<?php

namespace Tests\Feature;

use App\Models\BpomCatalogue;
use App\Models\Food;
use App\Models\NutritionLog;
use App\Models\PlanOrder;
use App\Models\User;
use Illuminate\Foundation\Testing\RefreshDatabase;
use Illuminate\Support\Facades\Hash;
use Tests\TestCase;

/**
 * Regresi perbaikan panel admin.
 *
 * Setiap test di sini mengunci satu bug yang benar-benar ditemukan saat audit:
 *
 *  1. centang "Aktif" tidak bisa dimatikan saat menambah/mengubah makanan;
 *  2. makanan yang sudah dipakai catatan pengguna bisa dihapus (id menggantung);
 *  3. endpoint penautan BPOM ada tetapi tidak punya antarmuka dan memakai flash
 *     `status` yang tidak pernah ditampilkan layout;
 *  4. pesan validasi tampil dalam bahasa Inggris di antarmuka berbahasa Indonesia;
 *  5. pesan sukses tampil dua kali di halaman Paket Premium & Laporan Chat;
 *  6. judul halaman tampil dua kali.
 */
class AdminPanelFixTest extends TestCase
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

    private function food(array $overrides = []): Food
    {
        return Food::create(array_merge([
            'name' => 'Nasi Uji ' . uniqid(),
            'category' => 'makanan_pokok',
            'calories' => 180,
            'protein_g' => 3,
            'carbs_g' => 40,
            'fat_g' => 1,
            'serving_size_ml' => 100,
        ], $overrides));
    }

    public function test_makanan_bisa_disimpan_sebagai_nonaktif(): void
    {
        $this->actingAs($this->admin())
            ->post('/admin/foods', [
                'name' => 'Makanan Nonaktif Uji',
                'category' => 'lainnya',
                'calories' => 100,
                'protein_g' => 1,
                'carbs_g' => 2,
                'fat_g' => 3,
                'serving_size_ml' => 100,
                // is_active sengaja TIDAK dikirim: kondisi saat centang dilepas.
            ])
            ->assertRedirect('/admin/foods');

        $food = Food::where('name', 'Makanan Nonaktif Uji')->first();
        $this->assertNotNull($food);
        $this->assertFalse((bool) $food->is_active, 'Centang "Aktif" yang dilepas harus tersimpan sebagai nonaktif.');
    }

    public function test_makanan_yang_sudah_dicatat_pengguna_tidak_bisa_dihapus(): void
    {
        $food = $this->food();
        $member = User::create([
            'name' => 'Anggota',
            'email' => 'anggota' . uniqid() . '@example.test',
            'password' => Hash::make('rahasia123'),
            'goal' => 'weight_loss',
            'status' => 'active',
            'is_admin' => false,
        ]);

        NutritionLog::create([
            'user_id' => $member->id,
            'food_id' => $food->id,
            'log_date' => today(),
            'meal_type' => 'sarapan',
            'food_name' => $food->name,
            'calories' => 180,
        ]);

        $this->actingAs($this->admin())
            ->delete("/admin/foods/{$food->id}")
            ->assertSessionHas('error');

        $this->assertNotNull($food->fresh(), 'Makanan yang sudah dipakai tidak boleh terhapus.');
    }

    public function test_makanan_tanpa_catatan_bisa_dihapus(): void
    {
        $food = $this->food();

        $this->actingAs($this->admin())
            ->delete("/admin/foods/{$food->id}")
            ->assertRedirect('/admin/foods');

        $this->assertNull($food->fresh());
    }

    public function test_produk_bpom_bisa_ditautkan_ke_makanan(): void
    {
        $food = $this->food();
        $item = BpomCatalogue::create([
            'package_code' => 'BPOM-UJI-' . uniqid(),
            'name' => 'Produk Uji',
        ]);

        $this->actingAs($this->admin())
            ->post("/admin/bpom/{$item->id}/link", ['food_id' => $food->id])
            ->assertSessionHas('success');

        $this->assertSame($food->id, (int) $item->fresh()->food_id);
    }

    public function test_produk_bpom_yang_sudah_terhubung_ke_makanan_lain_ditolak(): void
    {
        $pertama = $this->food();
        $kedua = $this->food();
        $item = BpomCatalogue::create([
            'package_code' => 'BPOM-UJI2-' . uniqid(),
            'name' => 'Produk Uji 2',
            'food_id' => $pertama->id,
        ]);

        $this->actingAs($this->admin())
            ->post("/admin/bpom/{$item->id}/link", ['food_id' => $kedua->id])
            ->assertSessionHas('error');

        $this->assertSame($pertama->id, (int) $item->fresh()->food_id);
    }

    public function test_pesan_validasi_memakai_bahasa_indonesia(): void
    {
        $this->actingAs($this->admin())
            ->post('/admin/users', [
                'name' => 'Tanpa Email Valid',
                'email' => 'bukan-email',
                'password' => '123',
                'goal' => 'weight_loss',
                'status' => 'active',
            ])
            ->assertSessionHasErrors('email');

        $pesan = session('errors')->first('email');
        $this->assertStringContainsString('Kolom email', $pesan);
    }

    public function test_pesan_sukses_tampil_sekali_di_halaman_paket(): void
    {
        $admin = $this->admin();
        $member = User::create([
            'name' => 'Anggota Paket',
            'email' => 'paket' . uniqid() . '@example.test',
            'password' => Hash::make('rahasia123'),
            'goal' => 'weight_loss',
            'status' => 'active',
            'is_admin' => false,
            'plan' => 'premium',
            'premium_until' => now()->addMonth(),
        ]);

        $order = PlanOrder::create([
            'user_id' => $member->id,
            'plan_code' => 'premium_monthly',
            'amount' => 29000,
            'status' => 'pending',
        ]);

        // Aktivasi manual sudah dihapus: paket aktif otomatis setelah pembayaran.
        // Aksi admin yang tersisa adalah mencabut premium, dan pesan suksesnya harus
        // tetap tampil sekali (tidak dobel antara layout dan view).
        $this->actingAs($admin)->post("/admin/plans/user/{$member->id}/cancel")->assertRedirect();

        $html = $this->actingAs($admin)->get('/admin/plans?status=all')->getContent();
        $this->assertSame(
            1,
            substr_count($html, 'dicabut'),
            'Pesan sukses tidak boleh dirender dua kali (layout + view).'
        );
    }

    public function test_judul_halaman_tidak_berulang(): void
    {
        $admin = $this->admin();

        foreach (['/admin/bpom', '/admin/plans', '/admin/community', '/admin/users'] as $url) {
            $html = $this->actingAs($admin)->get($url)->getContent();
            $this->assertSame(1, substr_count($html, '<h1'), "Judul ganda di {$url}.");
        }
    }

    public function test_grafik_dashboard_memakai_data_nyata(): void
    {
        $admin = $this->admin();
        $member = User::create([
            'name' => 'Anggota Grafik',
            'email' => 'grafik' . uniqid() . '@example.test',
            'password' => Hash::make('rahasia123'),
            'goal' => 'healthy_bulk',
            'status' => 'active',
            'is_admin' => false,
        ]);

        NutritionLog::create([
            'user_id' => $member->id, 'log_date' => today(), 'meal_type' => 'sarapan',
            'food_name' => 'Nasi Uji Grafik', 'calories' => 200,
        ]);
        \App\Models\ActivityLog::create([
            'user_id' => $member->id, 'log_date' => today(), 'activity_type' => 'Jalan kaki',
            'duration_min' => 20, 'calories_burned' => 80, 'steps' => 2000,
        ]);
        PlanOrder::create([
            'user_id' => $member->id, 'plan_code' => 'premium_monthly',
            'amount' => 29000, 'status' => 'pending',
        ]);

        \Illuminate\Support\Facades\Cache::flush();

        $html = $this->actingAs($admin)->get('/admin')->getContent();

        // Keempat grafik dirender dan sumbernya berkas lokal (bisa dipakai offline).
        foreach (['userGrowthChart', 'dailyLogChart', 'goalChart', 'planChart'] as $id) {
            $this->assertStringContainsString($id, $html, "Grafik {$id} tidak dirender.");
        }
        $this->assertStringContainsString('vendor/chart.umd.min.js', $html);

        // Label grafik memakai bahasa Indonesia dan angka dari database.
        $this->assertStringContainsString('Naik berat badan', $html);
        $this->assertStringContainsString('Catatan makanan', $html);
        $this->assertStringContainsString('Belum dibayar', $html);
    }

    public function test_grafik_dashboard_menampilkan_pesan_saat_data_kosong(): void
    {
        $admin = $this->admin();
        \Illuminate\Support\Facades\Cache::flush();

        $html = $this->actingAs($admin)->get('/admin')->getContent();

        // Tanpa data, canvas tidak dirender sama sekali (menghindari grafik kosong).
        $this->assertStringNotContainsString('userGrowthChart', $html);
        $this->assertStringContainsString('Belum ada pendaftaran dalam 30 hari terakhir', $html);
        $this->assertStringContainsString('Belum ada catatan makanan atau aktivitas', $html);
    }

    public function test_halaman_data_aktivitas_sudah_dihapus(): void
    {
        // Menu ini dianggap tidak perlu: catatan aktivitas tetap tersimpan (dipakai grafik
        // dashboard), tetapi halaman admin-nya dihapus supaya menu lebih ringkas.
        $this->actingAs($this->admin())->get('/admin/activities')->assertNotFound();
    }

    public function test_admin_bisa_mencabut_premium_pengguna(): void
    {
        $admin = $this->admin();
        $member = User::create([
            'name' => 'Anggota Premium',
            'email' => 'premium' . uniqid() . '@example.test',
            'password' => Hash::make('rahasia123'),
            'goal' => 'weight_loss',
            'status' => 'active',
            'is_admin' => false,
            'plan' => 'premium',
            'premium_until' => now()->addMonth(),
        ]);

        $pending = PlanOrder::create([
            'user_id' => $member->id,
            'plan_code' => 'premium_monthly',
            'amount' => 29000,
            'status' => 'pending',
        ]);

        $this->actingAs($admin)
            ->post("/admin/plans/user/{$member->id}/cancel")
            ->assertSessionHas('success');

        $member->refresh();
        $this->assertSame('free', $member->plan);
        $this->assertNull($member->premium_until);
        $this->assertSame('rejected', $pending->fresh()->status, 'Pesanan menunggu ikut ditolak.');
    }

    public function test_menu_sidebar_hanya_menyorot_halaman_yang_sedang_dibuka(): void
    {
        $admin = $this->admin();

        // Di halaman Pengguna, menu Dashboard tidak boleh ikut aktif.
        $html = $this->actingAs($admin)->get('/admin/users')->getContent();
        preg_match_all('/<a href="\/admin"[^>]*class="([^"]*)"/', $html, $matches);
        $this->assertNotEmpty($matches[1], 'Tautan Dashboard tidak ditemukan di sidebar.');
        foreach ($matches[1] as $class) {
            $this->assertStringNotContainsString('bg-green-50', $class, 'Dashboard tersorot di halaman lain.');
        }

        // Di halaman Dashboard, menunya aktif.
        $dash = $this->actingAs($admin)->get('/admin')->getContent();
        preg_match('/<a href="\/admin"[^>]*class="([^"]*)"/', $dash, $single);
        $this->assertStringContainsString('bg-green-50', $single[1], 'Dashboard tidak tersorot di halamannya sendiri.');
    }

    public function test_sidebar_tampil_sebagai_kolom_tetap(): void
    {
        // Regresi: saat blok menu diganti, tag <aside> pernah ikut terhapus sehingga
        // menu tampil melebar selebar halaman dan konten terdorong ke kanan.
        $html = $this->actingAs($this->admin())->get('/admin')->getContent();

        $this->assertStringContainsString('id="adminSidebar"', $html, 'Sidebar tidak dirender.');
        $this->assertSame(
            substr_count($html, '<aside'),
            substr_count($html, '</aside>'),
            'Tag <aside> tidak seimbang.'
        );
        $this->assertStringContainsString('lg:static', $html, 'Sidebar kehilangan kelas kolom tetap.');
    }

    public function test_paginasi_memakai_bahasa_indonesia(): void
    {
        // Butuh lebih dari satu halaman agar bilah paginasi benar-benar dirender.
        for ($i = 1; $i <= 30; $i++) {
            User::create([
                'name' => "Peserta {$i}",
                'email' => "peserta{$i}@example.test",
                'password' => Hash::make('rahasia123'),
                'goal' => 'weight_loss',
                'status' => 'active',
                'is_admin' => false,
            ]);
        }

        $html = $this->actingAs($this->admin())->get('/admin/users')->getContent();

        $this->assertStringContainsString('Menampilkan', $html);
        $this->assertStringContainsString('Berikutnya', $html);
        $this->assertStringNotContainsString('Showing', $html);
    }

    public function test_pengajuan_lama_tidak_muncul_setelah_premium_dicabut(): void
    {
        $admin = $this->admin();
        $member = User::create([
            'name' => 'Anggota Dua Kali',
            'email' => 'duakali' . uniqid() . '@example.test',
            'password' => Hash::make('rahasia123'),
            'goal' => 'weight_loss',
            'status' => 'active',
            'is_admin' => false,
            'plan' => 'premium',
            'premium_until' => now()->addMonth(),
        ]);

        // Pengajuan pertama: sudah disetujui.
        $lama = PlanOrder::create([
            'user_id' => $member->id,
            'plan_code' => 'premium_monthly',
            'amount' => 29000,
            'status' => 'approved',
            'decided_at' => now()->subDays(20),
        ]);

        // Admin mencabut premium: pesanan yang menggantung ikut ditolak.
        $this->actingAs($admin)->post("/admin/plans/user/{$member->id}/cancel");

        // Pengguna mengajukan lagi.
        $baru = PlanOrder::create([
            'user_id' => $member->id,
            'plan_code' => 'premium_monthly',
            'amount' => 29000,
            'status' => 'pending',
        ]);

        $html = $this->actingAs($admin)->get('/admin/plans?status=all')->getContent();

        // Tidak ada lagi tombol persetujuan manual di halaman paket.
        $this->assertStringNotContainsString('/approve', $html, 'Tombol Aktifkan harus sudah dihapus.');
        $this->assertStringNotContainsString('/reject', $html, 'Tombol Tolak harus sudah dihapus.');

        // Satu pengguna hanya boleh memakan satu baris, walau punya dua pesanan.
        $this->assertSame(
            1,
            substr_count($html, $member->email),
            'Satu pengguna hanya boleh memakan satu baris.'
        );
    }
}
