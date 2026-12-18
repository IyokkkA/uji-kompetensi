<?php

namespace App\Http\Controllers\Admin;

use App\Http\Controllers\Controller;
use App\Models\PlanOrder;
use App\Models\User;
use App\Support\Plans;
use Illuminate\Http\Request;

/**
 * Pemantauan pesanan paket premium.
 *
 * Halaman ini HANYA untuk melihat: paket aktif otomatis begitu pembayaran diterima
 * (webhook Xendit, atau PIN benar di halaman simulasi). Admin tidak lagi memverifikasi
 * pembayaran secara manual — satu-satunya kuasa yang tersisa adalah MENCABUT premium
 * (mis. pembayaran dibatalkan atau salah aktif).
 */
class AdminPlanOrderController extends Controller
{
    public function index(Request $request)
    {
        $status = $request->query('status', 'pending');

        /*
         | Hanya pengajuan TERBARU tiap pengguna yang ditampilkan.
         |
         | Kasusnya: admin mencabut premium (pesanan lama ditolak), lalu pengguna
         | mengajukan lagi. Sebelum ini tabel menampilkan semua pesanan lama yang sudah
         | tidak berlaku, sehingga admin harus menebak mana yang masih hidup. Sekarang
         | satu pengguna = satu baris, yaitu pesanan dengan id terbesar.
         |
         | Riwayat lamanya tetap tersimpan di database untuk keperluan pemeriksaan.
         */
        $latestPerUser = PlanOrder::query()
            ->selectRaw('MAX(id) as id')
            ->groupBy('user_id')
            ->pluck('id');

        $orders = PlanOrder::query()
            ->with('user:id,name,email,plan,premium_until')
            ->whereIn('id', $latestPerUser)
            ->when($status !== 'all', fn ($q) => $q->where('status', $status))
            ->latest()
            ->paginate(20)
            ->withQueryString();

        return view('admin.plans.index', compact('orders', 'status'));
    }

    /**
     * POST /admin/plans/user/{user}/cancel
     *
     * Kuasa admin: mencabut status premium seorang pengguna (mis. pembayaran dibatalkan,
     * salah aktifkan, atau permintaan pengembalian dana). Pesanan yang masih menunggu
     * ikut ditolak supaya tidak teraktifkan lagi tanpa sengaja.
     */
    public function cancelPremium(User $user)
    {
        if ($user->is_admin) {
            return back()->with('error', 'Akun admin tidak memakai langganan premium.');
        }

        $wasPremium = Plans::isPremium($user);

        $user->planOrders()->where('status', 'pending')->update([
            'status' => 'rejected',
            'decided_at' => now(),
            'note' => 'Dibatalkan admin',
        ]);

        $user->update(['plan' => 'free', 'premium_until' => null]);

        return back()->with('success', $wasPremium
            ? "Premium {$user->name} dicabut. Akun kembali ke paket gratis."
            : "{$user->name} memang belum berlangganan premium. Pesanan menunggu sudah ditolak.");
    }
}
