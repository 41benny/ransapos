<?php

namespace App\Http\Controllers\POS\Native;

use App\Http\Requests\POS\CloseCashSessionRequest;
use App\Http\Requests\POS\OpenCashSessionRequest;
use App\Models\CashSession;
use App\Models\CashSessionExpense;
use App\Models\PackagingAdjustment;
use App\Models\SalesType;
use App\Services\CashSessionService;
use App\Services\PackagingService;
use App\Services\PosDrawerExpenseService;
use App\Services\ShiftAttendanceService;
use App\Services\ShiftReportService;
use Exception;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Validation\ValidationException;

class ShiftController extends NativePosController
{
    public function __construct(
        private readonly CashSessionService $cashSessions,
        private readonly PackagingService $packaging,
        private readonly PosDrawerExpenseService $drawer,
        private readonly ShiftAttendanceService $shiftAttendance,
        private readonly ShiftReportService $report,
    ) {
    }

    /**
     * Rantai modal awal dan kewajiban absen ditegakkan OpenCashSessionRequest,
     * aturan yang sama persis dengan form buka shift di web.
     */
    public function open(OpenCashSessionRequest $request): JsonResponse
    {
        $user = $request->user();
        $data = $request->validated();
        $reason = trim((string) ($data['opening_override_reason'] ?? ''));
        unset($data['opening_override_reason']);

        $suggested = $this->drawer->isEnabled()
            ? $this->cashSessions->suggestedOpeningBalance((int) $user->outlet_id)
            : null;
        if ($suggested !== null && abs($suggested - (float) $data['opening_balance']) >= 0.01) {
            $data['notes'] = trim(($data['notes'] ?? '') . sprintf(
                "\n[Modal awal diubah oleh %s: Rp %s menjadi Rp %s] %s",
                $user->name,
                number_format($suggested, 0, ',', '.'),
                number_format((float) $data['opening_balance'], 0, ',', '.'),
                $reason
            ));
        }

        try {
            [$session, $receivedCount] = DB::transaction(function () use ($request, $user, $data) {
                $session = $this->cashSessions->openSession(
                    $data,
                    $user,
                    $request->attributes->get('pos_device')?->id,
                    $request->ip()
                );

                return [$session, $this->savePackaging($request, $session)];
            });
        } catch (ValidationException $e) {
            throw $e;
        } catch (Exception $e) {
            return $this->fail('Gagal membuka shift: ' . $e->getMessage());
        }

        $message = "Shift berhasil dibuka! ({$session->session_number})";
        if ($receivedCount > 0) {
            $message .= " — {$receivedCount} item penerimaan pagi menunggu approval.";
        }

        return $this->ok($this->serializeSession($session->fresh(['outlet', 'user'])), $message, 201);
    }

    public function closeContext(): JsonResponse
    {
        $session = $this->activeSession();
        if (! $session) {
            return $this->ok(null);
        }

        $session->load(['sales' => fn ($query) => $query
            ->where('status', 'completed')
            ->with('payments.paymentMethod')]);

        $byMethod = fn ($sales) => $sales->flatMap->payments
            ->groupBy(fn ($payment) => $payment->paymentMethod?->name ?? 'Unknown')
            ->map(fn ($payments, $name) => [
                'name' => (string) $name,
                'count' => $payments->count(),
                'total' => (float) $payments->sum('amount'),
            ]);
        $paymentStats = $byMethod($session->sales)->values();
        // Kode bisa huruf besar (GO_FOOD) atau kecil (gofood), tergantung data outlet.
        $salesTypes = SalesType::query()->get()->keyBy(fn (SalesType $type) => strtolower($type->code));
        $salesTypeStats = $session->sales
            ->groupBy(fn ($sale) => strtolower(trim((string) $sale->sales_type)) ?: 'regular')
            ->map(fn ($sales, $code) => [
                'name' => (string) ($salesTypes->get($code)?->name ?? ucfirst(str_replace('_', ' ', $code))),
                // Hanya dibaca aplikasi 1.1.3 (baris Total Online).
                'is_online' => (bool) $salesTypes->get($code)?->isOnline(),
                'count' => $sales->count(),
                'total' => (float) $sales->sum('total_amount'),
                'payments' => $byMethod($sales)->sortByDesc('total')->values(),
            ])->sortByDesc('total')->values();
        $transactions = $session->sales->count();

        $drawerEnabled = $this->drawer->isEnabled() && ! $session->isBackdateCorrection();
        $expenses = $cashIns = collect();
        if ($drawerEnabled) {
            $this->drawer->recalculateSessionTotals($session);
            $session->refresh();
            $expenses = $this->drawer->expensesFor($session);
            $cashIns = $this->drawer->cashInsFor($session);
        }

        $packaging = $this->packaging->closingContext($session);

        return $this->ok([
            'session' => $this->serializeSession($session),
            'transactions_count' => $transactions,
            'payment_stats' => $paymentStats,
            'sales_type_stats' => $salesTypeStats,
            'drawer_enabled' => $drawerEnabled,
            'difference_tolerance' => $this->drawer->differenceTolerance(),
            'drawer_expenses' => $expenses->map(fn (CashSessionExpense $row) => $this->serializeDrawerRow(
                $row,
                CashSessionExpense::paymentSourceLabels()[$row->payment_source] ?? ''
            ))->values(),
            'drawer_cash_ins' => $cashIns->map(fn (CashSessionExpense $row) => $this->serializeDrawerRow(
                $row,
                $row->isOwnerCapital() ? 'uang pribadi pemilik' : ($row->sourceCashAccount?->name ?? 'akun kas outlet')
            ))->values(),
            'packaging_rows' => $packaging['rows'] ?? [],
            'has_pending_packaging' => (bool) ($packaging['has_pending'] ?? false),
            'dimsum_pieces_sold' => (int) ($packaging['dimsum_pieces_sold'] ?? 0),
            'unmapped_products' => collect($packaging['unmapped'] ?? [])->map(fn ($row) => [
                'product_name' => (string) ($row->product_name ?? '-'),
                'qty_sold' => (float) ($row->qty_sold ?? 0),
            ])->values(),
            'pending_clock_outs' => $this->shiftAttendance->pendingClockOuts($session)->map(fn ($attendance) => [
                'id' => $attendance->id,
                'user_name' => $attendance->user?->name ?? ('Karyawan #' . $attendance->user_id),
                'clock_in' => $attendance->clock_in?->format('H:i'),
            ])->values(),
            'pending_open_bills' => [],
        ]);
    }

    public function close(CloseCashSessionRequest $request, CashSession $cashSession): JsonResponse
    {
        $user = $request->user();
        if ((int) $cashSession->user_id !== (int) $user->id
            || (int) $cashSession->outlet_id !== (int) $user->outlet_id) {
            return $this->fail('Shift ini bukan milik akun Anda.', 403);
        }

        $data = $request->validated();

        try {
            $session = DB::transaction(function () use ($request, $cashSession, $data) {
                $this->shiftAttendance->assertCanClose($cashSession);
                if (! empty($data['packaging_physical'])) {
                    $this->packaging->saveClosings($cashSession, $data['packaging_physical']);
                }

                return $this->cashSessions->closeSession(
                    $cashSession,
                    (float) $data['actual_balance'],
                    $data['notes'] ?? null,
                    $request->attributes->get('pos_device')?->id,
                    $request->ip(),
                    (float) ($data['retained_balance'] ?? 0)
                );
            });
        } catch (ValidationException $e) {
            throw $e;
        } catch (Exception $e) {
            return $this->fail('Gagal menutup shift: ' . $e->getMessage());
        }

        $difference = (float) $session->difference;
        $suffix = $difference == 0.0 ? '' : sprintf(
            ' (%s Rp %s)',
            $difference > 0 ? 'Lebih' : 'Kurang',
            number_format(abs($difference), 0, ',', '.')
        );

        // Shift sudah tertutup; gagal menyiapkan cetakan tidak boleh terbaca sebagai gagal tutup.
        $slip = rescue(fn () => $this->report->escposBase64($session, $user->name));

        return $this->ok(
            ['session' => $this->serializeSession($session), 'escpos_base64' => $slip],
            "Shift berhasil ditutup!{$suffix}"
        );
    }

    /** Shift mana pun di outlet kasir ini, sama dengan aturan cetak di web. */
    public function escpos(Request $request, CashSession $cashSession): JsonResponse
    {
        if ((int) $cashSession->outlet_id !== (int) $request->user()->outlet_id) {
            return $this->fail('Shift tidak ditemukan di outlet ini.', 404);
        }

        return $this->slip($request, $cashSession);
    }

    /** Cetak ulang setelah shift ditutup, misalnya karena kertas habis. */
    public function lastClosedEscpos(Request $request): JsonResponse
    {
        $user = $request->user();
        $session = CashSession::query()
            ->where('user_id', $user->id)
            ->where('outlet_id', $user->outlet_id)
            ->where('status', 'closed')
            ->where(fn ($query) => $query
                ->whereNull('session_type')
                ->orWhere('session_type', '!=', 'backdate_correction'))
            ->orderByDesc('closed_at')
            ->orderByDesc('id')
            ->first();

        return $session
            ? $this->slip($request, $session)
            : $this->fail('Belum ada shift yang ditutup.', 404);
    }

    private function slip(Request $request, CashSession $session): JsonResponse
    {
        return $this->ok([
            'session_id' => $session->id,
            'session_number' => $session->session_number,
            'is_final' => $session->status === 'closed',
            'escpos_base64' => $this->report->escposBase64($session, $request->user()->name),
        ]);
    }

    /** @return int jumlah item "Penerimaan Pagi" yang menunggu approval */
    private function savePackaging(OpenCashSessionRequest $request, CashSession $session): int
    {
        $itemIds = $this->packaging->activeItems()->pluck('id')->all();
        $defaults = $this->packaging->openingDefaults($session->outlet_id);

        // Hitungan manual hanya untuk shift pertama. Setelah itu saldo awal
        // selalu dari closing terakhir (di web kolomnya readonly).
        $openings = $defaults !== []
            ? collect($itemIds)->mapWithKeys(fn ($id) => [$id => $defaults[$id] ?? 0])->all()
            : collect($request->validated('packaging', []))->only($itemIds)->all();
        if ($openings !== []) {
            $this->packaging->saveOpenings($session, $openings, $request->user());
        }

        $received = collect((array) $request->input('packaging_received', []))
            ->only($itemIds)
            ->filter(fn ($qty) => is_numeric($qty) && $qty > 0);
        foreach ($received as $itemId => $qty) {
            PackagingAdjustment::create([
                'cash_session_id' => $session->id,
                'outlet_id' => $session->outlet_id,
                'packaging_item_id' => (int) $itemId,
                'type' => 'in',
                'qty' => (float) $qty,
                'reason' => 'Penerimaan Pagi',
                'status' => 'pending',
                'requested_by' => $request->user()->id,
            ]);
        }

        return $received->count();
    }

    private function serializeDrawerRow(CashSessionExpense $row, string $source): array
    {
        return [
            'id' => $row->id,
            'description' => (string) $row->description,
            'recipient_name' => (string) ($row->recipient_name ?? '-'),
            'source_label' => $source,
            'amount' => (float) $row->amount,
        ];
    }
}
