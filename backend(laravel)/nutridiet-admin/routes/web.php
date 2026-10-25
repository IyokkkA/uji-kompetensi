<?php

use App\Http\Controllers\Admin\AdminAuthController;
use App\Http\Controllers\Admin\DashboardController;
use App\Http\Controllers\Admin\TrackerController;
use App\Http\Controllers\Admin\UserController;
use Illuminate\Support\Facades\Route;

Route::get('/', fn () => redirect('/admin'));

Route::get('/admin/login', [AdminAuthController::class, 'showLogin'])->name('admin.login');
Route::post('/admin/login', [AdminAuthController::class, 'login']);
Route::post('/admin/logout', [AdminAuthController::class, 'logout'])->name('admin.logout');

Route::prefix('admin')->middleware('admin')->group(function () {
    Route::get('/', [DashboardController::class, 'index'])->name('admin.dashboard');
    Route::post('/users/{user}/toggle-status', [UserController::class, 'toggleStatus'])->name('admin.users.toggle');
    Route::resource('users', UserController::class)->names([
        'index' => 'admin.users.index',
        'create' => 'admin.users.create',
        'store' => 'admin.users.store',
        'show' => 'admin.users.show',
        'edit' => 'admin.users.edit',
        'update' => 'admin.users.update',
        'destroy' => 'admin.users.destroy',
    ]);
    Route::get('/nutrition', [TrackerController::class, 'nutrition'])->name('admin.nutrition');
    Route::get('/nutrition/{log}/edit', [TrackerController::class, 'nutritionEdit'])->name('admin.nutrition.edit');
    Route::put('/nutrition/{log}', [TrackerController::class, 'nutritionUpdate'])->name('admin.nutrition.update');
    Route::delete('/nutrition/{log}', [TrackerController::class, 'nutritionDestroy'])->name('admin.nutrition.destroy');
    Route::get('/activities', [TrackerController::class, 'activities'])->name('admin.activities');
    Route::get('/activities/{log}/edit', [TrackerController::class, 'activitiesEdit'])->name('admin.activities.edit');
    Route::put('/activities/{log}', [TrackerController::class, 'activitiesUpdate'])->name('admin.activities.update');
    Route::delete('/activities/{log}', [TrackerController::class, 'activitiesDestroy'])->name('admin.activities.destroy');
    Route::post('/users/{user}/reset-password', [UserController::class, 'resetPassword'])->name('admin.users.reset-password');
});
