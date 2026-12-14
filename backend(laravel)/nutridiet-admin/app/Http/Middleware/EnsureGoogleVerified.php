<?php

namespace App\Http\Middleware;

use Closure;
use Illuminate\Http\Request;
use Symfony\Component\HttpFoundation\Response;

/**
 * Akun yang dibuat lewat "Masuk dengan Google" harus menyelesaikan verifikasi OTP sekali
 * sebelum bisa memakai API. Tanpa ini, token yang dikeluarkan sebelum verifikasi masih
 * bisa dipakai untuk menulis catatan — padahal alurnya belum selesai.
 *
 * Aplikasi memakai `needs_otp` pada jawaban 409 untuk membuka layar verifikasi.
 */
class EnsureGoogleVerified
{
    public function handle(Request $request, Closure $next): Response
    {
        $user = $request->user();

        if ($user && $user->google_id !== null && $user->email_verified_at === null) {
            return response()->json([
                'message' => 'Verifikasi email dulu untuk mengaktifkan akun Google ini.',
                'needs_otp' => true,
            ], 409);
        }

        return $next($request);
    }
}
