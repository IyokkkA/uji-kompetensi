<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Support\CaptchaGuard;
use App\Support\CaptchaTicket;
use App\Support\Turnstile;
use Illuminate\Http\Request;

/**
 * Halaman Cloudflare Turnstile untuk aplikasi Android.
 *
 * Kenapa lewat browser: widget Turnstile adalah halaman web, dan aplikasi tidak punya
 * WebView ber-captcha. Layar Daftar membuka tautan ini di browser HP; setelah widget
 * selesai, server menerbitkan tiket lalu browser diarahkan kembali ke aplikasi lewat
 * deep link `nutridiet://captcha?ticket=...`.
 */
class CaptchaController extends Controller
{
    /** GET /api/captcha/turnstile - halaman widget. */
    public function page()
    {
        if (CaptchaGuard::mode() !== 'turnstile') {
            return response('Mode CAPTCHA bukan Turnstile.', 404);
        }

        $siteKey = (string) Turnstile::siteKey();
        $siteJson = json_encode($siteKey);

        // Widget dirender dengan `execution: "execute"` supaya tantangannya TIDAK jalan
        // otomatis: pengguna harus menekan kotak "Saya bukan robot" dulu, baru
        // `turnstile.execute()` dijalankan. Inilah yang membuat verifikasinya benar-benar
        // hasil tindakan manusia, bukan lolos sendiri saat halaman dibuka.
        $html = <<<HTML
<!doctype html>
<html lang="id">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Verifikasi Keamanan</title>
<style>
  :root { color-scheme: light; }
  body { font-family: -apple-system, "Segoe UI", Roboto, system-ui, sans-serif;
         margin: 0; padding: 24px 18px; background: #F7F9F8; color: #101828; }
  .card { max-width: 420px; margin: 0 auto; background: #fff; border-radius: 16px;
          padding: 20px; box-shadow: 0 6px 24px rgba(16,24,40,.08); }
  h1 { font-size: 17px; margin: 0 0 6px; }
  p  { font-size: 13px; line-height: 1.5; color: #5B6B63; margin: 0 0 14px; }
  /* Kotak centang kita sendiri: tantangan Cloudflare baru dijalankan setelah ditekan. */
  #box { display: flex; align-items: center; gap: 12px; width: 100%; box-sizing: border-box;
         padding: 14px 16px; border: 1px solid #DDE3E0; border-radius: 12px; background: #FAFBFB;
         cursor: pointer; user-select: none; -webkit-tap-highlight-color: transparent; }
  #box:active { background: #F1F4F2; }
  #box.done { border-color: #12924B; background: #F2FBF6; cursor: default; }
  .tick { width: 24px; height: 24px; border: 2px solid #9AA7A0; border-radius: 5px;
          background: #fff; flex: 0 0 auto; position: relative; }
  #box.done .tick { border-color: #12924B; background: #12924B; }
  #box.done .tick::after { content: ""; position: absolute; left: 6px; top: 2px; width: 6px;
          height: 12px; border: solid #fff; border-width: 0 2px 2px 0; transform: rotate(45deg); }
  .label { flex: 1; font-size: 14px; font-weight: 600; }
  .brand { font-size: 10px; color: #98A2A0; text-align: right; line-height: 1.3; }
  #slot { margin-top: 12px; min-height: 0; }
  #status { font-size: 12px; color: #5B6B63; margin-top: 12px; min-height: 18px; }
  .ok { color: #067647; font-weight: 600; }
  .err { color: #B42318; font-weight: 600; }
  a.btn { display: inline-block; margin-top: 14px; padding: 10px 16px; border-radius: 10px;
          background: #12924B; color: #fff; text-decoration: none; font-size: 13px; font-weight: 600; }
</style>
<script src="https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit" async defer></script>
</head>
<body>
  <div class="card">
    <h1>Verifikasi Keamanan</h1>
    <p>Tekan kotak di bawah ini untuk membuktikan bahwa kamu manusia, bukan robot.</p>

    <div id="box" role="checkbox" aria-checked="false" tabindex="0">
      <span class="tick"></span>
      <span class="label">Saya bukan robot</span>
      <span class="brand">CLOUDFLARE<br>Turnstile</span>
    </div>

    <div id="slot"></div>
    <div id="status">Menunggu kamu menekan kotak verifikasi.</div>
    <a id="back" class="btn" href="nutridiet://captcha?ticket=" style="display:none">Kembali ke aplikasi</a>
  </div>
<script>
  var KEY = $siteJson;
  var box = document.getElementById('box');
  var statusEl = document.getElementById('status');
  var backEl = document.getElementById('back');
  var widgetId = null;
  var berjalan = false;

  function setStatus(text, cls) { statusEl.textContent = text; statusEl.className = cls || ''; }

  function kirim(token) {
    setStatus('Memeriksa ke server…');
    fetch('/api/captcha/turnstile/verify', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Accept': 'application/json' },
      body: JSON.stringify({ token: token })
    }).then(function (r) { return r.json(); }).then(function (d) {
      if (d && d.ticket) {
        box.className = 'done';
        box.setAttribute('aria-checked', 'true');
        setStatus('Berhasil. Mengembalikan ke aplikasi…', 'ok');
        var url = 'nutridiet://captcha?ticket=' + encodeURIComponent(d.ticket);
        backEl.href = url;
        backEl.style.display = 'inline-block';
        setTimeout(function () { window.location.href = url; }, 600);
      } else {
        gagal('Verifikasi ditolak server. Tekan kotak lagi.');
      }
    }).catch(function () { gagal('Gagal menghubungi server. Tekan kotak lagi.'); });
  }

  function gagal(pesan) {
    berjalan = false;
    box.className = '';
    box.setAttribute('aria-checked', 'false');
    setStatus(pesan, 'err');
    if (window.turnstile && widgetId !== null) { try { window.turnstile.reset(widgetId); } catch (e) {} }
  }

  function render() {
    if (!window.turnstile) { return false; }
    widgetId = window.turnstile.render('#slot', {
      sitekey: KEY,
      theme: 'light',
      language: 'id',
      // Tantangan tidak jalan sendiri: hanya setelah pengguna menekan kotak.
      execution: 'execute',
      // Widget Cloudflare muncul hanya saat tantangan benar-benar dijalankan.
      appearance: 'execute',
      callback: kirim,
      'error-callback': function () { gagal('Cloudflare gagal memverifikasi. Tekan kotak lagi.'); },
      'timeout-callback': function () { gagal('Verifikasi kedaluwarsa. Tekan kotak lagi.'); }
    });
    return true;
  }

  function tekan() {
    if (berjalan || box.className === 'done') return;
    if (!window.turnstile || widgetId === null) {
      setStatus('Komponen verifikasi belum siap. Tunggu sebentar lalu tekan lagi.');
      if (!render()) return;
    }
    berjalan = true;
    box.setAttribute('aria-checked', 'true');
    setStatus('Memverifikasi…');
    try {
      window.turnstile.execute(widgetId);
    } catch (e) {
      // Kalau execute() belum bisa, jalankan render ulang lalu coba sekali lagi.
      gagal('Coba tekan kotak sekali lagi.');
    }
  }

  box.addEventListener('click', tekan);
  box.addEventListener('keydown', function (e) {
    if (e.key === ' ' || e.key === 'Enter') { e.preventDefault(); tekan(); }
  });

  window.addEventListener('load', function () {
    if (!render()) { setTimeout(render, 1200); }
  });
</script>
</body>
</html>
HTML;

        return response($html, 200)->header('Content-Type', 'text/html; charset=utf-8');
    }

    /** POST /api/captcha/turnstile/verify { token } -> { ticket } */
    public function verify(Request $request)
    {
        if (CaptchaGuard::mode() !== 'turnstile') {
            return response()->json(['message' => 'Mode CAPTCHA bukan Turnstile.'], 404);
        }

        $data = $request->validate([
            'token' => 'required|string|max:4096',
        ]);

        if (! Turnstile::verify($data['token'], $request->ip())) {
            return response()->json([
                'message' => 'Verifikasi Cloudflare gagal. Ulangi verifikasi.',
            ], 422);
        }

        return response()->json([
            'ticket' => CaptchaTicket::issue(),
            'expires_in' => CaptchaTicket::TTL_SECONDS,
        ]);
    }
}
