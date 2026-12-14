<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Sambungan ke platform aktivitas (Strava, Google Fit).
 *
 * Token disimpan di server, bukan di HP: kunci API (client secret) tidak boleh ikut
 * ke aplikasi, dan kalau HP hilang pengguna cukup memutus dari sisi server.
 * Kolom token dienkripsi lewat cast "encrypted" pada model.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::create('integrations', function (Blueprint $table) {
            $table->id();
            $table->foreignId('user_id')->constrained()->cascadeOnDelete();
            $table->string('provider', 32);                 // strava | googlefit
            $table->string('status', 16)->default('pending'); // pending | connected | error
            $table->string('external_name')->nullable();    // nama akun di platform
            $table->string('state', 64)->nullable();        // pengaman OAuth (anti-CSRF)
            $table->text('access_token')->nullable();
            $table->text('refresh_token')->nullable();
            $table->timestamp('expires_at')->nullable();
            $table->timestamp('last_synced_at')->nullable();
            $table->json('meta')->nullable();
            $table->timestamps();

            $table->unique(['user_id', 'provider']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('integrations');
    }
};
