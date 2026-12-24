<?php

namespace App\Http\Requests\POS;

use App\Http\Requests\StoreSaleRequest;

/** Aturan transaksi web, ditambah pengaman khusus aplikasi Android. */
class NativeStoreSaleRequest extends StoreSaleRequest
{
    protected function prepareForValidation(): void
    {
        parent::prepareForValidation();

        // Kasir hanya boleh memotong harga lewat promo, voucher, atau token dPOS.
        // Diskon bebas dari aplikasi dibuang, bukan dipercaya.
        $items = $this->input('items');
        $this->merge([
            'discount_type' => 'none',
            'discount_value' => 0,
            'items' => is_array($items)
                ? array_map(fn ($item) => is_array($item) ? array_replace($item, ['discount_amount' => 0]) : $item, $items)
                : $items,
        ]);
    }

    public function rules(): array
    {
        // Jaringan tablet bisa putus setelah transaksi tersimpan. Tanpa kunci
        // ini, percobaan ulang akan mencatat penjualan dua kali.
        return array_replace(parent::rules(), ['idempotency_key' => 'required|string|max:100']);
    }

    public function messages(): array
    {
        return parent::messages() + [
            'idempotency_key.required' => 'Kunci transaksi (idempotency_key) wajib dikirim.',
        ];
    }
}
