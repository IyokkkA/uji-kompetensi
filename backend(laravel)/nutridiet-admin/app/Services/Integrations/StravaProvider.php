<?php

namespace App\Services\Integrations;

use Illuminate\Support\Facades\Http;
use RuntimeException;

class StravaProvider implements ActivityProvider
{
    public function key(): string
    {
        return 'strava';
    }

    public function label(): string
    {
        return 'Strava';
    }

    public function isConfigured(): bool
    {
        return filled(config('services.strava.client_id')) && filled(config('services.strava.client_secret'));
    }

    public function authorizeUrl(string $state): string
    {
        return 'https://www.strava.com/oauth/authorize?' . http_build_query([
            'client_id' => config('services.strava.client_id'),
            'redirect_uri' => $this->redirectUri(),
            'response_type' => 'code',
            'approval_prompt' => 'auto',
            'scope' => 'read,activity:read_all',
            'state' => $state,
        ]);
    }

    public function exchange(string $code): array
    {
        $response = Http::asForm()->timeout(20)->post('https://www.strava.com/oauth/token', [
            'client_id' => config('services.strava.client_id'),
            'client_secret' => config('services.strava.client_secret'),
            'code' => $code,
            'grant_type' => 'authorization_code',
        ]);

        if (! $response->ok()) {
            throw new RuntimeException('Strava menolak penukaran token: ' . $response->body());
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
            ->get('https://www.strava.com/api/v3/athlete');

        if (! $response->ok()) {
            throw new RuntimeException('Tidak bisa membaca profil Strava: ' . $response->status());
        }

        $athlete = $response->json();

        return [
            'name' => trim(($athlete['firstname'] ?? '') . ' ' . ($athlete['lastname'] ?? '')),
            'id' => $athlete['id'] ?? null,
            'city' => $athlete['city'] ?? null,
        ];
    }

    public function summary(string $accessToken): array
    {
        $response = Http::withToken($accessToken)->timeout(20)
            ->get('https://www.strava.com/api/v3/athlete/activities', ['per_page' => 10]);

        if (! $response->ok()) {
            throw new RuntimeException('Tidak bisa membaca aktivitas Strava: ' . $response->status());
        }

        $activities = $response->json() ?? [];

        return [
            'count' => count($activities),
            'minutes' => (int) round(array_sum(array_map(
                fn ($a) => ((int) ($a['moving_time'] ?? 0)) / 60,
                $activities
            ))),
            'latest' => $activities[0]['name'] ?? null,
        ];
    }

    private function redirectUri(): string
    {
        return config('services.strava.redirect')
            ?: url('/api/integrations/strava/callback');
    }
}
