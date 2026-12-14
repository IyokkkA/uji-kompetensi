<?php

namespace App\Support;

use Illuminate\Support\Facades\Http;
use Illuminate\Support\Facades\Log;

/**
 * Cloudflare Turnstile.
 *
 * Widget-nya berupa halaman web (dimuat di browser HP), lalu token yang dihasilkan
 * diverifikasi di server ke Cloudflare. Kalau lolos, server menerbitkan satu "tiket"
 * (lihat `CaptchaTicket`) yang dipakai aplikasi sebagai bukti bahwa manusia sudah lolos
 * verifikasi saat meminta kode OTP / mendaftar dengan Google.
 *
 * Secret key hanya ada di `.env` server, tidak pernah dikirim ke aplikasi.
 */
class Turnstile
{
    private const VERIFY_URL = 'https://challenges.cloudflare.com/turnstile/v0/siteverify';

    public static function isConfigured(): bool
    {
        return filled(config('services.turnstile.site_key'))
            && filled(config('services.turnstile.secret_key'));
    }

    /** Site key memang publik: dipakai halaman widget. */
    public static function siteKey(): ?string
    {
        $key = config('services.turnstile.site_key');

        return filled($key) ? (string) $key : null;
    }

    /**
     * Verifikasi token dari widget Cloudflare.
     *
     * `success` hanya true kalau token asli, belum dipakai, dan belum kedaluwarsa
     * (token Turnstile berlaku 300 detik dan sekali pakai).
     */
    public static function verify(?string $token, ?string $ip = null): bool
    {
        if (! self::isConfigured() || ! is_string($token) || trim($token) === '') {
            return false;
        }

        try {
            $response = Http::asForm()->timeout(15)->post(self::VERIFY_URL, array_filter([
                'secret' => (string) config('services.turnstile.secret_key'),
                'response' => trim($token),
                'remoteip' => $ip,
            ]));
        } catch (\Throwable $e) {
            Log::warning('turnstile.tidak-terhubung: ' . mb_substr($e->getMessage(), 0, 120));

            return false;
        }

        $json = $response->json();
        if (! is_array($json)) {
            return false;
        }

        if (($json['success'] ?? false) === true) {
            return true;
        }

        Log::info('turnstile.gagal', ['kode' => $json['error-codes'] ?? null]);

        return false;
    }
}
