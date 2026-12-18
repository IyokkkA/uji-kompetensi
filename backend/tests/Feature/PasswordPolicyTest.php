<?php

namespace Tests\Feature;

use App\Models\User;
use App\Support\Captcha;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * Aturan kata sandi untuk AKUN BARU.
 *
 * Minimal 8 karakter dan harus memuat huruf besar, huruf kecil, angka, serta simbol.
 * Akun yang sudah ada tidak dipaksa mengganti kata sandi (login lama tetap jalan).
 */
class PasswordPolicyTest extends TestCase
{
    use RefreshDatabase;

    private function captcha(): array
    {
        $captcha = Captcha::issue();

        return [
            'captcha_token' => $captcha['token'],
            'captcha_answer' => (string) Cache::get('captcha:' . $captcha['token']),
        ];
    }

    private function daftar(array $override = [])
    {
        return $this->postJson('/api/register', array_merge([
            'name' => 'Uji Sandi',
            'email' => 'sandi' . uniqid() . '@example.test',
            'password' => 'Rahasia1!',
            'password_confirmation' => 'Rahasia1!',
            'goal' => 'weight_loss',
            'otp_token' => 'token-palsu',
        ], $this->captcha(), $override));
    }

    public function test_tanpa_simbol_ditolak(): void
    {
        $response = $this->daftar([
            'password' => 'Rahasia123',
            'password_confirmation' => 'Rahasia123',
        ]);

        $response->assertStatus(422);
        $this->assertStringContainsString('simbol', (string) $response->json('errors.password.0'));
        $this->assertSame(0, User::where('email', $response->json('email'))->count());
    }

    public function test_tanpa_huruf_besar_ditolak(): void
    {
        $response = $this->daftar([
            'password' => 'rahasia1!',
            'password_confirmation' => 'rahasia1!',
        ]);

        $response->assertStatus(422);
        $this->assertStringContainsString('huruf besar', (string) $response->json('errors.password.0'));
    }

    public function test_tanpa_huruf_kecil_ditolak(): void
    {
        $response = $this->daftar([
            'password' => 'RAHASIA1!',
            'password_confirmation' => 'RAHASIA1!',
        ]);

        $response->assertStatus(422);
        $this->assertStringContainsString('huruf kecil', (string) $response->json('errors.password.0'));
    }

    public function test_tanpa_angka_ditolak(): void
    {
        $response = $this->daftar([
            'password' => 'Rahasia!!',
            'password_confirmation' => 'Rahasia!!',
        ]);

        $response->assertStatus(422);
        $this->assertStringContainsString('angka', (string) $response->json('errors.password.0'));
    }

    public function test_kurang_dari_delapan_karakter_ditolak(): void
    {
        $response = $this->daftar([
            'password' => 'Ra1!',
            'password_confirmation' => 'Ra1!',
        ]);

        $response->assertStatus(422);
        $this->assertNotEmpty($response->json('errors.password'));
    }

    public function test_kata_sandi_kuat_lolos_validasi_lalu_berhenti_di_otp(): void
    {
        $response = $this->daftar([
            'password' => 'Nutri2024!',
            'password_confirmation' => 'Nutri2024!',
        ]);

        // Lolos aturan kata sandi: penolakan datang dari token OTP yang palsu.
        $response->assertStatus(422);
        $this->assertArrayNotHasKey('password', (array) $response->json('errors'));
        $this->assertStringContainsString('verifikasi', strtolower((string) $response->json('message')));
    }

    public function test_akun_lama_dengan_sandi_lemah_tetap_bisa_masuk(): void
    {
        $user = User::factory()->create([
            'email' => 'lama' . uniqid() . '@example.test',
            'password' => Hash::make('password123'),
        ]);

        $this->postJson('/api/login', [
            'email' => $user->email,
            'password' => 'password123',
        ])->assertOk()->assertJsonStructure(['token']);
    }
}
