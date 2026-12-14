<?php

namespace App\Support;

use Illuminate\Support\Facades\Http;
use Illuminate\Support\Facades\Log;

/**
 * Google reCAPTCHA v2 (opsional).
 *
 * Kalau `RECAPTCHA_SECRET_KEY` diisi, pendaftaran memakai token reCAPTCHA yang
 * diverifikasi langsung ke Google. Kalau kosong, aplikasi memakai CAPTCHA puzzle
 * buatan server sendiri (`App\Support\Captcha`) yang tetap jalan tanpa internet.
 *
 * Kenapa opsional: reCAPTCHA hanya bisa menggambar widget-nya kalau halaman dimuat dari
 * domain yang didaftarkan di konsol Google. Saat demo lokal, aplikasi memuat halaman dari
 * `127.0.0.1` (lewat adb reverse) yang tidak mungkin didaftarkan, jadi puzzle tetap
 * dipakai sebagai jalur utama. reCAPTCHA berguna begitu server punya domain publik.
 */
class Recaptcha
{
    /**
     * Aktif kalau kuncinya diisi. Pemilihan penyedia CAPTCHA ada di satu tempat:
     * `App\Support\CaptchaGuard` (`CAPTCHA_MODE`).
     */
    public static function isConfigured(): bool
    {
        return filled(config('services.recaptcha.secret_key'))
            && filled(config('services.recaptcha.site_key'));
    }

    /** Site key memang publik (dipakai halaman/WebView untuk menggambar widget). */
    public static function siteKey(): ?string
    {
        $key = config('services.recaptcha.site_key');

        return filled($key) ? (string) $key : null;
    }

    public static function secretKey(): string
    {
        return (string) config('services.recaptcha.secret_key');
    }

    /**
     * Verifikasi token ke Google.
     *
     * Google membalas `{"success":true}` untuk token yang sah; kode galatnya
     * (`invalid-input-secret`, `timeout-or-duplicate`, ...) dicatat supaya kesalahan
     * konfigurasi cepat terlihat di log.
     */
    public static function verify(?string $token, ?string $ip = null): bool
    {
        if (! self::isConfigured() || ! is_string($token) || trim($token) === '') {
            return false;
        }

        try {
            $response = Http::asForm()
                ->timeout(15)
                ->post('https://www.google.com/recaptcha/api/siteverify', array_filter([
                    'secret' => self::secretKey(),
                    'response' => trim($token),
                    'remoteip' => $ip,
                ]));
        } catch (\Throwable $e) {
            Log::warning('recaptcha.tidak-terhubung: ' . mb_substr($e->getMessage(), 0, 120));

            return false;
        }

        $json = $response->json();
        if (! is_array($json)) {
            return false;
        }

        if (($json['success'] ?? false) === true) {
            return true;
        }

        Log::info('recaptcha.gagal', [
            'kode' => $json['error-codes'] ?? null,
        ]);

        return false;
    }
}
