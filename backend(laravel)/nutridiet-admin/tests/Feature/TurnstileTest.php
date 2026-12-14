<?php

namespace Tests\Feature;

use App\Support\CaptchaGuard;
use App\Support\CaptchaTicket;
use App\Support\Turnstile;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Facades\Mail;
use Tests\TestCase;

/**
 * Cloudflare Turnstile.
 *
 * Yang dikunci:
 *  - token diverifikasi ke Cloudflare di server (secret tidak pernah ke aplikasi);
 *  - verifikasi menghasilkan TIKET sekali pakai, bukan kepercayaan pada aplikasi;
 *  - kode OTP hanya terkirim kalau tiket sah;
 *  - halaman widget hanya tersedia saat mode turnstile aktif.
 */
class TurnstileTest extends TestCase
{
    use RefreshDatabase;

    private function pakaiTurnstile(bool $suksesCloudflare = true): void
    {
        config([
            'services.captcha.mode' => 'turnstile',
            'services.turnstile.site_key' => 'site-key-uji',
            'services.turnstile.secret_key' => 'secret-key-uji',
        ]);

        Http::fake([
            'challenges.cloudflare.com/turnstile/v0/siteverify' => Http::response([
                'success' => $suksesCloudflare,
                'error-codes' => $suksesCloudflare ? [] : ['invalid-input-response'],
            ]),
        ]);
    }

    public function test_mode_turnstile_hanya_aktif_kalau_kunci_diisi(): void
    {
        config([
            'services.captcha.mode' => 'turnstile',
            'services.turnstile.site_key' => null,
            'services.turnstile.secret_key' => null,
        ]);

        // Tanpa kunci, server jatuh ke puzzle supaya pendaftaran tidak mati.
        $this->assertSame('puzzle', CaptchaGuard::mode());
    }

    public function test_tiket_sekali_pakai(): void
    {
        $ticket = CaptchaTicket::issue();

        $this->assertTrue(CaptchaTicket::consume($ticket));
        $this->assertFalse(CaptchaTicket::consume($ticket), 'Tiket harus sekali pakai.');
        $this->assertFalse(CaptchaTicket::consume('tiket-ngawur'));
    }

    public function test_verifikasi_cloudflare_sukses_menerbitkan_tiket(): void
    {
        $this->pakaiTurnstile(true);

        $response = $this->postJson('/api/captcha/turnstile/verify', ['token' => 'token-cloudflare']);

        $response->assertOk();
        $ticket = (string) $response->json('ticket');
        $this->assertNotEmpty($ticket);
        $this->assertTrue(CaptchaTicket::consume($ticket), 'Tiket dari server harus sah.');
    }

    public function test_verifikasi_cloudflare_ditolak_tidak_menerbitkan_tiket(): void
    {
        $this->pakaiTurnstile(false);

        $this->postJson('/api/captcha/turnstile/verify', ['token' => 'token-palsu'])
            ->assertStatus(422)
            ->assertJsonMissingPath('ticket');
    }

    public function test_otp_register_tanpa_tiket_ditolak_dan_tidak_mengirim_email(): void
    {
        $this->pakaiTurnstile();
        Mail::fake();

        $this->postJson('/api/otp/request', [
            'email' => 'tanpatiket' . uniqid() . '@example.test',
            'purpose' => 'register',
        ])->assertStatus(422)->assertJsonPath('captcha_required', true);

        Mail::assertNothingSent();
    }

    public function test_otp_register_dengan_tiket_sah_mengirim_email(): void
    {
        $this->pakaiTurnstile();
        Mail::fake();
        $ticket = CaptchaTicket::issue();

        $this->postJson('/api/otp/request', [
            'email' => 'dengantiket' . uniqid() . '@example.test',
            'purpose' => 'register',
            'captcha_ticket' => $ticket,
        ])->assertOk();

        Mail::assertSent(\App\Mail\OtpMail::class, 1);
        $this->assertFalse(CaptchaTicket::consume($ticket), 'Tiket sudah terpakai di permintaan tadi.');
    }

    public function test_tiket_tidak_bisa_dipakai_dua_kali_untuk_dua_email(): void
    {
        $this->pakaiTurnstile();
        Mail::fake();
        $ticket = CaptchaTicket::issue();

        $this->postJson('/api/otp/request', [
            'email' => 'pertama' . uniqid() . '@example.test',
            'purpose' => 'register',
            'captcha_ticket' => $ticket,
        ])->assertOk();

        $this->postJson('/api/otp/request', [
            'email' => 'kedua' . uniqid() . '@example.test',
            'purpose' => 'register',
            'captcha_ticket' => $ticket,
        ])->assertStatus(422)->assertJsonPath('captcha_required', true);
    }

    // ------------------------------------------------ pendaftaran Google + Turnstile

    /** Palsukan jawaban Google: ID token dianggap sah milik $email. */
    private function palsuGoogle(string $email, string $sub = 'sub-turnstile'): void
    {
        config(['services.google.web_client_id' => 'uji-client-id.apps.googleusercontent.com']);

        Http::fake([
            'oauth2.googleapis.com/tokeninfo' => Http::response([
                'aud' => 'uji-client-id.apps.googleusercontent.com',
                'iss' => 'https://accounts.google.com',
                'email' => $email,
                'sub' => $sub,
                'name' => 'Pengguna Google',
                'email_verified' => 'true',
            ]),
            'challenges.cloudflare.com/turnstile/v0/siteverify' => Http::response(['success' => true]),
        ]);
    }

    public function test_google_tanpa_verifikasi_cloudflare_ditolak_dan_tidak_mengirim_kode(): void
    {
        $this->pakaiTurnstile();
        Mail::fake();
        $email = 'google.tanpacf' . uniqid() . '@example.test';
        $this->palsuGoogle($email);

        $this->postJson('/api/auth/google', ['id_token' => 'id-token-uji'])
            ->assertStatus(422)
            ->assertJsonPath('captcha_required', true);

        Mail::assertNothingSent();
        $this->assertSame(0, \App\Models\User::where('email', $email)->count());
    }

    public function test_google_setelah_verifikasi_cloudflare_baru_mengirim_kode_otp(): void
    {
        $this->pakaiTurnstile();
        Mail::fake();
        $email = 'google.dengancf' . uniqid() . '@example.test';
        $this->palsuGoogle($email);
        $ticket = CaptchaTicket::issue();

        $response = $this->postJson('/api/auth/google', [
            'id_token' => 'id-token-uji',
            'captcha_ticket' => $ticket,
        ]);

        $response->assertOk()
            ->assertJsonPath('needs_otp', true)
            ->assertJsonPath('token', '');
        $this->assertNotEmpty($response->json('pending_token'));

        Mail::assertSent(\App\Mail\OtpMail::class, 1);
        $this->assertSame(0, \App\Models\User::where('email', $email)->count(), 'Akun belum boleh dibuat sebelum OTP.');
    }

    public function test_halaman_widget_404_kalau_mode_bukan_turnstile(): void
    {
        config(['services.captcha.mode' => 'puzzle']);

        $this->get('/api/captcha/turnstile')->assertNotFound();
    }

    public function test_halaman_widget_tampil_dengan_site_key(): void
    {
        $this->pakaiTurnstile();

        $html = (string) $this->get('/api/captcha/turnstile')->assertOk()->getContent();

        $this->assertStringContainsString('challenges.cloudflare.com/turnstile', $html);
        $this->assertStringContainsString('site-key-uji', $html);
        $this->assertStringContainsString('nutridiet://captcha', $html);
        // Pengguna wajib menekan kotak centang: tantangan tidak boleh jalan sendiri.
        $this->assertStringContainsString('Saya bukan robot', $html);
        $this->assertStringContainsString("execution: 'execute'", $html);
        $this->assertStringContainsString("appearance: 'execute'", $html);
        $this->assertStringContainsString('turnstile.execute(', $html);
        // Secret tidak boleh bocor ke halaman.
        $this->assertStringNotContainsString('secret-key-uji', $html);
    }
}
