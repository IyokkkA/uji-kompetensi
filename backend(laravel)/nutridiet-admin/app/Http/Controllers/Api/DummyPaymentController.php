<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\PlanOrder;
use App\Support\Payment;
use App\Support\Plans;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Log;

/**
 * Halaman pembayaran SIMULASI bergaya checkout Xendit (`PAYMENT_DRIVER=dummy`).
 *
 * Tujuannya: memperlihatkan alur pembayaran seperti Xendit sungguhan — banner test
 * mode, halaman "pilih metode", lalu layar e-wallet (ShopeePay/GoPay) dengan akun
 * pengguna dan PIN — tetapi tanpa uang dan tanpa callback.
 *
 *   1. checkout   : banner merah, nominal biru, daftar metode, ringkasan pesanan
 *   2. e-wallet   : layar aplikasi e-wallet (header warna merek) + akun + PIN
 *   3. PIN        : 1x salah = pembayaran ditolak (masih boleh coba),
 *                   3x salah = pesanan dijeda 24 jam (disimpan di database)
 *   4. berhasil   : Plans::activate(), lalu kembali ke aplikasi
 *
 * Pengamannya tetap: hanya hidup kalau `.env` menyetel `PAYMENT_DRIVER=dummy`,
 * ditolak saat `APP_ENV=production`, dan tautan wajib bertanda tangan HMAC.
 */
class DummyPaymentController extends Controller
{
    /** Percobaan PIN sebelum pesanan dijeda. */
    private const MAX_PIN_ATTEMPTS = 3;

    /** Lama jeda setelah PIN salah terlalu sering. */
    private const LOCK_HOURS = 24;

    /** Nomor akun e-wallet contoh (hanya tampilan). */
    private const WALLET_ACCOUNT = '0812 •••• 8899';

    private const WALLETS = [
        'shopeepay' => ['label' => 'ShopeePay', 'color' => '#EE4D2D', 'soft' => '#FDEEE9'],
        'gopay' => ['label' => 'GoPay', 'color' => '#00AA13', 'soft' => '#E9F8EC'],
        'dana' => ['label' => 'DANA', 'color' => '#118EEA', 'soft' => '#E8F3FD'],
        'paypal' => ['label' => 'PayPal', 'color' => '#003087', 'soft' => '#EAF0FA'],
    ];

    /** GET /api/payment/dummy/{order}?sig=... */
    public function show(Request $request, PlanOrder $order)
    {
        $this->guard($request, $order);

        if ($order->status === 'approved') {
            return $this->resultPage($order, 'paid');
        }
        if ($order->status !== 'pending') {
            return $this->resultPage($order, 'closed');
        }
        if ($this->isLocked($order)) {
            return $this->resultPage($order, 'locked');
        }

        // Pratinjau langsung (untuk demo): ?channel=shopeepay atau ?channel=gopay[&step=pin]
        $preview = (string) $request->query('channel', '');
        if (array_key_exists($preview, self::WALLETS)) {
            if ((string) $request->query('step', '') === 'pin') {
                return $this->walletPage($request, $order, $preview);
            }

            return $this->walletPage($request, $order, $preview, 'intro');
        }

        return $this->checkoutPage($request, $order);
    }

    /** POST /api/payment/dummy/{order}?sig=... */
    public function pay(Request $request, PlanOrder $order)
    {
        $this->guard($request, $order);

        if ($order->status === 'approved') {
            return $this->resultPage($order, 'paid');
        }
        if ($order->status !== 'pending') {
            return $this->resultPage($order, 'closed');
        }
        if ($this->isLocked($order)) {
            return $this->resultPage($order, 'locked');
        }

        $action = (string) $request->input('action', 'pay');
        $channel = (string) $request->input('channel', (string) $order->payment_channel);

        if ($action === 'back' || $action === 'choose') {
            return $this->checkoutPage($request, $order);
        }

        if (! array_key_exists($channel, self::WALLETS)) {
            return $this->checkoutPage($request, $order, 'Metode pembayaran itu tidak tersedia pada simulasi.');
        }

        // Langkah 2: pengguna memilih ShopeePay/GoPay -> tampilkan layar e-wallet + PIN.
        if ($action === 'wallet') {
            $order->forceFill(['payment_channel' => $channel])->save();

            return $this->walletPage($request, $order, $channel);
        }

        // Langkah 3: PIN dikirim. Tidak ada status yang berubah kalau PIN salah.
        return $this->authorizePin($request, $order, $channel);
    }

    // ------------------------------------------------------------------ PIN

    private function authorizePin(Request $request, PlanOrder $order, string $channel)
    {
        $pin = trim((string) $request->input('pin', ''));

        if (! Payment::verifyDummyPin($pin)) {
            $fails = (int) $order->payment_pin_fails + 1;

            if ($fails >= self::MAX_PIN_ATTEMPTS) {
                // 3x salah: pesanan dijeda 24 jam. Disimpan di database, jadi tahan
                // restart server dan tetap terlihat oleh admin.
                $order->forceFill([
                    'payment_pin_fails' => 0,
                    'payment_locked_until' => now()->addHours(self::LOCK_HOURS),
                ])->save();

                Log::warning('Pembayaran simulasi: PIN salah 3x, pembayaran dijeda 24 jam', [
                    'order' => $order->id,
                    'user' => $order->user_id,
                ]);

                return $this->resultPage($order->fresh(), 'locked');
            }

            $order->forceFill(['payment_pin_fails' => $fails])->save();

            Log::info('Pembayaran simulasi: PIN salah, pembayaran ditolak', [
                'order' => $order->id,
                'fails' => $fails,
            ]);

            return $this->walletPage($request, $order->fresh(), $channel, 'rejected', self::MAX_PIN_ATTEMPTS - $fails);
        }

        $order->forceFill([
            'gateway' => Payment::DRIVER_DUMMY,
            'gateway_status' => 'PAID',
            'payment_channel' => $channel,
            'payment_pin_fails' => 0,
            'payment_locked_until' => null,
        ])->save();

        // Implementasi aktivasi yang sama dengan webhook Xendit dan tombol admin.
        Plans::activate($order);

        Log::info('Pembayaran simulasi (dummy) mengaktifkan paket', [
            'order' => $order->id,
            'amount' => $order->amount,
            'channel' => $channel,
            'user' => $order->user_id,
        ]);

        // Halaman "memproses" sebentar, seperti pembayaran sungguhan, lalu halaman hasil.
        return $this->processingPage($request, $order->fresh());
    }

    private function isLocked(PlanOrder $order): bool
    {
        return $order->payment_locked_until !== null && $order->payment_locked_until->isFuture();
    }

    // ------------------------------------------------------------------ halaman

    /** Halaman 1: meniru invoice checkout Xendit (banner test mode + ringkasan pesanan). */
    private function checkoutPage(Request $request, PlanOrder $order, ?string $error = null)
    {
        $plan = Plans::find($order->plan_code);
        $amount = $this->idr((int) $order->amount);
        $action = e($request->fullUrl());

        $methods = [
            ['Bank Transfer', 'Virtual Account BCA, BNI, Mandiri', 'BCA · BNI · Mandiri', '+9', 'bank'],
            ['Credit / Debit Card', 'Kartu kredit atau debit', 'VISA · Mastercard · JCB', '', 'card'],
            ['Retail Outlet', 'Bayar di gerai terdekat', 'Alfamart · Indomaret', '', 'store'],
        ];

        $rows = '';
        foreach ($methods as [$name, $sub, $chips, $more, $glyph]) {
            $rows .= '<div class="row"><div class="rowicon">' . $this->icon($glyph) . '</div>'
                . '<div class="rowmain"><p class="rowname">' . e($name) . '</p>'
                . '<p class="rowsub">' . e($sub) . '</p></div>'
                . '<div class="rowchips">' . $this->chips($chips, $more) . '</div>'
                . '<div class="chev">' . $this->icon('chevron') . '</div></div>';
        }

        // E-Wallet: satu-satunya grup yang benar-benar bisa dipakai di simulasi ini.
        $rows .= '<div class="row open"><div class="rowicon">' . $this->icon('wallet') . '</div>'
            . '<div class="rowmain"><p class="rowname">E-Wallet</p>'
            . '<p class="rowsub">ShopeePay, GoPay, DANA, PayPal (simulasi)</p></div>'
            . '<div class="rowchips">' . $this->walletChips() . '</div>'
            . '<div class="chev up">' . $this->icon('chevron') . '</div></div>'
            . '<div class="wallets">';
        foreach (self::WALLETS as $code => $wallet) {
            $rows .= '<form method="post" action="' . $action . '" class="wform">'
                . '<input type="hidden" name="action" value="wallet">'
                . '<input type="hidden" name="channel" value="' . e($code) . '">'
                . '<button type="submit" class="wbtn">'
                . $this->walletLogo($code)
                . '<span class="wname">' . e($wallet['label']) . '</span>'
                . '<span class="wgo">' . $this->icon('chevron') . '</span>'
                . '</button></form>';
        }
        $rows .= '</div>';

        foreach ([['QR Payments', 'QRIS', 'QRIS', '', 'qr'], ['Direct Debit', 'BRI, Mandiri', 'BRI · Mandiri', '', 'bank']] as [$name, $sub, $chips, $more, $glyph]) {
            $rows .= '<div class="row"><div class="rowicon">' . $this->icon($glyph) . '</div>'
                . '<div class="rowmain"><p class="rowname">' . e($name) . '</p>'
                . '<p class="rowsub">' . e($sub) . '</p></div>'
                . '<div class="rowchips">' . $this->chips($chips, $more) . '</div>'
                . '<div class="chev">' . $this->icon('chevron') . '</div></div>';
        }

        $body = '<div class="main"><div class="topline">'
            . '<div class="brand">' . $this->icon('hex') . '<span>Nutridiet</span></div>'
            . '<span class="lang">Bahasa Indonesia ' . $this->icon('chevron') . '</span></div>'
            . '<p class="expire">Bayar sebelum ' . $this->expireText($order)
            . ' <span class="countdown" id="cd" data-until="' . $this->expireAt($order) . '"></span></p>'
            . '<p class="amount">' . $amount . '</p>'
            . ($error !== null ? '<p class="alert">' . e($error) . '</p>' : '')
            . '<p class="section">Metode pembayaran</p>'
            . '<div class="methods">' . $rows . '</div>'
            . '<div class="powered">Powered by ' . $this->icon('hex') . ' <strong>xendit</strong>'
            . '<span class="sim">mode simulasi</span></div>'
            . '<p class="secure">' . $this->icon('lock') . ' Koneksi aman · data pembayaran '
            . 'tidak disimpan di perangkat ini</p>'
            . '</div>';

        $script = '<script>(function(){'
            . 'var el=document.getElementById("cd");if(!el)return;'
            . 'var until=parseInt(el.getAttribute("data-until"),10)*1000;'
            . 'function pad(n){return n<10?"0"+n:""+n;}'
            . 'function tick(){'
            . 'var left=Math.round((until-Date.now())/1000);'
            . 'if(left<=0){el.textContent="· waktu habis";el.style.color="#B42318";return;}'
            . 'var h=Math.floor(left/3600),m=Math.floor((left%3600)/60),ss=left%60;'
            . 'el.textContent="· sisa "+pad(h)+":"+pad(m)+":"+pad(ss);'
            . 'setTimeout(tick,1000);}tick();})();</script>';

        return $this->shell(
            'Pembayaran · ' . ($plan['name'] ?? 'Nutridiet Premium'),
            $body . $this->summaryPanel($order),
            true,
            $script
        );
    }

    /**
     * Halaman 2-3: layar e-wallet (ShopeePay/GoPay) dengan akun pengguna dan PIN.
     *
     * @param  string  $state  'intro' (tanpa pesan), 'form', atau 'rejected' (PIN salah)
     */
    private function walletPage(Request $request, PlanOrder $order, string $channel, string $state = 'form', ?int $left = null)
    {
        $wallet = self::WALLETS[$channel];
        $amount = $this->idr((int) $order->amount);
        $action = e($request->fullUrl());
        $plan = Plans::find($order->plan_code);
        $user = $order->user;

        $notice = '';
        if ($state === 'rejected') {
            $notice = '<div class="reject"><strong>PIN salah — pembayaran ditolak.</strong>'
                . '<span>Sisa percobaan: ' . (int) $left . ' dari ' . self::MAX_PIN_ATTEMPTS
                . '. Setelah 3x salah, pembayaran dijeda ' . self::LOCK_HOURS . ' jam.</span></div>';
        }

        $form = $state === 'intro' ? '' : '<form method="post" action="' . $action . '" class="pinform">'
            . '<input type="hidden" name="action" value="pay">'
            . '<input type="hidden" name="channel" value="' . e($channel) . '">'
            . '<label for="pin">Masukkan PIN ' . e($wallet['label']) . '</label>'
            // type="tel" + -webkit-text-security: angka tetap tampil sebagai titik, tetapi
            // tidak memicu dekorasi field sandi bawaan browser (garis tebal/ring gelap).
            . '<input id="pin" name="pin" type="tel" inputmode="numeric" maxlength="6" pattern="[0-9]{6}" '
            . 'required autofocus autocomplete="off" placeholder="••••••">'
            . '<p class="hint">PIN demo: <code>123456</code></p>'
            . '<button type="submit" class="paybtn" style="background:' . e($wallet['color']) . '">'
            . 'Bayar ' . $amount . '</button>'
            . '</form>';

        $intro = $state === 'intro' ? '<form method="post" action="' . $action . '">'
            . '<input type="hidden" name="action" value="wallet">'
            . '<input type="hidden" name="channel" value="' . e($channel) . '">'
            . '<button type="submit" class="paybtn" style="background:' . e($wallet['color']) . '">'
            . 'Lanjut bayar ' . $amount . '</button></form>' : '';

        $body = '<div class="phone">'
            . '<div class="whead" style="background:' . e($wallet['color']) . '">'
            . '<form method="post" action="' . $action . '" class="inline">'
            . '<input type="hidden" name="action" value="back">'
            . '<button type="submit" class="back" aria-label="Kembali">‹</button></form>'
            . '<span class="wheadlogo">' . $this->walletLogo($channel, 22) . '</span>'
            . '<span>' . e($wallet['label']) . '</span></div>'
            . '<div class="wacct"><span class="avatar">' . e(mb_substr((string) ($user->name ?? 'Pengguna'), 0, 1)) . '</span>'
            . '<div><p class="aname">' . e($user->name ?? 'Pengguna Nutridiet') . '</p>'
            . '<p class="anumb">' . self::WALLET_ACCOUNT . '</p></div>'
            . '<span class="wbadge" style="background:' . e($wallet['soft']) . ';color:' . e($wallet['color']) . '">'
            . 'Saldo ' . $this->idr(150000) . '</span></div>'
            . '<div class="wcard"><p class="wlabel">Pembayaran ke</p>'
            . '<p class="wmerchant">Nutridiet</p>'
            . '<p class="wdesc">' . e($plan['name'] ?? 'Premium') . ' · pesanan #' . $order->id . '</p>'
            . '<div class="wrow"><span>Nominal</span><span>' . $amount . '</span></div>'
            . '<div class="wrow"><span>Biaya layanan</span><span>IDR 0</span></div>'
            . '<div class="wrow wrowtotal"><span>Total</span><span>' . $amount . '</span></div>'
            . '<div class="wrow"><span>Sumber dana</span><span>Saldo ' . e($wallet['label'])
            . ' (' . $this->idr(150000) . ')</span></div>'
            . '<p class="wbalance">Saldo setelah bayar: <strong>'
            . $this->idr(150000 - (int) $order->amount) . '</strong></p></div>'
            . $notice . $form . $intro
            . '<p class="wfoot">Dana dilindungi · ini simulasi, tidak ada uang yang ditarik</p>'
            . '</div>';

        return $this->shell('Bayar dengan ' . $wallet['label'], $body, false);
    }

    /** Halaman "memproses pembayaran": spinner sebentar sebelum struk muncul. */
    private function processingPage(Request $request, PlanOrder $order)
    {
        $wallet = self::WALLETS[(string) $order->payment_channel] ?? null;
        $target = e($request->fullUrl());

        $body = '<div class="result"><div class="spinner" style="border-top-color:'
            . e($wallet['color'] ?? '#4A6CF5') . '"></div>'
            . '<h1 style="color:#101828">Memproses pembayaran</h1>'
            . '<p class="rtext">' . ($wallet ? e($wallet['label']) . ' sedang memverifikasi PIN' : 'Memverifikasi')
            . ' dan memotong saldo. Jangan tutup halaman ini.</p>'
            . '<p class="rnote">Pesanan #' . $order->id . ' · ' . $this->idr((int) $order->amount) . '</p>'
            . '<meta http-equiv="refresh" content="2;url=' . $target . '">'
            . '</div>';

        return $this->shell('Memproses pembayaran', $body, false);
    }

    /** Halaman 4: hasil (berhasil / ditolak massal / ditutup). */
    private function resultPage(PlanOrder $order, string $status)
    {
        $wallet = self::WALLETS[(string) $order->payment_channel] ?? null;
        $amount = $this->idr((int) $order->amount);

        [$icon, $color, $title, $text, $finish] = match ($status) {
            'paid' => [
                '✓', '#12B76A', 'Pembayaran berhasil',
                'Paket premium sudah aktif. Status di aplikasi Nutridiet diperbarui otomatis.',
                false,
            ],
            'locked' => [
                '⏳', '#B54708', 'Pembayaran dijeda ' . self::LOCK_HOURS . ' jam',
                'PIN salah ' . self::MAX_PIN_ATTEMPTS . ' kali, jadi pembayaran untuk pesanan #'
                    . $order->id . ' ditunda sampai '
                    . ($order->payment_locked_until ? $this->wib($order->payment_locked_until) : '-') . '.',
                false,
            ],
            'closed' => [
                '!', '#B42318', 'Pesanan tidak bisa dibayar',
                'Pesanan #' . $order->id . ' berstatus ' . $order->status . '. Ajukan paket baru dari aplikasi.',
                false,
            ],
            default => ['✓', '#12B76A', 'Selesai', '', true],
        };

        $reference = $order->gateway_order_id ?: ('ND-' . $order->id);
        $deepLink = 'nutridiet://payment/done?order=' . $order->id;

        $body = '<div class="result"><div class="ricon" style="background:' . $color . '">'
            . e($icon) . '</div>'
            . '<h1 style="color:' . $color . '">' . e($title) . '</h1>'
            . '<p class="rtext">' . e($text) . '</p>'
            . '<div class="rcard">'
            . '<div class="rhead"><span>Struk pembayaran</span>'
            . ($status === 'paid' ? '<span class="paid">LUNAS</span>' : '') . '</div>'
            . '<div><span>Total</span><strong>' . $amount . '</strong></div>'
            . ($wallet ? '<div><span>Metode</span><strong>' . e($wallet['label'])
                . ' · saldo</strong></div>' : '')
            . '<div><span>No. referensi</span><strong class="mono">' . e($reference) . '</strong></div>'
            . '<div><span>Pesanan</span><strong>#' . $order->id . '</strong></div>'
            . ($order->paid_at ? '<div><span>Waktu</span><strong>'
                . $this->wib($order->paid_at) . '</strong></div>' : '')
            . '</div>'
            . ($status === 'paid'
                ? '<p class="rnote">Mengembalikan ke aplikasi Nutridiet…</p>'
                    . '<a class="rlink btnlink" href="' . e($deepLink) . '">Buka aplikasi Nutridiet</a>'
                    . '<script>setTimeout(function(){window.location.href='
                    . json_encode($deepLink) . ';},2200);</script>'
                : '<a class="rlink" href="' . e(url('/api/payment/finish')) . '">Kembali ke aplikasi</a>')
            . '</div>';

        return $this->shell($title, $body, false);
    }

    // ------------------------------------------------------------------ komponen

    /** Panel kanan "Order Summary" seperti di invoice Xendit. */
    private function summaryPanel(PlanOrder $order): string
    {
        $plan = Plans::find($order->plan_code);

        return '<aside class="side"><h2>Order Summary</h2>'
            . '<p class="srow"><span class="slabel">Invoice #:</span> '
            . e((string) ($order->gateway_order_id ?: 'ND-' . $order->id)) . '</p>'
            . '<div class="sitem">' . $this->icon('doc')
            . '<div><p class="stit">Description</p>'
            . '<p class="ssub">Nutridiet · ' . e($plan['name'] ?? 'Premium') . '</p></div></div>'
            . '<div class="sitem">' . $this->icon('clock')
            . '<div><p class="stit">Bayar sebelum</p>'
            . '<p class="ssub">' . $this->expireText($order) . '</p></div></div>'
            . '<div class="sdiv"></div>'
            . '<div class="stotal"><span>Total Amount Due</span>'
            . '<strong>' . $this->idr((int) $order->amount) . '</strong></div>'
            . '</aside>';
    }

    private function shell(string $title, string $body, bool $testBanner, string $script = '')
    {
        $banner = $testBanner
            ? '<div class="testbar">Anda berada di Test Mode. Semua transaksi disimulasikan '
                . 'dan tidak ada uang sungguhan yang ditarik.</div>'
            : '';

        return response(
            '<!doctype html><html lang="id"><head><meta charset="utf-8">'
            . '<meta name="viewport" content="width=device-width,initial-scale=1">'
            . '<title>' . e($title) . '</title><style>'
            . 'body{margin:0;background:#fff;color:#2A2A2A;font:15px/1.45 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}'
            . 'a{color:#4A6CF5}.testbar{background:#EE4B4B;color:#fff;font-size:12px;padding:10px 16px;text-align:center}'
            . '.wrap{display:flex;flex-wrap:wrap;max-width:1060px;margin:0 auto;align-items:flex-start}'
            . '.main{flex:1 1 560px;min-width:300px;padding:20px 20px 26px}'
            . '.side{flex:0 1 330px;min-width:260px;background:#FAFAFA;border-left:1px solid #E5E5E5;padding:22px 20px;align-self:stretch}'
            . '@media(max-width:780px){.side{flex:1 1 100%;border-left:0;border-top:1px solid #E5E5E5}}'
            . '.topline{display:flex;align-items:center;justify-content:space-between;gap:10px;margin-bottom:18px}'
            . '.brand{display:flex;align-items:center;gap:8px;color:#4A6CF5;font-weight:700;font-size:17px}'
            . '.brand svg{width:22px;height:22px}.lang{font-size:12px;color:#6B7280;border:1px solid #E5E5E5;'
            . 'border-radius:999px;padding:5px 10px;display:inline-flex;align-items:center;gap:4px}'
            . '.lang svg{width:12px;height:12px}'
            . '.expire{text-align:center;font-size:11px;letter-spacing:.08em;text-transform:uppercase;color:#6B7280;margin:6px 0 2px}
            .countdown{color:#4A6CF5;font-variant-numeric:tabular-nums}
            .secure{display:flex;align-items:center;justify-content:center;gap:6px;font-size:11px;color:#9CA3AF;margin:14px 0 0}
            .secure svg{width:13px;height:13px}'
            . '.amount{text-align:center;font-size:34px;font-weight:600;color:#4A6CF5;margin:0 0 18px}'
            . '.section{font-size:11px;letter-spacing:.09em;text-transform:uppercase;color:#6B7280;margin:18px 0 8px}'
            . '.alert{background:#FEF3F2;border:1px solid #FDA29B;color:#B42318;border-radius:6px;padding:10px 12px;font-size:13px;margin:0 0 12px}'
            . '.methods{border:1px solid #E5E5E5;border-radius:6px;overflow:hidden}'
            . '.row{display:flex;align-items:center;gap:12px;padding:14px 14px;border-bottom:1px solid #E5E5E5;background:#fff}'
            . '.row:last-child{border-bottom:0}.row.open{background:#FCFCFD}'
            . '.rowicon{width:22px;color:#9CA3AF;flex:0 0 22px}.rowicon svg{width:20px;height:20px}'
            . '.rowmain{flex:1;min-width:0}.rowname{margin:0;font-size:14px;font-weight:600}'
            . '.rowsub{margin:2px 0 0;font-size:12px;color:#9CA3AF}'
            . '.rowchips{display:none;align-items:center;gap:6px;color:#6B7280;font-size:11px}
            .wlogos{display:inline-flex;align-items:center;gap:4px}
            .wlogo{display:block;border-radius:5px;flex:0 0 auto}
            .chipmore{font-size:10px;color:#6B7280;font-weight:600}
            .wheadlogo{display:inline-flex;align-items:center;background:#fff;border-radius:7px;padding:2px}'
            . '.chev{color:#9CA3AF;flex:0 0 16px}.chev svg{width:14px;height:14px}.chev.up svg{transform:rotate(-90deg)}'
            . '@media(min-width:520px){.rowchips{display:flex}}'
            . '.wallets{background:#FCFCFD;padding:12px 14px 16px;display:flex;gap:10px;flex-wrap:wrap}'
            . '.wform{flex:1 1 150px;margin:0}.wbtn{width:100%;display:flex;align-items:center;gap:10px;'
            . 'padding:12px 14px;background:#fff;border:1px solid #E5E5E5;border-radius:8px;font:inherit;cursor:pointer}'
            . '.wbrand{width:26px;height:26px;border-radius:7px;color:#fff;display:flex;align-items:center;'
            . 'justify-content:center;font-weight:700;font-size:13px;flex:0 0 26px}'
            . '.wname{flex:1;text-align:left;font-size:14px;font-weight:600}.wgo{color:#9CA3AF}.wgo svg{width:14px;height:14px}'
            . '.powered{display:flex;align-items:center;justify-content:center;gap:6px;margin:22px auto 0;'
            . 'font-size:11px;color:#4A6CF5;border:1px solid #DCE3FF;border-radius:999px;padding:6px 12px;width:fit-content}'
            . '.powered svg{width:14px;height:14px}.powered strong{font-weight:700}'
            . '.sim{color:#9CA3AF;border-left:1px solid #DCE3FF;padding-left:6px}'
            . '.side h2{font-size:18px;margin:0 0 12px}.srow{margin:0 0 14px;font-size:13px;color:#6B7280}'
            . '.slabel{color:#2A2A2A;font-weight:600}'
            . '.sitem{display:flex;gap:10px;margin:0 0 12px}.sitem svg{width:18px;height:18px;color:#4A6CF5;flex:0 0 18px}'
            . '.stit{margin:0;font-size:13px;font-weight:600}.ssub{margin:2px 0 0;font-size:12px;color:#6B7280}'
            . '.sdiv{border-top:1px solid #E5E5E5;margin:16px 0}'
            . '.stotal{display:flex;justify-content:space-between;align-items:baseline;gap:10px;font-size:13px}'
            . '.stotal strong{font-size:19px}'
            . '.phone{max-width:420px;margin:0 auto;background:#fff;min-height:100vh}'
            . '.whead{display:flex;align-items:center;gap:10px;padding:14px 16px;color:#fff;font-weight:700;font-size:16px}'
            . '.inline{margin:0}.back{background:transparent;border:0;color:#fff;font-size:22px;line-height:1;cursor:pointer;padding:0 6px}'
            . '.wacct{display:flex;align-items:center;gap:10px;padding:14px 16px;border-bottom:1px solid #F0F0F0}'
            . '.avatar{width:36px;height:36px;border-radius:50%;background:#EEF2FF;color:#4A6CF5;display:flex;'
            . 'align-items:center;justify-content:center;font-weight:700}'
            . '.aname{margin:0;font-size:14px;font-weight:600}.anumb{margin:2px 0 0;font-size:12px;color:#9CA3AF}'
            . '.wacct>div{flex:1}.wbadge{font-size:11px;border-radius:999px;padding:5px 9px;font-weight:600}'
            . '.wcard{margin:16px;padding:16px;border:1px solid #F0F0F0;border-radius:12px;background:#FCFCFD}'
            . '.wlabel{margin:0;font-size:11px;letter-spacing:.06em;text-transform:uppercase;color:#9CA3AF}'
            . '.wmerchant{margin:4px 0 0;font-size:16px;font-weight:700}'
            . '.wdesc{margin:2px 0 10px;font-size:12px;color:#6B7280}'
            . '.wamount{margin:0;font-size:26px;font-weight:700}
            .wrow{display:flex;justify-content:space-between;gap:10px;font-size:13px;color:#6B7280;padding:6px 0}
            .wrowtotal{border-top:1px solid #EAECF0;margin-top:4px;padding-top:10px;color:#101828;font-weight:700;font-size:15px}
            .wbalance{margin:10px 0 0;font-size:12px;color:#6B7280}
            .wbalance strong{color:#101828}'
            . '.reject{margin:0 16px 12px;padding:12px;border-radius:10px;background:#FEF3F2;border:1px solid #FDA29B;color:#B42318;font-size:13px}'
            . '.reject span{display:block;margin-top:4px;color:#B42318;opacity:.85;font-size:12px}'
            . '.pinform{margin:0 16px}label{display:block;font-size:12px;color:#6B7280;margin-bottom:6px}'
            . 'input#pin{width:100%;box-sizing:border-box;padding:16px;border:1px solid #E4E7EC;border-radius:14px;'
            . 'font-size:22px;letter-spacing:.45em;text-align:center;color:#2A2A2A;background:#fff;'
            . 'outline:none;box-shadow:0 1px 2px rgba(16,24,40,.04);appearance:none;-webkit-appearance:none;'
            . '-webkit-text-security:disc;text-security:disc}'
            . 'input#pin:focus{border-color:#4A6CF5;box-shadow:0 0 0 3px rgba(74,108,245,.14)}'
            . 'input#pin::placeholder{color:#C6CBD4;letter-spacing:.35em}'
            . 'input#pin::-webkit-outer-spin-button,input#pin::-webkit-inner-spin-button{display:none}'
            . '.hint{margin:8px 0 0;font-size:11px;color:#9CA3AF;text-align:center}'
            . '.paybtn{width:100%;margin-top:14px;padding:15px;border:0;border-radius:12px;color:#fff;'
            . 'font-size:16px;font-weight:700;cursor:pointer}'
            . '.wfoot{margin:22px 16px 30px;text-align:center;font-size:11px;color:#9CA3AF}'
            . '.result{max-width:460px;margin:0 auto;padding:40px 20px;text-align:center}'
            . '.ricon{width:64px;height:64px;border-radius:50%;color:#fff;font-size:30px;display:flex;'
            . 'align-items:center;justify-content:center;margin:0 auto 16px}'
            . '.result h1{font-size:20px;margin:0 0 8px}.rtext{margin:0 0 18px;font-size:13px;color:#6B7280}'
            . '.rcard{border:1px solid #E5E5E5;border-radius:12px;padding:14px;text-align:left;font-size:13px}'
            . '.rcard>div{display:flex;justify-content:space-between;gap:10px;padding:6px 0;color:#6B7280}'
            . '.rcard strong{color:#2A2A2A}.rnote{margin:14px 0 0;font-size:12px;color:#9CA3AF}'
            . '.rlink{display:inline-block;margin-top:16px;font-size:13px}
            .btnlink{display:block;padding:14px;border-radius:12px;background:#4A6CF5;color:#fff;
            text-decoration:none;font-weight:700}
            .rhead{display:flex;justify-content:space-between;align-items:center;border-bottom:1px solid #EAECF0;
            margin:0 0 4px;padding:0 0 8px;color:#6B7280;font-size:12px;font-weight:600}
            .rhead .paid{background:#ECFDF3;color:#027A48;border-radius:999px;padding:3px 8px;font-size:10px}
            .mono{font-family:ui-monospace,monospace;font-size:12px}
            .spinner{width:52px;height:52px;margin:0 auto 18px;border:4px solid #EAECF0;border-radius:50%;
            animation:spin .8s linear infinite}
            @keyframes spin{to{transform:rotate(360deg)}}'
            . '</style></head><body>' . $banner
            . ($testBanner ? '<div class="wrap">' : '') . $body . ($testBanner ? '</div>' : '')
            . $script
            . '</body></html>',
            200
        )->header('Content-Type', 'text/html; charset=utf-8');
    }

    /**
     * Logo merek untuk tiap e-wallet, digambar sebagai SVG inline.
     *
     * Tidak memuat gambar dari internet: halaman ini juga harus tampil saat PC hanya
     * terhubung ke HP lewat `adb reverse` (tanpa internet sama sekali).
     */
    /**
     * Logo merek tiap e-wallet sebagai SVG inline.
     *
     * Shopee dan PayPal memakai jalur gambar dari paket Simple Icons (lisensi CC0);
     * GoPay dan DANA digambar sebagai wordmark di kotak warna merek. Semuanya ditanam
     * di halaman, tidak memuat berkas dari internet: demo harus tetap tampil saat PC
     * hanya terhubung ke HP lewat `adb reverse`.
     */
    private function walletLogo(string $code, int $size = 28): string
    {
        $shopee = 'M15.9414 17.9633c.229-1.879-.981-3.077-4.1758-4.0969-1.548-.528-2.277-1.22-2.26-2.1719.065-1.056 1.048-1.825 2.352-1.85a5.2898 5.2898 0 0 1 2.8838.89c.116.072.197.06.263-.039.09-.145.315-.494.39-.62.051-.081.061-.187-.068-.281-.185-.1369-.704-.4149-.983-.5319a6.4697 6.4697 0 0 0-2.5118-.514c-1.909.008-3.4129 1.215-3.5389 2.826-.082 1.1629.494 2.1078 1.73 2.8278.262.152 1.6799.716 2.2438.892 1.774.552 2.695 1.5419 2.478 2.6969-.197 1.047-1.299 1.7239-2.818 1.7439-1.2039-.046-2.2878-.537-3.1278-1.19l-.141-.11c-.104-.08-.218-.075-.287.03-.05.077-.376.547-.458.67-.077.108-.035.168.045.234.35.293.817.613 1.134.775a6.7097 6.7097 0 0 0 2.8289.727 4.9048 4.9048 0 0 0 2.0759-.354c1.095-.465 1.8029-1.394 1.9449-2.554zM11.9986 1.4009c-2.068 0-3.7539 1.95-3.8329 4.3899h7.6657c-.08-2.44-1.765-4.3899-3.8328-4.3899zm7.8516 22.5981-.08.001-15.7843-.002c-1.074-.04-1.863-.91-1.971-1.991l-.01-.195L1.298 6.2858a.459.459 0 0 1 .45-.494h4.9748C6.8448 2.568 9.1607 0 11.9996 0c2.8388 0 5.1537 2.5689 5.2757 5.7898h4.9678a.459.459 0 0 1 .458.483l-.773 15.5883-.007.131c-.094 1.094-.979 1.9769-2.0709 2.0059z';
        $paypal = 'M15.607 4.653H8.941L6.645 19.251H1.82L4.862 0h7.995c3.754 0 6.375 2.294 6.473 5.513-.648-.478-2.105-.86-3.722-.86m6.57 5.546c0 3.41-3.01 6.853-6.958 6.853h-2.493L11.595 24H6.74l1.845-11.538h3.592c4.208 0 7.346-3.634 7.153-6.949a5.24 5.24 0 0 1 2.848 4.686M9.653 5.546h6.408c.907 0 1.942.222 2.363.541-.195 2.741-2.655 5.483-6.441 5.483H8.714Z';

        $body = match ($code) {
            // Shopee: kotak oranye + lambang tas putih (seperti ikon ShopeePay).
            'shopeepay' => '<rect width="40" height="40" rx="11" fill="#EE4D2D"/>'
                . '<g transform="translate(9.5 9.5) scale(.875)"><path fill="#fff" d="' . $shopee . '"/></g>',
            // GoPay: hijau dengan wordmark gopay.
            'gopay' => '<rect width="40" height="40" rx="11" fill="#00AA13"/>'
                . '<text x="20" y="25" text-anchor="middle" font-family="system-ui,Arial,sans-serif" '
                . 'font-size="10.5" font-weight="700" fill="#fff">gopay</text>',
            // DANA: biru dengan wordmark dana.
            'dana' => '<rect width="40" height="40" rx="11" fill="#118EEA"/>'
                . '<text x="20" y="24.5" text-anchor="middle" font-family="system-ui,Arial,sans-serif" '
                . 'font-size="11" font-weight="800" letter-spacing=".3" fill="#fff">dana</text>',
            // PayPal: lambang P resmi di kotak putih.
            'paypal' => '<rect width="40" height="40" rx="11" fill="#fff" stroke="#E5E5E5"/>'
                . '<g transform="translate(10 10) scale(.83)"><path fill="#002991" d="' . $paypal . '"/></g>',
            default => '',
        };

        return '<svg class="wlogo" viewBox="0 0 40 40" width="' . $size . '" height="' . $size . '" '
            . 'aria-hidden="true">' . $body . '</svg>';
    }

    /** Logo kecil berjajar di baris "E-Wallet" pada halaman checkout. */
    private function walletChips(): string
    {
        $html = '';
        foreach (['shopeepay', 'gopay', 'dana', 'paypal'] as $code) {
            $html .= $this->walletLogo($code, 20);
        }

        return '<span class="wlogos">' . $html . '</span>';
    }

    private function chips(string $text, string $more = ''): string
    {
        $html = '';
        foreach (array_filter(array_map('trim', explode('·', $text))) as $chip) {
            $html .= '<span class="chip">' . e($chip) . '</span>';
        }
        if ($more !== '') {
            $html .= '<span class="chip">' . e($more) . '</span>';
        }

        return $html;
    }

    private function icon(string $name): string
    {
        $stroke = 'fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"';

        return match ($name) {
            'bank' => '<svg viewBox="0 0 24 24" ' . $stroke . '><path d="M3 10 12 4l9 6"/><path d="M5 10v9M19 10v9M9 19v-5M15 19v-5M3 19h18"/></svg>',
            'wallet' => '<svg viewBox="0 0 24 24" ' . $stroke . '><rect x="3" y="6" width="18" height="12" rx="3"/><path d="M16 12h2"/><path d="M3 10h18"/></svg>',
            'qr' => '<svg viewBox="0 0 24 24" ' . $stroke . '><rect x="3" y="3" width="7" height="7"/><rect x="14" y="3" width="7" height="7"/><rect x="3" y="14" width="7" height="7"/><path d="M14 14h3v3h-3zM20 14h1M14 20h3M20 20h1"/></svg>',
            'card' => '<svg viewBox="0 0 24 24" ' . $stroke . '><rect x="3" y="5" width="18" height="14" rx="2"/><path d="M3 10h18"/></svg>',
            'store' => '<svg viewBox="0 0 24 24" ' . $stroke . '><path d="M4 9h16v11H4z"/><path d="M3 9l2-5h14l2 5"/><path d="M9 20v-6h6v6"/></svg>',
            'chevron' => '<svg viewBox="0 0 24 24" ' . $stroke . '><path d="m9 6 6 6-6 6"/></svg>',
            'hex' => '<svg viewBox="0 0 24 24" ' . $stroke . '><path d="M12 3l7.8 4.5v9L12 21l-7.8-4.5v-9z"/><path d="M9 15V9l6 6V9"/></svg>',
            'doc' => '<svg viewBox="0 0 24 24" ' . $stroke . '><path d="M7 3h7l4 4v14H7z"/><path d="M14 3v4h4M9.5 13h5M9.5 17h5"/></svg>',
            'clock' => '<svg viewBox="0 0 24 24" ' . $stroke . '><circle cx="12" cy="12" r="8"/><path d="M12 8v4l3 2"/></svg>',
            'lock' => '<svg viewBox="0 0 24 24" ' . $stroke . '><rect x="4.5" y="10" width="15" height="10" rx="2.5"/><path d="M8.5 10V7.5a3.5 3.5 0 0 1 7 0V10"/></svg>',
            default => '',
        };
    }

    private function idr(int $amount): string
    {
        return 'IDR ' . number_format($amount, 0, ',', '.');
    }

    private function expireText(PlanOrder $order): string
    {
        $seconds = max(60, (int) config('services.xendit.invoice_duration', 86400));
        $expires = ($order->created_at ?? now())->copy()->addSeconds($seconds);

        return $this->wib($expires);
    }

    /** Batas bayar sebagai epoch (dipakai hitung mundur di halaman checkout). */
    private function expireAt(PlanOrder $order): int
    {
        $seconds = max(60, (int) config('services.xendit.invoice_duration', 86400));

        return ($order->created_at ?? now())->copy()->addSeconds($seconds)->getTimestamp();
    }

    /** Tanggal/jam dalam WIB, apa pun setelan APP_TIMEZONE server. */
    private function wib(\Illuminate\Support\Carbon $moment): string
    {
        $months = [1 => 'Januari', 'Februari', 'Maret', 'April', 'Mei', 'Juni', 'Juli',
            'Agustus', 'September', 'Oktober', 'November', 'Desember'];
        $local = $moment->copy()->timezone('Asia/Jakarta');

        return $local->format('j ') . $months[(int) $local->format('n')] . $local->format(' Y, H:i') . ' WIB';
    }

    /** 404 (bukan 403) supaya keberadaan mode simulasi tidak bisa ditebak. */
    private function guard(Request $request, PlanOrder $order): void
    {
        if (! Payment::dummyAllowed() || ! Payment::verifyDummySignature($order, $request->query('sig'))) {
            abort(404);
        }
    }
}
