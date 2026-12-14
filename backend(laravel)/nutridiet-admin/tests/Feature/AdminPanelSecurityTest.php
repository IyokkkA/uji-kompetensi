<?php

namespace Tests\Feature;

use App\Models\NutritionLog;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use PHPUnit\Framework\Attributes\DataProvider;
use Tests\TestCase;

/**
 * Regresi panel admin.
 *
 * Mengunci tiga hal yang pernah bocor atau belum pernah bisa dipakai:
 *
 *  1. seluruh menu (termasuk Nutrisi & Aktivitas yang dulu tanpa route) bisa dibuka admin;
 *  2. pengunjung tanpa login dan pengguna biasa tidak bisa masuk;
 *  3. akun admin tidak bisa dinonaktifkan/dihapus dari panel, dan login dibatasi lajunya.
 */
class AdminPanelSecurityTest extends TestCase
{
    use RefreshDatabase;

    private function admin(): User
    {
        return User::create([
            'name' => 'Admin Uji',
            'email' => 'admin' . uniqid() . '@example.test',
            'password' => Hash::make('rahasia123'),
            'goal' => 'weight_loss',
            'status' => 'active',
            'is_admin' => true,
        ]);
    }

    private function member(array $overrides = []): User
    {
        return User::create(array_merge([
            'name' => 'Anggota',
            'email' => 'anggota' . uniqid() . '@example.test',
            'password' => Hash::make('rahasia123'),
            'goal' => 'weight_loss',
            'status' => 'active',
            'is_admin' => false,
        ], $overrides));
    }

    /** Semua halaman menu yang harus terbuka untuk admin. */
    public static function menuProvider(): array
    {
        return [
            'dashboard' => ['/admin'],
            'pengguna' => ['/admin/users'],
            'tambah pengguna' => ['/admin/users/create'],
            'makanan' => ['/admin/foods'],
            'tambah makanan' => ['/admin/foods/create'],
            'katalog bpom' => ['/admin/bpom'],
            'paket premium' => ['/admin/plans'],
            'laporan chat' => ['/admin/community'],
            'data nutrisi' => ['/admin/nutrition'],
        ];
    }

    #[DataProvider('menuProvider')]
    public function test_admin_bisa_membuka_setiap_menu(string $url): void
    {
        $this->actingAs($this->admin())
            ->get($url)
            ->assertOk();
    }

    #[DataProvider('menuProvider')]
    public function test_tamu_diarahkan_ke_halaman_login(string $url): void
    {
        $this->get($url)->assertRedirect('/admin/login');
    }

    #[DataProvider('menuProvider')]
    public function test_pengguna_biasa_tidak_bisa_masuk_panel(string $url): void
    {
        $this->actingAs($this->member())
            ->get($url)
            ->assertRedirect('/admin/login');
    }

    public function test_halaman_nutrisi_bisa_disaring_per_user_dan_tanggal(): void
    {
        $admin = $this->admin();
        $budi = $this->member(['name' => 'Budi Santoso']);
        $sari = $this->member(['name' => 'Sari Dewi']);

        NutritionLog::create([
            'user_id' => $budi->id, 'log_date' => today(), 'meal_type' => 'sarapan',
            'food_name' => 'Nasi Goreng', 'calories' => 300,
        ]);
        NutritionLog::create([
            'user_id' => $sari->id, 'log_date' => today(), 'meal_type' => 'makan siang',
            'food_name' => 'Gado-Gado', 'calories' => 250,
        ]);

        $this->actingAs($admin)
            ->get('/admin/nutrition?q=Budi')
            ->assertOk()
            ->assertSee('Nasi Goreng')
            ->assertDontSee('Gado-Gado');

        $this->actingAs($admin)
            ->get('/admin/nutrition?meal=makan+siang')
            ->assertOk()
            ->assertSee('Gado-Gado');
    }

    public function test_akun_admin_tidak_bisa_dihapus_atau_dinonaktifkan(): void
    {
        $admin = $this->admin();
        $lain = $this->admin();

        $this->actingAs($admin)->delete("/admin/users/{$lain->id}")->assertRedirect();
        $this->assertNotNull($lain->fresh(), 'Akun admin lain tidak boleh terhapus.');

        $this->actingAs($admin)->post("/admin/users/{$admin->id}/ban")->assertRedirect();
        $this->assertSame('active', $admin->fresh()->status, 'Admin tidak boleh menonaktifkan akunnya sendiri.');
    }

    public function test_nonaktifkan_lalu_aktifkan_kembali_lewat_tombol_yang_sama(): void
    {
        $admin = $this->admin();
        $member = $this->member();

        $this->actingAs($admin)->post("/admin/users/{$member->id}/ban");
        $this->assertSame('inactive', $member->fresh()->status);

        $this->actingAs($admin)->post("/admin/users/{$member->id}/ban");
        $this->assertSame('active', $member->fresh()->status);
    }

    public function test_login_admin_dibatasi_setelah_lima_percobaan(): void
    {
        $user = $this->admin();

        for ($i = 0; $i < 5; $i++) {
            $this->post('/admin/login', [
                'email' => $user->email,
                'password' => 'salah-terus',
            ])->assertSessionHas('error');
        }

        // Percobaan ke-6 harus ditahan, bukan lagi "password salah".
        $this->post('/admin/login', [
            'email' => $user->email,
            'password' => 'salah-terus',
        ])->assertSessionHas('error', fn ($message) => str_contains($message, 'Terlalu banyak percobaan'));

        $this->assertGuest();
    }

    public function test_login_admin_berhasil_dengan_kredensial_benar(): void
    {
        $user = $this->admin();

        $this->post('/admin/login', [
            'email' => $user->email,
            'password' => 'rahasia123',
        ])->assertRedirect('/admin');

        $this->assertAuthenticatedAs($user->fresh());
    }
}
