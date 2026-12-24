<?php

namespace App\Http\Controllers\POS\Native;

use App\Exceptions\NativePosException;
use App\Http\Requests\POS\StoreDrawerCashInRequest;
use App\Http\Requests\POS\StoreDrawerExpenseRequest;
use App\Models\CashSessionExpense;
use App\Models\User;
use App\Services\PosDrawerExpenseService;
use Exception;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;

class ExpenseController extends NativePosController
{
    public function __construct(private readonly PosDrawerExpenseService $drawer)
    {
    }

    public function index(Request $request): JsonResponse
    {
        $enabled = $this->drawer->isEnabled();
        $session = $this->activeSession();
        if (! $enabled || ! $session) {
            return $this->ok([
                'enabled' => $enabled,
                'has_session' => $session !== null,
                'message' => $enabled
                    ? 'Buka shift terlebih dahulu sebelum mencatat pengeluaran.'
                    : 'Modul Pengeluaran Kios belum diaktifkan. Hubungi admin.',
            ]);
        }

        $account = fn ($row) => $row->only(['id', 'name', 'code', 'type']);

        return $this->ok([
            'enabled' => true,
            'has_session' => true,
            'on_hand' => $this->drawer->currentDrawerOnHand($session),
            'total_cash_expense' => (float) $session->total_cash_expense,
            'total_noncash_expense' => (float) $session->total_noncash_expense,
            'total_cash_in' => (float) $session->total_cash_in,
            'can_cash_in' => $this->canCashIn($request->user()),
            'max_per_transaction' => $this->drawer->maxPerTransaction(),
            'coa_accounts' => $this->drawer->selectableCoaAccounts()
                ->map(fn ($coa) => $coa->only(['id', 'code', 'name']))->values(),
            'payment_sources' => collect(CashSessionExpense::selectablePaymentSources())
                ->map(fn ($label, $key) => ['key' => $key, 'label' => $label])->values(),
            'source_accounts' => $this->drawer->selectableSourceAccounts((int) $session->outlet_id)
                ->map($account)->values(),
            'cash_in_sources' => $this->drawer->selectableCashInSources((int) $session->outlet_id)
                ->map($account)->values(),
            'ledger' => $this->drawer->ledgerFor($session)->map(fn (CashSessionExpense $row) => [
                'id' => $row->id,
                'direction' => $row->direction,
                'payment_source' => $row->payment_source,
                'status' => $row->status,
                'amount' => (float) $row->amount,
                'recipient_name' => $row->recipient_name,
                'description' => $row->description,
                'coa_name' => $row->coaAccount?->name,
                'source_account_name' => $row->sourceCashAccount?->name,
                'created_by' => $row->creator?->name,
                'created_at' => $row->created_at?->format('d/m H:i'),
                'void_reason' => $row->void_reason,
            ])->values(),
        ]);
    }

    public function store(StoreDrawerExpenseRequest $request): JsonResponse
    {
        $this->requireEnabled();
        $user = $request->user();
        $session = $this->requireActiveSession();
        $allowOverLimit = $user->hasPermission('pos.expense.override_limit') || $user->hasRole('admin');

        try {
            $expense = $this->drawer->record($session, $request->validated(), $user, $allowOverLimit);
        } catch (Exception $e) {
            return $this->fail($e->getMessage());
        }

        return $this->ok(['id' => $expense->id], 'Pengeluaran ' . $this->rupiah($expense) . ' tercatat.', 201);
    }

    public function storeCashIn(StoreDrawerCashInRequest $request): JsonResponse
    {
        $this->requireEnabled();
        $user = $request->user();
        if (! $this->canCashIn($user)) {
            return $this->fail('Anda tidak punya izin mencatat kas masuk laci.', 403);
        }
        $session = $this->requireActiveSession();

        try {
            $cashIn = $this->drawer->recordCashIn($session, $request->validated(), $user);
        } catch (Exception $e) {
            return $this->fail($e->getMessage());
        }

        return $this->ok(['id' => $cashIn->id], 'Kas masuk ' . $this->rupiah($cashIn) . ' tercatat.', 201);
    }

    public function void(Request $request, CashSessionExpense $expense): JsonResponse
    {
        $validated = $request->validate(
            ['void_reason' => 'required|string|max:200'],
            ['void_reason.required' => 'Alasan pembatalan wajib diisi.']
        );

        $session = $this->activeSession();
        if (! $session || (int) $expense->cash_session_id !== (int) $session->id) {
            return $this->fail('Baris ini bukan milik shift Anda yang sedang berjalan.', 403);
        }
        if ($expense->isCashIn() && ! $this->canCashIn($request->user())) {
            return $this->fail('Anda tidak punya izin membatalkan kas masuk laci.', 403);
        }

        try {
            $this->drawer->void($expense, $request->user(), $validated['void_reason']);
        } catch (Exception $e) {
            return $this->fail($e->getMessage());
        }

        return $this->ok(null, ($expense->isCashIn() ? 'Kas masuk' : 'Pengeluaran') . ' berhasil dibatalkan.');
    }

    private function requireEnabled(): void
    {
        if (! $this->drawer->isEnabled()) {
            throw new NativePosException('Modul Pengeluaran Kios belum diaktifkan. Hubungi admin.');
        }
    }

    private function canCashIn(User $user): bool
    {
        return $user->hasPermission('pos.session.cash_in') || $user->hasRole('admin');
    }

    private function rupiah(CashSessionExpense $row): string
    {
        return 'Rp ' . number_format((float) $row->amount, 0, ',', '.');
    }
}
