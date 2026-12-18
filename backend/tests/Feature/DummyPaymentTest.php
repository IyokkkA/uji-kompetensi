<?php

namespace Tests\Feature;

use App\Models\PlanOrder;
use App\Models\User;
use App\Support\Payment;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Laravel\Sanctum\Sanctum;
use Tests\TestCase;

/**
 * Pembayaran simulasi bergaya checkout Xendit (`PAYMENT_DRIVER=dummy`).
 *
 * Yang dikunci di sini:
 *   1. hanya hidup kalau .env menyalakannya, dan mati di APP_ENV=production;
 *   2. tautan wajib bertanda tangan HMAC (tanpa itu 404);
 *   3. memilih e-wallet / membuka PIN TIDAK melunasi apa pun;
 *   4. PIN salah = pembayaran ditolak; 3x salah = pesanan dijeda 24 jam (di database);
 *   5. hanya PIN benar yang memanggil Plans::activate().
 */
class DummyPaymentTest extends TestCase
{
    use RefreshDatabase;

    private const PIN = '123456';

    private function user(): User
    {
        return User::create([
            'name' => 'Angga Pratama',
            'email' => 'demo' . uniqid() . '@example.test',
            'phone' => '081200008899',
            'password' => Hash::make('rahasia123'),
            'goal' => 'weight_loss',
            'status' => 'active',
        ]);
    }

    private function order(?User $user = null): PlanOrder
    {
        $user ??= $this->user();

        return PlanOrder::create([
            'user_id' => $user->id,
            'plan_code' => 'premium_monthly',
            'amount' => 29000,
            'status' => 'pending',
        ]);
    }

    private function dummy(): void
    {
        config(['services.payment.driver' => 'dummy', 'app.env' => 'testing']);
    }

    public function test_mode_dummy_mati_secara_bawaan(): void
    {
        $order = $this->order();

        $this->get(Payment::dummyUrl($order))->assertNotFound();
        $this->assertSame('xendit', Payment::driver());
        $this->assertFalse(Payment::isDummy());
    }

    public function test_tanpa_tanda_tangan_ditolak(): void
    {
        $this->dummy();
        $order = $this->order();

        $this->get("/api/payment/dummy/{$order->id}")->assertNotFound();
        $this->get("/api/payment/dummy/{$order->id}?sig=palsu")->assertNotFound();
        $this->assertSame('pending', $order->fresh()->status);
    }

    public function test_halaman_checkout_meniru_invoice_xendit(): void
    {
        $this->dummy();
        $order = $this->order();

        $this->get(Payment::dummyUrl($order))
            ->assertOk()
            ->assertSee('Test Mode')
            ->assertSee('IDR 29.000')
            ->assertSee('Metode pembayaran')
            ->assertSee('Bank Transfer')
            ->assertSee('E-Wallet')
            ->assertSee('ShopeePay')
            ->assertSee('GoPay')
            ->assertSee('DANA')
            ->assertSee('PayPal')
            ->assertSee('Order Summary')
            ->assertSee('Total Amount Due')
            ->assertSee('xendit')
            ->assertSee('Koneksi aman')
            ->assertSee('data-until', false);
    }

    public function test_memilih_e_wallet_menampilkan_layar_dan_pin(): void
    {
        $this->dummy();
        $user = $this->user();
        $order = $this->order($user);

        $this->post(Payment::dummyUrl($order), ['action' => 'wallet', 'channel' => 'shopeepay'])
            ->assertOk()
            ->assertSee('ShopeePay')
            ->assertSee('Angga Pratama')
            ->assertSee('0812 •••• 8899')
            ->assertSee('Saldo')
            ->assertSee('Masukkan PIN ShopeePay')
            ->assertSee('Bayar IDR 29.000')
            ->assertSee('-webkit-text-security:disc', false)
            ->assertSee('type="tel"', false);

        // Belum ada uang: status tetap pending.
        $this->assertSame('pending', $order->fresh()->status);
        $this->assertSame('shopeepay', $order->fresh()->payment_channel);
        $this->assertSame('free', $user->fresh()->plan);
    }

    public function test_dana_dan_paypal_tersedia_dengan_logo_brand(): void
    {
        $this->dummy();
        $order = $this->order();

        foreach (['dana' => 'DANA', 'paypal' => 'PayPal'] as $code => $label) {
            $this->post(Payment::dummyUrl($order), ['action' => 'wallet', 'channel' => $code])
                ->assertOk()
                ->assertSee('Masukkan PIN ' . $label)
                ->assertSee('<svg', false);
        }

        $this->assertSame('pending', $order->fresh()->status);
    }

    public function test_logo_e_wallet_digambar_sendiri_tanpa_url_luar(): void
    {
        $this->dummy();
        $order = $this->order();

        $html = $this->get(Payment::dummyUrl($order))->assertOk()->getContent();

        // 4 logo di baris "E-Wallet" + 4 logo di tombol pilihannya.
        $this->assertSame(8, substr_count($html, 'class="wlogo"'));
        $this->assertStringNotContainsString('<img', $html);
        $this->assertStringNotContainsString('http://', str_replace('http://127.0.0.1', '', $html));
    }

    public function test_metode_selain_e_wallet_kembali_ke_checkout(): void
    {
        $this->dummy();
        $order = $this->order();

        $this->post(Payment::dummyUrl($order), ['action' => 'wallet', 'channel' => 'mbanking'])
            ->assertOk()
            ->assertSee('tidak tersedia pada simulasi')
            ->assertSee('Metode pembayaran');

        $this->assertSame('pending', $order->fresh()->status);
    }

    public function test_pin_salah_pembayaran_ditolak_tanpa_mengubah_status(): void
    {
        $this->dummy();
        $user = $this->user();
        $order = $this->order($user);

        $this->post(Payment::dummyUrl($order), ['action' => 'pay', 'channel' => 'gopay', 'pin' => '999999'])
            ->assertOk()
            ->assertSee('PIN salah — pembayaran ditolak')
            ->assertSee('Sisa percobaan: 2 dari 3');

        $order->refresh();
        $this->assertSame('pending', $order->status);
        $this->assertSame(1, (int) $order->payment_pin_fails);
        $this->assertNull($order->payment_locked_until);
        $this->assertSame('free', $user->fresh()->plan);
    }

    public function test_tanpa_pin_dianggap_salah(): void
    {
        $this->dummy();
        $order = $this->order();

        $this->post(Payment::dummyUrl($order), ['action' => 'pay', 'channel' => 'gopay'])
            ->assertOk()
            ->assertSee('PIN salah');

        $this->assertSame('pending', $order->fresh()->status);
    }

    public function test_tiga_kali_salah_menjeda_pembayaran_24_jam(): void
    {
        $this->dummy();
        $user = $this->user();
        $order = $this->order($user);
        $url = Payment::dummyUrl($order);

        foreach (['111111', '222222', '333333'] as $pin) {
            $this->post($url, ['action' => 'pay', 'channel' => 'gopay', 'pin' => $pin])->assertOk();
        }

        $order->refresh();
        $this->assertSame('pending', $order->status);
        $this->assertSame(0, (int) $order->payment_pin_fails);
        $this->assertNotNull($order->payment_locked_until);
        // Jeda ±24 jam.
        $this->assertEqualsWithDelta(
            now()->addHours(24)->timestamp,
            $order->payment_locked_until->timestamp,
            60
        );

        // Saat terkunci, PIN benar pun ditolak.
        $this->post($url, ['action' => 'pay', 'channel' => 'gopay', 'pin' => self::PIN])
            ->assertOk()
            ->assertSee('Pembayaran dijeda 24 jam');

        $this->assertSame('pending', $order->fresh()->status);
        $this->assertSame('free', $user->fresh()->plan);
    }

    public function test_kunci_habis_sendiri_setelah_24_jam(): void
    {
        $this->dummy();
        $user = $this->user();
        $order = $this->order($user);
        $order->forceFill(['payment_locked_until' => now()->subMinute()])->save();

        $this->post(Payment::dummyUrl($order), ['action' => 'pay', 'channel' => 'gopay', 'pin' => self::PIN])
            ->assertOk()
            ->assertSee('Memproses pembayaran');

        $this->assertSame('approved', $order->fresh()->status);
        $this->assertSame('premium', $user->fresh()->plan);
    }

    public function test_pin_benar_melunasi_dan_menyimpan_kanal(): void
    {
        $this->dummy();
        $user = $this->user();
        $order = $this->order($user);

        $url = Payment::dummyUrl($order);
        $this->post($url, ['action' => 'pay', 'channel' => 'gopay', 'pin' => self::PIN])
            ->assertOk()
            ->assertSee('Memproses pembayaran')
            ->assertSee('Jangan tutup halaman ini');

        // Setelah "memproses", halaman yang sama menampilkan struk lunas.
        $this->get($url)
            ->assertOk()
            ->assertSee('Pembayaran berhasil')
            ->assertSee('Struk pembayaran')
            ->assertSee('LUNAS')
            ->assertSee('GoPay')
            ->assertSee('IDR 29.000')
            ->assertSee('nutridiet://payment/done', false);

        $order->refresh();
        $this->assertSame('approved', $order->status);
        $this->assertSame('dummy', $order->gateway);
        $this->assertSame('PAID', $order->gateway_status);
        $this->assertSame('gopay', $order->payment_channel);
        $this->assertNotNull($order->paid_at);
        $this->assertSame(0, (int) $order->payment_pin_fails);
        $this->assertSame('premium', $user->fresh()->plan);
    }

    public function test_pin_salah_lalu_benar_tetap_bisa_lunas(): void
    {
        $this->dummy();
        $user = $this->user();
        $order = $this->order($user);
        $url = Payment::dummyUrl($order);

        $this->post($url, ['action' => 'pay', 'channel' => 'shopeepay', 'pin' => '000000'])->assertOk();
        $this->assertSame(1, (int) $order->fresh()->payment_pin_fails);

        $this->post($url, ['action' => 'pay', 'channel' => 'shopeepay', 'pin' => self::PIN])
            ->assertOk()
            ->assertSee('Memproses pembayaran');

        $this->assertSame('approved', $order->fresh()->status);
        $this->assertSame(0, (int) $order->fresh()->payment_pin_fails);
    }

    public function test_pratinjau_kanal_dan_halaman_pin_lewat_get(): void
    {
        $this->dummy();
        $order = $this->order();

        $this->get(Payment::dummyUrl($order) . '&channel=gopay')
            ->assertOk()->assertSee('Lanjut bayar IDR 29.000');

        $this->get(Payment::dummyUrl($order) . '&channel=shopeepay&step=pin')
            ->assertOk()->assertSee('Masukkan PIN ShopeePay');

        $order->refresh();
        $this->assertNull($order->payment_channel);
        $this->assertSame('pending', $order->status);
    }

    public function test_dummy_ditolak_di_production(): void
    {
        $this->dummy();
        $this->app['env'] = 'production';
        config(['app.env' => 'production']);

        $order = $this->order();

        $this->get(Payment::dummyUrl($order))->assertNotFound();
        $this->post(Payment::dummyUrl($order), ['action' => 'pay', 'pin' => self::PIN])->assertNotFound();
        $this->assertSame('pending', $order->fresh()->status);
    }

    public function test_pesanan_dari_aplikasi_memakai_halaman_dummy(): void
    {
        $this->dummy();
        $user = $this->user();
        Sanctum::actingAs($user);

        $response = $this->postJson('/api/plan/orders', ['plan_code' => 'premium_monthly']);

        $response->assertCreated()
            ->assertJsonPath('payment.provider', 'dummy')
            ->assertJsonPath('gateway_ready', true);

        $url = (string) $response->json('payment.redirect_url');
        $this->assertStringContainsString('/api/payment/dummy/', $url);
        $this->get($url)->assertOk()->assertSee('ShopeePay')->assertSee('GoPay');
    }

    public function test_endpoint_pay_lama_tetap_tertutup(): void
    {
        $this->dummy();
        $user = $this->user();
        $order = $this->order($user);
        Sanctum::actingAs($user);

        $this->postJson("/api/plan/orders/{$order->id}/pay")->assertStatus(403);
        $this->assertSame('pending', $order->fresh()->status);
    }
}
