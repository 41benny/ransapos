<?php

namespace App\Http\Controllers\POS\Native;

use App\Support\AndroidRelease;
use Illuminate\Http\JsonResponse;
use Symfony\Component\HttpFoundation\BinaryFileResponse;

/** Unduhan dan info versi APK kasir. Terbuka untuk umum: APK tidak memuat rahasia. */
class AppReleaseController extends NativePosController
{
    public function version(): JsonResponse
    {
        return $this->ok(['release' => AndroidRelease::current()?->toApi()])
            ->header('Cache-Control', 'no-store');
    }

    public function download(): BinaryFileResponse
    {
        $release = AndroidRelease::current();
        abort_unless($release !== null, 404, 'APK belum tersedia.');

        return response()->download($release->path, "GanxiePOS-{$release->versionName}.apk", [
            'Content-Type' => 'application/vnd.android.package-archive',
            // Tanpa cache: nama tautan tetap sama untuk semua versi.
            'Cache-Control' => 'no-store',
        ]);
    }
}
