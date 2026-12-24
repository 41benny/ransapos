<?php

namespace App\Services;

use App\Http\Controllers\POS\SaleController;
use App\Models\CashSession;
use App\Models\Outlet;
use App\Models\User;
use Illuminate\Support\Facades\Auth;

/** Data awal layar kasir untuk aplikasi Android. */
class NativePosCatalogService
{
    public function __construct(
        private readonly PackagingService $packaging,
        private readonly PosDrawerExpenseService $drawer,
        private readonly CashSessionService $cashSessions,
    ) {
    }

    public function forUser(User $user, ?CashSession $activeSession): array
    {
        Auth::setUser($user);
        $outletId = (int) $user->outlet_id;

        // Data diambil dari halaman kasir web (view-nya tidak dirender) supaya
        // produk, harga per outlet, promo, dan voucher selalu sama dengan web.
        $web = app(SaleController::class)->create()->getData();

        $outlet = Outlet::findOrFail($outletId);
        $data = [
            'categories' => $web['categories'],
            'products' => $web['products']->map(fn (array $product) => array_replace($product, [
                'image_url' => $product['image_url'] ? url($product['image_url']) : null,
            ])),
            'payment_methods' => $web['paymentMethods']->map(fn ($method) => [
                'id' => $method->id,
                'code' => $method->code,
                'name' => $method->name,
                'is_online_only' => (bool) $method->is_online_only,
            ]),
            'price_levels' => collect($web['priceLevels'])
                ->map(fn ($label, $key) => ['key' => (string) $key, 'label' => (string) $label])->values(),
            'online_sales_types' => $web['onlineSalesTypes'],
            'sales_type_payment_map' => (object) $web['salesTypePaymentMap'],
            'customers' => $web['customers'],
            'promotions' => $web['activePromotions'],
            'vouchers' => $web['activeVouchers'],
            'outlet' => [
                'id' => $outlet->id,
                'name' => $outlet->name,
                'code' => $outlet->code,
                'tax_rate' => (float) $outlet->tax_rate,
                'service_charge_rate' => (float) $outlet->service_charge_rate,
            ],
            'drawer_enabled' => $this->drawer->isEnabled(),
        ];

        return $data + $this->openingData($user, $outletId, $activeSession);
    }

    /** Kebutuhan form buka shift; kosong kalau shift sudah berjalan. */
    private function openingData(User $user, int $outletId, ?CashSession $activeSession): array
    {
        $suggested = ! $activeSession && $this->drawer->isEnabled()
            ? $this->cashSessions->suggestedOpeningBalance($outletId)
            : null;

        return [
            'suggested_opening' => $suggested,
            // Kasir: modal awal terkunci begitu ada modal disisakan (SHIFT-01).
            'can_override_opening' => $suggested === null
                || $user->hasPermission('pos.session.override_opening')
                || $user->hasRole(['admin', 'manager', 'superadmin']),
            'packaging_items' => $activeSession
                ? []
                : $this->packaging->activeItems()->map(fn ($item) => $item->only(['id', 'name', 'unit']))->values(),
            'packaging_defaults' => (object) ($activeSession ? [] : $this->packaging->openingDefaults($outletId)),
        ];
    }
}
