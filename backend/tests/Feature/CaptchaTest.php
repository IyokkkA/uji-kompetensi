<?php

namespace Tests\Feature;

use App\Support\Captcha;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Cache;
use Tests\TestCase;

/**
 * CAPTCHA puzzle (geser potongan ke lubang).
 *
 * Yang dikunci: gambar latar + potongan benar-benar PNG, posisi benar TIDAK dikirim ke
 * aplikasi (hanya di cache server), toleransi ±5%, token sekali pakai, dan
 * `POST /api/register` menolak permintaan tanpa posisi yang cocok.
 */
class CaptchaTest extends TestCase
{
    use RefreshDatabase;

    /** Posisi benar hanya diketahui server (dibaca dari cache di tes). */
    private function target(array $captcha): float
    {
        return (float) Cache::get('captcha:' . $captcha['token']);
    }

    private function png(string $dataUri): string
    {
        $this->assertStringStartsWith('data:image/png;base64,', $dataUri);
        $binary = base64_decode(substr($dataUri, strlen('data:image/png;base64,')), true);
        $this->assertIsString($binary);

        return $binary;
    }

    public function test_endpoint_mengembalikan_latar_dan_potongan_puzzle(): void
    {
        $response = $this->getJson('/api/captcha');

        $response->assertOk()
            ->assertJsonPath('expires_in', Captcha::TTL)
            ->assertJsonStructure([
                'token', 'bg', 'piece', 'width', 'height', 'piece_size', 'gap_top', 'tolerance',
            ]);

        $this->assertSame("\x89PNG", substr($this->png((string) $response->json('bg')), 0, 4));
        $this->assertSame("\x89PNG", substr($this->png((string) $response->json('piece')), 0, 4));

        // Posisi benar disimpan di server, bukan di respons.
        $this->assertArrayNotHasKey('gap_left', $response->json());
        $this->assertArrayNotHasKey('target', $response->json());
    }

    public function test_posisi_benar_diterima_dan_token_sekali_pakai(): void
    {
        $captcha = Captcha::issue();

        $this->assertTrue(Captcha::verify($captcha['token'], (string) $this->target($captcha)));
        $this->assertFalse(Captcha::verify($captcha['token'], (string) $this->target($captcha)));
    }

    public function test_toleransi_lima_persen(): void
    {
        $dekat = Captcha::issue();
        $this->assertTrue(
            Captcha::verify($dekat['token'], (string) ($this->target($dekat) + 4)),
            'Selisih 4% masih manusiawi.'
        );

        $jauh = Captcha::issue();
        $this->assertFalse(
            Captcha::verify($jauh['token'], (string) ($this->target($jauh) + 12)),
            'Selisih 12% harus ditolak.'
        );
    }

    public function test_jawaban_bukan_angka_ditolak(): void
    {
        $captcha = Captcha::issue();

        $this->assertFalse(Captcha::verify($captcha['token'], 'bukan-angka'));
    }

    // -------------------------------------------- gerbang captcha = permintaan kode OTP

    /*
     * Aturan yang diuji: captcha diperiksa SEBELUM kode OTP dikirim. Kalau belum lolos,
     * tidak ada email yang terkirim dan tidak ada kode yang dibuat di database.
     */

    public function test_otp_register_tanpa_captcha_tidak_mengirim_email(): void
    {
        \Illuminate\Support\Facades\Mail::fake();

        $this->postJson('/api/otp/request', [
            'email' => 'tanpacaptcha' . uniqid() . '@example.test',
            'purpose' => 'register',
        ])->assertStatus(422)->assertJsonPath('captcha_required', true);

        \Illuminate\Support\Facades\Mail::assertNothingSent();
        $this->assertSame(0, \App\Models\OtpCode::count());
    }

    public function test_otp_register_dengan_puzzle_benar_mengirim_email(): void
    {
        \Illuminate\Support\Facades\Mail::fake();
        $captcha = Captcha::issue();
        $email = 'puzzlebenar' . uniqid() . '@example.test';

        $this->postJson('/api/otp/request', [
            'email' => $email,
            'purpose' => 'register',
            'captcha_token' => $captcha['token'],
            'captcha_answer' => (string) $this->target($captcha),
        ])->assertOk();

        \Illuminate\Support\Facades\Mail::assertSent(\App\Mail\OtpMail::class, 1);
        $this->assertSame(1, \App\Models\OtpCode::where('email', $email)->count());
    }

    public function test_otp_register_dengan_puzzle_salah_ditolak(): void
    {
        \Illuminate\Support\Facades\Mail::fake();
        $captcha = Captcha::issue();

        $this->postJson('/api/otp/request', [
            'email' => 'puzzlesalah' . uniqid() . '@example.test',
            'purpose' => 'register',
            'captcha_token' => $captcha['token'],
            'captcha_answer' => (string) (((int) $this->target($captcha) + 50) % 100),
        ])->assertStatus(422)->assertJsonPath('captcha_required', true);

        \Illuminate\Support\Facades\Mail::assertNothingSent();
    }

    public function test_captcha_diperiksa_sebelum_membocorkan_email_terdaftar(): void
    {
        \Illuminate\Support\Facades\Mail::fake();
        $user = \App\Models\User::factory()->create();

        // Tanpa captcha yang benar, jawabannya harus 422 captcha - bukan "email sudah terdaftar".
        $response = $this->postJson('/api/otp/request', [
            'email' => $user->email,
            'purpose' => 'register',
        ]);

        $response->assertStatus(422)->assertJsonPath('captcha_required', true);
        $this->assertStringNotContainsString('sudah terdaftar', (string) $response->json('message'));
    }

    public function test_kirim_ulang_kode_setelah_captcha_lolos_tidak_perlu_captcha(): void
    {
        \Illuminate\Support\Facades\Mail::fake();
        $captcha = Captcha::issue();
        $email = 'ulang' . uniqid() . '@example.test';

        $this->postJson('/api/otp/request', [
            'email' => $email,
            'purpose' => 'register',
            'captcha_token' => $captcha['token'],
            'captcha_answer' => (string) $this->target($captcha),
        ])->assertOk();

        // Kirim ulang (tombol "Kirim ulang kode" di layar OTP) tanpa captcha baru.
        $this->postJson('/api/otp/request', [
            'email' => $email,
            'purpose' => 'register',
        ])->assertOk();

        \Illuminate\Support\Facades\Mail::assertSent(\App\Mail\OtpMail::class, 2);
    }

    public function test_pengiriman_dibatasi_tiga_kali_per_sepuluh_menit(): void
    {
        \Illuminate\Support\Facades\Mail::fake();
        $captcha = Captcha::issue();
        $email = 'batas' . uniqid() . '@example.test';

        $this->postJson('/api/otp/request', [
            'email' => $email,
            'purpose' => 'register',
            'captcha_token' => $captcha['token'],
            'captcha_answer' => (string) $this->target($captcha),
        ])->assertOk();

        $this->postJson('/api/otp/request', ['email' => $email, 'purpose' => 'register'])->assertOk();
        $this->postJson('/api/otp/request', ['email' => $email, 'purpose' => 'register'])->assertOk();

        // Percobaan keempat wajib captcha lagi.
        $this->postJson('/api/otp/request', ['email' => $email, 'purpose' => 'register'])
            ->assertStatus(422)->assertJsonPath('captcha_required', true);

        \Illuminate\Support\Facades\Mail::assertSent(\App\Mail\OtpMail::class, 3);
    }

    // ---------------------------------------------------------------- reCAPTCHA

    private function pakaiRecaptcha(bool $suksesGoogle = true): void
    {
        config([
            'services.captcha.mode' => 'recaptcha',
            'services.recaptcha.site_key' => 'site-key-uji',
            'services.recaptcha.secret_key' => 'secret-key-uji',
        ]);

        \Illuminate\Support\Facades\Http::fake([
            'www.google.com/recaptcha/api/siteverify' => \Illuminate\Support\Facades\Http::response([
                'success' => $suksesGoogle,
                'error-codes' => $suksesGoogle ? [] : ['invalid-input-response'],
            ]),
        ]);
    }

    public function test_recaptcha_dipakai_hanya_kalau_mode_dinyalakan(): void
    {
        config([
            'services.captcha.mode' => 'puzzle',
            'services.recaptcha.site_key' => 'site-key-uji',
            'services.recaptcha.secret_key' => 'secret-key-uji',
        ]);

        // Kunci ada, tetapi mode-nya puzzle: yang dipakai tetap puzzle.
        $this->assertSame('puzzle', \App\Support\CaptchaGuard::mode());
    }

    public function test_otp_register_wajib_token_recaptcha_saat_mode_recaptcha(): void
    {
        $this->pakaiRecaptcha();
        \Illuminate\Support\Facades\Mail::fake();

        $this->postJson('/api/otp/request', [
            'email' => 'norecap' . uniqid() . '@example.test',
            'purpose' => 'register',
        ])->assertStatus(422)->assertJsonPath('captcha_required', true);

        \Illuminate\Support\Facades\Mail::assertNothingSent();
    }

    public function test_otp_register_dengan_token_recaptcha_diterima_google(): void
    {
        $this->pakaiRecaptcha(true);
        \Illuminate\Support\Facades\Mail::fake();

        $this->postJson('/api/otp/request', [
            'email' => 'recap' . uniqid() . '@example.test',
            'purpose' => 'register',
            'recaptcha_token' => 'token-dari-widget',
        ])->assertOk();

        \Illuminate\Support\Facades\Mail::assertSent(\App\Mail\OtpMail::class, 1);
    }

    public function test_otp_register_ditolak_kalau_google_menolak_token(): void
    {
        $this->pakaiRecaptcha(false);
        \Illuminate\Support\Facades\Mail::fake();

        $this->postJson('/api/otp/request', [
            'email' => 'recapgagal' . uniqid() . '@example.test',
            'purpose' => 'register',
            'recaptcha_token' => 'token-palsu',
        ])->assertStatus(422)->assertJsonPath('captcha_required', true);

        \Illuminate\Support\Facades\Mail::assertNothingSent();
    }

    // ------------------------------------------------- lapis kedua di /api/register

    public function test_register_masih_menolak_token_captcha_yang_belum_dijawab_benar(): void
    {
        $captcha = Captcha::issue();

        $this->postJson('/api/register', [
            'name' => 'Salah Puzzle',
            'email' => 'salah' . uniqid() . '@example.test',
            'password' => 'Rahasia123!',
            'password_confirmation' => 'Rahasia123!',
            'goal' => 'weight_loss',
            'otp_token' => 'palsu',
            'captcha_token' => $captcha['token'],
            'captcha_answer' => (string) (((int) $this->target($captcha) + 50) % 100),
        ])->assertStatus(422)->assertJsonPath('captcha_required', true);
    }

    public function test_register_lanjut_ke_pemeriksaan_otp_setelah_captcha_dipakai_di_langkah_otp(): void
    {
        // Meniru alur aplikasi: captcha dipakai saat minta OTP, lalu token yang sama
        // ikut terkirim ke /api/register - tidak boleh membuat pendaftaran gagal.
        $captcha = Captcha::issue();
        $answer = (string) $this->target($captcha);
        $this->assertTrue(Captcha::verify($captcha['token'], $answer));

        $response = $this->postJson('/api/register', [
            'name' => 'Captcha Sudah Dipakai',
            'email' => 'dipakai' . uniqid() . '@example.test',
            'password' => 'Rahasia123!',
            'password_confirmation' => 'Rahasia123!',
            'goal' => 'weight_loss',
            'otp_token' => 'palsu',
            'captcha_token' => $captcha['token'],
            'captcha_answer' => $answer,
        ]);

        // Penolakan datang dari OTP, bukan captcha.
        $response->assertStatus(422);
        $this->assertStringContainsString('verifikasi', strtolower((string) $response->json('message')));
        $this->assertNotSame(true, $response->json('captcha_required'));
    }
}
