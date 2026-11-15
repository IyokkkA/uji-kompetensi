<?php

use App\Http\Controllers\Admin\AdminAuthController;
use App\Http\Controllers\Admin\AdminFoodController;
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
});
