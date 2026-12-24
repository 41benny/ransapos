<?php

namespace App\Http\Controllers\POS\Native;

use App\Models\PosDevice;
use App\Models\User;
use App\Services\NativePosAuthService;
use App\Services\NativePosCatalogService;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Hash;

class AuthController extends NativePosController
{
    public function __construct(
        private readonly NativePosAuthService $auth,
        private readonly NativePosCatalogService $catalog,
    ) {
    }

    public function bootstrap(Request $request): JsonResponse
    {
        $device = $this->auth->resolveDevice($request);
        $user = $device ? $this->auth->resolveUser($device, $request->bearerToken()) : null;

        $data = [
            'device' => $device ? $this->serializeDevice($device) : null,
            'device_enforced' => $this->auth->pairingRequired(),
            'pin_users' => $device ? $this->pinUsers($device) : [],
            'authenticated' => $user !== null,
            'user' => $user ? $this->serializeUser($user) : null,
            'features' => $this->features(),
        ];

        if ($user) {
            $data['pos_data'] = $this->posData($user);
        }

        return $this->ok($data);
    }

    public function pair(Request $request): JsonResponse
    {
        $validated = $request->validate([
            'pairing_code' => 'required|string|max:12',
            'device_name' => 'nullable|string|max:100',
        ], ['pairing_code.required' => 'Kode pairing wajib diisi.']);

        [$device, $token] = $this->auth->pair(
            $request,
            $validated['pairing_code'],
            $validated['device_name'] ?? null
        );

        return $this->ok(
            ['device_token' => $token, 'device' => $this->serializeDevice($device)],
            'Perangkat berhasil didaftarkan.'
        );
    }

    public function login(Request $request): JsonResponse
    {
        $validated = $request->validate([
            'email' => 'required|string|email|max:255',
            'password' => 'required|string|max:255',
            'pairing_code' => 'nullable|string|max:12',
            'device_name' => 'nullable|string|max:100',
        ], [
            'email.required' => 'Email wajib diisi.',
            'email.email' => 'Format email tidak valid.',
            'password.required' => 'Password wajib diisi.',
        ]);

        $attemptKey = 'native-login:' . mb_strtolower($validated['email']) . '|' . $request->ip();
        $this->auth->countAttempt('login', $attemptKey);

        $user = User::query()->with(['role', 'outlet'])
            ->where('email', $validated['email'])
            ->where('is_active', true)
            ->first();
        if (! $user || ! Hash::check($validated['password'], $user->password)) {
            return $this->fail('Email atau password salah, atau akun tidak aktif.', 401);
        }
        $this->auth->clearAttempts($attemptKey);

        if (! $user->hasRole(NativePosAuthService::OPERATOR_ROLES)) {
            return $this->fail('Akun Anda tidak memiliki akses ke aplikasi POS.', 403);
        }
        if (! $user->outlet_id) {
            return $this->fail('Akun ini belum terhubung ke outlet aktif. Hubungi admin.');
        }
        if (! $user->outlet?->is_active) {
            return $this->fail('Outlet Anda sedang dinonaktifkan. Hubungi admin.', 403);
        }

        $device = $this->auth->resolveDevice($request);
        $deviceToken = null;

        if (filled($validated['pairing_code'] ?? null)) {
            [$device, $deviceToken] = $this->auth->pair(
                $request,
                $validated['pairing_code'],
                $validated['device_name'] ?? null,
                $user
            );
        }

        // Kontrol perangkat nonaktif: boleh dari tablet mana saja, sama seperti POS web.
        $sameOutlet = $device && (int) $device->outlet_id === (int) $user->outlet_id;
        if (! $sameOutlet && ! $this->auth->pairingRequired()) {
            [$device, $deviceToken] = $this->auth->registerWithoutPairing($request, $user, $validated['device_name'] ?? null);
        }

        if (! $device) {
            return $this->fail('Perangkat belum terdaftar. Masukkan kode pairing dari admin.');
        }
        if ((int) $device->outlet_id !== (int) $user->outlet_id) {
            return $this->fail('Perangkat ini terdaftar untuk outlet lain. Masukkan kode pairing outlet Anda.', 403);
        }

        return $this->loggedIn($device, $user, $deviceToken);
    }

    public function pinLogin(Request $request): JsonResponse
    {
        $device = $this->auth->resolveDevice($request);
        if (! $device) {
            return response()->json([
                'success' => false,
                'message' => $this->auth->pairingRequired()
                    ? 'Perangkat belum terdaftar atau sudah dinonaktifkan. Minta kode pairing ke admin.'
                    : 'Silakan login dengan email dan password dulu.',
                'code' => 'device_invalid',
            ], 401);
        }

        $validated = $request->validate([
            'user_id' => 'required|integer',
            'pin' => ['required', 'string', 'regex:/\A[0-9]{6}\z/'],
        ], [
            'user_id.required' => 'Pilih user terlebih dahulu.',
            'pin.required' => 'PIN wajib diisi.',
            'pin.regex' => 'PIN harus 6 digit angka.',
        ]);

        // Tanpa IP: pindah jaringan tidak boleh memberi jatah tebakan baru.
        $attemptKey = "native-pin:{$device->id}:{$validated['user_id']}";
        $this->auth->countAttempt('PIN', $attemptKey);

        // Hanya user yang pernah login dengan password di perangkat ini.
        $user = User::query()->with(['role', 'outlet'])
            ->whereKey($validated['user_id'])
            ->where('is_active', true)
            ->where('outlet_id', $device->outlet_id)
            ->whereNotNull('attendance_pin')
            ->whereExists(fn ($query) => $query->selectRaw('1')
                ->from('pos_device_user_logins')
                ->whereColumn('pos_device_user_logins.user_id', 'users.id')
                ->where('pos_device_id', $device->id))
            ->first();
        if (! $user || ! Hash::check($validated['pin'], $user->attendance_pin)) {
            return $this->fail('PIN tidak valid atau user belum terdaftar di perangkat ini.', 401);
        }

        $response = $this->loggedIn($device, $user);
        $this->auth->clearAttempts($attemptKey);

        return $response;
    }

    public function logout(Request $request): JsonResponse
    {
        $this->auth->revokeToken($request->attributes->get('pos_device'), $request->user());

        return $this->ok(null, 'Logout berhasil.');
    }

    private function loggedIn(PosDevice $device, User $user, ?string $deviceToken = null): JsonResponse
    {
        // device_token hanya dikirim saat baru pairing; aplikasi menyimpan yang lama.
        return $this->ok(array_filter(['device_token' => $deviceToken]) + [
            'auth_token' => $this->auth->issueToken($device, $user),
            'device' => $this->serializeDevice($device),
            'user' => $this->serializeUser($user),
            'features' => $this->features(),
            'pos_data' => $this->posData($user),
        ], 'Login berhasil.');
    }

    private function posData(User $user): array
    {
        $session = app(\App\Services\CashSessionService::class)
            ->getActiveSessionFor($user, (int) $user->outlet_id);

        return $this->catalog->forUser($user, $session)
            + ['active_session' => $session ? $this->serializeSession($session) : null];
    }

    /** Fitur yang tersedia di Ransapos, supaya aplikasi menyembunyikan sisanya. */
    private function features(): array
    {
        return [
            'open_bills' => false,
            'kitchen_print' => false,
            'order_checklist' => false,
            'shift_escpos' => true,
        ];
    }

    private function serializeDevice(PosDevice $device): array
    {
        return [
            'id' => $device->id,
            'name' => $device->name,
            'outlet_id' => $device->outlet_id,
            'outlet_name' => $device->outlet?->name,
        ];
    }

    private function pinUsers(PosDevice $device): array
    {
        return DB::table('pos_device_user_logins as logins')
            ->join('users', 'users.id', '=', 'logins.user_id')
            ->join('roles', 'roles.id', '=', 'users.role_id')
            ->where('logins.pos_device_id', $device->id)
            ->where('users.is_active', true)
            ->whereNotNull('users.attendance_pin')
            ->where('users.outlet_id', $device->outlet_id)
            ->whereIn('roles.name', NativePosAuthService::OPERATOR_ROLES)
            ->orderByDesc('logins.last_login_at')
            ->limit(8)
            ->get(['users.id', 'users.name', 'roles.name as role', 'roles.display_name as role_name'])
            ->map(fn ($row) => (array) $row)
            ->all();
    }
}
