<?php

namespace Tests\Feature;

use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Laravel\Sanctum\Sanctum;
use Tests\TestCase;

/**
 * "Sudah pernah isi data" tidak boleh diminta mengisi data lagi saat login.
 *
 * Dulu `onboarded` hanya dibaca dari kolom `onboarded_at`. Akun yang datanya sudah
 * lengkap tetapi penandanya kosong (dibuat dari panel admin, atau penyimpanan profil
 * saat pendaftaran Google dulu gagal) terus-menerus dilempar ke layar isi data.
 */
class OnboardedStatusTest extends TestCase
{
    use RefreshDatabase;

    private function user(array $overrides = []): User
    {
        return User::create(array_merge([
            'name' => 'Pengguna Lama',
            'email' => 'lama' . uniqid() . '@example.test',
            'password' => Hash::make('rahasia123'),
            'goal' => 'weight_loss',
            'status' => 'active',
        ], $overrides));
    }

    public function test_login_menganggap_onboarded_kalau_data_profil_sudah_lengkap(): void
    {
        $user = $this->user([
            'height_cm' => 170,
            'weight_kg' => 68,
            'target_weight' => 63,
            // onboarded_at sengaja dibiarkan kosong (kasus data lama / buatan admin).
            'onboarded_at' => null,
        ]);

        $this->postJson('/api/login', [
            'email' => $user->email,
            'password' => 'rahasia123',
        ])->assertOk()->assertJsonPath('onboarded', true);
    }

    public function test_login_menganggap_belum_onboarded_kalau_profil_kosong(): void
    {
        $user = $this->user();

        $this->postJson('/api/login', [
            'email' => $user->email,
            'password' => 'rahasia123',
        ])->assertOk()->assertJsonPath('onboarded', false);
    }

    public function test_onboarded_at_tetap_dihormati(): void
    {
        $user = $this->user([
            'onboarded_at' => now()->subDay(),
            'height_cm' => null,
            'weight_kg' => null,
            'target_weight' => null,
        ]);

        $this->postJson('/api/login', [
            'email' => $user->email,
            'password' => 'rahasia123',
        ])->assertOk()->assertJsonPath('onboarded', true);
    }

    public function test_me_melaporkan_status_onboarded_yang_sama(): void
    {
        $user = $this->user([
            'height_cm' => 165,
            'weight_kg' => 60,
            'target_weight' => 58,
            'onboarded_at' => null,
        ]);
        Sanctum::actingAs($user);

        $this->getJson('/api/me')->assertOk()->assertJsonPath('onboarded', true);
    }

    public function test_profil_setengah_jadi_tetap_dianggap_belum_onboarded(): void
    {
        $user = $this->user([
            'height_cm' => 165,
            'weight_kg' => null,
            'target_weight' => 58,
        ]);

        $this->assertFalse($user->isOnboarded());
    }
}
