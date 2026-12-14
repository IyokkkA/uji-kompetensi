<?php

namespace App\Support;

use Illuminate\Http\Request;

/**
 * Satu pintu untuk memeriksa CAPTCHA, apa pun penyedianya.
 *
 * Mode dipilih lewat `CAPTCHA_MODE` di `.env`:
 *   - `puzzle`    : CAPTCHA bawaan (geser potongan), jalan tanpa internet. Bawaan.
 *   - `turnstile` : Cloudflare Turnstile. Butuh internet + domain terdaftar.
 *   - `recaptcha` : Google reCAPTCHA. Butuh internet + domain terdaftar.
 *
 * Semua mode menghasilkan pemeriksaan yang sama kuatnya: server yang memutuskan,
 * aplikasi hanya mengirim bukti.
 */
class CaptchaGuard
{
    public static function mode(): string
    {
        $mode = strtolower(trim((string) config('services.captcha.mode', 'puzzle')));

        if ($mode === 'turnstile' && ! Turnstile::isConfigured()) {
            return 'puzzle';
        }
        if ($mode === 'recaptcha' && ! Recaptcha::isConfigured()) {
            return 'puzzle';
        }

        return in_array($mode, ['puzzle', 'turnstile', 'recaptcha'], true) ? $mode : 'puzzle';
    }

    /**
     * Apakah permintaan ini membawa bukti CAPTCHA yang sah?
     *
     * Perhatikan: pemeriksaan bisa "memakai" bukti (token/tiket sekali pakai), jadi
     * jangan memanggilnya dua kali untuk satu permintaan.
     */
    public static function passes(Request $request): bool
    {
        return match (self::mode()) {
            'turnstile' => CaptchaTicket::consume($request->input('captcha_ticket')),
            'recaptcha' => Recaptcha::verify($request->input('recaptcha_token'), $request->ip()),
            default => Captcha::verify(
                $request->input('captcha_token'),
                $request->input('captcha_answer')
            ),
        };
    }

    /** Pesan galat yang sesuai dengan mode yang sedang aktif. */
    public static function failureMessage(): string
    {
        return match (self::mode()) {
            'turnstile' => 'Verifikasi keamanan Cloudflare belum selesai. Selesaikan verifikasinya lalu coba lagi.',
            'recaptcha' => 'Verifikasi reCAPTCHA gagal. Selesaikan verifikasi lalu coba lagi.',
            default => 'Verifikasi captcha gagal. Geser potongan ke lubangnya, lalu coba lagi.',
        };
    }
}
