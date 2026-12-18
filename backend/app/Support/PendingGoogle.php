<?php

namespace App\Support;

use Illuminate\Support\Facades\Crypt;

/**
 * Tiket pendaftaran Google yang belum terverifikasi.
 *
 * Selama email belum dibuktikan lewat kode OTP, akun **tidak** dibuat di database.
 * Yang disimpan sementara hanyalah tiket terenkripsi (ditandatangani Laravel lewat
 * `Crypt`), berisi klaim Google + waktu kedaluwarsa. Tiket ini tidak bisa dipalsukan
 * karena butuh APP_KEY di server, dan tidak berisi kata sandi apa pun.
 */
class PendingGoogle
{
    /** Berlaku 15 menit - cukup untuk mengetik kode OTP yang berlaku 5 menit. */
    public const TTL_MINUTES = 15;

    /** @param array{google_id: string, email: string, name: string} $claims */
    public static function make(array $claims): string
    {
        return Crypt::encryptString(json_encode([
            'google_id' => (string) $claims['google_id'],
            'email' => strtolower((string) $claims['email']),
            'name' => (string) $claims['name'],
            'exp' => now()->addMinutes(self::TTL_MINUTES)->getTimestamp(),
        ]));
    }

    /**
     * @return array{google_id: string, email: string, name: string}|null
     *         Null kalau tiket rusak, dipalsukan, atau kedaluwarsa.
     */
    public static function parse(?string $token): ?array
    {
        if (! is_string($token) || trim($token) === '') {
            return null;
        }

        try {
            $payload = json_decode(Crypt::decryptString(trim($token)), true);
        } catch (\Throwable $e) {
            return null;
        }

        if (! is_array($payload)) {
            return null;
        }

        $email = strtolower((string) ($payload['email'] ?? ''));
        $googleId = (string) ($payload['google_id'] ?? '');
        $exp = (int) ($payload['exp'] ?? 0);

        if ($email === '' || $googleId === '' || $exp < now()->getTimestamp()) {
            return null;
        }

        return [
            'google_id' => $googleId,
            'email' => $email,
            'name' => (string) ($payload['name'] ?? ''),
        ];
    }
}
