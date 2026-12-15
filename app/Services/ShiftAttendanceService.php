<?php

namespace App\Services;

use App\Models\Attendance;
use App\Models\CashSession;
use App\Models\Outlet;
use App\Models\Setting;
use App\Models\User;
use Illuminate\Database\Eloquent\Collection;
use Illuminate\Database\Eloquent\Builder;
use Illuminate\Database\Eloquent\Relations\Relation;
use Illuminate\Support\Carbon;
use Illuminate\Validation\ValidationException;

class ShiftAttendanceService
{
    public const SETTING = 'require_attendance_checkout_before_close';

    public function dayStartFor(User $cashier): Carbon
    {
        $session = CashSession::query()->where('user_id', $cashier->id)
            ->where('outlet_id', $cashier->outlet_id)->where('status', 'open')
            ->where(fn ($query) => $query->whereNull('session_type')->orWhere('session_type', '!=', 'backdate_correction'))
            ->latest('opened_at')->first();

        return $session ? $session->opened_at->copy()->startOfDay() : today();
    }

    public function pendingClockOuts(CashSession $session): Collection
    {
        if ($session->isBackdateCorrection() || !Setting::getBool(self::SETTING, true)) {
            return new Collection();
        }

        // Include employees arriving before the drawer opened and shifts crossing midnight.
        // Use the physical attendance outlet, including employees visiting from another outlet.
        return Attendance::query()->with('user:id,name')
            ->where('outlet_id', $session->outlet_id)
            ->whereBetween('clock_in', [$session->opened_at->copy()->startOfDay(), now()])
            ->whereNull('clock_out')->orderBy('clock_in')->get();
    }

    public function forCashierDay(Builder|Relation $query, User $cashier): Builder
    {
        $query = $query instanceof Relation ? $query->getQuery() : $query;
        $start = $this->dayStartFor($cashier);

        // Keep today's history visible, plus unfinished attendance from an overnight drawer shift.
        return $query->where('clock_in', '<=', now())->where(function ($query) use ($start) {
            $query->whereDate('clock_in', today())
                ->orWhere(fn ($query) => $query->where('clock_in', '>=', $start)->whereNull('clock_out'));
        });
    }

    /**
     * Alasan shift belum boleh dibuka di outlet ini, atau null kalau boleh.
     *
     * Syaratnya minimal satu karyawan sudah absen masuk di outlet, BUKAN akun yang
     * login: outlet memakai akun kasir bersama, sedangkan karyawan absen atas nama
     * sendiri lewat PIN. Admin dikecualikan supaya outlet tetap bisa dibuka darurat.
     */
    public function openingBlockReason(User $cashier, ?Outlet $outlet): ?string
    {
        if (!$outlet?->require_attendance_before_open || $cashier->hasRole(['admin', 'manager', 'superadmin'])) {
            return null;
        }

        // Absensi kemarin hanya berlaku untuk shift lewat tengah malam yang belum
        // selesai. Lupa check-out kemarin tidak boleh dihitung sebagai hadir hari ini.
        $isPresent = Attendance::query()->with('shift')
            ->where('outlet_id', $outlet->id)
            ->whereNull('clock_out')
            ->whereBetween('clock_in', [today()->subDay(), now()])
            ->get()
            ->contains(fn (Attendance $attendance) => $attendance->clock_in->isToday()
                || ($attendance->shift?->is_overnight && now()->lte($attendance->shift->endFor($attendance->clock_in))));

        if ($isPresent) {
            return null;
        }

        return 'Belum ada karyawan yang absen masuk hari ini di outlet ini. Absen dulu, lalu buka shift.';
    }

    /**
     * Absensi masuk hari ini di outlet, untuk pengingat di layar buka shift dan kasir.
     */
    public function clockedInToday(Outlet $outlet): Collection
    {
        return Attendance::query()->with('user:id,name')
            ->where('outlet_id', $outlet->id)
            ->whereBetween('clock_in', [today(), now()])
            ->orderBy('clock_in')->get();
    }

    public function assertCanClose(CashSession $session): void
    {
        $pending = $this->pendingClockOuts($session);
        if ($pending->isEmpty()) {
            return;
        }

        $names = $pending->map(fn (Attendance $attendance) => $attendance->user?->name ?? 'Karyawan #' . $attendance->user_id)
            ->unique()->implode(', ');

        throw ValidationException::withMessages([
            'attendance' => 'Shift belum bisa ditutup. Karyawan yang belum check-out absensi: ' . $names . '. Selesaikan check-out di menu Absensi terlebih dahulu.',
        ]);
    }
}
