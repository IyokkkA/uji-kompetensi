<?php

namespace App\Services\Integrations;

use Illuminate\Support\Facades\Http;
use RuntimeException;

/**
 * Google Fit lewat REST API resmi Google.
 *
 * Catatan penting: Google sedang mengganti Google Fit dengan **Health Connect**
 * (penyimpanan data kesehatan di dalam HP). Untuk aplikasi baru, Health Connect
 * adalah jalur yang dianjurkan; integrasi REST di bawah tetap dipakai karena
 * akun Google Fit pengguna lama masih menyimpan riwayat langkahnya.
 */
class GoogleFitProvider implements ActivityProvider
{
    public function key(): string
    {
        return 'googlefit';
    }

    public function label(): string
    {
        return 'Google Fit';
    }

    public function isConfigured(): bool
    {
        return filled(config('services.googlefit.client_id')) && filled(config('services.googlefit.client_secret'));
    }

    public function authorizeUrl(string $state): string
    {
        return 'https://accounts.google.com/o/oauth2/v2/auth?' . http_build_query([
            'client_id' => config('services.googlefit.client_id'),
            'redirect_uri' => $this->redirectUri(),
            'response_type' => 'code',
            'scope' => implode(' ', [
                'https://www.googleapis.com/auth/fitness.activity.read',
                'https://www.googleapis.com/auth/userinfo.profile',
            ]),
            'access_type' => 'offline',
            'prompt' => 'consent',
            'state' => $state,
        ]);
    }

    public function exchange(string $code): array
    {
        $response = Http::asForm()->timeout(20)->post('https://oauth2.googleapis.com/token', [
            'client_id' => config('services.googlefit.client_id'),
            'client_secret' => config('services.googlefit.client_secret'),
            'code' => $code,
            'grant_type' => 'authorization_code',
            'redirect_uri' => $this->redirectUri(),
        ]);

        if (! $response->ok()) {
            throw new RuntimeException('Google menolak penukaran token: ' . $response->body());
        }

        $data = $response->json();

        return [
            'access_token' => (string) ($data['access_token'] ?? ''),
            'refresh_token' => $data['refresh_token'] ?? null,
            'expires_in' => isset($data['expires_in']) ? (int) $data['expires_in'] : null,
        ];
    }

    public function profile(string $accessToken): array
    {
        $response = Http::withToken($accessToken)->timeout(20)
            ->get('https://www.googleapis.com/oauth2/v3/userinfo');

        if (! $response->ok()) {
            throw new RuntimeException('Tidak bisa membaca profil Google: ' . $response->status());
        }

        $user = $response->json();

        return [
            'name' => $user['name'] ?? ($user['email'] ?? 'Akun Google'),
            'id' => $user['sub'] ?? null,
            'email' => $user['email'] ?? null,
        ];
    }

    public function summary(string $accessToken): array
    {
        $now = (int) (microtime(true) * 1000);

        $response = Http::withToken($accessToken)->timeout(20)
            ->post('https://www.googleapis.com/fitness/v1/users/me/dataset:aggregate', [
                'aggregateBy' => [[
                    'dataTypeName' => 'com.google.step_count.delta',
                ]],
                'bucketByTime' => ['durationMillis' => 86_400_000],
                'startTimeMillis' => $now - 7 * 86_400_000,
                'endTimeMillis' => $now,
            ]);

        if (! $response->ok()) {
            throw new RuntimeException('Tidak bisa membaca langkah Google Fit: ' . $response->status());
        }

        $steps = 0;
        foreach ($response->json('bucket', []) as $bucket) {
            foreach ($bucket['dataset'][0]['point'] ?? [] as $point) {
                $steps += (int) ($point['value'][0]['intVal'] ?? 0);
            }
        }

        return [
            'count' => count($response->json('bucket', [])),
            'steps_7_days' => $steps,
            'latest' => $steps > 0 ? 'Langkah 7 hari terakhir' : null,
        ];
    }

    private function redirectUri(): string
    {
        return config('services.googlefit.redirect')
            ?: url('/api/integrations/googlefit/callback');
    }
}
