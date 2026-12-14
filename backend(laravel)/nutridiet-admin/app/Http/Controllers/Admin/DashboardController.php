<?php

namespace App\Http\Controllers\Admin;

use App\Http\Controllers\Controller;
use App\Models\CommunityReport;
use App\Models\NutritionLog;
use App\Models\PlanOrder;
use App\Models\User;
use Illuminate\Support\Facades\DB;

class DashboardController extends Controller
{
    public function index()
    {
        // Angka ringkasan dihitung ulang maksimal sekali per menit. Dashboard dibuka
        // berulang-ulang saat rapat/demo, dan setiap kali sebelumnya menjalankan
        // hitungan penuh atas tabel users + scan tabel log.
        $metrics = \Illuminate\Support\Facades\Cache::remember('admin:dashboard', 60, function () {
            $totalUsers = (int) User::where('is_admin', false)->count();
            $activeUsers = (int) User::where('is_admin', false)->where('status', 'active')->count();

            $targetReached = (int) User::where('is_admin', false)
                ->whereNotNull('weight_kg')
                ->whereNotNull('target_weight')
                ->where(function ($q) {
                    $q->where('goal', 'weight_loss')->whereColumn('weight_kg', '<=', 'target_weight')
                        ->orWhere('goal', 'healthy_bulk')->whereColumn('weight_kg', '>=', 'target_weight')
                        ->orWhere('goal', 'maintenance')->whereRaw('ABS(weight_kg - target_weight) <= 2');
                })
                ->count();

            $goalStats = User::where('is_admin', false)
                ->select('goal', DB::raw('count(*) as total'))
                ->groupBy('goal')->pluck('total', 'goal')
                ->all();

            // User growth — last 30 days with zero-fill
            $userGrowth = User::where('is_admin', false)
                ->select(DB::raw('DATE(created_at) as d'), DB::raw('count(*) as total'))
                ->where('created_at', '>=', now()->subDays(29)->toDateString())
                ->groupBy('d')->orderBy('d')->pluck('total', 'd')
                ->all();

            // Aktivitas harian 14 hari terakhir: jumlah catatan makanan dan aktivitas.
            // Grafik di dashboard memakai angka ini, bukan contoh.
            $foodSeries = NutritionLog::query()
                ->select(DB::raw('DATE(log_date) as d'), DB::raw('count(*) as total'))
                ->where('log_date', '>=', now()->subDays(13)->toDateString())
                ->groupBy('d')->pluck('total', 'd')->all();

            $activitySeries = \App\Models\ActivityLog::query()
                ->select(DB::raw('DATE(log_date) as d'), DB::raw('count(*) as total'))
                ->where('log_date', '>=', now()->subDays(13)->toDateString())
                ->groupBy('d')->pluck('total', 'd')->all();

            // Pesanan premium per status (dipakai grafik donat).
            $planStats = PlanOrder::query()
                ->select('status', DB::raw('count(*) as total'))
                ->groupBy('status')->pluck('total', 'status')->all();

            // Pengguna premium aktif (dipakai kartu ringkasan).
            $premiumUsers = (int) User::where('is_admin', false)
                ->where('plan', 'premium')
                ->where(fn ($q) => $q->whereNull('premium_until')->orWhere('premium_until', '>', now()))
                ->count();

            /*
             | Pendapatan premium.
             |
             | Hanya pesanan berstatus `approved` yang dihitung: status itulah yang berarti
             | uang benar-benar diterima (lewat webhook Xendit, halaman simulasi, atau admin
             | menekan "Aktivasi"). Pesanan `pending` sengaja TIDAK masuk supaya angka di
             | dashboard tidak pernah lebih besar dari uang yang ada.
             */
            $paidOrders = PlanOrder::query()->where('status', 'approved');
            $revenueTotal = (int) (clone $paidOrders)->sum('amount');
            $revenueOrders = (int) (clone $paidOrders)->count();
            $revenueBuyers = (int) (clone $paidOrders)->distinct()->count('user_id');
            $revenueMonth = (int) (clone $paidOrders)
                ->where('paid_at', '>=', now()->startOfMonth())
                ->sum('amount');
            $revenueMonthOrders = (int) (clone $paidOrders)
                ->where('paid_at', '>=', now()->startOfMonth())
                ->count();
            $revenueAverage = $revenueOrders > 0 ? (int) round($revenueTotal / $revenueOrders) : 0;

            // Rincian per paket, dipakai tabel kecil di bawah kartu pendapatan.
            $revenueByPlan = PlanOrder::query()
                ->where('status', 'approved')
                ->select('plan_code', DB::raw('count(*) as orders'), DB::raw('sum(amount) as rupiah'))
                ->groupBy('plan_code')
                ->orderByDesc(DB::raw('sum(amount)'))
                ->get();

            // 12 transaksi terakhir yang benar-benar lunas (untuk daftar "pembelian terakhir").
            $recentPaid = PlanOrder::with('user:id,name,email')
                ->where('status', 'approved')
                ->latest('paid_at')
                ->take(6)
                ->get();

            return compact(
                'totalUsers', 'activeUsers', 'targetReached', 'goalStats', 'userGrowth',
                'foodSeries', 'activitySeries', 'planStats', 'premiumUsers',
                'revenueTotal', 'revenueOrders', 'revenueBuyers', 'revenueMonth',
                'revenueMonthOrders', 'revenueAverage', 'revenueByPlan', 'recentPaid'
            );
        });

        $totalUsers = $metrics['totalUsers'];
        $activeUsers = $metrics['activeUsers'];
        $targetReached = $metrics['targetReached'];
        $goalStats = $metrics['goalStats'];
        $userGrowth = $metrics['userGrowth'];
        $inactiveUsers = $totalUsers - $activeUsers;
        $premiumUsers = $metrics['premiumUsers'];

        // Pendapatan premium (default 0 supaya dashboard tetap jalan saat cache lama
        // belum punya kunci ini, mis. tepat setelah pembaruan kode).
        $revenueTotal = (int) ($metrics['revenueTotal'] ?? 0);
        $revenueOrders = (int) ($metrics['revenueOrders'] ?? 0);
        $revenueBuyers = (int) ($metrics['revenueBuyers'] ?? 0);
        $revenueMonth = (int) ($metrics['revenueMonth'] ?? 0);
        $revenueMonthOrders = (int) ($metrics['revenueMonthOrders'] ?? 0);
        $revenueAverage = (int) ($metrics['revenueAverage'] ?? 0);
        $revenueByPlan = $metrics['revenueByPlan'] ?? collect();
        $recentPaid = $metrics['recentPaid'] ?? collect();

        // Isi hari yang kosong dengan 0 supaya sumbu X grafik tetap sesuai tanggal.
        $logLabels = [];
        $foodValues = [];
        $activityValues = [];
        for ($i = 13; $i >= 0; $i--) {
            $day = now()->subDays($i);
            $key = $day->toDateString();
            $logLabels[] = $day->format('d M');
            $foodValues[] = (int) ($metrics['foodSeries'][$key] ?? 0);
            $activityValues[] = (int) ($metrics['activitySeries'][$key] ?? 0);
        }

        $planStats = $metrics['planStats'];
        $logsTotal14 = array_sum($foodValues) + array_sum($activityValues);

        // Label grafik dibentuk dari data yang benar-benar ada, bukan daftar tetap:
        // kalau nanti ada tujuan diet baru, grafiknya otomatis ikut menampilkannya.
        $goalLabelMap = [
            'weight_loss' => 'Turun berat badan',
            'maintenance' => 'Jaga berat badan',
            'healthy_bulk' => 'Naik berat badan',
        ];
        // Warna dikaitkan ke jenisnya, bukan ke urutan baris. Tanpa ini, warna "Turun
        // berat badan" bisa berubah jadi hijau hanya karena urutan GROUP BY berubah.
        $goalColorMap = [
            'weight_loss' => '#dc2626',
            'maintenance' => '#2563eb',
            'healthy_bulk' => '#059669',
        ];
        $goalLabels = [];
        $goalValues = [];
        $goalColors = [];
        foreach ($goalStats as $key => $total) {
            $goalLabels[] = $goalLabelMap[$key] ?? ucfirst(str_replace('_', ' ', (string) $key));
            $goalValues[] = (int) $total;
            $goalColors[] = $goalColorMap[$key] ?? '#a855f7';
        }

        $planLabelMap = [
            'pending' => 'Belum dibayar',
            'approved' => 'Lunas',
            'rejected' => 'Ditolak',
        ];
        $planColorMap = [
            'pending' => '#f59e0b',
            'approved' => '#059669',
            'rejected' => '#e11d48',
        ];
        $planLabels = [];
        $planValues = [];
        $planColors = [];
        foreach ($planStats as $key => $total) {
            $planLabels[] = $planLabelMap[$key] ?? ucfirst((string) $key);
            $planValues[] = (int) $total;
            $planColors[] = $planColorMap[$key] ?? '#94a3b8';
        }

        $growthLabels = [];
        $growthValues = [];
        for ($i = 29; $i >= 0; $i--) {
            $d = now()->subDays($i)->toDateString();
            $growthLabels[] = now()->subDays($i)->format('d M');
            $growthValues[] = (int) ($userGrowth[$d] ?? 0);
        }

        // System health
        $memoryUsage = round(memory_get_usage(true) / 1024 / 1024, 1);
        $memoryLimitRaw = ini_get('memory_limit');
        $memoryLimit = ($memoryLimitRaw === '-1') ? 'Unlimited' : $memoryLimitRaw;
        $memoryLimitFormatted = preg_replace('/^(\d+)([KMGT])$/i', '$1 $2B', $memoryLimitRaw);

        $diskFree = @disk_free_space(storage_path());
        $diskTotal = @disk_total_space(storage_path());
        $diskUsage = ($diskTotal > 0) ? round(($diskFree / $diskTotal) * 100, 1) : 0;

        $recentUsers = User::where('is_admin', false)->latest()->take(8)->get();

        // Angka yang benar-benar perlu ditindaklanjuti admin (juga di-cache sebentar).
        $pendingPlans = (int) PlanOrder::where('status', 'pending')->count();
        $openReports = (int) CommunityReport::where('status', 'open')->count();
        $restrictedChatUsers = (int) User::where('is_admin', false)
            ->where(fn ($q) => $q->where('chat_banned', true)
                ->orWhere('chat_muted_until', '>', now()))
            ->count();
        // Catatan hari ini sengaja TIDAK di-cache: angkanya harus langsung berubah
        // saat pengguna mencatat makanan dari HP.
        $logsToday = (int) NutritionLog::whereDate('created_at', today())->count();

        return view('admin.dashboard', compact(
            'revenueTotal', 'revenueOrders', 'revenueBuyers', 'revenueMonth',
            'revenueMonthOrders', 'revenueAverage', 'revenueByPlan', 'recentPaid',
            'totalUsers', 'activeUsers', 'inactiveUsers', 'targetReached', 'premiumUsers',
            'goalStats', 'growthLabels', 'growthValues',
            'memoryUsage', 'memoryLimitFormatted', 'diskUsage',
            'recentUsers', 'pendingPlans', 'openReports', 'restrictedChatUsers', 'logsToday',
            'logLabels', 'foodValues', 'activityValues', 'planStats', 'logsTotal14',
            'goalLabels', 'goalValues', 'goalColors', 'planLabels', 'planValues', 'planColors'
        ));
    }
}
