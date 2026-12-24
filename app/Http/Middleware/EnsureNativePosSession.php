<?php

namespace App\Http\Middleware;

use App\Exceptions\NativePosException;
use App\Services\NativePosAuthService;
use Closure;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Auth;
use Symfony\Component\HttpFoundation\Response;

/**
 * Gerbang API POS native: perangkat DAN token login dicek di setiap request,
 * terlepas dari saklar "wajib perangkat" milik POS web.
 */
class EnsureNativePosSession
{
    public function __construct(private readonly NativePosAuthService $auth)
    {
    }

    public function handle(Request $request, Closure $next): Response
    {
        $device = $this->auth->resolveDevice($request)
            ?? throw new NativePosException(
                'Perangkat belum terdaftar atau sudah dinonaktifkan. Minta kode pairing ke admin.',
                401,
                'device_invalid'
            );

        $user = $this->auth->resolveUser($device, $request->bearerToken())
            ?? throw new NativePosException('Sesi login habis. Silakan login ulang.', 401, 'session_invalid');

        Auth::setUser($user);
        $request->setUserResolver(fn () => $user);
        $request->attributes->set('pos_device', $device);

        // Outlet selalu ikut akun yang login; nilai dari aplikasi diabaikan.
        $request->merge(['outlet_id' => (int) $user->outlet_id]);

        if (! $device->last_seen_at || $device->last_seen_at->lt(now()->subMinutes(5))) {
            $device->forceFill(['last_seen_at' => now()])->save();
        }

        return $next($request);
    }
}
