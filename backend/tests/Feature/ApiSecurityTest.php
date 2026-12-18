<?php

namespace Tests\Feature;

use App\Models\PlanOrder;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Laravel\Sanctum\Sanctum;
use Tests\TestCase;

/**
 * Regresi keamanan API.
 *
 * Setiap test di sini mengunci satu celah yang pernah ada (atau bisa muncul lagi
 * kalau kode diubah seenaknya):
 *
 *  1. request tanpa token harus 401 JSON, bukan 500 "Route [login] not defined";
 *  2. pengguna biasa tidak boleh mengaktifkan Premium sendiri;
 *  3. "keluar dari semua perangkat" harus mencabut token perangkat lain;
 *  4. token harus punya masa berlaku;
 *  5. kode OTP tidak boleh tercatat di log secara default.
 */
class ApiSecurityTest extends TestCase
{
    use RefreshDatabase;

    private function user(array $overrides = []): User
    {
        return User::create(array_merge([
            'name' => 'Penguji',
            'email' => 'penguji' . uniqid() . '@example.test',
            'password' => Hash::make('rahasia123'),
            'goal' => 'weight_loss',
            'status' => 'active',
        ], $overrides));
    }

    public function test_api_tanpa_token_dibalas_401_json(): void
    {
        $response = $this->withHeaders(['Accept' => 'application/json'])
            ->getJson('/api/nutrition');

        $response->assertStatus(401)
            ->assertJson(['message' => 'Sesi berakhir. Silakan masuk lagi.']);
    }

    public function test_pengguna_tidak_bisa_mengaktifkan_premium_sendiri(): void
    {
        $user = $this->user();
        $order = PlanOrder::create([
            'user_id' => $user->id,
            'plan_code' => 'monthly',
            'amount' => 29000,
            'status' => 'pending',
        ]);

        Sanctum::actingAs($user);

        $this->postJson("/api/plan/orders/{$order->id}/pay")
            ->assertStatus(403)
            ->assertJson(['status' => 'pending']);

        $this->assertSame('pending', $order->fresh()->status);
        $this->assertSame('free', $user->fresh()->plan);
        $this->assertNull($user->fresh()->premium_until);
    }

    public function test_pesanan_milik_orang_lain_tetap_ditolak(): void
    {
        $pemilik = $this->user();
        $penyusup = $this->user();

        $order = PlanOrder::create([
            'user_id' => $pemilik->id,
            'plan_code' => 'monthly',
            'amount' => 29000,
            'status' => 'pending',
        ]);

        Sanctum::actingAs($penyusup);

        $this->postJson("/api/plan/orders/{$order->id}/pay")->assertStatus(403);
        $this->assertSame('pending', $order->fresh()->status);
    }

    public function test_logout_all_mencabut_semua_token(): void
    {
        $user = $this->user();
        $user->createToken('hp-lama');
        $kini = $user->createToken('hp-sekarang');

        $this->assertSame(2, $user->tokens()->count());

        $this->withHeaders([
            'Accept' => 'application/json',
            'Authorization' => 'Bearer ' . $kini->plainTextToken,
        ])->postJson('/api/logout-all')->assertOk();

        $this->assertSame(0, $user->tokens()->count());
    }

    public function test_token_punya_masa_berlaku(): void
    {
        $expiration = config('sanctum.expiration');

        $this->assertNotNull($expiration, 'sanctum.expiration harus diisi, bukan null.');
        $this->assertGreaterThan(0, (int) $expiration);
        $this->assertLessThanOrEqual(60 * 24 * 90, (int) $expiration, 'Token tidak boleh berlaku lebih dari 90 hari.');
    }

    public function test_kode_otp_tidak_masuk_log_secara_default(): void
    {
        $this->assertFalse((bool) config('app.otp_log_code'));
    }
}
