<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Mail\OtpMail;
use App\Models\OtpCode;
use App\Models\User;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Hash;
use Illuminate\Support\Facades\Mail;
use Illuminate\Support\Str;

/**
 * Kode verifikasi (OTP) untuk pendaftaran dan atur ulang kata sandi.
 *
 * Kode dibuat di server, disimpan sebagai hash, berlaku 5 menit, maksimal 5 percobaan,
 * dan hanya bisa dipakai sekali. Setelah kode benar, server mengeluarkan `otp_token`
 * yang dipakai untuk menyelesaikan pendaftaran / penggantian kata sandi.
 */
class OtpController extends Controller
{
    private const TTL_MINUTES = 5;
    private const MAX_ATTEMPTS = 5;

    /** Jendela kirim ulang: setelah captcha lolos sekali, kirim ulang tidak perlu captcha. */
    private const RESEND_WINDOW_MINUTES = 5;

    /** Batas total pengiriman per email dalam 10 menit, supaya tidak jadi alat spam. */
    private const MAX_SENDS_PER_10_MINUTES = 3;

    /** POST /api/otp/request  { email, purpose } */
    public function request(Request $request)
    {
        $data = $request->validate([
            'email' => 'required|email',
            'purpose' => 'required|in:register,reset,profile,verify,delete',
            // CAPTCHA untuk pendaftaran: jawaban puzzle atau token reCAPTCHA.
            'captcha_token' => 'nullable|string|max:64',
            'captcha_answer' => 'nullable|string|max:12',
            'recaptcha_token' => 'nullable|string|max:4096',
            // Tiket bukti Turnstile (mode turnstile).
            'captcha_ticket' => 'nullable|string|max:64',
            // Tiket pendaftaran Google yang belum terverifikasi (akun belum dibuat).
            'pending_token' => 'nullable|string|max:4096',
        ]);

        // CAPTCHA diperiksa paling awal: kalau tidak lolos, tidak ada email OTP yang
        // dikirim dan tidak ada info "email sudah terdaftar" yang bisa ditebak bot.
        // Ini yang memastikan pengirim kode verifikasi benar-benar manusia. Kirim ulang
        // dalam 5 menit setelah captcha lolos tidak perlu captcha baru (tetap dibatasi
        // 3 pengiriman per 10 menit supaya tidak bisa dipakai membanjiri email).
        if ($data['purpose'] === 'register' && ! $this->bolehKirimUlangTanpaCaptcha($data['email'])) {
            if (! \App\Support\CaptchaGuard::passes($request)) {
                return response()->json([
                    'message' => \App\Support\CaptchaGuard::failureMessage(),
                    'captcha_required' => true,
                ], 422);
            }
        }

        $user = User::where('email', $data['email'])->first();

        if ($data['purpose'] === 'register' && $user) {
            return response()->json(['message' => 'Email ini sudah terdaftar. Silakan masuk.'], 422);
        }
        if (in_array($data['purpose'], ['verify', 'delete'], true) && ! $user) {
            // Pendaftaran Google yang belum selesai: akun sengaja BELUM dibuat di database.
            // Jadi tiket pending (terenkripsi server, bukti captcha sudah lolos) dipakai
            // sebagai izin mengirim kode ulang ke email tersebut.
            $pending = \App\Support\PendingGoogle::parse($request->input('pending_token'));
            $boleh = $data['purpose'] === 'verify'
                && $pending !== null
                && $pending['email'] === strtolower($data['email']);

            if (! $boleh) {
                return response()->json(['message' => 'Akun tidak ditemukan. Masuk dengan Google lagi.'], 404);
            }
        }
        if ($data['purpose'] === 'reset' && ! $user) {
            // Jangan bocorkan apakah email terdaftar atau tidak.
            return response()->json(['message' => 'Kode dikirim jika email terdaftar.'], 200);
        }

        $gagal = self::kirimKode($data['email'], $data['purpose'], $user?->name);
        if ($gagal !== null) {
            return $gagal;
        }

        return response()->json([
            'message' => 'Kode verifikasi dikirim ke ' . $data['email'],
            'expires_in' => self::TTL_MINUTES * 60,
        ]);
    }

    /**
     * Membuat kode OTP lalu mengirimkannya lewat email.
     *
     * Dipakai dua jalur: permintaan biasa (`POST /api/otp/request`) dan pendaftaran
     * Google, yang mengirim kode sebelum akunnya dibuat.
     *
     * @return \Illuminate\Http\JsonResponse|null Null kalau kode terkirim, respons galat kalau gagal.
     */
    public static function kirimKode(string $email, string $purpose, ?string $name = null): ?\Illuminate\Http\JsonResponse
    {
        $code = (string) random_int(100000, 999999);

        $otp = OtpCode::create([
            'email' => $email,
            'purpose' => $purpose,
            'code_hash' => Hash::make($code),
            'expires_at' => now()->addMinutes(self::TTL_MINUTES),
        ]);

        // Kode OTP hanya dicatat kalau OTP_LOG_CODE=true diminta eksplisit.
        // Menyimpan kode verifikasi sebagai teks biasa di log = membocorkan kunci
        // sementara akun, jadi default-nya mati.
        if (config('app.otp_log_code')) {
            \Log::warning('Kode OTP untuk ' . $email . ' (' . $purpose . '): ' . $code);
        }

        // Kalau pengiriman email gagal (SMTP belum diatur / kredensial salah), jangan
        // membohongi pengguna dengan pesan "kode dikirim". Hapus kode dan laporkan.
        try {
            Mail::to($email)->send(
                new OtpMail(
                    $code,
                    $purpose,
                    $name ?: 'Sahabat Nutridiet',
                    $email
                )
            );
        } catch (\Throwable $e) {
            $otp->delete();
            report($e);

            return response()->json([
                'message' => 'Email verifikasi gagal dikirim. Periksa pengaturan email server.',
                'reason' => config('app.debug') ? $e->getMessage() : null,
            ], 502);
        }

        return null;
    }

    /**
     * Kirim ulang kode tidak perlu captcha lagi, asalkan captcha sudah lolos pada
     * pengiriman pertama dan jumlah pengiriman masih di bawah batas.
     */
    private function bolehKirimUlangTanpaCaptcha(string $email): bool
    {
        $sudahPernah = OtpCode::where('email', $email)
            ->where('purpose', 'register')
            ->where('created_at', '>=', now()->subMinutes(self::RESEND_WINDOW_MINUTES))
            ->exists();

        if (! $sudahPernah) {
            return false;
        }

        $terkirim = OtpCode::where('email', $email)
            ->where('purpose', 'register')
            ->where('created_at', '>=', now()->subMinutes(10))
            ->count();

        return $terkirim < self::MAX_SENDS_PER_10_MINUTES;
    }

    /** POST /api/otp/verify  { email, code, purpose } */
    public function verify(Request $request)
    {
        $data = $request->validate([
            'email' => 'required|email',
            'code' => 'required|string|size:6',
            'purpose' => 'required|in:register,reset,profile,verify,delete',
        ]);

        $otp = OtpCode::where('email', $data['email'])
            ->where('purpose', $data['purpose'])
            ->whereNull('consumed_at')
            ->latest('id')
            ->first();

        if (! $otp || $otp->isExpired()) {
            return response()->json(['message' => 'Kode sudah kedaluwarsa. Minta kode baru.'], 422);
        }
        if ($otp->attempts >= self::MAX_ATTEMPTS) {
            return response()->json(['message' => 'Terlalu banyak percobaan. Minta kode baru.'], 429);
        }

        if (! Hash::check($data['code'], $otp->code_hash)) {
            $otp->increment('attempts');
            return response()->json(['message' => 'Kode tidak cocok. Periksa lagi.'], 422);
        }

        $token = Str::random(48);
        $otp->update([
            'consumed_at' => now(),
            'token_hash' => hash('sha256', $token),
        ]);

        return response()->json([
            'message' => 'Kode terverifikasi',
            'otp_token' => $token,
        ]);
    }

    /** Memastikan token dari /otp/verify milik email tersebut dan belum terpakai. */
    public static function consumeToken(string $email, string $purpose, ?string $token): bool
    {
        if (! $token) {
            return false;
        }

        $otp = OtpCode::where('email', $email)
            ->where('purpose', $purpose)
            ->where('token_hash', hash('sha256', $token))
            ->whereNotNull('consumed_at')
            ->where('expires_at', '>=', now()->subMinutes(15))
            ->latest('id')
            ->first();

        return $otp !== null;
    }
}
