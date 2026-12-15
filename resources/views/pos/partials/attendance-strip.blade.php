{{--
    Pengingat absen di layar yang dipakai kru sepanjang hari. Hanya tampil di
    outlet yang mewajibkan absen sebelum buka shift. Tidak mengunci apa pun:
    tujuannya supaya karyawan yang datang belakangan melihat namanya belum ada.
--}}
@php
    $stripOutlet = auth()->user()?->outlet;
    $stripAttendances = $stripOutlet?->require_attendance_before_open
        ? app(\App\Services\ShiftAttendanceService::class)->clockedInToday($stripOutlet)
        : null;
@endphp
@if($stripAttendances !== null)
<div v-pre class="{{ $stripClass ?? '' }} flex items-center gap-3 text-sm {{ $stripAttendances->isEmpty() ? 'bg-amber-50 text-amber-800' : 'text-gray-700' }}" data-attendance-strip>
    <span class="font-semibold whitespace-nowrap">Sudah absen hari ini:</span>
    <span class="flex-1 min-w-0 truncate">
        @forelse($stripAttendances as $attendance)
            {{ $attendance->user?->name ?? 'Karyawan #' . $attendance->user_id }} {{ $attendance->clock_in->format('H:i') }}@if($attendance->clock_out) (pulang)@endif{{ $loop->last ? '' : ',' }}
        @empty
            belum ada
        @endforelse
    </span>
    <a href="{{ route('pos.attendance.index') }}"
       class="shrink-0 px-3 py-1 rounded-lg bg-amber-500 hover:bg-amber-400 text-white text-xs font-bold">
        Absen
    </a>
</div>
@endif
