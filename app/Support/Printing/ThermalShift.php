<?php

namespace App\Support\Printing;

use App\Models\CashSession;

/**
 * Byte ESC/POS untuk LAPORAN SHIFT 58mm. Isinya mengikuti
 * resources/views/pos/sessions/print.blade.php, ditambah modal disisakan dan setoran.
 */
class ThermalShift
{
    private const WIDTH = 32;
    private const CENTER = "\x1Ba\x01";
    private const LEFT = "\x1Ba\x00";
    private const BOLD_ON = "\x1BE\x01";
    private const BOLD_OFF = "\x1BE\x00";

    /**
     * @param array{paymentStats?: array, salesTypeStats?: array, categoryStats?: array, productStats?: array} $stats
     */
    public static function build(CashSession $session, array $stats, ?string $printedBy = null): string
    {
        $isFinal = $session->status === 'closed';

        $out = "\x1B@\x1Bt\x00" . self::CENTER;
        $out .= self::BOLD_ON . self::lines($session->outlet?->name ?? 'Outlet');
        $out .= "LAPORAN SHIFT\n" . self::BOLD_OFF;
        if (! $isFinal) {
            $out .= self::interimLabel();
        }
        $out .= self::LEFT . self::divider();

        $out .= self::row('Shift', (string) $session->session_number);
        $out .= self::row('Kasir', (string) ($session->user?->name ?? '-'));
        $out .= self::row('Buka', $session->opened_at?->format('d/m/Y H:i') ?? '-');
        $out .= self::row('Tutup', $session->closed_at?->format('d/m/Y H:i') ?? 'Belum ditutup');
        $out .= self::divider();

        $out .= self::title('RINGKASAN PENJUALAN');
        $out .= self::row('Total Transaksi', (string) $session->sales->count());
        $out .= self::row('Total Penjualan', self::money($session->total_sales));

        $out .= self::totals('METODE PEMBAYARAN', $stats['paymentStats'] ?? []);
        $out .= self::totals('JENIS PENJUALAN', $stats['salesTypeStats'] ?? []);
        $out .= self::totals('PER KATEGORI', $stats['categoryStats'] ?? []);

        $products = $stats['productStats'] ?? [];
        $out .= self::divider() . self::title('PER ITEM (QTY KELUAR)');
        foreach ($products as $product) {
            $out .= self::row((string) $product['name'], trim(self::qty($product['qty']) . ' ' . ($product['unit'] ?? '')));
        }
        $out .= $products === []
            ? self::row('-', '0')
            : self::BOLD_ON . self::row('Total Qty Keluar', self::qty(array_sum(array_column($products, 'qty')))) . self::BOLD_OFF;

        $out .= self::divider() . self::cashFlow($session, $isFinal) . self::divider();

        $out .= self::CENTER;
        if (! $isFinal) {
            $out .= self::interimLabel();
        }
        $out .= self::lines('Dicetak: ' . now()->format('d/m/Y H:i:s'));
        if ($printedBy) {
            $out .= self::lines('oleh ' . $printedBy);
        }

        return $out . self::LEFT . "\n\n\n";
    }

    public static function buildBase64(CashSession $session, array $stats, ?string $printedBy = null): string
    {
        return base64_encode(self::build($session, $stats, $printedBy));
    }

    private static function cashFlow(CashSession $session, bool $isFinal): string
    {
        $out = self::title('ARUS KAS');
        $out .= self::row('Modal Awal', self::money($session->opening_balance));
        $out .= self::row('Cash Masuk', self::money($session->total_cash));
        if ((float) $session->total_cash_in > 0) {
            $out .= self::row('Modal Tambahan', self::money($session->total_cash_in));
        }
        if ((float) $session->total_cash_expense > 0) {
            $out .= self::row('Pengeluaran Tunai', '-' . self::money($session->total_cash_expense));
        }
        $out .= self::row('Kas Seharusnya', self::money($session->expected_balance));

        // Hitungan fisik dan setoran baru ada setelah shift ditutup.
        if (! $isFinal) {
            return $out;
        }

        $out .= self::row('Kas Aktual', self::money($session->actual_balance));
        $out .= self::BOLD_ON . self::row('Selisih', self::money($session->difference)) . self::BOLD_OFF;
        // Shift tanpa modul laci tidak punya setoran; kolomnya bernilai bawaan 0.
        $retained = (float) $session->retained_balance;
        $deposit = (float) $session->deposit_amount;
        if (abs($retained + $deposit - (float) $session->actual_balance) < 0.01) {
            $out .= self::row('Modal Disisakan', self::money($retained));
            $out .= self::BOLD_ON . self::row('SETORAN', self::money($deposit)) . self::BOLD_OFF;
        }

        return $out;
    }

    private static function interimLabel(): string
    {
        return self::BOLD_ON . "*** SEMENTARA ***\nSHIFT BELUM DITUTUP\nBUKAN BUKTI SETORAN\n" . self::BOLD_OFF;
    }

    private static function totals(string $title, array $rows): string
    {
        $out = self::divider() . self::title($title);
        foreach ($rows as $row) {
            $out .= self::row($row['name'] . ' x' . self::qty($row['count'] ?? $row['qty'] ?? 0), self::money($row['total']));
        }

        return $rows === [] ? $out . self::row('-', '0') : $out;
    }

    private static function title(string $text): string
    {
        return self::BOLD_ON . $text . "\n" . self::BOLD_OFF;
    }

    private static function divider(): string
    {
        return str_repeat('-', self::WIDTH) . "\n";
    }

    /** Label kiri, nilai rata kanan. Label panjang dilipat, nilainya tidak pernah terpotong. */
    private static function row(string $left, string $right): string
    {
        $left = self::ascii($left);
        $right = self::ascii($right);
        if (strlen($left) + strlen($right) < self::WIDTH) {
            return $left . str_repeat(' ', self::WIDTH - strlen($left) - strlen($right)) . $right . "\n";
        }

        $out = self::lines($left);
        foreach (explode("\n", wordwrap($right, self::WIDTH, "\n", true)) as $line) {
            $out .= str_pad($line, self::WIDTH, ' ', STR_PAD_LEFT) . "\n";
        }

        return $out;
    }

    private static function lines(string $text): string
    {
        return wordwrap(self::ascii($text), self::WIDTH, "\n", true) . "\n";
    }

    private static function money($value): string
    {
        return number_format((float) $value, 0, ',', '.');
    }

    private static function qty($value): string
    {
        $value = round((float) $value, 2);

        return $value == round($value)
            ? number_format($value, 0, ',', '.')
            : rtrim(number_format($value, 2, ',', '.'), '0');
    }

    private static function ascii(string $text): string
    {
        $converted = @iconv('UTF-8', 'ASCII//TRANSLIT', $text);

        return trim(preg_replace('/[^\x20-\x7E]+/', ' ', $converted !== false ? $converted : $text));
    }
}
