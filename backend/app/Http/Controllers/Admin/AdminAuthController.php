<?php

namespace App\Http\Controllers\Admin;

use App\Http\Controllers\Controller;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Auth;
use Illuminate\Support\Facades\RateLimiter;
use Illuminate\Support\Str;

class AdminAuthController extends Controller
{
    /** Maksimal percobaan login per email+IP sebelum ditahan sementara. */
    private const MAX_ATTEMPTS = 5;
    private const DECAY_SECONDS = 60;

    public function showLogin()
    {
        if (Auth::check() && Auth::user()->is_admin) {
            return redirect('/admin');
        }

        return view('admin.login');
    }

    public function login(Request $request)
    {
        $cred = $request->validate([
            'email' => 'required|email',
            'password' => 'required|string',
        ]);

        // Panel admin adalah pintu masuk ke seluruh data pengguna. Tanpa pembatas,
        // tebakan kata sandi bisa dilakukan ribuan kali per menit. Kuncinya per
        // email+IP supaya satu IP tidak bisa menebak banyak akun sekaligus.
        $throttleKey = 'admin-login:' . Str::lower($cred['email']) . '|' . $request->ip();
        if (RateLimiter::tooManyAttempts($throttleKey, self::MAX_ATTEMPTS)) {
            $seconds = RateLimiter::availableIn($throttleKey);

            return back()
                ->with('error', "Terlalu banyak percobaan login. Coba lagi dalam {$seconds} detik.")
                ->withInput();
        }

        if (Auth::attempt($cred, $request->boolean('remember'))) {
            if (! Auth::user()->is_admin) {
                Auth::logout();
                RateLimiter::hit($throttleKey, self::DECAY_SECONDS);

                return back()->with('error', 'Akun ini bukan admin.')->withInput();
            }
            RateLimiter::clear($throttleKey);
            $request->session()->regenerate();

            return redirect('/admin')->with('success', 'Selamat datang kembali, Admin!');
        }

        RateLimiter::hit($throttleKey, self::DECAY_SECONDS);
        $left = self::MAX_ATTEMPTS - RateLimiter::attempts($throttleKey);

        return back()
            ->with('error', 'Email atau password salah.' . ($left > 0 ? " Sisa {$left} percobaan." : ''))
            ->withInput();
    }

    public function logout(Request $request)
    {
        Auth::logout();
        $request->session()->invalidate();
        $request->session()->regenerateToken();

        return redirect('/admin/login');
    }
}
