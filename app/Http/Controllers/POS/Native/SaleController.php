<?php

namespace App\Http\Controllers\POS\Native;

use App\Exceptions\NativePosException;
use App\Http\Controllers\POS\SaleController as WebSaleController;
use App\Http\Requests\POS\NativeStoreSaleRequest;
use App\Models\Payment;
use App\Models\Product;
use App\Models\Sale;
use App\Models\SalesType;
use App\Support\Printing\ThermalReceipt;
use Carbon\Carbon;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Throwable;

/**
 * Simpan, void, dan otorisasi diskon diteruskan ke controller POS web supaya
 * aturan transaksi (shift, stok, idempotency, token) hanya ada di satu tempat.
 */
class SaleController extends NativePosController
{
    public function __construct(private readonly WebSaleController $web)
    {
    }

    public function store(NativeStoreSaleRequest $request): JsonResponse
    {
        $data = $request->validated();

        // Dicek lebih dulu dari harga: transaksi yang sudah tersimpan tetap
        // harus bisa dijawab walau harga produk berubah sesudahnya.
        $saved = Sale::query()
            ->with(['items', 'payments'])
            ->where('idempotency_key', $data['idempotency_key'])
            ->where('outlet_id', $request->user()->outlet_id)
            ->where('cash_session_id', $data['cash_session_id'])
            ->first();
        if ($saved) {
            return $this->isSameOrder($saved, $data)
                ? $this->saleResponse($saved, 'Transaksi sudah tersimpan')
                : response()->json([
                    'success' => false,
                    'code' => 'order_already_saved',
                    'message' => "Pesanan sebelumnya sudah tersimpan sebagai {$saved->invoice_number}, tetapi isinya berbeda dengan keranjang sekarang.",
                    'data' => [
                        'sale_id' => $saved->id,
                        'invoice_number' => $saved->invoice_number,
                        'total_amount' => (float) $saved->total_amount,
                    ],
                ], 409);
        }

        $this->rejectOutdatedPrices($data, (int) $request->user()->outlet_id);

        $response = $this->web->store($request);
        $payload = $response->getData(true);
        if (! ($payload['success'] ?? false)) {
            return $this->fail(
                implode(': ', array_filter([$payload['message'] ?? 'Gagal menyimpan transaksi', $payload['error'] ?? null])),
                $response->getStatusCode()
            );
        }

        return $this->saleResponse(
            Sale::findOrFail($payload['data']['sale_id']),
            $payload['message'],
            $response->getStatusCode()
        );
    }

    public function authorizeManualDiscount(Request $request): JsonResponse
    {
        return $this->web->authorizeManualDiscount($request);
    }

    public function void(Request $request, Sale $sale): JsonResponse
    {
        if (! $this->ownsSale($request, $sale)) {
            return $this->fail('Transaksi tidak ditemukan di outlet ini.', 404);
        }

        return $this->web->void($request, $sale);
    }

    public function escpos(Request $request, Sale $sale): JsonResponse
    {
        if (! $this->ownsSale($request, $sale)) {
            return $this->fail('Transaksi tidak ditemukan di outlet ini.', 404);
        }

        return $this->ok([
            'sale_id' => $sale->id,
            'invoice_number' => $sale->invoice_number,
            'customer_base64' => ThermalReceipt::buildBase64($sale),
        ]);
    }

    public function recapEscpos(Request $request): JsonResponse
    {
        $request->validate(['date_from' => 'nullable|date', 'date_to' => 'nullable|date']);
        $request->merge(['print' => 1, 'format' => 'escpos', 'view' => 'product']);

        return $this->web->history($request);
    }

    public function history(Request $request): JsonResponse
    {
        $validated = $request->validate([
            'q' => 'nullable|string|max:100',
            'date_from' => 'nullable|date',
            'date_to' => 'nullable|date',
            'limit' => 'nullable|integer|min:1|max:100',
            'cursor' => 'nullable|string|max:500',
        ]);
        $user = $request->user();

        $from = Carbon::parse($validated['date_from'] ?? today())->startOfDay();
        $to = Carbon::parse($validated['date_to'] ?? today())->startOfDay();
        if ($from->gt($to)) {
            [$from, $to] = [$to, $from];
        }
        // Rentang maksimal satu bulan, sama dengan riwayat di web.
        $from = $from->max($to->copy()->subMonthNoOverflow());

        // Dibatasi ke shift milik kasir ini, bukan `sales.user_id`, supaya
        // transaksi backdate yang menempel ke shift-nya tetap terlihat.
        $base = Sale::query()
            ->where('outlet_id', $user->outlet_id)
            ->whereHas('cashSession', fn ($query) => $query
                ->whereIn('status', ['open', 'closed'])
                ->where('user_id', $user->id))
            ->whereDate('sale_date', '>=', $from->toDateString())
            ->whereDate('sale_date', '<=', $to->toDateString());

        $search = trim((string) ($validated['q'] ?? ''));
        $page = (clone $base)
            ->with(['items', 'customer', 'payments.paymentMethod'])
            ->when($search !== '', function ($query) use ($search) {
                $like = '%' . addcslashes($search, '\\%_') . '%';
                $query->where(fn ($match) => $match
                    ->where('invoice_number', 'like', $like)
                    ->orWhere('customer_name', 'like', $like)
                    ->orWhereHas('customer', fn ($customer) => $customer->where('name', 'like', $like))
                    ->orWhereHas('items', fn ($item) => $item->where('product_name', 'like', $like)));
            })
            ->orderByDesc('created_at')
            ->orderByDesc('id')
            ->cursorPaginate((int) ($validated['limit'] ?? 50));

        $completed = (clone $base)->where('status', 'completed');
        $count = (clone $completed)->count();
        $gross = (float) (clone $completed)->sum('total_amount');

        $breakdown = Payment::query()
            ->whereIn('sale_id', (clone $completed)->select('id'))
            ->leftJoin('payment_methods', 'payment_methods.id', '=', 'payments.payment_method_id')
            ->selectRaw("COALESCE(payment_methods.name, 'Tanpa Metode') as method_name")
            ->selectRaw('SUM(payments.amount) as total_amount, COUNT(payments.id) as payment_count')
            ->groupBy('payment_methods.name')
            ->orderByDesc('total_amount')
            ->get();

        return $this->ok([
            'filters' => [
                'date_from' => $from->toDateString(),
                'date_to' => $to->toDateString(),
                'q' => $search,
            ],
            'next_cursor' => $page->nextCursor()?->encode() ?? '',
            'summary' => [
                'transactions' => $count,
                'void_transactions' => (clone $base)->where('status', 'cancelled')->count(),
                'gross_sales' => $gross,
                'avg_ticket' => $count > 0 ? $gross / $count : 0.0,
                'server_now_epoch_ms' => now()->getTimestampMs(),
            ],
            'payment_breakdown' => $breakdown->map(fn ($row) => [
                'method_name' => (string) $row->method_name,
                'total_amount' => (float) $row->total_amount,
                'payment_count' => (int) $row->payment_count,
            ]),
            'sales' => $page->getCollection()->map(fn (Sale $sale) => $this->serializeSale($sale))->values(),
        ]);
    }

    private function serializeSale(Sale $sale): array
    {
        return [
            'id' => $sale->id,
            'invoice_number' => $sale->invoice_number,
            'customer_name' => $sale->customer?->name ?? $sale->customer_name,
            'sales_type' => $sale->sales_type,
            'status' => $sale->status,
            'subtotal' => (float) $sale->subtotal,
            'discount_amount' => (float) $sale->discount_amount,
            'tax_amount' => (float) $sale->tax_amount,
            'service_charge_amount' => (float) $sale->service_charge_amount,
            'total_amount' => (float) $sale->total_amount,
            'created_at' => $sale->created_at?->format('d/m/Y H:i'),
            'created_at_epoch_ms' => $sale->created_at?->getTimestampMs(),
            'has_kitchen_items' => false,
            'items' => $sale->items->map(fn ($item) => [
                'id' => (int) $item->id,
                'product_name' => $item->product_name,
                'quantity' => (float) $item->quantity,
                'unit_price' => (float) $item->unit_price,
                'subtotal' => (float) $item->subtotal,
                'notes' => $item->notes,
            ])->values(),
            'payments' => $sale->payments->map(fn ($payment) => [
                'method_name' => $payment->paymentMethod?->name ?? 'Metode',
                'amount' => (float) $payment->amount,
            ])->values(),
        ];
    }

    private function saleResponse(Sale $sale, string $message, int $status = 200): JsonResponse
    {
        return $this->ok([
            'sale_id' => $sale->id,
            'invoice_number' => $sale->invoice_number,
            'customer_name' => $sale->customer?->name ?? $sale->customer_name,
            'total_amount' => (float) $sale->total_amount,
            'customer_escpos_base64' => $this->receipt($sale) ?? '',
        ], $message, $status);
    }

    /** Kunci yang sama hanya boleh dijawab "tersimpan" untuk isi pesanan yang sama. */
    private function isSameOrder(Sale $sale, array $data): bool
    {
        $items = fn ($rows) => collect($rows)->map(fn ($row) => sprintf(
            '%d|%.2f|%.2f', $row['product_id'], $row['quantity'], $row['unit_price']
        ))->sort()->values()->all();
        $payments = fn ($rows) => collect($rows)->map(fn ($row) => sprintf(
            '%d|%.2f', $row['payment_method_id'], $row['amount']
        ))->sort()->values()->all();

        $sentPayments = $data['payments'] ?? [[
            'payment_method_id' => $data['payment_method_id'] ?? 0,
            'amount' => $data['payment_amount'] ?? 0,
        ]];

        return $items($sale->items) === $items($data['items'])
            && $payments($sale->payments) === $payments($sentPayments);
    }

    /**
     * Daftar harga di tablet bisa tertinggal dari admin. Kanal online dikecualikan
     * karena harganya memang boleh diketik manual, sama seperti di web.
     */
    private function rejectOutdatedPrices(array $data, int $outletId): void
    {
        $salesType = trim((string) ($data['sales_type'] ?? '')) ?: 'regular';
        if (SalesType::isOnlineCode($salesType)) {
            return;
        }

        $products = Product::whereIn('id', array_column($data['items'], 'product_id'))->get()->keyBy('id');
        $changed = [];
        foreach ($data['items'] as $item) {
            $product = $products[$item['product_id']];
            // Urutan cadangan ini sama dengan daftar harga di layar kasir.
            $price = $product->getPriceByLevelAndOutlet($salesType, $outletId);
            if ($price <= 0) {
                $price = $product->getPriceByLevelAndOutlet('regular', $outletId);
            }
            if ($price <= 0) {
                $price = (float) $product->selling_price;
            }
            if (abs($price - (float) $item['unit_price']) >= 0.01) {
                $changed[] = $product->name;
            }
        }

        if ($changed !== []) {
            throw new NativePosException(
                'Harga sudah berubah: ' . implode(', ', array_unique($changed)) . '. Periksa total terbaru lalu bayar lagi.',
                422,
                'price_changed'
            );
        }
    }

    private function ownsSale(Request $request, Sale $sale): bool
    {
        return (int) $sale->outlet_id === (int) $request->user()->outlet_id;
    }

    /** Gagal menyusun struk tidak boleh membuat transaksi tersimpan tampak gagal. */
    private function receipt(Sale $sale): ?string
    {
        try {
            return ThermalReceipt::buildBase64($sale);
        } catch (Throwable $e) {
            report($e);

            return null;
        }
    }
}
