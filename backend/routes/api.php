<?php

use App\Http\Controllers\Api\AuthController;
use App\Http\Controllers\Api\FoodController;
use App\Http\Controllers\Api\BarcodeController;
use App\Http\Controllers\Api\PlanController;
use App\Http\Controllers\Api\CoachController;
use App\Http\Controllers\Api\CommunityController;
use App\Http\Controllers\Api\IntegrationController;
use App\Http\Controllers\Api\OtpController;
use App\Http\Controllers\Api\TrackerController;
use Illuminate\Support\Facades\Route;

// Health check for the Android app: proves the phone reached this machine's database
// before the user types anything in.
Route::get('/ping', function (\Illuminate\Http\Request $request) {
    \Illuminate\Support\Facades\Log::info('api/ping hit', [
        'agent' => $request->userAgent(),
        'ip' => $request->ip(),
    ]);
    $foods = \App\Models\Food::count();

    return response()->json([
        'status' => 'ok',
        'app' => 'Nutridiet API',
        'foods' => $foods,
        'time' => now()->toIso8601String(),
    ]);
});

// Dipakai aplikasi Android (lihat ApiConfig + RegisterActivity/LoginActivity)
//
// Semua endpoint tanpa token dibatasi lajunya. Penting ketika API dibuka lewat
// tunnel (cloudflared/ngrok): tanpa throttle, alamat publik itu bisa dipakai
// menebak sandi atau membanjiri pengiriman OTP.
Route::middleware('throttle:10,1')->group(function () {
    Route::post('/login', [AuthController::class, 'login']);
    Route::post('/password/reset', [AuthController::class, 'resetPassword']);
});

// Callback OAuth datang dari browser (tanpa token Bearer), jadi harus di luar grup auth.
// Pengamannya adalah parameter `state` yang dibuat server saat tombol "Hubungkan" ditekan.
Route::middleware('throttle:20,1')->group(function () {
    Route::get('/integrations/{provider}/callback', [IntegrationController::class, 'callback']);
});

// Konfigurasi publik: client ID Google (memang publik, dipakai tombol "Masuk dengan
// Google" di aplikasi) dan kesiapan payment gateway. Tanpa kunci rahasia apa pun.
Route::get('/config', function () {
    return response()->json([
        'google_client_id' => config('services.google.web_client_id'),
        'xendit_ready' => \App\Support\Xendit::isConfigured(),
        // true hanya kalau secret key DAN token verifikasi webhook terisi.
        'payment_webhook_ready' => \App\Support\Xendit::webhookReady(),
        // Driver yang benar-benar dipakai: `xendit` atau `dummy` (simulasi).
        'payment_driver' => \App\Support\Payment::driver(),
        // CAPTCHA: `recaptcha` kalau kunci Google diisi, kalau tidak `puzzle` (bawaan).
        'captcha_mode' => \App\Support\CaptchaGuard::mode(),
        'recaptcha_site_key' => \App\Support\Recaptcha::siteKey(),
        'turnstile_site_key' => \App\Support\Turnstile::siteKey(),
        'captcha_page_url' => url('/api/captcha/turnstile'),
        'payment_ready' => \App\Support\Payment::ready(),
        'app_name' => config('app.name'),
    ]);
});

// Gambar CAPTCHA untuk pendaftaran (tanpa token, dibatasi lajunya).
Route::middleware('throttle:30,1')->group(function () {
    Route::get('/captcha', function () {
        // Dicatat supaya kalau kotak puzzle di aplikasi kosong, kelihatan apakah
        // permintaannya sama sekali sampai ke server.
        \Illuminate\Support\Facades\Log::info('captcha.diminta', [
            'ip' => request()->ip(),
            'agent' => mb_substr((string) request()->userAgent(), 0, 60),
        ]);

        return response()->json(\App\Support\Captcha::issue());
    });
});

// Pendaftaran & verifikasi: 30 permintaan/menit per IP. Satu alur pendaftaran Google
// saja memakai beberapa permintaan (auth/google -> 422 captcha -> auth/google lagi ->
// otp/verify -> auth/google/complete), jadi batas lama 5/menit membuat pengguna asli
// kena "Too Many Attempts" di tengah jalan. Penebakan sandi tetap dijaga di /login
// (10/menit) dan tebakan kode OTP dibatasi per kode (5 percobaan).
Route::middleware('throttle:30,1')->group(function () {
    Route::post('/register', [AuthController::class, 'register']);
    Route::post('/auth/google', [AuthController::class, 'google']);
    Route::post('/otp/request', [OtpController::class, 'request']);
    Route::post('/otp/verify', [OtpController::class, 'verify']);
    // Tanpa token: pendaftaran Google yang belum selesai belum punya sesi. Keamanan
    // dijaga oleh `pending_token` (terenkripsi APP_KEY) + `otp_token` yang terbukti.
    Route::post('/auth/google/complete', [AuthController::class, 'completeGoogle']);
});

// Uji apakah widget reCAPTCHA bisa dimuat dari halaman ini (dipakai untuk memastikan
// domain yang didaftarkan di konsol Google cocok). Hanya halaman uji, tanpa data pengguna.
// Cloudflare Turnstile: halaman widget (dibuka browser HP) + penukaran token jadi tiket.
// Tanpa token karena dibuka dari browser sebelum pengguna punya sesi.
Route::middleware('throttle:30,1')->group(function () {
    Route::get('/captcha/turnstile', [\App\Http\Controllers\Api\CaptchaController::class, 'page']);
    Route::post('/captcha/turnstile/verify', [\App\Http\Controllers\Api\CaptchaController::class, 'verify']);
});

// Webhook Xendit: tanpa auth:sanctum, diamankan oleh header `x-callback-token`.
Route::middleware('throttle:120,1')->group(function () {
    Route::post('/xendit/callback', [\App\Http\Controllers\Api\XenditController::class, 'callback']);
    // Halaman penutup setelah pembayaran (dibuka WebView aplikasi).
    Route::get('/payment/finish', [\App\Http\Controllers\Api\XenditController::class, 'finish']);
});

// Halaman pembayaran SIMULASI (PAYMENT_DRIVER=dummy). Tanpa token karena dibuka
// WebView; tautannya sendiri membawa tanda tangan HMAC, dan seluruh grup ini mati
// kalau mode dummy tidak dinyalakan.
Route::middleware('throttle:60,1')->group(function () {
    Route::get('/payment/dummy/{order}', [\App\Http\Controllers\Api\DummyPaymentController::class, 'show']);
    Route::post('/payment/dummy/{order}', [\App\Http\Controllers\Api\DummyPaymentController::class, 'pay']);
});

// Harus tetap bisa diakses walau email Google belum diverifikasi.
Route::middleware(['auth:sanctum', 'throttle:180,1'])->group(function () {
    Route::get('/me', [AuthController::class, 'me']);
    Route::delete('/me', [AuthController::class, 'destroy']);
});

Route::middleware(['auth:sanctum', 'throttle:180,1', 'google.verified'])->group(function () {
    Route::get('/me', [AuthController::class, 'me']);
    // Hak penghapusan data: akun + seluruh catatan (tabel anak memakai cascadeOnDelete).
    Route::delete('/me', [AuthController::class, 'destroy']);

    // Onboarding: data pribadi -> program diet & latihan (NutritionPlanner).
    Route::post('/profile', [\App\Http\Controllers\Api\ProfileController::class, 'store']);
    Route::patch('/profile', [\App\Http\Controllers\Api\ProfileController::class, 'update']);
    Route::post('/profile/otp', [\App\Http\Controllers\Api\ProfileController::class, 'requestOtp']);
    Route::patch('/profile/private', [\App\Http\Controllers\Api\ProfileController::class, 'updatePrivate']);
    Route::post('/profile/avatar', [\App\Http\Controllers\Api\ProfileController::class, 'avatar']);
    Route::get('/profile/plan', [\App\Http\Controllers\Api\ProfileController::class, 'show']);
    Route::post('/logout', [AuthController::class, 'logout']);
    Route::post('/logout-all', [AuthController::class, 'logoutAll']);

    // Food search (Android)
    Route::get('/foods', [FoodController::class, 'index']);
    Route::get('/foods/{food}', [FoodController::class, 'show']);
    Route::get('/barcode/{code}', [BarcodeController::class, 'show']);
    Route::get('/plan', [PlanController::class, 'show']);
    Route::post('/plan/orders', [PlanController::class, 'order']);
    Route::post('/coach/messages', [CoachController::class, 'reply']);
    Route::get('/coach/export.csv', [CoachController::class, 'exportCsv']);
    Route::delete('/nutrition/{log}', [TrackerController::class, 'nutritionDestroy']);
    Route::get('/community/messages', [CommunityController::class, 'index']);
    Route::post('/community/messages', [CommunityController::class, 'store']);
    Route::post('/community/report', [CommunityController::class, 'report']);
    Route::post('/plan/orders/{order}/pay', [PlanController::class, 'pay']);

    Route::get('/nutrition', [TrackerController::class, 'nutritionIndex']);
    Route::post('/nutrition', [TrackerController::class, 'nutritionStore']);
    Route::get('/activities', [TrackerController::class, 'activityIndex']);
    Route::post('/activities', [TrackerController::class, 'activityStore']);
    Route::get('/weights', [TrackerController::class, 'weightIndex']);
    Route::post('/weights', [TrackerController::class, 'weightStore']);
});
