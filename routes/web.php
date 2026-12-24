<?php

use Illuminate\Support\Facades\Route;
use App\Http\Controllers\Auth\AuthController;
use App\Http\Controllers\Admin\DashboardController as AdminDashboardController;
use App\Http\Controllers\Admin\ProductController;
use App\Http\Controllers\Admin\ProductCategoryController;
use App\Http\Controllers\Admin\OutletController;
use App\Http\Controllers\Admin\PaymentMethodController;
use App\Http\Controllers\Admin\SalesTypeController;
use App\Http\Controllers\Admin\SupplierController;
use App\Http\Controllers\Admin\PosDeviceController as AdminPosDeviceController;
use App\Http\Controllers\Admin\PromoVoucherController;
use App\Http\Controllers\Admin\ManualDiscountTokenController;
use App\Http\Controllers\Admin\PermissionController;
use App\Http\Controllers\Admin\BackdateSaleController;
use App\Http\Controllers\Admin\SettingController;
use App\Http\Controllers\POS\DashboardController as POSDashboardController;
use App\Http\Controllers\POS\SaleController;
use App\Http\Controllers\POS\KitchenController;
use App\Http\Controllers\POS\CashSessionController;
use App\Http\Controllers\POS\DeviceController as PosDeviceController;
use App\Http\Controllers\POS\PinLoginController as PosPinLoginController;
use App\Http\Controllers\POS\Native\AppReleaseController;

// Redirect root ke login
Route::get('/', function () {
    return redirect()->route('login');
});

// Authentication Routes
Route::get('/login', [AuthController::class, 'showLogin'])->name('login')->middleware(['guest', \App\Http\Middleware\NoCache::class]);
Route::post('/login', [AuthController::class, 'login'])->name('login.post')->middleware('guest');
Route::get('/pos/pin', [PosPinLoginController::class, 'show'])->name('pos.pin.show')->middleware(['guest', \App\Http\Middleware\NoCache::class]);
Route::post('/pos/pin', [PosPinLoginController::class, 'login'])->name('pos.pin.login')->middleware('guest');
// Unduh APK kasir. Tanpa sesi: diakses browser tablet maupun aplikasinya sendiri.
Route::get('/pos/apk', [AppReleaseController::class, 'download'])->withoutMiddleware('web')->name('pos.apk.download');
Route::post('/logout', [AuthController::class, 'logout'])->name('logout')->middleware('auth');

// Arahkan user ke beranda yang benar sesuai role (anti-nyasar / anti-403 loop).
Route::get('/beranda', [AuthController::class, 'home'])->name('home')->middleware('auth');

// Back Office (Admin) Routes
Route::prefix('admin')->name('admin.')->middleware(['auth', 'role:admin,manager,superadmin,pajak'])->group(function () {
    Route::get('/dashboard', [AdminDashboardController::class, 'index'])
        ->name('dashboard')
        ->middleware('permission:dashboard.view');
    Route::get('/dashboard/summary', [AdminDashboardController::class, 'summary'])
        ->name('dashboard.summary')
        ->middleware('permission:dashboard.view');

    // Admin backdate sales input (does not touch POS cashier flow)
    Route::get('backdate-sales', [BackdateSaleController::class, 'index'])
        ->name('backdate-sales.index')
        ->middleware('permission:sales.backdate.create');
    Route::post('backdate-sales', [BackdateSaleController::class, 'store'])
        ->name('backdate-sales.store')
        ->middleware('permission:sales.backdate.create');
    Route::get('backdate-sales/{sale}/edit', [BackdateSaleController::class, 'edit'])
        ->name('backdate-sales.edit')
        ->middleware('permission:sales.backdate.create');
    Route::put('backdate-sales/{sale}', [BackdateSaleController::class, 'update'])
        ->name('backdate-sales.update')
        ->middleware('permission:sales.backdate.create');
    Route::post('backdate-sales/import/preview', [BackdateSaleController::class, 'previewImport'])
        ->name('backdate-sales.import.preview')
        ->middleware('permission:sales.backdate.create');
    Route::post('backdate-sales/import/process', [BackdateSaleController::class, 'processImport'])
        ->name('backdate-sales.import.process')
        ->middleware('permission:sales.backdate.create');
    Route::get('backdate-sales/template', [BackdateSaleController::class, 'template'])
        ->name('backdate-sales.template')
        ->middleware('permission:sales.backdate.create');

    // Master Data
    Route::post('products/import', [ProductController::class, 'import'])
        ->name('products.import')
        ->middleware('permission:products.import');
    Route::get('products/generate-sku', [ProductController::class, 'generateSku'])
        ->name('products.generate-sku');
    Route::get('products/create-bundle', [ProductController::class, 'createBundle'])
        ->name('products.create-bundle')
        ->middleware('permission:products.create');
    Route::resource('products', ProductController::class)
        ->only(['create', 'store'])
        ->middleware('permission:products.create');
    Route::resource('products', ProductController::class)
        ->only(['index', 'show'])
        ->middleware('permission:products.view');
    Route::resource('products', ProductController::class)
        ->only(['edit', 'update'])
        ->middleware('permission:products.update');
    Route::resource('products', ProductController::class)
        ->only(['destroy'])
        ->middleware('permission:products.delete');

    Route::resource('product-categories', ProductCategoryController::class)
        ->only(['create', 'store'])
        ->middleware('permission:product-categories.create');
    Route::resource('product-categories', ProductCategoryController::class)
        ->only(['index'])
        ->middleware('permission:product-categories.view');
    Route::resource('product-categories', ProductCategoryController::class)
        ->only(['edit', 'update'])
        ->middleware('permission:product-categories.update');
    Route::resource('product-categories', ProductCategoryController::class)
        ->only(['destroy'])
        ->middleware('permission:product-categories.delete');

    Route::resource('outlets', OutletController::class)
        ->only(['create', 'store'])
        ->middleware('permission:outlets.create');
    Route::resource('outlets', OutletController::class)
        ->only(['index', 'show'])
        ->middleware('permission:outlets.view');
    Route::resource('outlets', OutletController::class)
        ->only(['edit', 'update'])
        ->middleware('permission:outlets.update');

    Route::resource('suppliers', SupplierController::class)
        ->only(['index'])
        ->middleware('permission:suppliers.view');
    Route::resource('suppliers', SupplierController::class)
        ->only(['create', 'store'])
        ->middleware('permission:suppliers.create');

    Route::resource('payment-methods', PaymentMethodController::class)
        ->only(['create', 'store'])
        ->middleware('permission:payment-methods.create');
    Route::resource('payment-methods', PaymentMethodController::class)
        ->only(['index'])
        ->middleware('permission:payment-methods.view');
    Route::resource('payment-methods', PaymentMethodController::class)
        ->only(['edit', 'update'])
        ->middleware('permission:payment-methods.update');
    Route::resource('payment-methods', PaymentMethodController::class)
        ->only(['destroy'])
        ->middleware('permission:payment-methods.delete');

    Route::resource('sales-types', SalesTypeController::class)
        ->only(['create', 'store'])
        ->middleware('permission:sales-types.create');
    Route::resource('sales-types', SalesTypeController::class)
        ->only(['index'])
        ->middleware('permission:sales-types.view');
    Route::resource('sales-types', SalesTypeController::class)
        ->only(['edit', 'update'])
        ->middleware('permission:sales-types.update');
    Route::resource('sales-types', SalesTypeController::class)
        ->only(['destroy'])
        ->middleware('permission:sales-types.delete');

    // Master Shift Absensi (CRUD via modal di halaman index)
    Route::resource('shifts', \App\Http\Controllers\Admin\ShiftController::class)
        ->only(['index', 'store', 'update', 'destroy'])
        ->middleware('permission:attendance.shifts.manage');

    // POS Device Management
    Route::get('pos-devices', [AdminPosDeviceController::class, 'index'])
        ->name('pos-devices.index')
        ->middleware('permission:pos-devices.view');
    Route::post('pos-devices/pairing', [AdminPosDeviceController::class, 'storePairing'])
        ->name('pos-devices.pairing')
        ->middleware('permission:pos-devices.manage');
    Route::post('pos-devices/enforce', [AdminPosDeviceController::class, 'updateEnforcement'])
        ->name('pos-devices.enforce')
        ->middleware('permission:pos-devices.manage');
    Route::post('pos-devices/{posDevice}/revoke', [AdminPosDeviceController::class, 'revoke'])
        ->name('pos-devices.revoke')
        ->middleware('permission:pos-devices.manage');
    Route::delete('pos-devices/{posDevice}', [AdminPosDeviceController::class, 'destroy'])
        ->name('pos-devices.destroy')
        ->middleware('permission:pos-devices.manage');

    // Purchases
    Route::resource('purchases', \App\Http\Controllers\Admin\PurchaseController::class)
        ->only(['create', 'store'])
        ->middleware('permission:purchases.create');
    Route::resource('purchases', \App\Http\Controllers\Admin\PurchaseController::class)
        ->only(['index', 'show'])
        ->middleware('permission:purchases.view');
    Route::resource('purchases', \App\Http\Controllers\Admin\PurchaseController::class)
        ->only(['edit', 'update'])
        ->middleware('permission:purchases.update');
    Route::resource('purchases', \App\Http\Controllers\Admin\PurchaseController::class)
        ->only(['destroy'])
        ->middleware('permission:purchases.delete');
    Route::get('purchases/{purchase}/print', [\App\Http\Controllers\Admin\PurchaseController::class, 'printPo'])
        ->name('purchases.print')
        ->middleware('permission:purchases.print');
    Route::post('purchases/{purchase}/receive', [\App\Http\Controllers\Admin\PurchaseController::class, 'receive'])
        ->name('purchases.receive')
        ->middleware('permission:purchases.receive');
    Route::post('purchases/{purchase}/cancel', [\App\Http\Controllers\Admin\PurchaseController::class, 'cancel'])
        ->name('purchases.cancel')
        ->middleware('permission:purchases.cancel');
    Route::get('purchases/{purchase}/payment', [\App\Http\Controllers\Admin\PurchaseController::class, 'showPaymentForm'])
        ->name('purchases.payment')
        ->middleware('permission:purchases.payment');
    Route::post('purchases/{purchase}/payment', [\App\Http\Controllers\Admin\PurchaseController::class, 'storePayment'])
        ->name('purchases.payment.store')
        ->middleware('permission:purchases.payment');

    // Promo & Voucher
    Route::get('promo-vouchers', [PromoVoucherController::class, 'index'])
        ->name('promo-vouchers.index')
        ->middleware('permission:promo-vouchers.view');
    Route::post('promo-vouchers/promotions', [PromoVoucherController::class, 'storePromotion'])
        ->name('promo-vouchers.promotions.store')
        ->middleware('permission:promo-vouchers.manage');
    Route::post('promo-vouchers/promotions/{promotion}/toggle', [PromoVoucherController::class, 'togglePromotion'])
        ->name('promo-vouchers.promotions.toggle')
        ->middleware('permission:promo-vouchers.manage');
    Route::delete('promo-vouchers/promotions/{promotion}', [PromoVoucherController::class, 'destroyPromotion'])
        ->name('promo-vouchers.promotions.destroy')
        ->middleware('permission:promo-vouchers.manage');
    Route::post('promo-vouchers/vouchers', [PromoVoucherController::class, 'storeVoucher'])
        ->name('promo-vouchers.vouchers.store')
        ->middleware('permission:promo-vouchers.manage');
    Route::post('promo-vouchers/vouchers/{voucher}/toggle', [PromoVoucherController::class, 'toggleVoucher'])
        ->name('promo-vouchers.vouchers.toggle')
        ->middleware('permission:promo-vouchers.manage');
    Route::delete('promo-vouchers/vouchers/{voucher}', [PromoVoucherController::class, 'destroyVoucher'])
        ->name('promo-vouchers.vouchers.destroy')
        ->middleware('permission:promo-vouchers.manage');

    // Token Promo dPOS (One-Time Token)
    Route::get('/manual-discount-tokens', [ManualDiscountTokenController::class, 'index'])
        ->name('manual-discount-tokens.index')
        ->middleware('permission:manual-discount-tokens.view');
    Route::post('/manual-discount-tokens', [ManualDiscountTokenController::class, 'store'])
        ->name('manual-discount-tokens.store')
        ->middleware('permission:manual-discount-tokens.create');

    // Cash Accounts & Transactions
    Route::resource('cash-accounts', \App\Http\Controllers\Admin\CashAccountController::class)
        ->only(['create', 'store'])
        ->middleware('permission:cash-accounts.create');
    Route::resource('cash-accounts', \App\Http\Controllers\Admin\CashAccountController::class)
        ->only(['index', 'show'])
        ->middleware('permission:cash-accounts.view');
    Route::resource('cash-accounts', \App\Http\Controllers\Admin\CashAccountController::class)
        ->only(['edit', 'update'])
        ->middleware('permission:cash-accounts.update');
    Route::resource('cash-accounts', \App\Http\Controllers\Admin\CashAccountController::class)
        ->only(['destroy'])
        ->middleware('permission:cash-accounts.delete');

    Route::get('cash-transactions', [\App\Http\Controllers\Admin\CashAccountController::class, 'transactions'])
        ->name('cash-transactions.index')
        ->middleware('permission:cash-transactions.view');
    Route::get('cash-transactions/export-excel', [\App\Http\Controllers\Admin\CashAccountController::class, 'exportExcel'])
        ->name('cash-transactions.export-excel')
        ->middleware('permission:cash-transactions.view');
    Route::get('cash-transactions/export-pdf', [\App\Http\Controllers\Admin\CashAccountController::class, 'exportPdf'])
        ->name('cash-transactions.export-pdf')
        ->middleware('permission:cash-transactions.view');
    Route::get('cash-transactions/create', [\App\Http\Controllers\Admin\CashAccountController::class, 'createTransaction'])
        ->name('cash-transactions.create')
        ->middleware('permission:cash-transactions.create');
    Route::post('cash-transactions', [\App\Http\Controllers\Admin\CashAccountController::class, 'storeTransaction'])
        ->name('cash-transactions.store')
        ->middleware('permission:cash-transactions.create');
    Route::get('cash-transactions/{cashTransaction}/edit', [\App\Http\Controllers\Admin\CashAccountController::class, 'editTransaction'])
        ->name('cash-transactions.edit')
        ->middleware('permission:cash-transactions.update');
    Route::put('cash-transactions/{cashTransaction}', [\App\Http\Controllers\Admin\CashAccountController::class, 'updateTransaction'])
        ->name('cash-transactions.update')
        ->middleware('permission:cash-transactions.update');
    Route::delete('cash-transactions/{cashTransaction}', [\App\Http\Controllers\Admin\CashAccountController::class, 'destroyTransaction'])
        ->name('cash-transactions.destroy')
        ->middleware('permission:cash-transactions.delete');
    Route::get('cash-transactions/{cashTransaction}/print', [\App\Http\Controllers\Admin\CashAccountController::class, 'printVoucher'])
        ->name('cash-transactions.print')
        ->middleware('permission:cash-transactions.print');
    Route::get('cash-transactions/{cashTransaction}', [\App\Http\Controllers\Admin\CashAccountController::class, 'showTransaction'])
        ->name('cash-transactions.show')
        ->middleware('permission:cash-transactions.view');
    Route::get('cash-accounts/{cashAccount}/mutation-report', [\App\Http\Controllers\Admin\CashAccountController::class, 'mutationReport'])
        ->name('cash-accounts.mutation-report')
        ->middleware('permission:cash-accounts.mutation-report.view');

    // Bank Transfers
    Route::resource('bank-transfers', \App\Http\Controllers\Admin\BankTransferController::class)
        ->only(['create', 'store'])
        ->middleware('permission:bank-transfers.create');
    Route::resource('bank-transfers', \App\Http\Controllers\Admin\BankTransferController::class)
        ->only(['index', 'show'])
        ->middleware('permission:bank-transfers.view');

    // COA (Chart of Accounts)
    Route::post('coa-accounts/generate-balance-template', [\App\Http\Controllers\Admin\CoaAccountController::class, 'generateBalanceTemplate'])
        ->name('coa-accounts.generate-balance-template')
        ->middleware('permission:coa-accounts.balance-template.generate');
    Route::resource('coa-accounts', \App\Http\Controllers\Admin\CoaAccountController::class)
        ->only(['create', 'store'])
        ->middleware('permission:coa-accounts.create');
    Route::resource('coa-accounts', \App\Http\Controllers\Admin\CoaAccountController::class)
        ->only(['index', 'show'])
        ->middleware('permission:coa-accounts.view');
    Route::resource('coa-accounts', \App\Http\Controllers\Admin\CoaAccountController::class)
        ->only(['edit', 'update'])
        ->middleware('permission:coa-accounts.update');
    Route::resource('coa-accounts', \App\Http\Controllers\Admin\CoaAccountController::class)
        ->only(['destroy'])
        ->middleware('permission:coa-accounts.delete');

    // Bill of Materials (BOM) - Export (must be before resource routes)
    Route::get('boms/export-excel', [\App\Http\Controllers\Admin\BomController::class, 'exportExcel'])
        ->name('boms.export-excel')
        ->middleware('permission:boms.view');
    Route::get('boms/export-pdf', [\App\Http\Controllers\Admin\BomController::class, 'exportPdf'])
        ->name('boms.export-pdf')
        ->middleware('permission:boms.view');

    // Bill of Materials (BOM) - Resource
    Route::resource('boms', \App\Http\Controllers\Admin\BomController::class)
        ->only(['create', 'store'])
        ->middleware('permission:boms.create');
    Route::resource('boms', \App\Http\Controllers\Admin\BomController::class)
        ->only(['index', 'show'])
        ->middleware('permission:boms.view');
    Route::resource('boms', \App\Http\Controllers\Admin\BomController::class)
        ->only(['edit', 'update'])
        ->middleware('permission:boms.update');
    Route::resource('boms', \App\Http\Controllers\Admin\BomController::class)
        ->only(['destroy'])
        ->middleware('permission:boms.delete');

    // Production Transactions
    Route::resource('productions', \App\Http\Controllers\Admin\ProductionController::class)
        ->only(['create', 'store'])
        ->middleware('permission:productions.create');
    Route::resource('productions', \App\Http\Controllers\Admin\ProductionController::class)
        ->only(['index', 'show'])
        ->middleware('permission:productions.view');

    // Inventory & Stock Management
    Route::get('/stocks', [\App\Http\Controllers\Admin\StockController::class, 'index'])
        ->name('stocks.index')
        ->middleware('permission:stocks.view');
    Route::get('/stocks/mutations', [\App\Http\Controllers\Admin\StockController::class, 'mutations'])
        ->name('stocks.mutations')
        ->middleware('permission:stocks.view');
    Route::get('/stocks/adjustment', [\App\Http\Controllers\Admin\StockController::class, 'adjustment'])
        ->name('stocks.adjustment')
        ->middleware('permission:stocks.view');
    Route::post('/stocks/adjustment', [\App\Http\Controllers\Admin\StockController::class, 'storeAdjustment'])
        ->name('stocks.adjustment.store')
        ->middleware('permission:stocks.adjust');
    Route::get('/stocks/card', [\App\Http\Controllers\Admin\StockController::class, 'stockCard'])
        ->name('stocks.card')
        ->middleware('permission:stocks.view');
    Route::get('/stocks/current', [\App\Http\Controllers\Admin\StockController::class, 'getCurrentStock'])
        ->name('stocks.current')
        ->middleware('permission:stocks.view');
    Route::get('/stocks/export', [\App\Http\Controllers\Admin\StockController::class, 'export'])
        ->name('stocks.export')
        ->middleware('permission:stocks.export');

    // Stock Transfers
    Route::get('stock-transfers/available-stock', [\App\Http\Controllers\Admin\StockTransferController::class, 'getAvailableStock'])
        ->name('stock-transfers.available-stock')
        ->middleware('permission:stock-transfers.create|stock-transfers.view');
    Route::get('stock-transfers/export-excel', [\App\Http\Controllers\Admin\StockTransferController::class, 'exportExcel'])
        ->name('stock-transfers.export-excel')
        ->middleware('permission:stock-transfers.view');
    Route::get('stock-transfers/export-pdf', [\App\Http\Controllers\Admin\StockTransferController::class, 'exportPdf'])
        ->name('stock-transfers.export-pdf')
        ->middleware('permission:stock-transfers.view');
    Route::resource('stock-transfers', \App\Http\Controllers\Admin\StockTransferController::class)
        ->only(['create', 'store'])
        ->middleware('permission:stock-transfers.create');
    Route::resource('stock-transfers', \App\Http\Controllers\Admin\StockTransferController::class)
        ->only(['index', 'show'])
        ->middleware('permission:stock-transfers.view');
    Route::resource('stock-transfers', \App\Http\Controllers\Admin\StockTransferController::class)
        ->only(['edit', 'update'])
        ->middleware('permission:stock-transfers.update');
    Route::resource('stock-transfers', \App\Http\Controllers\Admin\StockTransferController::class)
        ->only(['destroy'])
        ->middleware('permission:stock-transfers.cancel');
    Route::post('stock-transfers/{stockTransfer}/send', [\App\Http\Controllers\Admin\StockTransferController::class, 'send'])
        ->name('stock-transfers.send')
        ->middleware('permission:stock-transfers.update');
    Route::get('stock-transfers/{stockTransfer}/receive-form', [\App\Http\Controllers\Admin\StockTransferController::class, 'receiveForm'])
        ->name('stock-transfers.receive-form')
        ->middleware('permission:stock-transfers.update');
    Route::post('stock-transfers/{stockTransfer}/receive', [\App\Http\Controllers\Admin\StockTransferController::class, 'receive'])
        ->name('stock-transfers.receive')
        ->middleware('permission:stock-transfers.update');
    Route::post('stock-transfers/{stockTransfer}/cancel', [\App\Http\Controllers\Admin\StockTransferController::class, 'cancel'])
        ->name('stock-transfers.cancel')
        ->middleware('permission:stock-transfers.cancel');
    Route::patch('stock-transfers/{stockTransfer}/correct-date', [\App\Http\Controllers\Admin\StockTransferController::class, 'correctDate'])
        ->name('stock-transfers.correct-date')
        ->middleware('permission:stock-transfers.update');
    Route::get('stock-transfers/{stockTransfer}/print', [\App\Http\Controllers\Admin\StockTransferController::class, 'print'])
        ->name('stock-transfers.print')
        ->middleware('permission:stock-transfers.view');

    // Expense Management
    Route::resource('expense-categories', \App\Http\Controllers\Admin\ExpenseCategoryController::class)
        ->only(['create', 'store'])
        ->middleware('permission:expense-categories.create');
    Route::resource('expense-categories', \App\Http\Controllers\Admin\ExpenseCategoryController::class)
        ->only(['index', 'show'])
        ->middleware('permission:expense-categories.view');
    Route::resource('expense-categories', \App\Http\Controllers\Admin\ExpenseCategoryController::class)
        ->only(['edit', 'update'])
        ->middleware('permission:expense-categories.update');
    Route::resource('expense-categories', \App\Http\Controllers\Admin\ExpenseCategoryController::class)
        ->only(['destroy'])
        ->middleware('permission:expense-categories.delete');

    Route::resource('expenses', \App\Http\Controllers\Admin\ExpenseController::class)
        ->only(['create', 'store'])
        ->middleware('permission:expenses.create');
    Route::resource('expenses', \App\Http\Controllers\Admin\ExpenseController::class)
        ->only(['index', 'show'])
        ->middleware('permission:expenses.view');
    Route::resource('expenses', \App\Http\Controllers\Admin\ExpenseController::class)
        ->only(['edit', 'update'])
        ->middleware('permission:expenses.update');
    Route::resource('expenses', \App\Http\Controllers\Admin\ExpenseController::class)
        ->only(['destroy'])
        ->middleware('permission:expenses.delete');
    Route::post('expenses/{expense}/approve', [\App\Http\Controllers\Admin\ExpenseController::class, 'approve'])
        ->name('expenses.approve')
        ->middleware('permission:expenses.approve');
    Route::post('expenses/{expense}/reject', [\App\Http\Controllers\Admin\ExpenseController::class, 'reject'])
        ->name('expenses.reject')
        ->middleware('permission:expenses.reject');
    Route::post('expenses/{expense}/pay', [\App\Http\Controllers\Admin\ExpenseController::class, 'pay'])
        ->name('expenses.pay')
        ->middleware('permission:expenses.pay');
    Route::get('expenses-reports', [\App\Http\Controllers\Admin\ExpenseController::class, 'reports'])
        ->name('expenses.reports')
        ->middleware('permission:expenses.report.view');

    // Customer Management (CRM)
    Route::resource('customers', \App\Http\Controllers\Admin\CustomerController::class)
        ->only(['create', 'store'])
        ->middleware('permission:customers.create');
    Route::resource('customers', \App\Http\Controllers\Admin\CustomerController::class)
        ->only(['index', 'show'])
        ->middleware('permission:customers.view');
    Route::resource('customers', \App\Http\Controllers\Admin\CustomerController::class)
        ->only(['edit', 'update'])
        ->middleware('permission:customers.update');
    Route::resource('customers', \App\Http\Controllers\Admin\CustomerController::class)
        ->only(['destroy'])
        ->middleware('permission:customers.delete');
    Route::post('customers/{customer}/add-points', [\App\Http\Controllers\Admin\CustomerController::class, 'addPoints'])
        ->name('customers.add-points')
        ->middleware('permission:customers.points.adjust');
    Route::post('customers/{customer}/redeem-points', [\App\Http\Controllers\Admin\CustomerController::class, 'redeemPoints'])
        ->name('customers.redeem-points')
        ->middleware('permission:customers.points.adjust');
    Route::get('customers-reports', [\App\Http\Controllers\Admin\CustomerController::class, 'reports'])
        ->name('customers.reports')
        ->middleware('permission:customers.report.view');

    // Cash Sessions (History)
    Route::get('/cash-sessions', [\App\Http\Controllers\Admin\CashSessionController::class, 'index'])
        ->name('cash-sessions.index')
        ->middleware('permission:cash-sessions.view');

    // ===== Packaging Stock Control =====
    // Master item packaging
    Route::get('/packaging-items', [\App\Http\Controllers\Admin\PackagingItemController::class, 'index'])
        ->name('packaging-items.index')->middleware('permission:packaging-items.view');
    Route::post('/packaging-items', [\App\Http\Controllers\Admin\PackagingItemController::class, 'store'])
        ->name('packaging-items.store')->middleware('permission:packaging-items.create');
    Route::put('/packaging-items/{packagingItem}', [\App\Http\Controllers\Admin\PackagingItemController::class, 'update'])
        ->name('packaging-items.update')->middleware('permission:packaging-items.update');

    // Mapping produk -> packaging
    Route::get('/packaging-mappings', [\App\Http\Controllers\Admin\ProductPackagingMappingController::class, 'index'])
        ->name('packaging-mappings.index')->middleware('permission:packaging-mappings.view');
    Route::put('/packaging-mappings/{product}', [\App\Http\Controllers\Admin\ProductPackagingMappingController::class, 'update'])
        ->name('packaging-mappings.update')->middleware('permission:packaging-mappings.update');

    // Approval adjustment packaging
    Route::get('/packaging-adjustments', [\App\Http\Controllers\Admin\PackagingAdjustmentController::class, 'index'])
        ->name('packaging-adjustments.index')->middleware('permission:packaging-adjustments.view');
    Route::put('/packaging-adjustments/bulk/approve', [\App\Http\Controllers\Admin\PackagingAdjustmentController::class, 'bulkApprove'])
        ->name('packaging-adjustments.bulk-approve')->middleware('permission:packaging-adjustments.approve');
    Route::put('/packaging-adjustments/bulk/reject', [\App\Http\Controllers\Admin\PackagingAdjustmentController::class, 'bulkReject'])
        ->name('packaging-adjustments.bulk-reject')->middleware('permission:packaging-adjustments.reject');
    Route::put('/packaging-adjustments/{packagingAdjustment}/approve', [\App\Http\Controllers\Admin\PackagingAdjustmentController::class, 'approve'])
        ->name('packaging-adjustments.approve')->middleware('permission:packaging-adjustments.approve');
    Route::put('/packaging-adjustments/{packagingAdjustment}/reject', [\App\Http\Controllers\Admin\PackagingAdjustmentController::class, 'reject'])
        ->name('packaging-adjustments.reject')->middleware('permission:packaging-adjustments.reject');

    // Laporan packaging
    Route::get('/packaging-reports/closing', [\App\Http\Controllers\Admin\PackagingReportController::class, 'closing'])
        ->name('packaging-reports.closing')->middleware('permission:packaging-reports.view');
    Route::get('/packaging-reports/unmapped', [\App\Http\Controllers\Admin\PackagingReportController::class, 'unmapped'])
        ->name('packaging-reports.unmapped')->middleware('permission:packaging-reports.view');

    // Reports
    Route::prefix('reports')->name('reports.')->group(function () {
        // Katalog (semua yang punya reports.view bisa lihat)
        Route::get('/', [\App\Http\Controllers\Admin\Reports\CatalogReportController::class, 'index'])->name('index')
            ->middleware('permission:reports.view');
        Route::get('/catalog/sale/{sale}', [\App\Http\Controllers\Admin\Reports\CatalogReportController::class, 'saleDetail'])->name('catalog.sale-detail')
            ->middleware('permission:reports.sales.view');
        Route::get('/catalog/sale/{sale}/print', [SaleController::class, 'print'])->name('catalog.sale-print')
            ->middleware('permission:reports.sales.view');
        Route::get('/catalog/{slug}', [\App\Http\Controllers\Admin\Reports\CatalogReportController::class, 'show'])->name('catalog.show')
            ->middleware('permission:reports.view');

        // Laporan Penjualan
        Route::get('/sales', [\App\Http\Controllers\Admin\Reports\SalesReportController::class, 'index'])->name('sales.index')
            ->middleware('permission:reports.sales.view');
        Route::get('/sales/export', [\App\Http\Controllers\Admin\Reports\SalesReportController::class, 'exportIndex'])
            ->name('sales.export')
            ->middleware('permission:reports.sales.export');
        Route::get('/hpp-journal', [\App\Http\Controllers\Admin\Reports\SalesReportController::class, 'hppJournalIndex'])
            ->name('hpp-journal.index')
            ->middleware('permission:reports.sales.export');
        Route::get('/hpp-journal/export', [\App\Http\Controllers\Admin\Reports\SalesReportController::class, 'exportHppJournal'])
            ->name('hpp-journal.export')
            ->middleware('permission:reports.sales.export');

        // Laporan Penjualan Harian
        Route::get('/sales-daily', [\App\Http\Controllers\Admin\Reports\SalesReportController::class, 'dailySummary'])->name('sales.daily')
            ->middleware('permission:reports.daily.view');
        Route::get('/sales-daily/export', [\App\Http\Controllers\Admin\Reports\SalesReportController::class, 'exportDailySummary'])
            ->name('sales.daily.export')
            ->middleware('permission:reports.daily.export');

        // Laporan Per Produk
        Route::get('/sales-products', [\App\Http\Controllers\Admin\Reports\SalesReportController::class, 'products'])->name('sales.products')
            ->middleware('permission:reports.product.view');
        Route::get('/sales-products/export', [\App\Http\Controllers\Admin\Reports\SalesReportController::class, 'exportProducts'])
            ->name('sales.products.export')
            ->middleware('permission:reports.product.export');
        Route::get('/sales-products/export-old', [\App\Http\Controllers\Admin\Reports\SalesReportController::class, 'exportProductsOld'])
            ->name('sales.products.export-old')
            ->middleware('permission:reports.product.export');

        // Laporan Shift
        Route::get('/shifts', [\App\Http\Controllers\Admin\Reports\ShiftReportController::class, 'index'])->name('shifts.index')
            ->middleware('permission:reports.shift.view');
        Route::get('/shifts/{cashSession}', [\App\Http\Controllers\Admin\Reports\ShiftReportController::class, 'show'])->name('shifts.show')
            ->middleware('permission:reports.shift.view');
        Route::get('/shifts/export', [\App\Http\Controllers\Admin\Reports\ShiftReportController::class, 'exportIndex'])
            ->name('shifts.export')
            ->middleware('permission:reports.shift.export');
        Route::get('/shifts/{cashSession}/export', [\App\Http\Controllers\Admin\Reports\ShiftReportController::class, 'exportShow'])
            ->name('shifts.show.export')
            ->middleware('permission:reports.shift.export');

        // Laporan Laba Rugi
        Route::get('/profit-loss', [\App\Http\Controllers\Admin\Reports\ProfitLossReportController::class, 'index'])->name('profit-loss.index')
            ->middleware('permission:reports.profit.view');
        Route::get('/profit-loss/export', [\App\Http\Controllers\Admin\Reports\ProfitLossReportController::class, 'export'])
            ->name('profit-loss.export')
            ->middleware('permission:reports.profit.export');

        // Laporan Kehadiran
        Route::get('/attendance', [\App\Http\Controllers\Admin\AttendanceReportController::class, 'reportIndex'])->name('attendance.index')
            ->middleware('permission:reports.attendance.view');
        Route::get('/attendance/export', [\App\Http\Controllers\Admin\AttendanceReportController::class, 'exportReport'])
            ->name('attendance.export')
            ->middleware('permission:reports.attendance.export');
        // Koreksi salah pilih shift. Batas hari berjalan ditegakkan di service,
        // bukan hanya dengan menyembunyikan tombolnya di layar.
        Route::patch('/attendance/{attendance}/shift', [\App\Http\Controllers\Admin\AttendanceCorrectionController::class, 'updateShift'])
            ->name('attendance.correct-shift')
            ->middleware('permission:attendance.correct_shift');

        // Buku Hutang Supplier
        Route::get('/debts', [\App\Http\Controllers\Admin\DebtReportController::class, 'index'])->name('debts.index')
            ->middleware('permission:reports.debts.view');
        Route::get('/debts/{supplier}', [\App\Http\Controllers\Admin\DebtReportController::class, 'show'])->name('debts.show')
            ->middleware('permission:reports.debts.view');
    });

    // User Management
    Route::resource('users', \App\Http\Controllers\Admin\UserController::class)
        ->only(['index'])
        ->middleware('permission:users.view');
    Route::resource('users', \App\Http\Controllers\Admin\UserController::class)
        ->only(['create', 'store'])
        ->middleware('permission:users.create');
    Route::resource('users', \App\Http\Controllers\Admin\UserController::class)
        ->only(['edit', 'update'])
        ->middleware('permission:users.update');
    Route::resource('users', \App\Http\Controllers\Admin\UserController::class)
        ->only(['destroy'])
        ->middleware('permission:users.delete');

    // Employee PIN Management
    Route::post('/users/{user}/set-pin', [\App\Http\Controllers\Admin\UserController::class, 'setAttendancePin'])
        ->name('users.set-pin')
        ->middleware('permission:users.pin.manage');

    // Void Tokens (One-Time PIN)
    Route::get('/void-tokens', [\App\Http\Controllers\Admin\VoidTokenController::class, 'index'])
        ->name('void-tokens.index')
        ->middleware('permission:void-tokens.view');
    Route::post('/void-tokens', [\App\Http\Controllers\Admin\VoidTokenController::class, 'store'])
        ->name('void-tokens.store')
        ->middleware('permission:void-tokens.create');

    // Log Aktivitas (Audit Trail)
    Route::get('/activity-logs', [\App\Http\Controllers\Admin\ActivityLogController::class, 'index'])
        ->name('activity-logs.index')
        ->middleware('permission:activity-logs.view');

    // Setting & Logo Management
    Route::get('/settings', [SettingController::class, 'index'])->name('settings.index')
        ->middleware('permission:settings.manage');
    Route::put('/settings', [SettingController::class, 'update'])->name('settings.update')
        ->middleware('permission:settings.manage');

    // Role Permission Management (khusus superadmin)
    Route::prefix('permissions')->name('permissions.')->middleware(['role:superadmin', 'permission:permissions.manage'])->group(function () {
        Route::get('/', [PermissionController::class, 'index'])->name('index');
        Route::get('/{role}/edit', [PermissionController::class, 'edit'])->name('edit');
        Route::put('/{role}', [PermissionController::class, 'update'])->name('update');
        Route::post('/{role}/duplicate', [PermissionController::class, 'duplicate'])->name('duplicate');
    });
});

// POS Device Registration (Kasir/Admin/Kitchen)
Route::prefix('pos')->name('pos.')->middleware(['auth', \App\Http\Middleware\NoCache::class])->group(function () {
    Route::get('/device/register', [PosDeviceController::class, 'showRegister'])
        ->name('device.register')
        ->middleware('role:kasir,admin,manager,kitchen');
    Route::post('/device/register', [PosDeviceController::class, 'register'])
        ->name('device.register.store')
        ->middleware('role:kasir,admin,manager,kitchen');
});

// POS (Kasir / Kitchen) Routes
Route::prefix('pos')->name('pos.')->middleware(['auth', 'pos.device', \App\Http\Middleware\NoCache::class])->group(function () {
    Route::get('/dashboard', [POSDashboardController::class, 'index'])
        ->name('dashboard')
        ->middleware('role:kasir,admin');

    // Cash Session Management (Kasir/Admin)
    Route::get('/sessions/open', [\App\Http\Controllers\POS\CashSessionController::class, 'open'])
        ->name('sessions.open')
        ->middleware('role:kasir,admin');
    Route::post('/sessions', [CashSessionController::class, 'store'])
        ->name('sessions.store')
        ->middleware('role:kasir,admin');
    Route::get('/sessions/close', [CashSessionController::class, 'close'])
        ->name('sessions.close')
        ->middleware('role:kasir,admin');
    Route::post('/sessions/{cashSession}/close', [CashSessionController::class, 'closeStore'])
        ->name('sessions.close.store')
        ->middleware('role:kasir,admin');
    Route::get('/sessions/{cashSession}/print', [CashSessionController::class, 'print'])
        ->name('sessions.print')
        ->middleware('role:kasir,admin');

    // Packaging Adjustment (Kasir/Admin)
    Route::get('/packaging/adjustment', [\App\Http\Controllers\POS\PackagingAdjustmentController::class, 'index'])
        ->name('packaging.adjustment.index')
        ->middleware('role:kasir,admin');
    Route::post('/packaging/adjustment', [\App\Http\Controllers\POS\PackagingAdjustmentController::class, 'store'])
        ->name('packaging.adjustment.store')
        ->middleware('role:kasir,admin');

    // Sales Transactions (Kasir/Admin)
    Route::get('/sales', [SaleController::class, 'create'])
        ->name('sales.create')
        ->middleware('role:kasir,admin');
    Route::post('/sales', [SaleController::class, 'store'])
        ->name('sales.store')
        ->middleware('role:kasir,admin');
    Route::post('/sales/manual-discount/authorize', [SaleController::class, 'authorizeManualDiscount'])
        ->name('sales.manual-discount.authorize')
        ->middleware('role:kasir,admin');

    Route::get('/sales/{sale}/print', [SaleController::class, 'print'])
        ->name('sales.print')
        ->middleware('role:kasir,admin');

    Route::get('/sales/{sale}/escpos', [SaleController::class, 'escpos'])
        ->name('sales.escpos')
        ->middleware('role:kasir,admin');

    // History and Void
    Route::get('/sales/history', [SaleController::class, 'history'])
        ->name('sales.history')
        ->middleware('role:kasir,admin');
    Route::post('/sales/{sale}/void', [SaleController::class, 'void'])
        ->name('sales.void')
        ->middleware('role:kasir,admin');

    // Pengeluaran Kios — uang tunai keluar dari LACI kasir.
    // Berbeda dari Petty Cash di bawah yang memotong kantong kas kecil terpisah.
    Route::get('/expenses', [\App\Http\Controllers\POS\DrawerExpenseController::class, 'index'])
        ->name('expenses.index')
        ->middleware('role:kasir,admin,manager,superadmin');
    Route::get('/expenses/create', [\App\Http\Controllers\POS\DrawerExpenseController::class, 'create'])
        ->name('expenses.create')
        ->middleware('role:kasir,admin,manager,superadmin');
    Route::post('/expenses', [\App\Http\Controllers\POS\DrawerExpenseController::class, 'store'])
        ->name('expenses.store')
        ->middleware('role:kasir,admin,manager,superadmin');
    Route::post('/expenses/{expense}/void', [\App\Http\Controllers\POS\DrawerExpenseController::class, 'void'])
        ->name('expenses.void')
        ->middleware('role:kasir,admin,manager,superadmin');

    // Kas Masuk Laci — uang tambahan yang masuk ke laci di luar penjualan.
    // Izin sebenarnya (pos.session.cash_in) dicek di controller supaya bisa
    // dicabut per-role tanpa mengubah daftar route.
    Route::get('/expenses/cash-in/create', [\App\Http\Controllers\POS\DrawerExpenseController::class, 'createCashIn'])
        ->name('expenses.cash-in.create')
        ->middleware('role:kasir,admin,manager,superadmin');
    Route::post('/expenses/cash-in', [\App\Http\Controllers\POS\DrawerExpenseController::class, 'storeCashIn'])
        ->name('expenses.cash-in.store')
        ->middleware('role:kasir,admin,manager,superadmin');

    // Petty Cash POS (Kas Kecil Outlet, terpisah dari kas sales)
    Route::get('/petty-cash', [\App\Http\Controllers\POS\PettyCashController::class, 'index'])
        ->name('petty-cash.index')
        ->middleware('role:kasir,admin');
    Route::get('/petty-cash/create', [\App\Http\Controllers\POS\PettyCashController::class, 'create'])
        ->name('petty-cash.create')
        ->middleware('role:kasir,admin');
    Route::post('/petty-cash', [\App\Http\Controllers\POS\PettyCashController::class, 'store'])
        ->name('petty-cash.store')
        ->middleware('role:kasir,admin');
    Route::get('/petty-cash/{cashTransaction}/edit', [\App\Http\Controllers\POS\PettyCashController::class, 'edit'])
        ->name('petty-cash.edit')
        ->middleware('role:kasir,admin');
    Route::put('/petty-cash/{cashTransaction}', [\App\Http\Controllers\POS\PettyCashController::class, 'update'])
        ->name('petty-cash.update')
        ->middleware('role:kasir,admin');

    // Simple Kitchen Display (Admin/Kasir/Kitchen)
    Route::get('/kitchen', [KitchenController::class, 'index'])
        ->name('kitchen.index')
        ->middleware('role:admin,kasir,kitchen');
    Route::post('/kitchen/{sale}/status', [KitchenController::class, 'updateStatus'])
        ->name('kitchen.update-status')
        ->middleware('role:admin,kasir,kitchen');
    Route::get('/kitchen/{sale}/print', [KitchenController::class, 'print'])
        ->name('kitchen.print')
        ->middleware('role:admin,kasir,kitchen');

    // Attendance (Kasir/Admin)
    Route::prefix('attendance')->name('attendance.')->middleware('role:kasir,admin')->group(function () {
        Route::get('/', [\App\Http\Controllers\POS\AttendanceController::class, 'index'])->name('index');
        Route::get('/search', [\App\Http\Controllers\POS\AttendanceController::class, 'search'])->name('search');
        Route::post('/clock-in', [\App\Http\Controllers\POS\AttendanceController::class, 'clockIn'])->name('clock-in');
        Route::post('/clock-out', [\App\Http\Controllers\POS\AttendanceController::class, 'clockOut'])->name('clock-out');
    });
});
