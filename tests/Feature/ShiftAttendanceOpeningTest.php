<?php

namespace Tests\Feature;

use App\Models\Attendance;
use App\Models\CashSession;
use App\Models\Outlet;
use App\Models\Role;
use App\Models\Setting;
use App\Models\Shift;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

class ShiftAttendanceOpeningTest extends TestCase
{
    use RefreshDatabase;

    private Outlet $outlet;
    private User $cashier;
    private Shift $shift;

    protected function setUp(): void
    {
        parent::setUp();
        Setting::setValue('pos_drawer_expense_enabled', false);
        $this->travelTo(now()->setDate(2026, 11, 5)->setTime(9, 0));
        $this->outlet = Outlet::factory()->create(['require_attendance_before_open' => true]);
        $role = Role::firstOrCreate(['name' => 'kasir'], ['display_name' => 'Kasir']);
        $this->cashier = User::factory()->create([
            'role_id' => $role->id, 'outlet_id' => $this->outlet->id,
            'attendance_pin' => Hash::make('123456'), 'is_active' => true,
        ]);
        $this->shift = Shift::create([
            'name' => 'Pagi', 'start_time' => '08:00', 'end_time' => '17:00',
            'is_active' => true, 'is_overnight' => false,
        ]);
        $this->actingAs($this->cashier);
    }

    private function attendance(array $attributes = [], ?User $employee = null): Attendance
    {
        return Attendance::create(array_replace([
            'user_id' => ($employee ?? $this->cashier)->id, 'logged_in_user_id' => $this->cashier->id,
            'outlet_id' => $this->outlet->id, 'shift_id' => $this->shift->id,
            'clock_in' => today()->setTime(8, 0), 'status' => 'present',
        ], $attributes));
    }

    private function openShift(?int $outletId = null)
    {
        return $this->from(route('pos.sessions.open'))->post(route('pos.sessions.store'), [
            'outlet_id' => $outletId ?? $this->outlet->id, 'opening_balance' => 0,
        ]);
    }

    private function assertBlocked($response): void
    {
        $response->assertRedirect(route('pos.sessions.open'))->assertSessionHasErrors('attendance');
        $this->assertSame(0, CashSession::count());
    }

    private function assertOpened($response): void
    {
        $response->assertRedirect(route('pos.dashboard'))->assertSessionHas('success');
        $this->assertSame(1, CashSession::count());
    }

    public function test_shared_cashier_can_open_once_any_employee_has_clocked_in(): void
    {
        $employee = User::factory()->create([
            'name' => 'Sari Dapur', 'outlet_id' => $this->outlet->id,
            'attendance_pin' => Hash::make('654321'), 'is_active' => true,
        ]);

        $this->get(route('pos.sessions.open'))->assertSuccessful()
            ->assertSee('Belum ada karyawan yang absen masuk')->assertSee('Absen Dulu')
            ->assertDontSee('Buka Shift</button>', false);
        $this->assertBlocked($this->openShift());

        // Karyawan absen atas nama sendiri lewat akun kasir bersama.
        $this->post(route('pos.attendance.clock-in'), [
            'employee_id' => $employee->id, 'pin' => '654321', 'shift_id' => $this->shift->id,
        ])->assertSessionHas('success');

        $this->get(route('pos.sessions.open'))->assertSuccessful()
            ->assertDontSee('Absen Dulu')->assertSee('Sari Dapur');
        $this->assertOpened($this->openShift());
    }

    public function test_attendance_elsewhere_finished_or_from_yesterday_does_not_count(): void
    {
        $this->attendance(['outlet_id' => Outlet::factory()->create()->id]);
        $this->attendance(['clock_out' => today()->setTime(8, 30)]);
        $this->attendance(['clock_in' => today()->subDay()->setTime(16, 0)]);

        $this->assertBlocked($this->openShift());
    }

    public function test_unfinished_overnight_attendance_from_yesterday_counts(): void
    {
        $this->shift->update(['start_time' => '22:00', 'end_time' => '06:00', 'is_overnight' => true]);
        $this->travelTo(today()->setTime(0, 30));
        $this->attendance(['clock_in' => today()->subDay()->setTime(22, 0)]);

        $this->assertOpened($this->openShift());
    }

    public function test_submitting_another_outlet_id_does_not_skip_the_rule(): void
    {
        $this->assertBlocked($this->openShift(Outlet::factory()->create()->id));
    }

    public function test_dashboard_reminds_who_has_clocked_in_today(): void
    {
        $this->get(route('pos.dashboard'))->assertSuccessful()
            ->assertSee('data-attendance-strip', false)->assertSee('belum ada');

        $this->attendance([], User::factory()->create(['name' => 'Erika', 'outlet_id' => $this->outlet->id]));
        $this->attendance(['clock_in' => today()->subDay()->setTime(9, 0)],
            User::factory()->create(['name' => 'Kemarin Saja', 'outlet_id' => $this->outlet->id]));

        $this->get(route('pos.dashboard'))->assertSuccessful()
            ->assertSee('Erika 08:00')->assertDontSee('Kemarin Saja');
        $this->get(route('pos.sales.create'))->assertSuccessful()
            ->assertSee('data-attendance-strip', false)->assertSee('Erika 08:00');

        $this->outlet->update(['require_attendance_before_open' => false]);
        $this->cashier->unsetRelation('outlet');
        $this->get(route('pos.dashboard'))->assertSuccessful()
            ->assertDontSee('data-attendance-strip', false);
    }

    public function test_outlet_with_the_switch_off_is_unaffected(): void
    {
        $this->outlet->update(['require_attendance_before_open' => false]);

        $this->get(route('pos.sessions.open'))->assertSuccessful()
            ->assertDontSee('Sudah absen masuk hari ini');
        $this->assertOpened($this->openShift());
    }

    public function test_admin_is_exempt(): void
    {
        $this->cashier->update(['role_id' => Role::firstOrCreate(['name' => 'admin'], ['display_name' => 'Admin'])->id]);
        $this->cashier->unsetRelation('role');

        $this->assertOpened($this->openShift());
    }

    public function test_superadmin_can_switch_the_rule_on_and_off_per_outlet(): void
    {
        $this->cashier->update(['role_id' => Role::firstOrCreate(['name' => 'superadmin'], ['display_name' => 'Superadmin'])->id]);
        $this->cashier->unsetRelation('role');
        $payload = [
            'code' => $this->outlet->code, 'name' => $this->outlet->name,
            'tax_rate' => 0, 'service_charge_rate' => 0, 'is_active' => 1,
        ];

        $this->get(route('admin.outlets.create'))->assertSee('wajib absen masuk sebelum buka shift');
        $this->get(route('admin.outlets.edit', $this->outlet))->assertSee('wajib absen masuk sebelum buka shift');

        $this->put(route('admin.outlets.update', $this->outlet), $payload)->assertSessionHasNoErrors();
        $this->assertFalse($this->outlet->fresh()->require_attendance_before_open);

        $this->put(route('admin.outlets.update', $this->outlet), $payload + ['require_attendance_before_open' => 1])
            ->assertSessionHasNoErrors();
        $this->assertTrue($this->outlet->fresh()->require_attendance_before_open);
    }
}
