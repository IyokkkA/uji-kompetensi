<?php

namespace Tests\Feature;

use App\Models\OtpCode;
use App\Models\User;
use App\Support\Captcha;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\Hash;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Facades\Mail;
use Tests\TestCase;

/**
 * Pendaftaran lewat akun Google.
 *
 * Aturan yang dikunci:
 *  - CAPTCHA wajib sebelum kode OTP dikirim;
 *  - akun TIDAK ditulis ke database sebelum OTP terbukti;
 *  - pendaftaran yang dibatalkan tidak meninggalkan baris `users`;
 *  - akun lama yang sudah ada tetap bisa masuk tanpa CAPTCHA.
 */
class GoogleCaptchaTest extends TestCase
{
    use RefreshDatabase;

    private const CLIENT_ID = 'uji-client-id.apps.googleusercontent.com';

    private function palsuGoogle(string $email, string $sub = 'sub-uji'): void
    {
        config(['services.google.web_client_id' => self::CLIENT_ID]);

        Http::fake([
            'oauth2.googleapis.com/tokeninfo' => Http::response([
                'aud' => self::CLIENT_ID,
                'iss' => 'https://accounts.google.com',
                'email' => $email,
                'sub' => $sub,
                'name' => 'Pengguna Google',
                'email_verified' => 'true',
            ]),
        ]);
    }

    private function target(array $captcha): float
    {
        return (float) Cache::get('captcha:' . $captcha['token']);
    }

    /** Kode OTP yang bisa diprediksi di tes: dibuat sendiri, lalu diverifikasi lewat API. */
    private function otpToken(string $email): string
    {
        OtpCode::create([
            'email' => $email,
            'purpose' => 'verify',
            'code_hash' => Hash::make('123456'),
            'expires_at' => now()->addMinutes(5),
        ]);

        return (string) $this->postJson('/api/otp/verify', [
            'email' => $email,
            'code' => '123456',
            'purpose' => 'verify',
        ])->assertOk()->json('otp_token');
    }

    public function test_pendaftaran_google_baru_tanpa_captcha_ditolak_dan_tidak_membuat_akun(): void
    {
        Mail::fake();
        $email = 'baru.tanpacaptcha@example.test';
        $this->palsuGoogle($email);

        $this->postJson('/api/auth/google', ['id_token' => 'id-token-uji'])
            ->assertStatus(422)
            ->assertJsonPath('captcha_required', true);

        $this->assertSame(0, User::where('email', $email)->count());
        Mail::assertNothingSent();
    }

    public function test_pendaftaran_google_baru_dengan_captcha_mengirim_otp_tanpa_membuat_akun(): void
    {
        Mail::fake();
        $email = 'baru.dengancaptcha@example.test';
        $this->palsuGoogle($email);
        $captcha = Captcha::issue();

        $response = $this->postJson('/api/auth/google', [
            'id_token' => 'id-token-uji',
            'captcha_token' => $captcha['token'],
            'captcha_answer' => (string) $this->target($captcha),
        ]);

        $response->assertOk()
            ->assertJsonPath('needs_otp', true)
            ->assertJsonPath('token', '')
            ->assertJsonPath('email', $email);
        $this->assertNotEmpty($response->json('pending_token'));

        // Inti aturan: belum ada akun di database, tetapi kode OTP sudah dikirim.
        $this->assertSame(0, User::where('email', $email)->count());
        Mail::assertSent(\App\Mail\OtpMail::class, 1);
    }

    public function test_akun_baru_dibuat_setelah_otp_benar(): void
    {
        Mail::fake();
        $email = 'baru.setelahotp@example.test';
        $this->palsuGoogle($email);
        $captcha = Captcha::issue();

        $pending = (string) $this->postJson('/api/auth/google', [
            'id_token' => 'id-token-uji',
            'captcha_token' => $captcha['token'],
            'captcha_answer' => (string) $this->target($captcha),
        ])->json('pending_token');

        $otp = $this->otpToken($email);

        $response = $this->postJson('/api/auth/google/complete', [
            'pending_token' => $pending,
            'otp_token' => $otp,
        ]);

        $response->assertOk()
            ->assertJsonPath('email', $email)
            ->assertJsonPath('new_user', true);
        $this->assertNotEmpty($response->json('token'));

        $user = User::where('email', $email)->first();
        $this->assertNotNull($user, 'Akun harus dibuat setelah OTP terbukti.');
        $this->assertNotNull($user->email_verified_at);
    }

    public function test_complete_tanpa_otp_benar_tidak_membuat_akun(): void
    {
        Mail::fake();
        $email = 'baru.tanpaotp@example.test';
        $this->palsuGoogle($email);
        $captcha = Captcha::issue();

        $pending = (string) $this->postJson('/api/auth/google', [
            'id_token' => 'id-token-uji',
            'captcha_token' => $captcha['token'],
            'captcha_answer' => (string) $this->target($captcha),
        ])->json('pending_token');

        $this->postJson('/api/auth/google/complete', [
            'pending_token' => $pending,
            'otp_token' => 'token-palsu',
        ])->assertStatus(422);

        $this->assertSame(0, User::where('email', $email)->count());
    }

    public function test_login_google_akun_lama_tidak_perlu_captcha(): void
    {
        $user = User::factory()->create([
            'google_id' => 'sub-lama',
            'auth_provider' => 'google',
            'email_verified_at' => now(),
        ]);
        $this->palsuGoogle($user->email, 'sub-lama');

        $this->postJson('/api/auth/google', ['id_token' => 'id-token-uji'])
            ->assertOk()
            ->assertJsonPath('new_user', false)
            ->assertJsonPath('email', $user->email);
    }
}
