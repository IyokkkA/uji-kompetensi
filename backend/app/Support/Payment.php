<?php

namespace App\Support;

use App\Models\PlanOrder;
use App\Models\User;
use Illuminate\Support\Str;

/**
 * Pemilih payment gateway.
 *
 * Dua mode:
 *
 *   `xendit`  - invoice sungguhan di Xendit (lihat App\Support\Xendit dan
 *               docs/xendit.md). Butuh secret key; aktivasi paket lewat callback
 *               atau pembacaan status invoice.
 *
 *   `dummy`   - halaman pembayaran simulasi yang dibuat server sendiri
 *               (`/api/payment/dummy/{order}`). Tidak ada uang, tidak ada callback,
 *               tidak butuh kunci apa pun. Dipakai untuk demo/sidang.
 *
 * Mode `dummy` sengaja dikunci dua lapis: harus dinyalakan lewat .env
 * (`PAYMENT_DRIVER=dummy`) DAN ditolak kalau `APP_ENV=production`, supaya tidak
 * mungkin ada orang menjadi Premium gratis tanpa membayar di server sungguhan.
 */
class Payment
{
    public const DRIVER_XENDIT = 'xendit';
    public const DRIVER_DUMMY = 'dummy';

    public static function driver(): string
    {
        $driver = strtolower(trim((string) config('services.payment.driver', self::DRIVER_XENDIT)));

        return in_array($driver, [self::DRIVER_XENDIT, self::DRIVER_DUMMY], true)
            ? $driver
            : self::DRIVER_XENDIT;
    }

    public static function isDummy(): bool
    {
        return self::driver() === self::DRIVER_DUMMY;
    }

    /** Apakah mode simulasi boleh dipakai di lingkungan ini? */
    public static function dummyAllowed(): bool
    {
        if (! self::isDummy()) {
            return false;
        }

        // APP_ENV production = uang sungguhan. Simulasi tidak boleh ada di sana.
        return (string) config('app.env', 'production') !== 'production'
            && ! app()->environment('production');
    }

    /** true kalau aplikasi bisa membuka halaman pembayaran. */
    public static function ready(): bool
    {
        return self::isDummy() ? self::dummyAllowed() : Xendit::isConfigured();
    }

    /**
     * Membuat halaman pembayaran untuk pesanan.
     *
     * @return array{id: string, url: string}|null
     */
    public static function start(PlanOrder $order, User $user): ?array
    {
        return self::isDummy() ? self::startDummy($order) : Xendit::createInvoice($order, $user);
    }

    /**
     * Tanda tangan untuk halaman dummy.
     *
     * Halaman ini dibuka WebView tanpa token Bearer, jadi tautannya sendiri yang harus
     * membuktikan bahwa pemiliknya berhak: HMAC id pesanan + nominal dengan APP_KEY.
     * Tanpa ini, siapa pun bisa menebak `/api/payment/dummy/12` dan mengaktifkan paket.
     */
    public static function dummySignature(PlanOrder $order): string
    {
        return hash_hmac('sha256', $order->id . '|' . $order->amount, (string) config('app.key'));
    }

    public static function dummyUrl(PlanOrder $order): string
    {
        return url('/api/payment/dummy/' . $order->id) . '?sig=' . self::dummySignature($order);
    }

    /**
     * PIN simulasi. Dibaca dari `PAYMENT_DUMMY_PIN` (bawaan `123456`) dan hanya dipakai
     * mode dummy: halaman pembayaran tidak boleh menuntaskan transaksi sebelum PIN benar,
     * supaya alurnya sama seperti e-wallet/m-banking sungguhan.
     */
    public static function dummyPin(): string
    {
        return (string) config('services.payment.dummy_pin', '123456');
    }

    public static function verifyDummyPin(?string $pin): bool
    {
        $expected = self::dummyPin();

        if ($expected === '' || ! is_string($pin) || $pin === '') {
            return false;
        }

        return hash_equals($expected, trim($pin));
    }

    public static function verifyDummySignature(PlanOrder $order, ?string $signature): bool
    {
        if (! is_string($signature) || $signature === '') {
            return false;
        }

        return hash_equals(self::dummySignature($order), $signature);
    }

    /** @return array{id: string, url: string} */
    private static function startDummy(PlanOrder $order): array
    {
        $ref = 'dummy-' . $order->id;

        $order->forceFill([
            'gateway' => self::DRIVER_DUMMY,
            'gateway_ref' => $ref,
            'gateway_order_id' => $order->gateway_order_id ?: 'DUMMY-' . $order->id . '-' . Str::upper(Str::random(6)),
            'gateway_url' => self::dummyUrl($order),
            'gateway_status' => 'PENDING',
        ])->save();

        return ['id' => $ref, 'url' => (string) $order->gateway_url];
    }
}
