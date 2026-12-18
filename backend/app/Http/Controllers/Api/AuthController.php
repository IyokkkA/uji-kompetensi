<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Http\Controllers\Api\OtpController;
use App\Models\User;
use App\Support\Captcha;
use App\Support\PendingGoogle;
use App\Support\Recaptcha;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Hash;
use Illuminate\Support\Facades\Http;
use Illuminate\Support\Str;
use Illuminate\Validation\Rule;

class AuthController extends Controller
{
    /**
     * POST /api/register
     * Body: name, email, password, password_confirmation, goal [, phone]
     * Sesuai RegisterActivity.kt
     */
    public function register(Request $request)
    {
        $data = $request->validate([
            'name' => 'required|string|max:255',
            'email' => 'required|email|unique:users,email',
            'phone' => 'nullable|string|max:30|unique:users,phone',
            // Aturan kata sandi hanya untuk PENDAFTARAN BARU. Akun yang sudah ada
            // tidak dipaksa mengganti kata sandinya, jadi login lama tetap jalan.
            'password' => ['required', 'string', 'min:8', 'confirmed', $this->aturanKataSandi()],
            'goal' => ['nullable', Rule::in(['weight_loss', 'maintenance', 'healthy_bulk'])],
            // Wajib: token dari POST /api/otp/verify, membuktikan email benar milik pendaftar.
            'otp_token' => 'required|string',
            // Kalau reCAPTCHA dipakai: token dari widget Google.
            'recaptcha_token' => 'nullable|string|max:4096',
            // Kalau tidak: token + posisi geser dari GET /api/captcha.
            'captcha_token' => 'nullable|string|max:64',
            'captcha_answer' => 'nullable|string|max:12',
        ]);

        // CAPTCHA diperiksa lebih dulu: token captcha sekali pakai, jadi jangan sampai
        // OTP ikut terpakai oleh permintaan yang sebenarnya bot.
        if (Recaptcha::isConfigured()) {
            if (! Recaptcha::verify($data['recaptcha_token'] ?? null, $request->ip())) {
                return response()->json([
                    'message' => 'Verifikasi reCAPTCHA gagal. Centang "I\'m not a robot" lalu coba lagi.',
                    'captcha_required' => true,
                ], 422);
            }
        } elseif (Captcha::pending($data['captcha_token'] ?? null)
            && ! Captcha::verify($data['captcha_token'], $data['captcha_answer'] ?? null)) {
            // CAPTCHA utama sudah diperiksa saat meminta kode OTP (OtpController::request),
            // jadi token yang dikirim aplikasi biasanya sudah terpakai. Kalau masih ada
            // token yang belum dipakai, tetap diperiksa sebagai lapis kedua.
            return response()->json([
                'message' => 'Verifikasi captcha gagal. Ambil kode baru lalu coba lagi.',
                'captcha_required' => true,
            ], 422);
        }

        if (! OtpController::consumeToken($data['email'], 'register', $data['otp_token'])) {
            return response()->json([
                'message' => 'Kode verifikasi tidak valid atau sudah kedaluwarsa. Minta kode baru.',
            ], 422);
        }

        $user = User::create([
            'name' => $data['name'],
            'email' => $data['email'],
            'phone' => $data['phone'] ?? null,
            'password' => Hash::make($data['password']),
            'goal' => $data['goal'] ?? 'weight_loss',
        ]);

        $token = $user->createToken('android')->plainTextToken;

        return response()->json([
            'message' => 'Registrasi berhasil',
            'token' => $token,
            'name' => $user->name,
            'email' => $user->email,
            'goal' => $user->goal,
            'user' => $user,
        ], 201);
    }

    /**
     * Aturan kata sandi untuk akun baru: minimal 8 karakter dan memuat huruf besar,
     * huruf kecil, angka, serta simbol. Pesannya menyebut bagian yang kurang supaya
     * pengguna tidak menebak-nebak.
     */
    private function aturanKataSandi(): \Closure
    {
        return function (string $attribute, mixed $value, \Closure $fail) {
            if (! is_string($value) || $value === '') {
                return; // ditangani aturan `required`
            }

            $kurang = [];
            if (! preg_match('/[A-Z]/', $value)) {
                $kurang[] = 'huruf besar';
            }
            if (! preg_match('/[a-z]/', $value)) {
                $kurang[] = 'huruf kecil';
            }
            if (! preg_match('/[0-9]/', $value)) {
                $kurang[] = 'angka';
            }
            // Simbol = apa pun di luar huruf dan angka.
            if (! preg_match('/[^A-Za-z0-9]/', $value)) {
                $kurang[] = 'simbol';
            }

            if ($kurang !== []) {
                $fail('Kata sandi harus memuat ' . implode(', ', $kurang) . '.');
            }
        };
    }

    /**
     * POST /api/login
     * Body: email ATAU phone + password. Sesuai LoginActivity.kt
     */
    public function login(Request $request)
    {
        $request->validate([
            'email' => 'nullable|email',
            'phone' => 'nullable|string',
            'password' => 'required|string',
        ]);

        if (! $request->email && ! $request->phone) {
            return response()->json(['message' => 'Email atau nomor HP wajib diisi.'], 422);
        }

        $user = $request->email
            ? User::where('email', $request->email)->first()
            : User::where('phone', $request->phone)->first();

        if (! $user || ! Hash::check($request->password, $user->password)) {
            // Catat sebabnya tanpa menyimpan kata sandi: memudahkan membedakan
            // "email tidak terdaftar" dari "kata sandi salah" saat pengguna melapor.
            \Illuminate\Support\Facades\Log::info('login.gagal', [
                'email' => (string) $request->email,
                'akun_ditemukan' => (bool) $user,
                'punya_google' => $user ? (bool) $user->google_id : null,
            ]);

            return response()->json(['message' => 'Email / nomor HP atau password salah.'], 401);
        }

        if ($user->status !== 'active') {
            return response()->json(['message' => 'Akun dinonaktifkan. Hubungi admin.'], 403);
        }

        $token = $user->createToken('android')->plainTextToken;

        return response()->json([
            'message' => 'Login berhasil',
            'token' => $token,
            'name' => $user->name,
            'email' => $user->email,
            'goal' => $user->goal,
            // Aplikasi memakai ini untuk memilih Beranda atau layar isi data. Tanpa
            // field ini setiap login email dianggap akun baru.
            'onboarded' => $user->isOnboarded(),
            'user' => $user,
        ]);
    }

    /**
     * POST /api/password/reset
     * Body: email, otp_token (dari /api/otp/verify), password, password_confirmation
     */
    public function resetPassword(Request $request)
    {
        $data = $request->validate([
            'email' => 'required|email',
            'otp_token' => 'required|string',
            'password' => 'required|string|min:8|confirmed',
        ]);

        if (! OtpController::consumeToken($data['email'], 'reset', $data['otp_token'])) {
            return response()->json([
                'message' => 'Kode verifikasi tidak valid atau sudah kedaluwarsa. Minta kode baru.',
            ], 422);
        }

        $user = User::where('email', $data['email'])->first();
        if (! $user) {
            return response()->json(['message' => 'Akun tidak ditemukan.'], 404);
        }

        $user->update(['password' => Hash::make($data['password'])]);
        // Semua sesi lama diputus supaya perangkat lain harus masuk ulang.
        $user->tokens()->delete();

        return response()->json(['message' => 'Kata sandi berhasil diperbarui. Silakan masuk.']);
    }

    /**
     * GET /api/me
     *
     * Menyertakan `onboarded` karena aplikasi memakainya untuk menentukan apakah
     * pengguna langsung masuk Beranda atau perlu mengisi data dulu. Tanpa ini setiap
     * login dianggap akun baru.
     */
    public function me(Request $request)
    {
        $user = $request->user();

        return response()->json(array_merge($user->toArray(), [
            'onboarded' => $user->isOnboarded(),
        ]));
    }

    /**
     * POST /api/auth/google  { id_token }
     *
     * Login satu ketuk dengan akun Google. Token diverifikasi langsung ke Google
     * (bukan dipercaya dari aplikasi), lalu pengguna dicocokkan lewat `sub`/email.
     * Kalau belum punya akun, akun dibuat otomatis di database.
     */
    public function google(Request $request)
    {
        $data = $request->validate([
            'id_token' => 'required|string',
            // CAPTCHA untuk pendaftaran lewat Google (dikirim dari layar Daftar).
            'captcha_token' => 'nullable|string|max:64',
            'captcha_answer' => 'nullable|string|max:12',
            'recaptcha_token' => 'nullable|string|max:4096',
            'captcha_ticket' => 'nullable|string|max:64',
        ]);

        $claims = $this->verifyGoogleToken($data['id_token']);
        if (! $claims) {
            return response()->json([
                'message' => 'Token Google tidak valid atau sudah kedaluwarsa. Coba masuk lagi.',
            ], 401);
        }

        $email = strtolower((string) ($claims['email'] ?? ''));
        $googleId = (string) ($claims['sub'] ?? '');
        $name = (string) ($claims['name'] ?? '');

        if ($email === '' || $googleId === '') {
            return response()->json([
                'message' => 'Akun Google tidak mengirim email. Izinkan akses email lalu coba lagi.',
            ], 422);
        }
        if (isset($claims['email_verified']) && ! filter_var($claims['email_verified'], FILTER_VALIDATE_BOOLEAN)) {
            return response()->json(['message' => 'Email Google belum diverifikasi.'], 422);
        }

        $user = User::where('google_id', $googleId)->first()
            ?: User::where('email', $email)->first();

        $isNew = false;
        if (! $user) {
            // Ini pendaftaran baru: wajib lolos CAPTCHA lebih dulu, supaya akun Google
            // tidak bisa dibuat berulang-ulang oleh skrip otomatis. Pengguna lama yang
            // hanya masuk lagi tidak dimintai CAPTCHA.
            if (! \App\Support\CaptchaGuard::passes($request)) {
                return response()->json([
                    'message' => \App\Support\CaptchaGuard::failureMessage(),
                    'captcha_required' => true,
                ], 422);
            }

            // Aturan penting: akun TIDAK dibuat di sini. Kode OTP dikirim lebih dulu,
            // dan baris `users` baru ditulis setelah kode itu terbukti di
            // POST /api/auth/google/complete. Jadi pendaftaran yang dibatalkan (tidak
            // memasukkan OTP) tidak meninggalkan akun setengah jadi di database.
            $namaEmail = $name !== '' ? $name : (string) strtok($email, '@');

            $gagal = OtpController::kirimKode($email, 'verify', $namaEmail);
            if ($gagal !== null) {
                return $gagal;
            }

            return response()->json([
                'message' => 'Kode verifikasi dikirim ke ' . $email,
                // Token sesi sengaja kosong: belum ada akun yang bisa diakses.
                'token' => '',
                'name' => $namaEmail,
                'email' => $email,
                'new_user' => true,
                'onboarded' => false,
                'needs_otp' => true,
                // Tiket terenkripsi: dipakai untuk melanjutkan pendaftaran setelah OTP.
                'pending_token' => PendingGoogle::make([
                    'google_id' => $googleId,
                    'email' => $email,
                    'name' => $namaEmail,
                ]),
            ]);
        } else {
            // Akun lama yang dibuat lewat email: hubungkan ke Google-nya.
            // email_verified_at ikut diisi — dulu tidak, sehingga middleware
            // google.verified terus menjawab 409 dan akun lama tidak bisa dipakai
            // setelah masuk lewat Google.
            $user->forceFill([
                'google_id' => $googleId,
                'auth_provider' => $user->auth_provider ?: 'google',
                'email_verified_at' => $user->email_verified_at ?: now(),
            ])->save();
        }

        if (($user->status ?? 'active') !== 'active') {
            return response()->json(['message' => 'Akun ini sedang dinonaktifkan.'], 403);
        }

        $token = $user->createToken('android')->plainTextToken;

        // Verifikasi OTP hanya untuk pendaftaran pertama (email_verified_at kosong).
        // Akun yang sudah pernah terverifikasi langsung masuk Beranda.
        $needsOtp = $user->email_verified_at === null;

        return response()->json([
            'message' => $isNew ? 'Akun Google berhasil dibuat' : 'Login berhasil',
            'token' => $token,
            'name' => $user->name,
            'email' => $user->email,
            'new_user' => $isNew,
            'onboarded' => $user->isOnboarded(),
            'needs_otp' => $needsOtp,
        ]);
    }


    /**
     * POST /api/auth/google/complete  { pending_token, otp_token }
     *
     * Menyelesaikan pendaftaran Google: akun baru ditulis ke database HANYA setelah
     * kode OTP terbukti. Tanpa `pending_token` yang sah dan `otp_token` yang benar,
     * tidak ada baris `users` yang dibuat - jadi pendaftaran yang berhenti di tengah
     * jalan tidak meninggalkan akun di database.
     *
     * Jalur lama (sesi yang sudah terlanjur terbit sebelum aturan ini) tetap diterima:
     * kalau pengguna sudah login dan akunnya belum terverifikasi, cukup kirim otp_token.
     */
    public function completeGoogle(Request $request)
    {
        $data = $request->validate([
            'pending_token' => 'nullable|string|max:4096',
            'otp_token' => 'required|string',
        ]);

        $pending = PendingGoogle::parse($data['pending_token'] ?? null);

        if ($pending === null) {
            // Jalur lama: sesi sudah ada (dulu akun dibuat sebelum OTP).
            $user = $request->user('sanctum');
            if (! $user) {
                return response()->json([
                    'message' => 'Sesi pendaftaran tidak ditemukan atau sudah kedaluwarsa. Ulangi daftar dengan Google.',
                    'restart_required' => true,
                ], 422);
            }
            if ($user->google_id === null) {
                return response()->json(['message' => 'Akun ini bukan akun Google.'], 422);
            }
            if (! OtpController::consumeToken($user->email, 'verify', $data['otp_token'])) {
                return response()->json([
                    'message' => 'Kode verifikasi tidak sah atau sudah kedaluwarsa. Minta kode baru.',
                ], 422);
            }
            if ($user->email_verified_at === null) {
                $user->forceFill(['email_verified_at' => now()])->save();
            }

            return response()->json([
                'message' => 'Email terverifikasi',
                'token' => $user->createToken('android')->plainTextToken,
                'name' => $user->name,
                'email' => $user->email,
                'onboarded' => $user->fresh()->isOnboarded(),
                'new_user' => false,
            ]);
        }

        // Jalur baru: buktikan OTP, baru tulis akun.
        if (! OtpController::consumeToken($pending['email'], 'verify', $data['otp_token'])) {
            return response()->json([
                'message' => 'Kode verifikasi tidak sah atau sudah kedaluwarsa. Minta kode baru.',
            ], 422);
        }

        $user = User::where('google_id', $pending['google_id'])->first()
            ?: User::where('email', $pending['email'])->first();

        $isNew = false;
        if (! $user) {
            $user = User::create([
                'name' => $pending['name'] !== '' ? $pending['name'] : (string) strtok($pending['email'], '@'),
                'email' => $pending['email'],
                'google_id' => $pending['google_id'],
                'auth_provider' => 'google',
                'password' => Hash::make(Str::random(40)),
                'status' => 'active',
                'avatar' => null,
            ]);
            // OTP sudah terbukti di atas, jadi email langsung dianggap terverifikasi.
            // Lewat forceFill karena `email_verified_at` bukan kolom fillable.
            $user->forceFill(['email_verified_at' => now()])->save();
            $isNew = true;
        } else {
            $user->forceFill([
                'google_id' => $pending['google_id'],
                'auth_provider' => $user->auth_provider ?: 'google',
                'email_verified_at' => $user->email_verified_at ?: now(),
            ])->save();
        }

        if (($user->status ?? 'active') !== 'active') {
            return response()->json(['message' => 'Akun ini sedang dinonaktifkan.'], 403);
        }

        return response()->json([
            'message' => $isNew ? 'Akun Google berhasil dibuat' : 'Email terverifikasi',
            'token' => $user->createToken('android')->plainTextToken,
            'name' => $user->name,
            'email' => $user->email,
            'onboarded' => $user->fresh()->isOnboarded(),
            'new_user' => $isNew,
        ]);
    }

    /** Verifikasi ID token ke server Google (tokeninfo). Return klaim atau null. */
    private function verifyGoogleToken(string $idToken): ?array
    {
        try {
            // POST, bukan GET: ID token tidak ikut tercatat di URL (log server/proxy)
            // ketika ada gangguan jaringan.
            $response = Http::timeout(15)->asForm()->post('https://oauth2.googleapis.com/tokeninfo', [
                'id_token' => $idToken,
            ]);
        } catch (\Throwable $e) {
            // Jangan `report($e)` polos: pesan cURL memuat URL permintaan yang berisi
            // token. Cukup jenis galat dan 120 karakter pertama.
            \Illuminate\Support\Facades\Log::warning('google.verify.gagal', [
                'jenis' => $e::class,
                'pesan' => mb_substr($e->getMessage(), 0, 120),
            ]);

            return null;
        }

        if (! $response->ok()) {
            return null;
        }

        $claims = $response->json();
        $audience = (string) ($claims['aud'] ?? '');
        $allowed = array_filter([
            config('services.google.web_client_id'),
            config('services.google.android_client_id'),
        ]);

        // Fail closed: tanpa client ID di server, token Google mana pun akan diterima —
        // artinya token dari aplikasi lain bisa dipakai masuk ke akun ini. Jadi login
        // Google sengaja dimatikan sampai GOOGLE_WEB_CLIENT_ID diisi di .env.
        if (! $allowed || ! in_array($audience, $allowed, true)) {
            return null;
        }
        if (($claims['iss'] ?? '') !== 'https://accounts.google.com'
            && ($claims['iss'] ?? '') !== 'accounts.google.com') {
            return null;
        }

        return $claims;
    }


    /**
     * DELETE /api/me
     *
     * Menghapus akun beserta seluruh catatannya (hak penghapusan data pengguna).
     * Token dicabut lebih dulu supaya permintaan ini tidak bisa diulang dengan token
     * yang sama, lalu baris user dihapus; tabel anak (catatan makanan, aktivitas, berat,
     * integrasi, pesanan paket, pesan komunitas) sudah memakai cascadeOnDelete.
     */
    public function destroy(Request $request)
    {
        $user = $request->user();

        // Penghapusan akun bersifat permanen, jadi harus dikonfirmasi dengan kode
        // sekali pakai yang dikirim ke email pemilik akun (purpose=delete).
        $token = (string) $request->input('otp_token', '');
        if (! \App\Http\Controllers\Api\OtpController::consumeToken($user->email, 'delete', $token)) {
            return response()->json([
                'message' => 'Kode verifikasi tidak sah atau sudah kedaluwarsa. Minta kode baru.',
            ], 422);
        }

        $user->tokens()->delete();
        $user->delete();

        return response()->json(['message' => 'Akun dihapus']);
    }

    public function logout(Request $request)
    {
        $request->user()->currentAccessToken()?->delete();

        return response()->json(['message' => 'Logout berhasil']);
    }

    /**
     * POST /api/logout-all
     *
     * Mencabut SEMUA token akun, termasuk perangkat lain yang mungkin masih login.
     * Dipakai tombol "Keluar dari semua perangkat" di layar Profil: tanpa ini,
     * perangkat yang hilang tetap bisa memakai token lamanya sampai kedaluwarsa.
     */
    public function logoutAll(Request $request)
    {
        $user = $request->user();
        $count = $user->tokens()->count();
        $user->tokens()->delete();

        return response()->json([
            'message' => $count > 1
                ? 'Berhasil keluar dari semua perangkat (' . $count . ' sesi dicabut).'
                : 'Logout berhasil.',
            'revoked' => $count,
        ]);
    }
}
