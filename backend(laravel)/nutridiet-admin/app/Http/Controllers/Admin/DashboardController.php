<?php

namespace App\Http\Controllers\Admin;

use App\Http\Controllers\Controller;
use App\Models\User;
use Illuminate\Support\Facades\DB;

class DashboardController extends Controller
{
    public function index()
    {
        $totalUsers = (int) User::where('is_admin', false)->count();
        $activeUsers = (int) User::where('is_admin', false)->where('status', 'active')->count();
        $inactiveUsers = $totalUsers - $activeUsers;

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

        return view('admin.dashboard', compact(
            'totalUsers', 'activeUsers', 'inactiveUsers', 'targetReached',
            'goalStats', 'growthLabels', 'growthValues',
            'memoryUsage', 'memoryLimitFormatted', 'diskUsage',
            'recentUsers'
        ));
    }
}
