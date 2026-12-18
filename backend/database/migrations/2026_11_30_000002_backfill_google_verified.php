<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Support\Facades\DB;

/**
 * Akun Google yang sudah ada dianggap terverifikasi; yang baru mendaftar setelah ini
 * wajib menyelesaikan OTP sekali.
 */
return new class extends Migration
{
    public function up(): void
    {
        DB::table('users')
            ->whereNotNull('google_id')
            ->whereNull('email_verified_at')
            ->update(['email_verified_at' => now()]);
    }

    public function down(): void
    {
        // Tidak dikembalikan: verifikasi yang sudah diberikan tidak boleh dicabut.
    }
};
