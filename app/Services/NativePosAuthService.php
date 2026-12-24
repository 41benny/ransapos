<?php

namespace App\Services;

use App\Exceptions\NativePosException;
use App\Models\PosDevice;
use App\Models\Setting;
use App\Models\User;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\RateLimiter;
use Illuminate\Support\Str;

/**
 * Identitas perangkat dan user untuk API POS native (aplikasi Android).
 *
 * Setiap request membawa dua rahasia: token perangkat dan token login. Token
 * login hanya berlaku di perangkat tempat ia diterbitkan. Kode pairing hanya
 * wajib kalau admin mengaktifkan kontrol perangkat, sama seperti POS web.
 */
class NativePosAuthService
{
    /** Sama dengan route POS web (`role:kasir,admin`). */
    public const OPERATOR_ROLES = ['kasir', 'admin'];

    /** Role yang hanya boleh aktif di satu perangkat, sama dengan EnsurePosDevice. */
    private const SINGLE_DEVICE_ROLES = ['kasir'];

    private const DECAY_SECONDS = 900; // 15 menit

    private const MAX_PAIR_ATTEMPTS = 5;

    /** Batas gabungan semua IP: kode pairing hanya 6 digit. */
    private const MAX_PAIR_FAILURES_GLOBAL = 50;

    /** Saklar "Kontrol Fitur Perangkat" di Admin > Perangkat POS. */
    public function pairingRequired(): bool
    {
        return Setting::getBool('pos_device_enforce', (bool) config('pos.device_enforce', false));
    }

    public function resolveDevice(Request $request): ?PosDevice
    {
        // Hanya header. Cookie sengaja tidak dibaca karena API ini tanpa CSRF.
        $token = trim((string) $request->header('X-Pos-Device-Token'));
        if ($token === '') {
            return null;
        }

        $device = PosDevice::query()
            ->with('outlet')
            ->where('token_hash', hash('sha256', $token))
            ->where('is_active', true)
            ->whereNotNull('paired_at')
            ->whereNull('revoked_at')
            ->first();

        // Terdaftar otomatis saat kontrol nonaktif: begitu diaktifkan, wajib kode pairing.
        if ($device && ($device->device_meta['auto_registered'] ?? false) && $this->pairingRequired()) {
            return null;
        }

        return $device;
    }

    /**
     * Daftarkan tablet tanpa kode, hanya saat kontrol perangkat nonaktif dan
     * password user sudah benar.
     *
     * @return array{0: PosDevice, 1: string}
     */
    public function registerWithoutPairing(Request $request, User $user, ?string $deviceName): array
    {
        $token = Str::random(64);
        $device = PosDevice::create([
            'outlet_id' => $user->outlet_id,
            'name' => trim((string) $deviceName) ?: 'Tablet Android POS',
            'device_type' => 'kasir',
            'token_hash' => hash('sha256', $token),
            'device_meta' => $this->deviceMeta($request) + ['auto_registered' => true],
            'paired_at' => now(),
            'last_seen_at' => now(),
            'is_active' => true,
        ]);

        return [$device->load('outlet'), $token];
    }

    /**
     * User pemilik token login, atau null kalau token tidak (lagi) berlaku.
     */
    public function resolveUser(PosDevice $device, ?string $bearer): ?User
    {
        [$userId, $secret] = array_pad(explode('|', (string) $bearer, 2), 2, '');
        if (! ctype_digit($userId) || $secret === '') {
            return null;
        }

        $login = DB::table('pos_device_user_logins')
            ->where('pos_device_id', $device->id)
            ->where('user_id', (int) $userId)
            ->whereNotNull('native_token_hash')
            ->where('native_token_expires_at', '>', now())
            ->first(['native_token_hash']);
        if (! $login) {
            return null;
        }

        $user = User::query()->with(['role', 'outlet'])->find((int) $userId);
        if (! $user || ! hash_equals($login->native_token_hash, $this->tokenHash($user, $secret))) {
            return null;
        }

        return $this->mayOperate($user, $device) && $this->isActiveDevice($user, $device) ? $user : null;
    }

    /**
     * Catat login di perangkat ini dan terbitkan token baru. Token lama user di
     * perangkat yang sama otomatis tidak berlaku.
     */
    public function issueToken(PosDevice $device, User $user): string
    {
        if (! $this->mayOperate($user, $device)) {
            throw new NativePosException('Akun ini tidak bisa dipakai di perangkat ini.', 403, 'forbidden');
        }

        $secret = Str::random(64);

        DB::transaction(function () use ($device, $user, $secret) {
            if ($user->hasRole(self::SINGLE_DEVICE_ROLES) && ! $this->isActiveDevice($user, $device)) {
                // Perangkat baru mengambil alih, sama seperti login PIN di web.
                $user->forceFill(['active_pos_device_id' => $device->id])->save();
            }

            DB::table('pos_device_user_logins')->upsert([[
                'pos_device_id' => $device->id,
                'user_id' => $user->id,
                'last_login_at' => now(),
                'native_token_hash' => $this->tokenHash($user, $secret),
                'native_token_expires_at' => now()->addDays(max(1, (int) config('pos.native_token_ttl_days', 30))),
                'created_at' => now(),
                'updated_at' => now(),
            ]], ['pos_device_id', 'user_id'], [
                'last_login_at', 'native_token_hash', 'native_token_expires_at', 'updated_at',
            ]);

            $device->forceFill(['last_seen_at' => now()])->save();
        });

        return $user->id . '|' . $secret;
    }

    public function revokeToken(PosDevice $device, User $user): void
    {
        DB::table('pos_device_user_logins')
            ->where('pos_device_id', $device->id)
            ->where('user_id', $user->id)
            ->update(['native_token_hash' => null, 'native_token_expires_at' => null, 'updated_at' => now()]);

        if ($user->hasRole(self::SINGLE_DEVICE_ROLES) && (int) $user->active_pos_device_id === (int) $device->id) {
            $user->forceFill(['active_pos_device_id' => null])->save();
        }
    }

    /**
     * Tukar kode pairing dengan token perangkat.
     *
     * @return array{0: PosDevice, 1: string}
     */
    public function pair(Request $request, string $code, ?string $deviceName, ?User $user = null): array
    {
        // Pairing sambil login punya pembatas per akun, supaya batas gabungan
        // yang habis karena serangan anonim tidak ikut mengunci admin/kasir asli.
        $key = $user ? "native-pair:user:{$user->id}" : 'native-pair:ip:' . $request->ip();
        $globalKey = 'native-pair:global';

        if (RateLimiter::tooManyAttempts($key, self::MAX_PAIR_ATTEMPTS)) {
            throw $this->throttled('pairing', $key);
        }
        if (! $user && RateLimiter::tooManyAttempts($globalKey, self::MAX_PAIR_FAILURES_GLOBAL)) {
            throw $this->throttled('pairing', $globalKey);
        }
        RateLimiter::hit($key, self::DECAY_SECONDS);

        $token = Str::random(64);
        $device = DB::transaction(function () use ($request, $code, $deviceName, $user, $token) {
            // Dikunci supaya satu kode tidak bisa dipakai dua tablet bersamaan.
            $device = PosDevice::query()
                ->where('pairing_code', preg_replace('/\s+/', '', $code))
                ->where('pairing_expires_at', '>=', now())
                ->where('is_active', true)
                ->whereNull('token_hash')
                ->whereNull('revoked_at')
                ->lockForUpdate()
                ->first();

            if (! $device || ($user && (int) $device->outlet_id !== (int) $user->outlet_id)) {
                return null;
            }

            $device->forceFill([
                'name' => $device->name ?: (trim((string) $deviceName) ?: 'Tablet Android POS'),
                'token_hash' => hash('sha256', $token),
                'device_meta' => $this->deviceMeta($request),
                'paired_at' => now(),
                'last_seen_at' => now(),
                'pairing_code' => null,
                'pairing_expires_at' => null,
            ])->save();

            return $device;
        });

        if (! $device) {
            if (! $user) {
                RateLimiter::hit($globalKey, self::DECAY_SECONDS);
            }
            throw new NativePosException(
                'Kode pairing salah, sudah dipakai, kedaluwarsa, atau bukan untuk outlet Anda.',
                422,
                'pairing_invalid'
            );
        }

        RateLimiter::clear($key);

        return [$device->load('outlet'), $token];
    }

    private function deviceMeta(Request $request): array
    {
        return [
            'platform' => 'Android',
            'browser' => 'Aplikasi POS',
            'user_agent' => Str::limit((string) $request->userAgent(), 500, ''),
            'ip' => (string) $request->ip(),
        ];
    }

    /** Pembatas percobaan password/PIN: dihitung sebelum dicek, dihapus saat benar. */
    public function countAttempt(string $label, string $key, int $max = 5): void
    {
        if (RateLimiter::tooManyAttempts($key, $max)) {
            throw $this->throttled($label, $key);
        }
        RateLimiter::hit($key, self::DECAY_SECONDS);
    }

    public function clearAttempts(string $key): void
    {
        RateLimiter::clear($key);
    }

    private function throttled(string $label, string $key): NativePosException
    {
        $minutes = max(1, (int) ceil(RateLimiter::availableIn($key) / 60));

        return new NativePosException(
            "Terlalu banyak percobaan {$label}. Coba lagi dalam {$minutes} menit.",
            429,
            'throttled'
        );
    }

    private function mayOperate(User $user, PosDevice $device): bool
    {
        return $user->is_active
            && $user->hasRole(self::OPERATOR_ROLES)
            && $user->outlet_id
            && (int) $user->outlet_id === (int) $device->outlet_id
            && $user->outlet?->is_active;
    }

    /**
     * Satu akun kasir satu perangkat hanya berlaku saat kontrol perangkat aktif.
     * Selain itu login di tablet lain tidak boleh mengeluarkan tablet ini.
     */
    private function isActiveDevice(User $user, PosDevice $device): bool
    {
        return ! $user->hasRole(self::SINGLE_DEVICE_ROLES)
            || ! $this->pairingRequired()
            || (int) $user->active_pos_device_id === (int) $device->id;
    }

    /**
     * Password dan PIN ikut di-hash, jadi menggantinya langsung mematikan
     * semua token login user tersebut.
     */
    private function tokenHash(User $user, string $secret): string
    {
        return hash_hmac(
            'sha256',
            $secret,
            implode('|', [config('app.key'), $user->password, $user->attendance_pin])
        );
    }
}
