<?php

use Illuminate\Foundation\Application;
use Illuminate\Foundation\Configuration\Exceptions;
use Illuminate\Foundation\Configuration\Middleware;
use Illuminate\Support\Facades\Route;

return Application::configure(basePath: dirname(__DIR__))
    ->withRouting(
        web: __DIR__.'/../routes/web.php',
        commands: __DIR__.'/../routes/console.php',
        health: '/up',
        // API aplikasi Android: tanpa grup `web`, jadi tidak memakai sesi/cookie.
        then: fn () => Route::middleware('pos.native.json')
            ->prefix('pos/native-api')
            ->name('pos.native-api.')
            ->group(base_path('routes/native-pos.php')),
    )
    ->withMiddleware(function (Middleware $middleware): void {
        $middleware->web(append: [
            \App\Http\Middleware\VerifyCsrfToken::class,
            \App\Http\Middleware\StoreLastVisitedPage::class,
        ]);

        $middleware->alias([
            'role' => \App\Http\Middleware\CheckRole::class,
            'permission' => \App\Http\Middleware\CheckPermission::class,
            'pos.device' => \App\Http\Middleware\EnsurePosDevice::class,
            'pos.native' => \App\Http\Middleware\EnsureNativePosSession::class,
            'pos.native.json' => \App\Http\Middleware\ForceJsonResponse::class,
        ]);
    })
    ->withExceptions(function (Exceptions $exceptions): void {
        //
    })->create();
