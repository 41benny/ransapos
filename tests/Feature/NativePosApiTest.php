<?php

namespace Tests\Feature;

use App\Models\Attendance;
use App\Models\CashSession;
use App\Models\CashSessionExpense;
use App\Models\Outlet;
use App\Models\PaymentMethod;
use App\Models\PosDevice;
use App\Models\Product;
use App\Models\ProductCategory;
use App\Models\Role;
use App\Models\Sale;
use App\Models\SalesType;
use App\Models\Setting;
use App\Models\Shift;
use App\Models\User;
use App\Models\VoidToken;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;
use Illuminate\Testing\TestResponse;
use PHPUnit\Framework\Attributes\DataProvider;
use Tests\TestCase;

class NativePosApiTest extends TestCase
{
    use RefreshDatabase;

    private const API = '/pos/native-api';

    private Outlet $outlet;
    private User $cashier;

    protected function setUp(): void
    {
        parent::setUp();
        $this->travelTo(now()->setDate(2026, 11, 5)->setTime(9, 0));
        Setting::setValue('pos_drawer_expense_enabled', true);
        $this->outlet = Outlet::factory()->create(['tax_rate' => 0, 'service_charge_rate' => 0, 'is_active' => true]);
        $this->cashier = $this->user('kasir', $this->outlet);
    }

    // ---- Alat bantu ---------------------------------------------------------

    private function user(string $role, Outlet $outlet, array $attributes = []): User
    {
        return User::factory()->create(array_replace([
            'role_id' => Role::firstOrCreate(['name' => $role], ['display_name' => ucfirst($role)])->id,
            'outlet_id' => $outlet->id,
            'password' => Hash::make('rahasia-tes'),
            'attendance_pin' => Hash::make('123456'),
            'is_active' => true,
        ], $attributes));
    }

    private function pairingCode(?Outlet $outlet = null, string $code = '555111'): string
    {
        PosDevice::create([
            'outlet_id' => ($outlet ?? $this->outlet)->id,
            'device_type' => 'kasir',
            'pairing_code' => $code,
            'pairing_expires_at' => now()->addMinutes(15),
            'is_active' => true,
        ]);

        return $code;
    }

    /** Request dengan header eksplisit; user dari request sebelumnya dibuang. */
    private function api(string $method, string $path, array $data = [], array $headers = [], string $ip = '10.0.0.1'): TestResponse
    {
        $this->app['auth']->forgetGuards();
        $this->flushHeaders();
        $this->withServerVariables(['REMOTE_ADDR' => $ip]);

        return $this->json($method, self::API . $path, $data, $headers);
    }

    /** @return array<string, string> header perangkat + login */
    private function login(?User $user = null, string $code = '555111'): array
    {
        $user ??= $this->cashier;
        $response = $this->api('POST', '/auth/login', [
            'email' => $user->email,
            'password' => 'rahasia-tes',
            'pairing_code' => $this->pairingCode($user->outlet, $code),
            'device_name' => 'Tablet Kasir',
        ])->assertOk();

        return [
            'X-Pos-Device-Token' => $response->json('data.device_token'),
            'Authorization' => 'Bearer ' . $response->json('data.auth_token'),
        ];
    }

    private function openShift(array $headers, float $balance = 100000, array $extra = []): TestResponse
    {
        return $this->api('POST', '/sessions/open', ['opening_balance' => $balance] + $extra, $headers);
    }

    private function product(): Product
    {
        SalesType::firstOrCreate(['code' => 'regular'], ['name' => 'Regular', 'is_active' => true]);

        return Product::factory()->create([
            'category_id' => ProductCategory::factory()->create(['is_active' => true])->id,
            'name' => 'Es Teh',
            'product_type' => 'service',
            'is_active' => true,
            'is_sellable' => true,
            'is_pos_available' => true,
            'is_available_all_outlets' => true,
            'is_available_all_users' => true,
            'selling_price' => 18000,
            'price_levels' => null,
        ]);
    }

    private function salePayload(int $sessionId, array $overrides = []): array
    {
        $cash = PaymentMethod::firstOrCreate(['code' => 'CASH'], ['name' => 'Tunai', 'is_active' => true]);

        return array_replace([
            'idempotency_key' => 'native-001',
            'cash_session_id' => $sessionId,
            'customer_name' => 'Budi',
            'sales_type' => 'regular',
            'items' => [['product_id' => $this->product()->id, 'quantity' => 2, 'unit_price' => 18000]],
            'payments' => [['payment_method_id' => $cash->id, 'amount' => 36000, 'tendered_amount' => 50000, 'change_amount' => 14000]],
        ], $overrides);
    }

    // ---- Cek perangkat ------------------------------------------------------

    public function test_every_protected_route_rejects_requests_without_device_or_login(): void
    {
        $headers = $this->login();
        $public = ['app-version', 'bootstrap', 'device.pair', 'auth.login', 'auth.pin-login'];
        $checked = 0;

        foreach (app('router')->getRoutes() as $route) {
            $name = (string) $route->getName();
            if (! str_starts_with($name, 'pos.native-api.') || in_array(substr($name, 15), $public, true)) {
                continue;
            }
            $path = '/' . preg_replace('/\{\w+\}/', '1', substr($route->uri(), strlen('pos/native-api/')));
            $method = $route->methods()[0];

            $this->api($method, $path)->assertUnauthorized()->assertJsonPath('code', 'device_invalid');
            $this->api($method, $path, [], ['Authorization' => $headers['Authorization']])
                ->assertUnauthorized()->assertJsonPath('code', 'device_invalid');
            $this->api($method, $path, [], ['X-Pos-Device-Token' => $headers['X-Pos-Device-Token']])
                ->assertUnauthorized()->assertJsonPath('code', 'session_invalid');
            $checked++;
        }

        $this->assertSame(22, $checked);
    }

    public function test_revoked_device_stops_immediately_and_cannot_re_register_itself(): void
    {
        Setting::setValue('pos_device_enforce', true);
        $headers = $this->login();
        $sessionId = $this->openShift($headers)->assertCreated()->json('data.id');

        $superadmin = $this->user('superadmin', $this->outlet);
        $this->actingAs($superadmin)
            ->post(route('admin.pos-devices.revoke', PosDevice::sole()))
            ->assertSessionHas('success');

        $this->api('POST', '/sales', $this->salePayload($sessionId), $headers)
            ->assertUnauthorized()->assertJsonPath('code', 'device_invalid');
        $this->assertSame(0, Sale::count());

        $this->api('POST', '/auth/login', ['email' => $this->cashier->email, 'password' => 'rahasia-tes'], $headers)
            ->assertUnprocessable();
        $this->api('POST', '/auth/pin-login', ['user_id' => $this->cashier->id, 'pin' => '123456'], $headers)
            ->assertUnauthorized();
        $this->assertSame(1, PosDevice::count());
    }

    public function test_login_token_only_works_on_the_device_it_was_issued_for(): void
    {
        $admin = $this->user('admin', $this->outlet);
        $first = $this->login($admin);
        $second = $this->login($admin, '555222');

        $this->api('GET', '/expenses', [], $first)->assertOk();
        $this->api('GET', '/expenses', [], $second)->assertOk();
        $this->api('GET', '/expenses', [], ['X-Pos-Device-Token' => $second['X-Pos-Device-Token']] + $first)
            ->assertUnauthorized()->assertJsonPath('code', 'session_invalid');
    }

    public function test_cashier_login_on_a_new_device_ends_the_old_one_when_device_control_is_on(): void
    {
        Setting::setValue('pos_device_enforce', true);
        $old = $this->login();
        $new = $this->login(code: '555222');

        $this->api('GET', '/expenses', [], $old)->assertUnauthorized();
        $this->api('GET', '/expenses', [], $new)->assertOk();
    }

    public function test_cashier_may_stay_logged_in_on_several_devices_when_device_control_is_off(): void
    {
        Setting::setValue('pos_device_enforce', false);
        $first = $this->login();
        $second = $this->login(code: '555222');

        $this->api('GET', '/bootstrap', [], $first)->assertOk()->assertJsonPath('data.authenticated', true);
        $this->api('GET', '/expenses', [], $second)->assertOk();

        // Keluar hanya berlaku di perangkat yang menekan Keluar.
        $this->api('POST', '/auth/logout', [], $second)->assertOk();
        $this->api('GET', '/expenses', [], $second)->assertUnauthorized();
        $this->api('GET', '/expenses', [], $first)->assertOk();
    }

    public function test_web_session_and_device_cookie_are_never_accepted(): void
    {
        $headers = $this->login();

        $this->actingAs($this->cashier)
            ->withCookie(config('pos.device_cookie'), $headers['X-Pos-Device-Token'])
            ->getJson(self::API . '/expenses')
            ->assertUnauthorized()->assertJsonPath('code', 'device_invalid');
        $this->actingAs($this->cashier)
            ->getJson(self::API . '/expenses', ['X-Pos-Device-Token' => $headers['X-Pos-Device-Token']])
            ->assertUnauthorized()->assertJsonPath('code', 'session_invalid');
    }

    public static function invalidations(): array
    {
        return [
            'password diganti' => [fn (self $t) => $t->cashier->fresh()->update(['password' => 'baru-sekali'])],
            'PIN diganti' => [fn (self $t) => $t->cashier->fresh()->update(['attendance_pin' => Hash::make('999999')])],
            'user nonaktif' => [fn (self $t) => $t->cashier->fresh()->update(['is_active' => false])],
            'pindah outlet' => [fn (self $t) => $t->cashier->fresh()->update(['outlet_id' => Outlet::factory()->create()->id])],
            'role bukan kasir' => [fn (self $t) => $t->cashier->fresh()->update(['role_id' => $t->user('kitchen', $t->outlet)->role_id])],
            'outlet nonaktif' => [fn (self $t) => $t->outlet->update(['is_active' => false])],
            'token kedaluwarsa' => [fn (self $t) => $t->travel(31)->days()],
        ];
    }

    #[DataProvider('invalidations')]
    public function test_login_token_dies_when_access_changes(\Closure $change): void
    {
        $headers = $this->login();
        $this->api('GET', '/expenses', [], $headers)->assertOk();

        $change($this);

        $this->api('GET', '/expenses', [], $headers)
            ->assertUnauthorized()->assertJsonPath('code', 'session_invalid');
    }

    public function test_logout_kills_the_token_but_keeps_the_device_for_pin_login(): void
    {
        $headers = $this->login();
        $this->api('POST', '/auth/logout', [], $headers)->assertOk();

        $this->api('GET', '/expenses', [], $headers)->assertUnauthorized();
        $this->api('GET', '/bootstrap', [], $headers)->assertOk()
            ->assertJsonPath('data.authenticated', false)
            ->assertJsonPath('data.pin_users.0.id', $this->cashier->id)
            ->assertJsonMissingPath('data.pos_data');

        $token = $this->api('POST', '/auth/pin-login', ['user_id' => $this->cashier->id, 'pin' => '123456'], $headers)
            ->assertOk()->json('data.auth_token');
        $this->api('GET', '/expenses', [], ['Authorization' => "Bearer {$token}"] + $headers)->assertOk();
    }

    public function test_tokens_are_not_stored_in_plain_text(): void
    {
        $headers = $this->login();
        $secret = explode('|', $headers['Authorization'])[1];

        $this->assertNotSame($headers['X-Pos-Device-Token'], PosDevice::sole()->token_hash);
        $this->assertNotSame($secret, DB::table('pos_device_user_logins')->value('native_token_hash'));
    }

    // ---- Pairing dan pembatas percobaan --------------------------------------

    public function test_pairing_code_works_once_and_not_after_it_expires(): void
    {
        $this->pairingCode();
        $this->api('POST', '/device/pair', ['pairing_code' => '555 111'])->assertOk()
            ->assertJsonPath('data.device.outlet_id', $this->outlet->id);
        $this->api('POST', '/device/pair', ['pairing_code' => '555111'])->assertUnprocessable();

        $this->pairingCode(code: '555222');
        $this->travel(16)->minutes();
        $this->api('POST', '/device/pair', ['pairing_code' => '555222'])->assertUnprocessable();
    }

    public function test_pairing_guesses_are_limited_per_ip(): void
    {
        $this->pairingCode();
        for ($i = 0; $i < 5; $i++) {
            $this->api('POST', '/device/pair', ['pairing_code' => "10000{$i}"])->assertUnprocessable();
        }

        // Kode yang benar pun ditolak selama masa blokir.
        $this->api('POST', '/device/pair', ['pairing_code' => '555111'])
            ->assertTooManyRequests()->assertJsonPath('code', 'throttled');
        $this->api('POST', '/device/pair', ['pairing_code' => '555111'], ip: '10.0.0.2')->assertOk();
    }

    public function test_pairing_guesses_from_many_ips_are_limited_without_locking_out_real_staff(): void
    {
        $this->pairingCode();
        for ($i = 0; $i < 50; $i++) {
            $this->api('POST', '/device/pair', ['pairing_code' => (string) (100000 + $i)], ip: "10.1.0.{$i}")
                ->assertUnprocessable();
        }
        $this->api('POST', '/device/pair', ['pairing_code' => '555111'], ip: '10.2.0.1')->assertTooManyRequests();

        $this->api('POST', '/auth/login', [
            'email' => $this->cashier->email, 'password' => 'rahasia-tes', 'pairing_code' => '555111',
        ], ip: '10.2.0.2')->assertOk();
    }

    public function test_pairing_through_login_is_limited_and_bound_to_the_users_outlet(): void
    {
        $code = $this->pairingCode(Outlet::factory()->create());
        $attempt = fn (string $ip) => $this->api('POST', '/auth/login', [
            'email' => $this->cashier->email, 'password' => 'rahasia-tes', 'pairing_code' => $code,
        ], ip: $ip);

        for ($i = 1; $i <= 5; $i++) {
            $attempt("10.3.0.{$i}")->assertUnprocessable()->assertJsonPath('code', 'pairing_invalid');
        }
        $attempt('10.3.0.6')->assertTooManyRequests();
        $this->assertNull(PosDevice::sole()->token_hash);
    }

    public function test_wrong_password_does_not_consume_the_pairing_code(): void
    {
        $code = $this->pairingCode();
        $this->api('POST', '/auth/login', [
            'email' => $this->cashier->email, 'password' => 'salah', 'pairing_code' => $code,
        ])->assertUnauthorized();

        $this->assertSame($code, PosDevice::sole()->pairing_code);
    }

    public function test_login_requires_pairing_only_when_device_control_is_on(): void
    {
        $attempt = fn (User $user, array $headers = [], string $password = 'rahasia-tes') => $this->api('POST', '/auth/login', [
            'email' => $user->email, 'password' => $password, 'device_name' => 'Tablet Kasir',
        ], $headers);
        $bootstrap = fn (array $headers = []) => $this->api('GET', '/bootstrap', [], $headers)->assertOk();

        Setting::setValue('pos_device_enforce', true);
        $bootstrap()->assertJsonPath('data.device_enforced', true);
        $attempt($this->cashier)->assertUnprocessable();
        $this->assertSame(0, PosDevice::count());

        Setting::setValue('pos_device_enforce', false);
        $bootstrap()->assertJsonPath('data.device_enforced', false);
        $attempt($this->cashier, password: 'salah')->assertUnauthorized();
        $this->assertSame(0, PosDevice::count());

        $login = $attempt($this->cashier)->assertOk();
        $headers = [
            'X-Pos-Device-Token' => $login->json('data.device_token'),
            'Authorization' => 'Bearer ' . $login->json('data.auth_token'),
        ];
        $this->openShift($headers)->assertCreated();

        // Login lagi di tablet yang sama tidak menambah perangkat.
        $again = $attempt($this->cashier, $headers)->assertOk()->assertJsonMissingPath('data.device_token');
        $headers['Authorization'] = 'Bearer ' . $again->json('data.auth_token');
        $this->assertSame(1, PosDevice::count());

        // Kasir outlet lain boleh memakai tablet itu, dengan outlet miliknya sendiri.
        $other = $this->user('kasir', Outlet::factory()->create(['is_active' => true]));
        $attempt($other, $headers)->assertOk()->assertJsonPath('data.device.outlet_id', $other->outlet_id);
        $this->api('GET', '/expenses', [], $headers)->assertOk();

        // Begitu kontrol diaktifkan, tablet yang masuk tanpa kode harus pairing.
        Setting::setValue('pos_device_enforce', true);
        $this->api('GET', '/expenses', [], $headers)->assertUnauthorized()->assertJsonPath('code', 'device_invalid');
        $attempt($this->cashier, $headers)->assertUnprocessable();
    }

    public function test_password_and_pin_guesses_are_limited(): void
    {
        $headers = $this->login();
        for ($i = 0; $i < 5; $i++) {
            $this->api('POST', '/auth/login', ['email' => $this->cashier->email, 'password' => 'salah'], $headers)
                ->assertUnauthorized();
            $this->api('POST', '/auth/pin-login', ['user_id' => $this->cashier->id, 'pin' => '000000'], $headers, "10.4.0.{$i}")
                ->assertUnauthorized();
        }

        $this->api('POST', '/auth/login', ['email' => $this->cashier->email, 'password' => 'rahasia-tes'], $headers)
            ->assertTooManyRequests();
        $this->api('POST', '/auth/pin-login', ['user_id' => $this->cashier->id, 'pin' => '123456'], $headers, '10.4.1.1')
            ->assertTooManyRequests();
    }

    public function test_pin_login_needs_an_earlier_password_login_on_the_device(): void
    {
        $headers = $this->login();
        $stranger = $this->user('kasir', $this->outlet);

        $this->api('POST', '/auth/pin-login', ['user_id' => $stranger->id, 'pin' => '123456'], $headers)
            ->assertUnauthorized();
    }

    public function test_only_pos_roles_can_log_in(): void
    {
        foreach (['manager', 'kitchen', 'superadmin'] as $role) {
            $this->api('POST', '/auth/login', [
                'email' => $this->user($role, $this->outlet)->email, 'password' => 'rahasia-tes',
            ])->assertForbidden();
        }
    }

    // ---- Aturan bisnis Ransapos ---------------------------------------------

    public function test_full_cashier_flow(): void
    {
        $headers = $this->login();
        $session = $this->openShift($headers)->assertCreated();
        $sessionId = $session->json('data.id');
        $this->assertSame(PosDevice::sole()->id, (int) CashSession::sole()->opened_pos_device_id);

        $payload = $this->salePayload($sessionId);
        $sale = $this->api('POST', '/sales', $payload, $headers)->assertCreated()
            ->assertJsonPath('data.total_amount', 36000);
        $this->assertStringContainsString('Es Teh', base64_decode($sale->json('data.customer_escpos_base64')));

        // Kiriman ulang karena jaringan putus tidak menggandakan penjualan.
        $this->api('POST', '/sales', $payload, $headers)->assertSuccessful()
            ->assertJsonPath('data.sale_id', $sale->json('data.sale_id'));
        $this->assertSame(1, Sale::count());

        $this->api('GET', '/bootstrap', [], $headers)->assertOk()
            ->assertJsonPath('data.authenticated', true)
            ->assertJsonPath('data.pos_data.active_session.id', $sessionId)
            ->assertJsonPath('data.pos_data.products.0.name', 'Es Teh')
            ->assertJsonPath('data.pos_data.products.0.selling_price', 18000);
        $this->api('GET', '/sales/history?q=Budi', [], $headers)->assertOk()
            ->assertJsonPath('data.summary.gross_sales', 36000)
            ->assertJsonPath('data.payment_breakdown.0.total_amount', 36000)
            ->assertJsonCount(1, 'data.sales');
        $this->assertNotEmpty($this->api('GET', '/sales/recap-escpos', [], $headers)->assertOk()->json('base64'));

        $this->api('GET', '/sessions/close-context', [], $headers)->assertOk()
            ->assertJsonPath('data.session.expected_balance', 136000)
            ->assertJsonPath('data.transactions_count', 1)
            ->assertJsonPath('data.payment_stats.0.total', 36000);
        $this->api('POST', "/sessions/{$sessionId}/close", ['actual_balance' => 136000, 'retained_balance' => 50000], $headers)
            ->assertOk()->assertJsonPath('data.session.status', 'closed');
        $this->assertSame(50000.0, (float) CashSession::sole()->retained_balance);
    }

    public function test_shift_summary_groups_payments_per_sales_type_and_ignores_voids(): void
    {
        // Produksi memakai kode huruf besar.
        SalesType::create(['code' => 'GO_FOOD', 'name' => 'Go-Food', 'is_active' => true, 'channel_type' => 'online']);
        SalesType::flushCache();
        $headers = $this->login();
        $sessionId = $this->openShift($headers)->json('data.id');
        $product = $this->product();
        $goPay = PaymentMethod::create(['code' => 'GO_FOOD', 'name' => 'GoFood', 'is_active' => true]);
        $qris = PaymentMethod::create(['code' => 'QRIS_BANK', 'name' => 'QRIS Bank', 'is_active' => true]);
        $sell = function (string $key, int $qty, array $extra = []) use ($headers, $sessionId, $product) {
            $payload = $this->salePayload($sessionId, $extra + [
                'idempotency_key' => $key,
                'items' => [['product_id' => $product->id, 'quantity' => $qty, 'unit_price' => 18000]],
            ]);
            $payload['payments'][0] = array_replace($payload['payments'][0], [
                'amount' => 18000 * $qty, 'tendered_amount' => 18000 * $qty, 'change_amount' => 0,
            ]);

            return $this->api('POST', '/sales', $payload, $headers)->assertCreated();
        };
        $online = fn (string $key) => ['sales_type' => 'GO_FOOD', 'payments' => [['payment_method_id' => $goPay->id]]];

        $sell('ring-1', 1);
        $sell('ring-2', 3, $online('ring-2'));
        $void = $sell('ring-3', 2, $online('ring-3'));
        // Bayar patungan: satu transaksi, dua metode.
        $split = $this->salePayload($sessionId, [
            'idempotency_key' => 'ring-4',
            'items' => [['product_id' => $product->id, 'quantity' => 3, 'unit_price' => 18000]],
        ]);
        $cash = array_replace($split['payments'][0], ['amount' => 10000, 'tendered_amount' => 10000, 'change_amount' => 0]);
        $split['payments'] = [$cash, array_replace($cash, [
            'payment_method_id' => $qris->id, 'amount' => 44000, 'tendered_amount' => 44000,
        ])];
        $this->api('POST', '/sales', $split, $headers)->assertCreated();
        $this->api('GET', '/sessions/close-context', [], $headers)->assertOk()
            ->assertJsonPath('data.session.total_sales', 162000);
        VoidToken::create([
            'token' => '777888', 'outlet_id' => $this->outlet->id, 'is_used' => false,
            'generated_by' => $this->cashier->id,
        ]);
        $this->api('POST', '/sales/' . $void->json('data.sale_id') . '/void', ['reason' => 'salah input', 'token' => '777888'], $headers)
            ->assertOk();

        $this->api('GET', '/sessions/close-context', [], $headers)->assertOk()
            ->assertJsonPath('data.session.total_sales', 126000)
            ->assertJsonPath('data.transactions_count', 3)
            ->assertJsonPath('data.sales_type_stats', [
                ['name' => 'Regular', 'is_online' => false, 'count' => 2, 'total' => 72000, 'payments' => [
                    ['name' => 'QRIS Bank', 'count' => 1, 'total' => 44000],
                    ['name' => 'Tunai', 'count' => 2, 'total' => 28000],
                ]],
                ['name' => 'Go-Food', 'is_online' => true, 'count' => 1, 'total' => 54000, 'payments' => [
                    ['name' => 'GoFood', 'count' => 1, 'total' => 54000],
                ]],
            ]);
    }

    public function test_cashier_cannot_change_the_chained_opening_balance(): void
    {
        $headers = $this->login();
        $sessionId = $this->openShift($headers)->json('data.id');
        $this->api('POST', "/sessions/{$sessionId}/close", ['actual_balance' => 100000, 'retained_balance' => 75000], $headers)
            ->assertOk();

        $this->api('GET', '/bootstrap', [], $headers)
            ->assertJsonPath('data.pos_data.suggested_opening', 75000)
            ->assertJsonPath('data.pos_data.can_override_opening', false);
        $this->openShift($headers, 90000, ['opening_override_reason' => 'coba-coba'])
            ->assertUnprocessable()->assertJsonValidationErrors('opening_balance');
        // Mengirim outlet lain tidak boleh melewati rantai modal.
        $this->openShift($headers, 90000, ['outlet_id' => Outlet::factory()->create()->id])->assertUnprocessable();

        $this->openShift($headers, 75000)->assertCreated()->assertJsonPath('data.outlet_id', $this->outlet->id);
    }

    public function test_admin_override_of_the_opening_balance_leaves_a_trace(): void
    {
        $admin = $this->user('admin', $this->outlet);
        $headers = $this->login($admin);
        $sessionId = $this->openShift($headers)->json('data.id');
        $this->api('POST', "/sessions/{$sessionId}/close", ['actual_balance' => 100000, 'retained_balance' => 75000], $headers);

        $this->openShift($headers, 90000)->assertUnprocessable();
        $this->openShift($headers, 90000, ['opening_override_reason' => 'tambah receh'])->assertCreated();
        $this->assertStringContainsString('Rp 75.000 menjadi Rp 90.000', CashSession::latest('id')->first()->notes);
    }

    public function test_attendance_is_required_before_opening_and_follows_the_web_rule(): void
    {
        $this->outlet->update(['require_attendance_before_open' => true]);
        $shift = Shift::create(['name' => 'Pagi', 'start_time' => '08:00', 'end_time' => '17:00', 'is_active' => true, 'is_overnight' => false]);
        $visitor = $this->user('kasir', Outlet::factory()->create(), ['name' => 'Rolling Rina']);
        $headers = $this->login();
        $clock = fn (string $action, string $pin = '123456') => $this->api('POST', "/attendance/{$action}", [
            'employee_id' => $visitor->id, 'pin' => $pin, 'shift_id' => $shift->id,
        ], $headers);

        $this->openShift($headers)->assertUnprocessable()->assertJsonValidationErrors('attendance');
        $this->api('GET', '/attendance', [], $headers)->assertOk()->assertJsonCount(1, 'data.employees');
        $this->api('GET', '/attendance/search?q=Rolling', [], $headers)->assertOk()
            ->assertJsonPath('data.employees.0.id', $visitor->id);

        $clock('clock-in', '000000')->assertUnprocessable()->assertJsonPath('code', 'pin_invalid');
        $clock('clock-in')->assertOk();
        $clock('clock-in')->assertUnprocessable();
        $attendance = Attendance::sole();
        $this->assertSame([$this->outlet->id, $visitor->outlet_id, true], [
            (int) $attendance->outlet_id, (int) $attendance->home_outlet_id, (bool) $attendance->is_cross_outlet,
        ]);

        $sessionId = $this->openShift($headers)->assertCreated()->json('data.id');
        $close = fn () => $this->api('POST', "/sessions/{$sessionId}/close", ['actual_balance' => 100000], $headers);
        $close()->assertUnprocessable();
        $clock('clock-out')->assertOk();
        $close()->assertOk();
    }

    public function test_sale_needs_an_idempotency_key_and_the_cashiers_own_open_shift(): void
    {
        $other = $this->user('kasir', $this->outlet);
        $otherSession = $this->openShift($this->login($other))->json('data.id');
        $headers = $this->login(code: '555222');
        $ownSession = $this->openShift($headers)->json('data.id');

        $this->api('POST', '/sales', $this->salePayload($otherSession), $headers)
            ->assertUnprocessable()->assertJsonValidationErrors('cash_session_id');
        $this->api('POST', '/sales', $this->salePayload($ownSession, ['idempotency_key' => '']), $headers)
            ->assertUnprocessable();
        $this->api('POST', "/sessions/{$otherSession}/close", ['actual_balance' => 100000], $headers)->assertForbidden();
        $this->assertSame(0, Sale::count());
    }

    public function test_free_discounts_from_the_app_are_ignored(): void
    {
        $headers = $this->login();
        $sessionId = $this->openShift($headers)->json('data.id');
        $payload = $this->salePayload($sessionId, ['discount_type' => 'fixed', 'discount_value' => 10000]);
        $payload['items'][0]['discount_amount'] = 5000;

        $this->api('POST', '/sales', $payload, $headers)->assertCreated()->assertJsonPath('data.total_amount', 36000);
        $this->assertSame(0.0, (float) Sale::sole()->items()->sum('discount_amount'));
    }

    public function test_outdated_or_edited_prices_are_rejected_except_on_online_channels(): void
    {
        $headers = $this->login();
        $sessionId = $this->openShift($headers)->json('data.id');
        $payload = $this->salePayload($sessionId);
        Product::sole()->update(['selling_price' => 20000]);

        $this->api('POST', '/sales', $payload, $headers)->assertUnprocessable()
            ->assertJsonPath('code', 'price_changed');
        $this->assertSame(0, Sale::count());

        // Kanal online memang boleh harga manual, sama seperti kasir web.
        SalesType::create(['code' => 'gofood', 'name' => 'GoFood', 'channel_type' => 'online', 'is_active' => true]);
        $this->api('POST', '/sales', ['sales_type' => 'gofood'] + $payload, $headers)->assertCreated()
            ->assertJsonPath('data.total_amount', 36000);
    }

    public function test_retry_answers_the_saved_sale_but_never_hides_a_changed_order(): void
    {
        $headers = $this->login();
        $sessionId = $this->openShift($headers)->json('data.id');
        $payload = $this->salePayload($sessionId);
        $sale = $this->api('POST', '/sales', $payload, $headers)->assertCreated();

        // Harga naik setelah tersimpan: kiriman ulang yang sama tetap berhasil.
        Product::sole()->update(['selling_price' => 20000]);
        $this->api('POST', '/sales', $payload, $headers)->assertOk()
            ->assertJsonPath('data.sale_id', $sale->json('data.sale_id'))
            ->assertJsonPath('data.total_amount', 36000);

        $moreItems = $payload;
        $moreItems['items'][0]['quantity'] = 3;
        $otherMethod = $payload;
        $otherMethod['payments'][0]['payment_method_id'] = PaymentMethod::create(['code' => 'QRIS', 'name' => 'QRIS', 'is_active' => true])->id;
        foreach ([$moreItems, $otherMethod] as $changed) {
            $this->api('POST', '/sales', $changed, $headers)->assertStatus(409)
                ->assertJsonPath('code', 'order_already_saved')
                ->assertJsonPath('data.invoice_number', $sale->json('data.invoice_number'));
        }
        $this->assertSame(1, Sale::count());
    }

    public function test_void_needs_a_token_and_other_outlets_cannot_touch_the_sale(): void
    {
        $headers = $this->login();
        $sessionId = $this->openShift($headers)->json('data.id');
        $saleId = $this->api('POST', '/sales', $this->salePayload($sessionId), $headers)->json('data.sale_id');
        $token = VoidToken::create([
            'token' => '777888', 'outlet_id' => $this->outlet->id, 'is_used' => false,
            'generated_by' => $this->cashier->id,
        ]);

        $outsider = $this->login($this->user('kasir', Outlet::factory()->create(['is_active' => true])), '555222');
        $this->api('GET', "/sales/{$saleId}/escpos", [], $outsider)->assertNotFound();
        $this->api('POST', "/sales/{$saleId}/void", ['reason' => 'salah input', 'token' => '777888'], $outsider)->assertNotFound();

        $this->api('POST', "/sales/{$saleId}/void", ['reason' => 'salah input', 'token' => '000000'], $headers)->assertForbidden();
        $this->api('POST', "/sales/{$saleId}/void", ['reason' => 'salah input', 'token' => '777888'], $headers)->assertOk();
        $this->assertSame('cancelled', Sale::sole()->status);
        $this->assertTrue((bool) $token->fresh()->is_used);
    }

    public function test_expenses_and_packaging_need_an_active_shift(): void
    {
        $headers = $this->login();
        $this->api('GET', '/expenses', [], $headers)->assertOk()->assertJsonPath('data.has_session', false);
        $this->api('POST', '/packaging/adjustments', ['type' => 'in', 'reason' => 'Rusak', 'items' => [1 => 2]], $headers)
            ->assertUnprocessable()->assertJsonPath('code', 'no_active_shift');

        $this->openShift($headers)->assertCreated();
        $this->api('GET', '/expenses', [], $headers)->assertOk()
            ->assertJsonPath('data.has_session', true)->assertJsonPath('data.on_hand', 100000);
        $this->api('GET', '/packaging/adjustments', [], $headers)->assertOk()
            ->assertJsonPath('data.has_active_session', true);
    }

    public function test_drawer_expense_is_recorded_and_only_its_own_shift_can_void_it(): void
    {
        $headers = $this->login();
        $this->openShift($headers)->assertCreated();
        $coaId = $this->api('GET', '/expenses', [], $headers)->json('data.coa_accounts.0.id');
        $this->assertNotNull($coaId);

        $expense = [
            'coa_account_id' => $coaId, 'recipient_name' => 'Warung', 'description' => 'Es batu',
            'amount' => 20000, 'payment_source' => CashSessionExpense::SOURCE_DRAWER, 'idempotency_key' => 'exp-1',
        ];
        $id = $this->api('POST', '/expenses', $expense, $headers)->assertCreated()->json('data.id');
        $this->api('GET', '/expenses', [], $headers)->assertJsonPath('data.on_hand', 80000);

        $other = $this->login($this->user('kasir', $this->outlet), '555222');
        $this->openShift($other, 80000);
        $this->api('POST', "/expenses/{$id}/void", ['void_reason' => 'iseng'], $other)->assertForbidden();

        $this->api('POST', "/expenses/{$id}/void", ['void_reason' => 'salah catat'], $headers)->assertOk();
        $this->api('GET', '/expenses', [], $headers)->assertJsonPath('data.on_hand', 100000);
    }

    /** Teks slip tanpa perintah printer. */
    private function slipText(TestResponse $response): string
    {
        $raw = base64_decode((string) $response->json('data.escpos_base64'));

        return preg_replace('/\x1B@|\x1B[atE].|\x1D!./s', '', $raw);
    }

    private function assertSlipRow(string $label, string $value, string $text): void
    {
        $this->assertMatchesRegularExpression('/^' . preg_quote($label, '/') . ' +' . preg_quote($value, '/') . '$/m', $text);
    }

    public function test_interim_shift_slip_is_labelled_and_has_no_closing_figures(): void
    {
        $headers = $this->login();
        $sessionId = $this->openShift($headers)->json('data.id');
        $this->api('POST', '/sales', $this->salePayload($sessionId), $headers)->assertCreated();
        $this->api('POST', '/expenses', [
            'coa_account_id' => $this->api('GET', '/expenses', [], $headers)->json('data.coa_accounts.0.id'),
            'recipient_name' => 'Warung', 'description' => 'Es batu', 'amount' => 20000,
            'payment_source' => CashSessionExpense::SOURCE_DRAWER, 'idempotency_key' => 'exp-slip',
        ], $headers)->assertCreated();

        $response = $this->api('GET', "/sessions/{$sessionId}/escpos", [], $headers)
            ->assertOk()->assertJsonPath('data.is_final', false);
        $text = $this->slipText($response);

        $this->assertStringContainsString('SHIFT BELUM DITUTUP', $text);
        $this->assertStringContainsString('BUKAN BUKTI SETORAN', $text);
        $this->assertSlipRow('Total Transaksi', '1', $text);
        $this->assertSlipRow('Tunai x1', '36.000', $text);
        $this->assertSlipRow('Modal Awal', '100.000', $text);
        $this->assertSlipRow('Pengeluaran Tunai', '-20.000', $text);
        $this->assertSlipRow('Kas Seharusnya', '116.000', $text);
        foreach (['Kas Aktual', 'Selisih', 'Modal Disisakan', 'SETORAN  '] as $label) {
            $this->assertStringNotContainsString($label, $text);
        }
        foreach (explode("\n", $text) as $line) {
            $this->assertLessThanOrEqual(32, strlen($line), $line);
        }
    }

    public function test_closing_returns_the_final_slip_and_it_can_be_reprinted(): void
    {
        $headers = $this->login();
        $this->api('GET', '/sessions/last-closed/escpos', [], $headers)->assertNotFound();
        $sessionId = $this->openShift($headers)->json('data.id');
        $this->api('POST', '/sales', $this->salePayload($sessionId), $headers)->assertCreated();

        $closed = $this->api('POST', "/sessions/{$sessionId}/close", ['actual_balance' => 135000, 'retained_balance' => 50000, 'notes' => 'Kurang seribu'], $headers)->assertOk();
        $reprint = $this->api('GET', '/sessions/last-closed/escpos', [], $headers)->assertOk()
            ->assertJsonPath('data.session_id', $sessionId)->assertJsonPath('data.is_final', true);

        foreach ([$closed, $reprint] as $response) {
            $text = $this->slipText($response);
            $this->assertStringNotContainsString('SEMENTARA', $text);
            $this->assertSlipRow('Kas Seharusnya', '136.000', $text);
            $this->assertSlipRow('Kas Aktual', '135.000', $text);
            $this->assertSlipRow('Selisih', '-1.000', $text);
            $this->assertSlipRow('Modal Disisakan', '50.000', $text);
            $this->assertSlipRow('SETORAN', '85.000', $text);
        }
    }

    public function test_shift_slip_is_limited_to_the_cashiers_outlet(): void
    {
        $headers = $this->login();
        $sessionId = $this->openShift($headers)->json('data.id');
        $other = $this->login($this->user('kasir', Outlet::factory()->create(['is_active' => true])), '555222');

        $this->api('GET', "/sessions/{$sessionId}/escpos", [], $other)->assertNotFound();
        $this->api('POST', "/sessions/{$sessionId}/close", ['actual_balance' => 100000], $headers)->assertOk();
        // Shift orang lain tidak pernah muncul sebagai "shift terakhir".
        $this->api('GET', '/sessions/last-closed/escpos', [], $other)->assertNotFound();
    }

    public function test_web_shift_print_still_shows_the_same_totals(): void
    {
        $headers = $this->login();
        $sessionId = $this->openShift($headers)->json('data.id');
        $this->api('POST', '/sales', $this->salePayload($sessionId), $headers)->assertCreated();

        $html = view('pos.sessions.print', ['session' => $session = CashSession::findOrFail($sessionId)]
            + $this->actingAs($this->cashier)->app->make(\App\Services\ShiftReportService::class)->stats($session))->render();
        $this->assertStringContainsString('Es Teh', $html);
        $this->assertStringContainsString('36.000', $html);
    }

    public function test_errors_are_json_even_without_an_accept_header(): void
    {
        $this->post(self::API . '/auth/login', [])->assertUnprocessable()->assertJsonValidationErrors('email');
        $this->get(self::API . '/expenses')->assertUnauthorized()->assertJsonPath('success', false);
    }
}
