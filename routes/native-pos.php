<?php

use App\Http\Controllers\POS\Native\AppReleaseController;
use App\Http\Controllers\POS\Native\AttendanceController;
use App\Http\Controllers\POS\Native\AuthController;
use App\Http\Controllers\POS\Native\ExpenseController;
use App\Http\Controllers\POS\Native\PackagingController;
use App\Http\Controllers\POS\Native\SaleController;
use App\Http\Controllers\POS\Native\ShiftController;
use Illuminate\Routing\Middleware\SubstituteBindings;
use Illuminate\Support\Facades\Route;

/*
| API aplikasi POS Android. Prefix `pos/native-api`, nama `pos.native-api.*`
| (lihat bootstrap/app.php). Tidak memakai sesi/cookie sama sekali.
*/

// Sebelum login: hanya info versi, bootstrap, pairing, dan login.
Route::get('/app-version', [AppReleaseController::class, 'version'])->name('app-version');
Route::get('/bootstrap', [AuthController::class, 'bootstrap'])->name('bootstrap');
Route::post('/device/pair', [AuthController::class, 'pair'])->name('device.pair');
Route::post('/auth/login', [AuthController::class, 'login'])->name('auth.login');
Route::post('/auth/pin-login', [AuthController::class, 'pinLogin'])->name('auth.pin-login');

// Selain itu wajib perangkat aktif + token login yang masih berlaku.
Route::middleware(['pos.native', SubstituteBindings::class])->group(function () {
    Route::post('/auth/logout', [AuthController::class, 'logout'])->name('auth.logout');

    Route::post('/sessions/open', [ShiftController::class, 'open'])->name('sessions.open');
    Route::get('/sessions/close-context', [ShiftController::class, 'closeContext'])->name('sessions.close-context');
    Route::get('/sessions/last-closed/escpos', [ShiftController::class, 'lastClosedEscpos'])->name('sessions.last-closed.escpos');
    Route::get('/sessions/{cashSession}/escpos', [ShiftController::class, 'escpos'])->name('sessions.escpos');
    Route::post('/sessions/{cashSession}/close', [ShiftController::class, 'close'])->name('sessions.close');

    Route::post('/sales', [SaleController::class, 'store'])->name('sales.store');
    Route::post('/sales/manual-discount/authorize', [SaleController::class, 'authorizeManualDiscount'])
        ->name('sales.manual-discount.authorize');
    Route::get('/sales/history', [SaleController::class, 'history'])->name('sales.history');
    Route::get('/sales/recap-escpos', [SaleController::class, 'recapEscpos'])->name('sales.recap-escpos');
    Route::get('/sales/{sale}/escpos', [SaleController::class, 'escpos'])->name('sales.escpos');
    Route::post('/sales/{sale}/void', [SaleController::class, 'void'])->name('sales.void');

    Route::get('/attendance', [AttendanceController::class, 'index'])->name('attendance.index');
    Route::get('/attendance/search', [AttendanceController::class, 'search'])->name('attendance.search');
    Route::post('/attendance/clock-in', [AttendanceController::class, 'clockIn'])->name('attendance.clock-in');
    Route::post('/attendance/clock-out', [AttendanceController::class, 'clockOut'])->name('attendance.clock-out');

    Route::get('/expenses', [ExpenseController::class, 'index'])->name('expenses.index');
    Route::post('/expenses', [ExpenseController::class, 'store'])->name('expenses.store');
    Route::post('/expenses/cash-in', [ExpenseController::class, 'storeCashIn'])->name('expenses.cash-in');
    Route::post('/expenses/{expense}/void', [ExpenseController::class, 'void'])->name('expenses.void');

    Route::get('/packaging/adjustments', [PackagingController::class, 'index'])->name('packaging-adjustments.index');
    Route::post('/packaging/adjustments', [PackagingController::class, 'store'])->name('packaging-adjustments.store');
});
