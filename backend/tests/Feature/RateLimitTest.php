<?php

namespace Tests\Feature;

use Illuminate\Foundation\Testing\RefreshDatabase;
use Tests\TestCase;

/**
 * Batas laju (throttle) pada endpoint tanpa token.
 *
 * Yang dijaga:
 *  - satu alur pendaftaran Google (auth/google gagal captcha -> auth/google lagi ->
 *    otp/verify -> auth/google/complete) tidak boleh kena "Too Many Attempts";
 *  - penebakan sandi di /api/login tetap dibatasi;
 *  - pesan 429 berbahasa Indonesia, bukan "Too Many Attempts.".
 */
class RateLimitTest extends TestCase
{
    use RefreshDatabase;

    public function test_alur_pendaftaran_google_tidak_kena_batas_laju(): void
    {
        // 6 permintaan berturut-turut: dulu batasnya 5/menit sehingga percobaan ke-6
        // sudah 429 di tengah alur pendaftaran.
        for ($i = 1; $i <= 6; $i++) {
            $response = $this->postJson('/api/auth/google', []);

            $this->assertNotSame(
                429,
                $response->status(),
                "Permintaan ke-$i seharusnya belum kena batas laju."
            );
        }
    }

    public function test_login_dibatasi_dan_pesannya_bahasa_indonesia(): void
    {
        $statuses = [];

        for ($i = 1; $i <= 11; $i++) {
            $response = $this->postJson('/api/login', [
                'email' => 'tidak.ada@example.test',
                'password' => 'salah',
            ]);
            $statuses[] = $response->status();

            if ($response->status() === 429) {
                $this->assertStringContainsString(
                    'Terlalu banyak percobaan',
                    (string) $response->json('message')
                );

                return;
            }
        }

        $this->fail('Setelah 11 percobaan login, permintaan seharusnya dibatasi: ' . implode(',', $statuses));
    }
}
