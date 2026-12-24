<?php

namespace App\Http\Controllers\POS\Native;

use App\Exceptions\NativePosException;
use App\Models\Attendance;
use App\Models\Shift;
use App\Models\User;
use App\Services\AttendanceMetricsService;
use App\Services\NativePosAuthService;
use App\Services\ShiftAttendanceService;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Illuminate\Support\Facades\Log;

/** Aturannya mengikuti App\Http\Controllers\POS\AttendanceController (web). */
class AttendanceController extends NativePosController
{
    public function __construct(
        private readonly AttendanceMetricsService $metrics,
        private readonly ShiftAttendanceService $shiftAttendance,
        private readonly NativePosAuthService $auth,
    ) {
    }

    public function index(Request $request): JsonResponse
    {
        $cashier = $request->user();

        // Karyawan titipan yang sudah absen di sini ikut tampil agar bisa clock-out.
        $crossOutletIds = $this->shiftAttendance->forCashierDay(Attendance::query(), $cashier)
            ->where('outlet_id', $cashier->outlet_id)
            ->where('is_cross_outlet', true)
            ->pluck('user_id');

        $employees = $this->employees($cashier)
            ->where(fn ($query) => $query
                ->where('outlet_id', $cashier->outlet_id)
                ->orWhereIn('id', $crossOutletIds))
            ->orderBy('name')
            ->get();

        return $this->ok([
            'employees' => $employees->map(fn (User $user) => $this->serializeEmployee($user, $cashier))->values(),
            'shifts' => Shift::availableOn(today())->get()->map(fn (Shift $shift) => [
                'id' => $shift->id,
                'name' => $shift->name,
                'start_time' => substr((string) $shift->start_time, 0, 5),
                'end_time' => substr((string) $shift->end_time, 0, 5),
            ])->values(),
        ]);
    }

    /** Cari karyawan outlet lain (kasir rolling); sengaja tidak tampil otomatis. */
    public function search(Request $request): JsonResponse
    {
        $keyword = trim($request->validate(['q' => 'required|string|min:3|max:50'])['q']);
        $cashier = $request->user();

        $employees = $this->employees($cashier)
            ->where(fn ($query) => $query
                ->whereNull('outlet_id')
                ->orWhere('outlet_id', '!=', $cashier->outlet_id))
            ->where('name', 'like', '%' . addcslashes($keyword, '\\%_') . '%')
            ->orderBy('name')
            ->limit(12)
            ->get();

        return $this->ok([
            'employees' => $employees->map(fn (User $user) => $this->serializeEmployee($user, $cashier))->values(),
        ]);
    }

    public function clockIn(Request $request): JsonResponse
    {
        $validated = $request->validate([
            'employee_id' => 'required|integer|exists:users,id',
            'pin' => ['required', 'string', 'regex:/\A[0-9]{6}\z/'],
            'shift_id' => 'required|integer|exists:shifts,id',
        ], ['pin.regex' => 'PIN harus 6 digit angka.']);
        $cashier = $request->user();

        $shift = Shift::findOrFail($validated['shift_id']);
        if (! $shift->is_active || ! $shift->appliesOn(today())) {
            return $this->fail("Shift \"{$shift->name}\" tidak aktif atau tidak berlaku untuk hari ini.");
        }

        $employee = $this->verifyPin((int) $validated['employee_id'], $validated['pin']);
        $isCrossOutlet = (int) $employee->outlet_id !== (int) $cashier->outlet_id;
        $clockIn = now();
        $arrival = $this->metrics->arrivalMetrics($shift, $clockIn);

        $attendance = DB::transaction(function () use ($request, $cashier, $employee, $shift, $isCrossOutlet, $clockIn, $arrival) {
            // Dikunci supaya dua ketukan beruntun tidak membuat dua absensi.
            User::query()->whereKey($employee->id)->lockForUpdate()->first();
            if ($this->openAttendance($cashier, $employee)) {
                return null;
            }

            return Attendance::create([
                'user_id' => $employee->id,
                'logged_in_user_id' => $cashier->id,
                'outlet_id' => $cashier->outlet_id,
                'home_outlet_id' => $employee->outlet_id,
                'is_cross_outlet' => $isCrossOutlet,
                'shift_id' => $shift->id,
                'clock_in' => $clockIn,
                'status' => $arrival['status'],
                'late_minutes' => $arrival['late_minutes'],
                'ip_address' => $request->ip(),
                'user_agent' => $request->userAgent(),
            ]);
        });
        if (! $attendance) {
            return $this->fail('Karyawan sudah melakukan clock-in hari ini.');
        }

        $this->logUnusual($attendance);

        $status = $arrival['status'] === 'late' ? "terlambat {$arrival['late_minutes']} menit" : 'tepat waktu';
        $origin = $isCrossOutlet ? ' [titipan dari ' . ($employee->outlet?->name ?? 'outlet lain') . ']' : '';

        return $this->ok(null, "Clock-in berhasil untuk {$employee->name} - Shift {$shift->name} ({$status}){$origin}");
    }

    public function clockOut(Request $request): JsonResponse
    {
        $validated = $request->validate([
            'employee_id' => 'required|integer|exists:users,id',
            'pin' => ['required', 'string', 'regex:/\A[0-9]{6}\z/'],
        ], ['pin.regex' => 'PIN harus 6 digit angka.']);
        $cashier = $request->user();

        $employee = $this->verifyPin((int) $validated['employee_id'], $validated['pin']);
        $attendance = $this->openAttendance($cashier, $employee);
        if (! $attendance) {
            return $this->fail('Karyawan belum melakukan clock-in hari ini.');
        }

        $clockOut = now();
        $attendance->loadMissing(['shift', 'outlet']);
        $departure = $this->metrics->departureMetrics($attendance->shift, $attendance->clock_in, $clockOut);
        $attendance->update(array_merge($departure, ['clock_out' => $clockOut]));

        $extra = match (true) {
            $departure['early_leave_minutes'] > 0 => " (pulang cepat {$departure['early_leave_minutes']} menit)",
            $departure['overtime_minutes'] > 0 => " (lembur {$departure['overtime_minutes']} menit)",
            default => '',
        };
        if ((int) $attendance->outlet_id !== (int) $cashier->outlet_id) {
            $extra .= ' - absen masuk tercatat di ' . ($attendance->outlet?->name ?? 'outlet lain');
        }

        return $this->ok(
            null,
            "Clock-out berhasil untuk {$employee->name}. Durasi kerja: {$attendance->getDurationFormatted()}{$extra}"
        );
    }

    private function employees(User $cashier)
    {
        return User::query()
            ->where('is_active', true)
            ->whereNotNull('attendance_pin')
            ->with(['role', 'outlet', 'attendances' => fn ($query) => $this->shiftAttendance
                ->forCashierDay($query, $cashier)
                ->with('shift')
                ->latest()]);
    }

    private function openAttendance(User $cashier, User $employee): ?Attendance
    {
        return $this->shiftAttendance->forCashierDay(Attendance::query(), $cashier)
            ->where('user_id', $employee->id)
            ->whereNull('clock_out')
            ->first();
    }

    private function verifyPin(int $employeeId, string $pin): User
    {
        $employee = User::with('outlet')->findOrFail($employeeId);
        if (! $employee->is_active || ! $employee->attendance_pin) {
            throw new NativePosException('Karyawan tidak aktif atau belum punya PIN absensi.');
        }

        // Kunci yang sama dengan web: jatah tebakan PIN tidak berlipat dua.
        $key = 'attendance-pin:' . $employee->id;
        $this->auth->countAttempt('PIN salah', $key);
        if (! Hash::check($pin, $employee->attendance_pin)) {
            // 422, bukan 401: aplikasi menganggap 401 sebagai sesi login habis.
            throw new NativePosException('PIN salah.', 422, 'pin_invalid');
        }
        $this->auth->clearAttempts($key);

        return $employee;
    }

    private function logUnusual(Attendance $attendance): void
    {
        if ($attendance->is_cross_outlet) {
            Log::info('Absensi lintas outlet', [
                'attendance_id' => $attendance->id,
                'employee_id' => $attendance->user_id,
                'home_outlet_id' => $attendance->home_outlet_id,
                'work_outlet_id' => $attendance->outlet_id,
                'logged_in_user_id' => $attendance->logged_in_user_id,
            ]);
        }

        $recent = Attendance::where('logged_in_user_id', $attendance->logged_in_user_id)
            ->where('outlet_id', $attendance->outlet_id)
            ->where('clock_in', '>=', now()->subMinutes(2))
            ->count();
        if ($recent > 3) {
            Log::warning('Anomali absensi terdeteksi', [
                'logged_in_user_id' => $attendance->logged_in_user_id,
                'outlet_id' => $attendance->outlet_id,
                'count' => $recent,
            ]);
        }
    }

    private function serializeEmployee(User $employee, User $cashier): array
    {
        $active = $employee->attendances->first(fn (Attendance $row) => $row->clock_out === null);
        $completed = $employee->attendances->first(fn (Attendance $row) => $row->clock_out !== null);

        return [
            'id' => $employee->id,
            'name' => $employee->name,
            'role_name' => $employee->role?->display_name ?? 'Staff',
            'outlet_name' => $employee->outlet?->name,
            'is_cross_outlet' => (int) $employee->outlet_id !== (int) $cashier->outlet_id,
            'active_attendance' => $active ? [
                'id' => $active->id,
                'shift_id' => $active->shift_id,
                'shift_name' => $active->shift?->name,
                'clock_in' => $active->clock_in?->format('H:i'),
                'status' => $active->status,
                'late_minutes' => (int) $active->late_minutes,
            ] : null,
            'completed_attendance' => $completed ? [
                'id' => $completed->id,
                'shift_name' => $completed->shift?->name,
                'clock_in' => $completed->clock_in?->format('H:i'),
                'clock_out' => $completed->clock_out?->format('H:i'),
                'duration' => $completed->getDurationFormatted(),
            ] : null,
        ];
    }
}
