<?php

namespace App\Support;

use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Str;

/**
 * Tiket bukti "manusia sudah lolos Turnstile".
 *
 * Alur: halaman widget di browser memverifikasi token ke Cloudflare, lalu server
 * menerbitkan tiket acak (disimpan di cache, 10 menit, sekali pakai). Aplikasi
 * mengirim tiket itu saat meminta kode OTP atau saat mendaftar dengan Google,
 * jadi aplikasi tidak pernah bisa mengaku "sudah captcha" tanpa melewati widget.
 */
class CaptchaTicket
{
    public const TTL_SECONDS = 600;

    public static function issue(): string
    {
        $ticket = Str::random(40);
        Cache::put(self::key($ticket), '1', self::TTL_SECONDS);

        return $ticket;
    }

    /** Sekali pakai: tiket langsung dihapus dari cache saat diperiksa. */
    public static function consume(?string $ticket): bool
    {
        if (! is_string($ticket) || trim($ticket) === '') {
            return false;
        }

        return Cache::pull(self::key(trim($ticket))) !== null;
    }

    private static function key(string $ticket): string
    {
        return 'captcha-ticket:' . $ticket;
    }
}
