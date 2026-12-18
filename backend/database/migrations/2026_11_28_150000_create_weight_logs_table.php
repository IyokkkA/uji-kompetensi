<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Riwayat berat badan per akun.
 *
 * Sebelumnya timbangan hanya disimpan di HP, sehingga berpindah akun atau memasang ulang
 * aplikasi menghapus riwayatnya, dan berat akun lama bisa terpakai di akun lain.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::create('weight_logs', function (Blueprint $table) {
            $table->id();
            $table->foreignId('user_id')->constrained()->cascadeOnDelete();
            $table->date('log_date');
            $table->decimal('weight_kg', 5, 1);
            $table->timestamps();
            $table->unique(['user_id', 'log_date']);
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('weight_logs');
    }
};
