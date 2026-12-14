<?php

namespace App\Support;

use Illuminate\Support\Facades\Cache;
use Illuminate\Support\Str;

/**
 * CAPTCHA puzzle (geser) untuk pendaftaran akun.
 *
 * Server membuat gambar latar dengan satu lubang, lalu memotong bagian itu menjadi
 * "potongan" (piece). Aplikasi menampilkan keduanya; pengguna menggeser potongan ke
 * lubang. Jawaban yang dikirim adalah **posisi geser dalam persen (0-100)**, bukan
 * gambar, sehingga tidak bergantung pada ukuran layar.
 *
 * Kenapa bukan reCAPTCHA/hCaptcha: aplikasi harus tetap bisa dipakai saat PC hanya
 * terhubung ke HP lewat `adb reverse` (tanpa internet) dan tanpa kunci pihak ketiga.
 *
 *   - posisi target disimpan di cache server, tidak pernah dikirim ke aplikasi;
 *   - token sekali pakai, kedaluwarsa 5 menit;
 *   - toleransi ±5% supaya manusia tidak dihukum karena ketelitian piksel.
 */
class Captcha
{
    /** Umur token (detik). */
    public const TTL = 300;

    /** Lebar/tinggi gambar latar (piksel). */
    private const WIDTH = 300;
    private const HEIGHT = 120;

    /** Ukuran sisi potongan puzzle. */
    private const PIECE = 46;

    /** Selisih maksimum yang masih diterima (persen dari lintasan geser). */
    public const TOLERANCE = 5.0;

    /**
     * Membuat puzzle baru.
     *
     * @return array{token: string, bg: string, piece: string, width: int, height: int,
     *               piece_size: int, gap_top: int, tolerance: int, expires_in: int}
     *               `bg` & `piece` berupa data URI PNG.
     */
    public static function issue(): array
    {
        $image = self::background(self::WIDTH, self::HEIGHT);

        $gapX = random_int(14, self::WIDTH - self::PIECE - 14);
        $gapTop = random_int(18, self::HEIGHT - self::PIECE - 18);

        // Potongan diambil dari latar SEBELUM lubang dibuat, jadi bentuknya menyambung.
        $piece = imagecreatetruecolor(self::PIECE, self::PIECE);
        imagecopy($piece, $image, 0, 0, $gapX, $gapTop, self::PIECE, self::PIECE);
        self::addNotch($piece);

        // Lubang + garis tepi di latar.
        // alpha 0 = pekat, 127 = BENING. Nilai tinggi membuat lubang terlihat seperti
        // bagian yang "dipotong", bukan blok hitam yang menutupi gambar.
        $hole = imagecolorallocatealpha($image, 16, 24, 40, 96);
        imagefilledrectangle(
            $image,
            $gapX, $gapTop,
            $gapX + self::PIECE, $gapTop + self::PIECE,
            $hole
        );
        $edge = imagecolorallocatealpha($image, 255, 255, 255, 35);
        imagerectangle($image, $gapX, $gapTop, $gapX + self::PIECE, $gapTop + self::PIECE, $edge);

        // Target dalam persen lintasan geser: 0% = paling kiri, 100% = paling kanan.
        $travel = self::WIDTH - self::PIECE;
        $target = round($gapX / $travel * 100, 2);

        $token = \Illuminate\Support\Str::random(40);
        Cache::put(self::key($token), (string) $target, self::TTL);

        return [
            'token' => $token,
            'bg' => self::dataUri($image),
            'piece' => self::dataUri($piece),
            'width' => self::WIDTH,
            'height' => self::HEIGHT,
            'piece_size' => self::PIECE,
            'gap_top' => $gapTop,
            'tolerance' => (int) self::TOLERANCE,
            'expires_in' => self::TTL,
        ];
    }

    /**
     * Memeriksa posisi geser. Token hangus setelah dipakai (sekali pakai).
     *
     * @param  string|null  $answer  posisi geser dalam persen, mis. "63.5"
     */
    /** Apakah token ini masih menunggu dijawab (belum dipakai)? */
    public static function pending(?string $token): bool
    {
        return is_string($token) && $token !== '' && Cache::has(self::key($token));
    }

    public static function verify(?string $token, ?string $answer): bool
    {
        if (! is_string($token) || $token === '' || ! is_string($answer) || trim($answer) === '') {
            return false;
        }

        if (! is_numeric(trim($answer))) {
            return false;
        }

        $target = Cache::pull(self::key($token));
        if (! is_numeric($target)) {
            return false;
        }

        return abs((float) trim($answer) - (float) $target) <= self::TOLERANCE;
    }

    private static function key(string $token): string
    {
        return 'captcha:' . $token;
    }

    /** Latar acak (gradien + bentuk) supaya potongannya jelas terlihat. */
    private static function background(int $width, int $height)
    {
        $image = imagecreatetruecolor($width, $height);

        // Gradien dasar.
        for ($x = 0; $x < $width; $x++) {
            $t = $x / $width;
            $color = imagecolorallocate(
                $image,
                (int) (32 + 60 * $t),
                (int) (110 + 70 * $t),
                (int) (170 + 55 * $t)
            );
            imageline($image, $x, 0, $x, $height, $color);
        }

        // Bentuk pengganggu supaya tidak bisa ditebak dari warna rata.
        for ($i = 0; $i < 26; $i++) {
            $color = imagecolorallocatealpha(
                $image,
                random_int(0, 255),
                random_int(0, 255),
                random_int(0, 255),
                random_int(40, 100)
            );
            $shape = random_int(0, 1);
            if ($shape === 0) {
                imagefilledellipse(
                    $image,
                    random_int(0, $width),
                    random_int(0, $height),
                    random_int(10, 70),
                    random_int(10, 70),
                    $color
                );
            } else {
                imagefilledrectangle(
                    $image,
                    random_int(0, $width - 40),
                    random_int(0, $height - 30),
                    random_int(40, $width),
                    random_int(30, $height),
                    $color
                );
            }
        }

        return $image;
    }

    /** Tonjolan kecil di atas potongan, ciri khas puzzle. */
    private static function addNotch($piece): void
    {
        $glow = imagecolorallocatealpha($piece, 255, 255, 255, 100);
        imagefilledellipse($piece, (int) (self::PIECE / 2), 4, 16, 12, $glow);
        $edge = imagecolorallocatealpha($piece, 255, 255, 255, 60);
        imagerectangle($piece, 0, 0, self::PIECE - 1, self::PIECE - 1, $edge);
    }

    private static function dataUri($image): string
    {
        ob_start();
        imagepng($image);
        $png = (string) ob_get_clean();
        imagedestroy($image);

        return 'data:image/png;base64,' . base64_encode($png);
    }
}
