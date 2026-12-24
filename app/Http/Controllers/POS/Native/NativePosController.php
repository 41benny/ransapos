<?php

namespace App\Http\Controllers\POS\Native;

use App\Exceptions\NativePosException;
use App\Http\Controllers\Controller;
use App\Models\CashSession;
use App\Models\User;
use App\Services\CashSessionService;
use Illuminate\Http\JsonResponse;

/** Bentuk respons yang dipakai bersama oleh semua controller API POS native. */
abstract class NativePosController extends Controller
{
    protected function ok(mixed $data = null, ?string $message = null, int $status = 200): JsonResponse
    {
        return response()->json(array_filter([
            'success' => true,
            'message' => $message,
        ], fn ($value) => $value !== null) + ['data' => $data], $status);
    }

    protected function fail(string $message, int $status = 422): JsonResponse
    {
        return response()->json(['success' => false, 'message' => $message], $status);
    }

    protected function activeSession(): ?CashSession
    {
        $user = auth()->user();

        return app(CashSessionService::class)->getActiveSessionFor($user, (int) $user->outlet_id);
    }

    protected function requireActiveSession(): CashSession
    {
        return $this->activeSession()
            ?? throw new NativePosException('Tidak ada shift aktif. Buka shift terlebih dahulu.', 422, 'no_active_shift');
    }

    protected function serializeUser(User $user): array
    {
        return [
            'id' => $user->id,
            'name' => $user->name,
            'email' => $user->email,
            'outlet_id' => $user->outlet_id,
            'outlet_name' => $user->outlet?->name,
            'role' => $user->role?->name,
            'role_name' => $user->role?->display_name ?? $user->role?->name,
        ];
    }

    protected function serializeSession(CashSession $session): array
    {
        return [
            'id' => $session->id,
            'session_number' => $session->session_number,
            'outlet_id' => $session->outlet_id,
            'outlet_name' => $session->outlet?->name,
            'user_id' => $session->user_id,
            'user_name' => $session->user?->name,
            'status' => $session->status,
            'opening_balance' => (float) $session->opening_balance,
            'expected_balance' => (float) $session->calculateExpectedBalance(),
            'actual_balance' => $session->actual_balance !== null ? (float) $session->actual_balance : null,
            'difference' => (float) $session->difference,
            'total_sales' => (float) $session->total_sales,
            'total_cash' => (float) $session->total_cash,
            'total_non_cash' => (float) $session->total_non_cash,
            'total_cash_expense' => (float) $session->total_cash_expense,
            'total_noncash_expense' => (float) $session->total_noncash_expense,
            'total_cash_in' => (float) $session->total_cash_in,
            'retained_balance' => $session->retained_balance !== null ? (float) $session->retained_balance : null,
            'opened_at' => $session->opened_at?->format('d/m/Y H:i'),
            'closed_at' => $session->closed_at?->format('d/m/Y H:i'),
        ];
    }
}
