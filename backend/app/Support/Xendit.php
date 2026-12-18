<?php

namespace App\Support;

use App\Models\PlanOrder;
use App\Models\User;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Facades\Log;
use Illuminate\Support\Str;

/**
 * Integrasi Xendit Invoice.
 *
 * Alurnya: aplikasi membuat pesanan (status `pending`) -> server membuat invoice di
 * Xendit -> aplikasi membuka `invoice_url` di WebView -> pembayaran selesai -> Xendit
 * memanggil webhook `/api/xendit/callback` -> token verifikasi diperiksa -> paket
 * diaktifkan.
 *
 * Paket TIDAK PERNAH diaktifkan dari aplikasi. Satu-satunya jalan otomatis adalah
 * webhook yang header `x-callback-token`-nya cocok; selain itu admin menekan "Setujui"
 * di panel setelah memeriksa pembayaran. Tanpa `XENDIT_SECRET_KEY`, aplikasi tetap bisa
 * membuat pesanan dan admin tetap bisa memverifikasi manual.
 *
 * Kenapa Invoice dan bukan XenPayments/QR saja: satu halaman invoice menampung semua
 * kanal (VA bank, e-wallet, QRIS, retail outlet), jadi aplikasi tidak perlu memilih
 * kanal sendiri dan cukup membuka satu URL.
 */
class Xendit
{
    public static function isConfigured(): bool
    {
        return filled(config('services.xendit.secret_key'));
    }

    /**
     * Webhook hanya aman kalau token verifikasi ikut diatur. Tanpa token, siapa pun yang
     * tahu URL callback bisa mengirim status PAID palsu, jadi pembayaran dianggap belum
     * siap dan pesanan tetap menunggu verifikasi admin.
     */
    public static function webhookReady(): bool
    {
        return self::isConfigured() && self::callbackTokenConfigured();
    }

    public static function callbackTokenConfigured(): bool
    {
        return filled(config('services.xendit.callback_token'));
    }

    /** Satu host untuk sandbox dan production; kunci yang menentukan mode. */
    public static function baseUrl(): string
    {
        return 'https://api.xendit.co';
    }

    /**
     * Nomor pesanan yang dikirim ke Xendit (`external_id`). Memakai id lokal + potongan
     * acak, karena id berurutan mudah ditebak dan nomor ini muncul di halaman pembayaran.
     */
    public static function orderId(PlanOrder $order): string
    {
        if (filled($order->gateway_order_id)) {
            return (string) $order->gateway_order_id;
        }

        return 'ND-' . $order->id . '-' . Str::upper(Str::random(6));
    }

    /**
     * Membuat invoice Xendit.
     *
     * @return array{id: string, url: string}|null null kalau gateway menolak / belum diatur
     */
    public static function createInvoice(PlanOrder $order, User $user): ?array
    {
        if (! self::isConfigured()) {
            return null;
        }

        $orderId = self::orderId($order);
        $amount = (int) $order->amount;
        $plan = Plans::find($order->plan_code);
        $name = Str::limit($plan['name'] ?? 'Nutridiet Premium', 100);

        $payload = [
            'external_id' => $orderId,
            'amount' => $amount,
            'currency' => 'IDR',
            'description' => Str::limit('Nutridiet · ' . $name, 255),
            'invoice_duration' => max(60, (int) config('services.xendit.invoice_duration', 86400)),
            'items' => [
                ['name' => $name, 'quantity' => 1, 'price' => $amount],
            ],
            'customer' => array_filter([
                'given_names' => Str::limit((string) $user->name, 100),
                'email' => $user->email,
                'mobile_number' => $user->phone,
            ]),
            // Halaman penutup milik backend: WebView aplikasi menutup dialog begitu URL
            // ini terbuka, lalu layar Premium memeriksa status paket.
            'success_redirect_url' => url('/api/payment/finish'),
            'failure_redirect_url' => url('/api/payment/finish'),
            'metadata' => ['order_id' => $order->id],
        ];

        // Kanal yang dibuka di halaman Xendit. Kosong = semua kanal akun.
        // Contoh .env: XENDIT_PAYMENT_METHODS=SHOPEEPAY,OVO,DANA (khusus e-wallet).
        $methods = array_values(array_filter(array_map('trim', explode(',', (string) config('services.xendit.payment_methods', '')))));
        if ($methods !== []) {
            $payload['payment_methods'] = $methods;
        }

        try {
            $response = Http::withBasicAuth((string) config('services.xendit.secret_key'), '')
                ->acceptJson()
                ->asJson()
                ->timeout(20)
                ->post(self::baseUrl() . '/v2/invoices', $payload);
        } catch (\Throwable $e) {
            Log::warning('Xendit: invoice gagal dihubungi: ' . $e->getMessage());

            return null;
        }

        if (! $response->successful()) {
            Log::warning('Xendit: invoice ditolak', [
                'status' => $response->status(),
                'body' => Str::limit($response->body(), 500),
            ]);

            return null;
        }

        $invoiceId = (string) $response->json('id');
        $invoiceUrl = (string) $response->json('invoice_url');
        if ($invoiceId === '' || $invoiceUrl === '') {
            return null;
        }

        $order->forceFill([
            'gateway' => 'xendit',
            'gateway_ref' => $invoiceId,
            'gateway_order_id' => $orderId,
            'gateway_url' => $invoiceUrl,
            'gateway_status' => strtoupper((string) $response->json('status', 'PENDING')),
        ])->save();

        return ['id' => $invoiceId, 'url' => $invoiceUrl];
    }

    /**
     * Memeriksa header `x-callback-token` dari Xendit.
     *
     * Tanpa pemeriksaan ini siapa pun bisa mengirim "PAID" palsu dan menjadi premium
     * gratis. Perbandingannya memakai hash_equals supaya tidak bisa ditebak lewat waktu
     * respons (timing attack).
     */
    public static function verifyCallbackToken(?string $token): bool
    {
        $expected = (string) config('services.xendit.callback_token');
        if ($expected === '' || ! is_string($token) || $token === '') {
            return false;
        }

        return hash_equals($expected, $token);
    }

    /**
     * Status invoice Xendit -> status pesanan lokal. Null = tidak mengubah apa pun.
     *
     * Xendit mengirim PAID lalu SETTLED untuk pembayaran yang sama. Keduanya berarti
     * uang sudah masuk, jadi sama-sama `approved` (aktivasi tetap idempotent).
     */
    public static function mapStatus(string $status): ?string
    {
        return match (strtoupper(trim($status))) {
            'PAID', 'SETTLED' => 'approved',
            'EXPIRED' => 'failed',
            'PENDING' => 'pending',
            default => null,
        };
    }

    /**
     * Membaca status invoice langsung dari Xendit.
     *
     * Dipakai sebagai jaring pengaman: kalau webhook tidak sampai (PC di balik NAT,
     * tunnel mati, atau sidang tanpa internet), status pesanan yang masih `pending`
     * tetap bisa diketahui saat aplikasi menanyakan /api/plan.
     */
    public static function fetchInvoice(string $invoiceId): ?array
    {
        if (! self::isConfigured() || $invoiceId === '') {
            return null;
        }

        try {
            $response = Http::withBasicAuth((string) config('services.xendit.secret_key'), '')
                ->acceptJson()
                ->timeout(10)
                ->get(self::baseUrl() . '/v2/invoices/' . rawurlencode($invoiceId));
        } catch (\Throwable $e) {
            Log::info('Xendit: status invoice tidak terbaca: ' . $e->getMessage());

            return null;
        }

        if (! $response->successful()) {
            return null;
        }

        return [
            'id' => (string) $response->json('id'),
            'status' => (string) $response->json('status'),
            'amount' => (int) $response->json('amount'),
            'paid_amount' => (int) $response->json('paid_amount'),
            'payment_method' => $response->json('payment_method'),
            'paid_at' => $response->json('paid_at'),
        ];
    }
}
