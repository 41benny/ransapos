<?php

namespace App\Services;

use App\Models\CashSession;
use App\Models\SalesType;
use App\Support\Printing\ThermalShift;

class ShiftReportService
{
    public function __construct(private readonly PosDrawerExpenseService $drawer)
    {
    }

    /** ESC/POS laporan shift. Shift yang masih terbuka dicetak sebagai laporan sementara. */
    public function escposBase64(CashSession $session, ?string $printedBy = null): string
    {
        if ($session->status === 'open' && $this->drawer->isEnabled() && ! $session->isBackdateCorrection()) {
            $this->drawer->recalculateSessionTotals($session);
        }

        return ThermalShift::buildBase64($session, $this->stats($session), $printedBy);
    }

    /**
     * Bangun data ringkasan laporan shift, dipakai cetak web dan aplikasi Android.
     * Hanya penjualan selesai yang dihitung.
     *
     * @return array{
     *   paymentStats: array<int, array{name: string, count: int, total: float}>,
     *   salesTypeStats: array<int, array{name: string, count: int, total: float}>,
     *   categoryStats: array<int, array{name: string, qty: float, total: float}>,
     *   productStats: array<int, array{name: string, sku: string, unit: string, qty: float, total: float}>
     * }
     */
    public function stats(CashSession $session): array
    {
        $session->load(['outlet', 'user', 'sales' => fn ($query) => $query
            ->where('status', 'completed')
            ->with(['payments.paymentMethod', 'items.product.category'])]);

        $salesTypeLabels = SalesType::priceLevels();

        $paymentStats = [];
        $salesTypeStats = [];
        $categoryStats = [];
        $productStats = [];

        foreach ($session->sales as $sale) {
            $rawSalesType = strtolower(trim((string) ($sale->sales_type ?? '')));
            $salesTypeKey = $rawSalesType !== '' ? $rawSalesType : 'regular';
            $salesTypeName = $salesTypeLabels[$salesTypeKey] ?? ucfirst(str_replace('_', ' ', $salesTypeKey));

            if (!isset($salesTypeStats[$salesTypeKey])) {
                $salesTypeStats[$salesTypeKey] = [
                    'name' => $salesTypeName,
                    'count' => 0,
                    'total' => 0,
                ];
            }
            $salesTypeStats[$salesTypeKey]['count']++;
            $salesTypeStats[$salesTypeKey]['total'] += (float) $sale->total_amount;

            foreach ($sale->payments as $payment) {
                $methodName = $payment->paymentMethod->name ?? 'Unknown';

                if (!isset($paymentStats[$methodName])) {
                    $paymentStats[$methodName] = [
                        'name' => $methodName,
                        'count' => 0,
                        'total' => 0,
                    ];
                }

                $paymentStats[$methodName]['count']++;
                $paymentStats[$methodName]['total'] += (float) $payment->amount;
            }

            foreach ($sale->items as $item) {
                $categoryName = $item->product?->category?->name ?? 'Tanpa Kategori';

                if (!isset($categoryStats[$categoryName])) {
                    $categoryStats[$categoryName] = [
                        'name' => $categoryName,
                        'qty' => 0,
                        'total' => 0,
                    ];
                }
                $categoryStats[$categoryName]['qty'] += (float) $item->quantity;
                $categoryStats[$categoryName]['total'] += (float) $item->subtotal;

                $productSku = trim((string) ($item->product_sku ?? ''));
                $productName = (string) ($item->product_name ?? $item->product?->name ?? 'Item');
                $productUnit = trim((string) ($item->product?->unit ?? ''));
                $productKey = $productSku !== ''
                    ? 'SKU:' . strtoupper($productSku)
                    : (string) ($item->product_id ?? strtolower($productName));

                if (!isset($productStats[$productKey])) {
                    $productStats[$productKey] = [
                        'name' => $productName,
                        'sku' => $productSku,
                        'unit' => $productUnit,
                        'qty' => 0,
                        'total' => 0,
                    ];
                }

                if ($productStats[$productKey]['unit'] === '' && $productUnit !== '') {
                    $productStats[$productKey]['unit'] = $productUnit;
                }

                $productStats[$productKey]['qty'] += (float) $item->quantity;
                $productStats[$productKey]['total'] += (float) $item->subtotal;
            }
        }

        $sortByTotalDesc = static function (array $stats): array {
            return collect($stats)->sortByDesc('total')->values()->all();
        };

        $paymentStats = $sortByTotalDesc($paymentStats);
        $salesTypeStats = $sortByTotalDesc($salesTypeStats);
        $categoryStats = $sortByTotalDesc($categoryStats);
        $productStats = collect($productStats)
            ->sortBy(fn (array $item) => strtolower($item['name']))
            ->values()
            ->all();

        return compact('paymentStats', 'salesTypeStats', 'categoryStats', 'productStats');
    }
}
