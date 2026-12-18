<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\Integration;
use App\Services\Integrations\ActivityProvider;
use App\Services\Integrations\GoogleFitProvider;
use App\Services\Integrations\StravaProvider;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Str;
use Throwable;

/**
 * Menyambungkan akun pengguna ke platform aktivitas (Strava, Google Fit).
 *
 * Kenapa OAuth dikerjakan di server: client secret tidak boleh ada di aplikasi Android
 * (APK bisa dibongkar), dan refresh token lebih aman tersimpan di database.
 * Aplikasi hanya menerima alamat izin, lalu menampilkan status terhubung/belum.
 */
class IntegrationController extends Controller
{
    /** @var array<string, ActivityProvider> */
    private array $providers;

    public function __construct()
    {
        $this->providers = [
            'strava' => new StravaProvider(),
            'googlefit' => new GoogleFitProvider(),
        ];
    }

    /** Daftar platform + status untuk pengguna yang sedang masuk. */
    public function index(Request $request): JsonResponse
    {
        $user = $request->user();
        $connected = Integration::where('user_id', $user->id)->get()->keyBy('provider');

        $data = [];
        foreach ($this->providers as $key => $provider) {
            $row = $connected->get($key);

            $data[] = [
                'provider' => $key,
                'label' => $provider->label(),
                'configured' => $provider->isConfigured(),
                'connected' => $row?->status === 'connected',
                'account_name' => $row?->external_name,
                'last_synced_at' => $row?->last_synced_at?->toIso8601String(),
            ];
        }

        return response()->json(['success' => true, 'data' => $data]);
    }

    /** Buat tautan izin platform; aplikasi membukanya di browser. */
    public function connect(Request $request, string $providerKey): JsonResponse
    {
        $provider = $this->providers[$providerKey] ?? null;
        if ($provider === null) {
            return response()->json(['success' => false, 'message' => 'Platform tidak dikenal.'], 404);
        }

        if (! $provider->isConfigured()) {
            return response()->json([
                'success' => false,
                'message' => $provider->label() . ' belum diatur di server. '
                    . 'Isi client id/secret lewat docs/tools/set-integrations.sh.',
            ], 409);
        }

        $state = Str::random(40);

        Integration::updateOrCreate(
            ['user_id' => $request->user()->id, 'provider' => $providerKey],
            ['status' => 'pending', 'state' => $state]
        );

        return response()->json([
            'success' => true,
            'data' => [
                'authorize_url' => $provider->authorizeUrl($state),
                'state' => $state,
            ],
        ]);
    }

    /** Kembali dari platform: tukar code jadi token, simpan, lalu arahkan ke aplikasi. */
    public function callback(Request $request, string $providerKey)
    {
        $provider = $this->providers[$providerKey] ?? null;
        if ($provider === null) {
            return response('Platform tidak dikenal.', 404);
        }

        if ($request->filled('error')) {
            return view('integrations.done', [
                'ok' => false,
                'provider' => $provider->label(),
                'message' => 'Izin dibatalkan di ' . $provider->label() . '.',
            ]);
        }

        $state = (string) $request->query('state', '');
        $code = (string) $request->query('code', '');

        $row = Integration::where('provider', $providerKey)->where('state', $state)->first();
        if ($row === null || $code === '') {
            return view('integrations.done', [
                'ok' => false,
                'provider' => $provider->label(),
                'message' => 'Tautan izin tidak valid atau sudah kedaluwarsa. Coba hubungkan lagi dari aplikasi.',
            ]);
        }

        try {
            $tokens = $provider->exchange($code);
            $profile = $provider->profile($tokens['access_token']);

            $row->forceFill([
                'status' => 'connected',
                'state' => null,
                'external_name' => $profile['name'] ?: $provider->label(),
                'access_token' => $tokens['access_token'],
                'refresh_token' => $tokens['refresh_token'],
                'expires_at' => $tokens['expires_in'] ? now()->addSeconds($tokens['expires_in']) : null,
                'meta' => $profile,
            ])->save();

            return view('integrations.done', [
                'ok' => true,
                'provider' => $provider->label(),
                'message' => 'Tersambung sebagai ' . $row->external_name . '.',
            ]);
        } catch (Throwable $e) {
            $row->forceFill(['status' => 'error', 'state' => null])->save();
            report($e);

            return view('integrations.done', [
                'ok' => false,
                'provider' => $provider->label(),
                'message' => 'Gagal menyambung: ' . $e->getMessage(),
            ]);
        }
    }

    public function disconnect(Request $request, string $providerKey): JsonResponse
    {
        Integration::where('user_id', $request->user()->id)
            ->where('provider', $providerKey)
            ->delete();

        return response()->json(['success' => true, 'message' => 'Sambungan diputus.']);
    }

    /** Ambil ringkasan aktivitas terbaru dari platform (dipakai tombol "Sinkronkan"). */
    public function sync(Request $request, string $providerKey): JsonResponse
    {
        $provider = $this->providers[$providerKey] ?? null;
        $row = Integration::where('user_id', $request->user()->id)
            ->where('provider', $providerKey)
            ->first();

        if ($provider === null || $row === null || $row->status !== 'connected') {
            return response()->json(['success' => false, 'message' => 'Belum tersambung.'], 409);
        }

        try {
            $summary = $provider->summary($row->access_token);
            $row->forceFill(['last_synced_at' => now(), 'meta' => array_merge($row->meta ?? [], ['last_summary' => $summary])])->save();

            return response()->json(['success' => true, 'data' => $summary]);
        } catch (Throwable $e) {
            report($e);

            return response()->json(['success' => false, 'message' => $e->getMessage()], 502);
        }
    }
}
