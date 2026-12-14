<?php

namespace Tests\Feature;

use App\Models\PlanOrder;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * Webhook Xendit.
 *
 * Yang dikunci di sini: premium hanya bisa aktif dari callback yang tokennya benar,
 * nominalnya sama dengan pesanan, dan statusnya benar-benar berarti uang masuk
 * (PAID/SETTLED). Kunci ini penting — kalau salah satu lolos, siapa pun bisa menjadi
 * Premium gratis hanya dengan mengirim satu request.
 */
class XenditCallbackTest extends TestCase
{
    use RefreshDatabase;

    private const TOKEN = 'token-verifikasi-uji';

    protected function setUp(): void
    {
        parent::setUp();

        config([
            'services.xendit.secret_key' => 'xnd_development_uji',
            'services.xendit.callback_token' => self::TOKEN,
        ]);
    }

    private function user(): User
    {
        return User::create([
            'name' => 'Pembayar',
            'email' => 'bayar' . uniqid() . '@example.test',
            'password' => Hash::make('rahasia123'),
            'goal' => 'weight_loss',
            'status' => 'active',
        ]);
    }

    private function order(User $user): PlanOrder
    {
        return PlanOrder::create([
            'user_id' => $user->id,
            'plan_code' => 'premium_monthly',
            'amount' => 29000,
            'status' => 'pending',
            'gateway' => 'xendit',
            'gateway_ref' => 'inv-123',
            'gateway_order_id' => 'ND-' . $user->id . '-ABC123',
        ]);
    }

    private function kirimCallback(array $payload, ?string $token = self::TOKEN)
    {
        return $this->postJson('/api/xendit/callback', $payload, array_filter([
            'x-callback-token' => $token,
        ]));
    }

    public function test_callback_dengan_token_salah_ditolak(): void
    {
        $order = $this->order($this->user());

        $this->kirimCallback([
            'id' => 'inv-123',
            'external_id' => $order->gateway_order_id,
            'status' => 'PAID',
            'amount' => 29000,
            'paid_amount' => 29000,
        ], 'token-palsu')->assertStatus(403);

        $this->assertSame('pending', $order->fresh()->status);
        $this->assertSame('free', $order->user->fresh()->plan);
    }

    public function test_callback_tanpa_header_token_ditolak(): void
    {
        $order = $this->order($this->user());

        $this->postJson('/api/xendit/callback', [
            'external_id' => $order->gateway_order_id,
            'status' => 'PAID',
            'amount' => 29000,
        ])->assertStatus(403);

        $this->assertSame('pending', $order->fresh()->status);
    }

    public function test_external_id_tidak_dikenal_dibalas_404(): void
    {
        $this->kirimCallback([
            'id' => 'inv-x',
            'external_id' => 'ND-999-ZZZZZZ',
            'status' => 'PAID',
            'amount' => 29000,
        ])->assertStatus(404);
    }

    public function test_nominal_tidak_cocok_tidak_mengaktifkan_paket(): void
    {
        $order = $this->order($this->user());

        $this->kirimCallback([
            'id' => 'inv-123',
            'external_id' => $order->gateway_order_id,
            'status' => 'PAID',
            'amount' => 1000,
            'paid_amount' => 1000,
        ])->assertStatus(422);

        $this->assertSame('pending', $order->fresh()->status);
        $this->assertSame('free', $order->user->fresh()->plan);
    }

    public function test_paid_mengaktifkan_paket_dan_idempotent(): void
    {
        $order = $this->order($this->user());

        $payload = [
            'id' => 'inv-123',
            'external_id' => $order->gateway_order_id,
            'status' => 'PAID',
            'amount' => 29000,
            'paid_amount' => 29000,
            'payment_method' => 'EWALLET',
        ];

        $this->kirimCallback($payload)->assertStatus(200);

        $order->refresh();
        $this->assertSame('approved', $order->status);
        $this->assertSame('PAID', $order->gateway_status);
        $this->assertNotNull($order->paid_at);
        $this->assertSame('premium', $order->user->fresh()->plan);

        $until = $order->user->fresh()->premium_until;

        // PAID lalu SETTLED untuk pembayaran yang sama: masa aktif tidak boleh dobel.
        $this->kirimCallback(array_merge($payload, ['status' => 'SETTLED']))->assertStatus(200);

        $this->assertSame('approved', $order->fresh()->status);
        $this->assertSame('SETTLED', $order->fresh()->gateway_status);
        $this->assertEquals(
            $until->toDateTimeString(),
            $order->user->fresh()->premium_until->toDateTimeString()
        );
    }

    public function test_expired_menandai_pesanan_gagal(): void
    {
        $order = $this->order($this->user());

        $this->kirimCallback([
            'id' => 'inv-123',
            'external_id' => $order->gateway_order_id,
            'status' => 'EXPIRED',
            'amount' => 29000,
        ])->assertStatus(200);

        $this->assertSame('failed', $order->fresh()->status);
        $this->assertSame('free', $order->user->fresh()->plan);
    }
}
