<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\PlanOrder;
use App\Support\Plans;
use App\Support\Xendit;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Log;

/**
 * Webhook Xendit Invoice.
 *
 * Endpoint ini TIDAK memakai auth:sanctum karena yang memanggil adalah server Xendit.
 * Pengamannya adalah header `x-callback-token` yang dibandingkan dengan token verifikasi
 * di dashboard Xendit (XENDIT_CALLBACK_TOKEN di .env).
 *
 * Selalu balas 200 setelah token cocok, kalau tidak Xendit akan mengulang pengiriman
 * terus-menerus.
 *
 * Contoh isi callback (disingkat):
 *   {
 *     "id": "579c8d61f23fa4ca35e52da4",
 *     "external_id": "ND-12-AB12CD",
 *     "status": "PAID",
 *     "amount": 29000,
 *     "paid_amount": 29000,
 *     "payment_method": "EWALLET",
 *     "paid_at": "2026-12-01T07:31:00.000Z"
 *   }
 */
class XenditController extends Controller
{
    public function callback(Request $request)
    {
        // Token boleh datang sebagai header (bawaan Xendit) atau query `?token=`
        // (dipakai kalau token disisipkan langsung di URL webhook).
        $token = $request->header('x-callback-token') ?? $request->query('token');

        if (! Xendit::verifyCallbackToken(is_string($token) ? $token : null)) {
            Log::warning('Xendit: token callback tidak sah', [
                'external_id' => $request->input('external_id'),
                'ip' => $request->ip(),
            ]);

            return response()->json(['message' => 'Token callback tidak sah.'], 403);
        }

        $externalId = (string) $request->input('external_id', '');
        $order = PlanOrder::where('gateway_order_id', $externalId)->first();
        if (! $order) {
            Log::warning('Xendit: pesanan tidak dikenal', ['external_id' => $externalId]);

            return response()->json(['message' => 'Pesanan tidak dikenal.'], 404);
        }

        $status = strtoupper(trim((string) $request->input('status', '')));
        $amount = (int) $request->input('amount', 0);
        $paidAmount = (int) $request->input('paid_amount', 0);

        // Nominal harus sama dengan yang tercatat; kalau tidak, jangan aktifkan apa pun.
        if ($amount !== (int) $order->amount) {
            Log::warning('Xendit: nominal tidak cocok', [
                'order' => $order->id,
                'expected' => $order->amount,
                'received' => $amount,
            ]);

            return response()->json(['message' => 'Nominal tidak cocok.'], 422);
        }

        $mapped = Xendit::mapStatus($status);
        $invoiceId = (string) $request->input('id', '');

        $method = $request->input('payment_method');

        $order->forceFill([
            'gateway' => 'xendit',
            'gateway_ref' => $invoiceId !== '' ? $invoiceId : $order->gateway_ref,
            'gateway_status' => $status !== '' ? $status : $order->gateway_status,
            // Kanal yang dipakai pembayar (EWALLET, VA, QRIS, ...) untuk ditampilkan di panel.
            'payment_channel' => is_string($method) && $method !== ''
                ? mb_substr($method, 0, 32)
                : $order->payment_channel,
        ])->save();

        if ($mapped === 'approved') {
            // Uang benar-benar masuk: PAID/SETTLED. Untuk PAID, paid_amount ikut
            // diperiksa supaya invoice yang dibayar sebagian tidak dianggap lunas.
            if ($status !== 'SETTLED' && $paidAmount > 0 && $paidAmount < (int) $order->amount) {
                Log::warning('Xendit: pembayaran kurang dari nominal', [
                    'order' => $order->id,
                    'paid' => $paidAmount,
                ]);

                return response()->json(['message' => 'Nominal pembayaran kurang.'], 422);
            }

            // Idempotent: PAID lalu SETTLED adalah pembayaran yang sama.
            if ($order->status !== 'approved') {
                Plans::activate($order);
            }
        } elseif ($mapped === 'failed' && $order->status === 'pending') {
            $order->update([
                'status' => 'failed',
                'decided_at' => now(),
                'note' => trim(($order->note ?: 'Premium') . ' · pembayaran ' . strtolower($status)),
            ]);
        }

        return response()->json(['message' => 'OK']);
    }

    /**
     * Halaman penutup setelah pembayaran selesai.
     *
     * Dibuka di browser (bukan WebView), jadi halaman ini yang mengembalikan pengguna ke
     * aplikasi lewat tautan `nutridiet://payment/done` — skema itu ditangkap
     * PaymentReturnActivity di aplikasi. Ada juga tautan manual kalau browser memblokir
     * pengalihan otomatis ke skema aplikasi.
     */
    public function finish(Request $request)
    {
        $orderId = (string) $request->query('order', '');
        $deepLink = 'nutridiet://payment/done' . ($orderId !== '' ? '?order=' . urlencode($orderId) : '');

        return response(
            '<!doctype html><html lang="id"><head><meta charset="utf-8">'
            . '<meta name="viewport" content="width=device-width,initial-scale=1">'
            . '<title>Pembayaran selesai</title><style>'
            . 'body{margin:0;font:15px/1.5 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;'
            . 'background:#F9FAFB;color:#101828;display:flex;align-items:center;justify-content:center;'
            . 'min-height:100vh;padding:24px;text-align:center}'
            . '.card{max-width:420px;width:100%;background:#fff;border:1px solid #EAECF0;border-radius:18px;'
            . 'padding:28px 22px;box-shadow:0 8px 24px rgba(16,24,40,.06)}'
            . '.mark{width:64px;height:64px;border-radius:50%;background:#12B76A;color:#fff;font-size:30px;'
            . 'display:flex;align-items:center;justify-content:center;margin:0 auto 16px}'
            . 'h1{font-size:20px;margin:0 0 8px}p{color:#667085;font-size:13px;margin:0 0 18px}'
            . 'a.btn{display:block;padding:15px;border-radius:12px;background:#4A6CF5;color:#fff;'
            . 'text-decoration:none;font-weight:700;font-size:15px}'
            . '.hint{margin:14px 0 0;font-size:11px;color:#98A2B3}'
            . '</style></head><body><div class="card">'
            . '<div class="mark">✓</div>'
            . '<h1>Pembayaran selesai</h1>'
            . '<p>Terima kasih. Paket premium sudah aktif dan status di aplikasi Nutridiet '
            . 'diperbarui otomatis.</p>'
            . '<a class="btn" href="' . e($deepLink) . '">Kembali ke aplikasi Nutridiet</a>'
            . '<p class="hint">Pengalihan otomatis dalam sekejap… Kalau browser memblokir, '
            . 'tekan tombol di atas.</p>'
            . '</div><script>'
            . 'setTimeout(function(){window.location.href=' . json_encode($deepLink) . ';},900);'
            . '</script></body></html>',
            200
        )->header('Content-Type', 'text/html; charset=utf-8');
    }
}
