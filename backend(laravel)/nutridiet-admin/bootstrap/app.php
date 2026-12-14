<?php

use App\Http\Middleware\CompressResponse;
use App\Http\Middleware\EnsureIsAdmin;
use Illuminate\Foundation\Application;
use Illuminate\Auth\AuthenticationException;
use Illuminate\Foundation\Configuration\Exceptions;
use Illuminate\Foundation\Configuration\Middleware;

return Application::configure(basePath: dirname(__DIR__))
    ->withRouting(
        web: __DIR__.'/../routes/web.php',
        api: __DIR__.'/../routes/api.php',
        health: '/up',
    )
    ->withMiddleware(function (Middleware $middleware): void {
        $middleware->alias([
            'admin' => EnsureIsAdmin::class,
            'google.verified' => \App\Http\Middleware\EnsureGoogleVerified::class,
        ]);

        // gzip untuk HTML/JSON: halaman daftar admin turun dari ~50 KB ke ~8 KB.
        $middleware->append(CompressResponse::class);
    })
    ->withExceptions(function (Exceptions $exceptions): void {
        // Permintaan API tanpa token harus dijawab 401 JSON, bukan HTML 500
        // "Route [login] not defined" yang membingungkan aplikasi Android.
        // "Too Many Attempts." dari Laravel diganti pesan Indonesia supaya pengguna
        // tahu harus menunggu, bukan mengira aplikasinya rusak.
        $exceptions->render(function (\Illuminate\Http\Exceptions\ThrottleRequestsException $e, $request) {
            if ($request->is('api/*')) {
                $detik = (int) ($e->getHeaders()['Retry-After'] ?? 60);

                return response()->json([
                    'message' => 'Terlalu banyak percobaan. Tunggu ' . max(1, $detik) . ' detik lalu coba lagi.',
                ], 429);
            }
        });

        $exceptions->render(function (AuthenticationException $e, $request) {
            if ($request->is('api/*')) {
                return response()->json(['message' => 'Sesi berakhir. Silakan masuk lagi.'], 401);
            }
        });
    })->create();
