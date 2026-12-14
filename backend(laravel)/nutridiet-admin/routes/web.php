<?php

use App\Http\Controllers\Admin\AdminAuthController;
use App\Http\Controllers\Admin\AdminFoodController;
use App\Http\Controllers\Admin\AdminBpomController;
use App\Http\Controllers\Admin\AdminPlanOrderController;
use App\Http\Controllers\Admin\AdminCommunityController;
use App\Http\Controllers\Admin\DashboardController;
use App\Http\Controllers\Admin\TrackerController;
use App\Http\Controllers\Admin\UserController;
use Illuminate\Support\Facades\Route;

Route::redirect('/', '/admin');

Route::get('/admin/login', [AdminAuthController::class, 'showLogin'])->name('admin.login');
Route::post('/admin/login', [AdminAuthController::class, 'login']);
Route::post('/admin/logout', [AdminAuthController::class, 'logout'])->name('admin.logout');

Route::prefix('admin')->middleware('admin')->group(function () {
    Route::get('/', [DashboardController::class, 'index'])->name('admin.dashboard');
    Route::post('/users/{user}/ban', [UserController::class, 'ban'])->name('admin.users.ban');
    Route::delete('/users/{user}', [UserController::class, 'destroy'])->name('admin.users.destroy');
    Route::resource('users', UserController::class)->only([
        'index', 'create', 'store',
    ])->names([
        'index' => 'admin.users.index',
        'create' => 'admin.users.create',
        'store' => 'admin.users.store',
    ]);

    // Food management (admin only)
    Route::get('/foods', [AdminFoodController::class, 'index'])->name('admin.foods.index');
    Route::get('/foods/create', [AdminFoodController::class, 'create'])->name('admin.foods.create');
    Route::post('/foods', [AdminFoodController::class, 'store'])->name('admin.foods.store');
    Route::get('/foods/{food}/edit', [AdminFoodController::class, 'edit'])->name('admin.foods.edit');
    Route::put('/foods/{food}', [AdminFoodController::class, 'update'])->name('admin.foods.update');
    Route::delete('/foods/{food}', [AdminFoodController::class, 'destroy'])->name('admin.foods.destroy');
    Route::post('/foods/{food}/toggle-status', [AdminFoodController::class, 'toggleStatus'])->name('admin.foods.toggle');

    // Katalog BPOM (fakta pendaftaran, bukan nilai gizi)
    Route::get('/bpom', [AdminBpomController::class, 'index'])->name('admin.bpom.index');
    Route::post('/bpom/{item}/link', [AdminBpomController::class, 'link'])->name('admin.bpom.link');

    // Pesanan paket premium (konfirmasi pembayaran manual)
    Route::get('/plans', [AdminPlanOrderController::class, 'index'])->name('admin.plans.index');
    // Kuasa admin: mencabut status premium seorang pengguna.
    Route::post('/plans/user/{user}/cancel', [AdminPlanOrderController::class, 'cancelPremium'])->name('admin.plans.cancel');

    // Laporan chat komunitas: mute, ban, atau abaikan
    Route::get('/community', [AdminCommunityController::class, 'index'])->name('admin.community.index');
    Route::post('/community/{report}/mute', [AdminCommunityController::class, 'mute'])->name('admin.community.mute');
    Route::post('/community/{report}/ban', [AdminCommunityController::class, 'ban'])->name('admin.community.ban');
    Route::post('/community/{report}/dismiss', [AdminCommunityController::class, 'dismiss'])->name('admin.community.dismiss');
    Route::post('/community/user/{user}/release', [AdminCommunityController::class, 'release'])->name('admin.community.release');

    // Log makanan & aktivitas pengguna.
    // Controller dan view-nya sudah ada sejak awal, tetapi route-nya belum pernah
    // didaftarkan sehingga menu ini tidak bisa dibuka sama sekali (halaman 404).
    Route::get('/nutrition', [TrackerController::class, 'nutrition'])->name('admin.nutrition.index');
    Route::get('/nutrition/{log}/edit', [TrackerController::class, 'nutritionEdit'])->name('admin.nutrition.edit');
    Route::put('/nutrition/{log}', [TrackerController::class, 'nutritionUpdate'])->name('admin.nutrition.update');
    Route::delete('/nutrition/{log}', [TrackerController::class, 'nutritionDestroy'])->name('admin.nutrition.destroy');
});
