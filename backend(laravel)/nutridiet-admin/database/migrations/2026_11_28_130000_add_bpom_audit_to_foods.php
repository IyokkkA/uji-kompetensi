<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Jejak audit nomor izin edar.
 *
 * Nomor izin hanya dianggap sah kalau sudah dicocokkan ke database resmi BPOM
 * (cekbpom.pom.go.id). Kolom ini menyimpan hasil pencocokan itu: nama pendaftar,
 * masa berlaku, dan waktu verifikasi.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('foods', function (Blueprint $table) {
            $table->string('package_registrar', 160)->nullable()->after('package_code_type');
            $table->date('package_valid_until')->nullable()->after('package_registrar');
            $table->timestamp('package_verified_at')->nullable()->after('package_valid_until');
        });
    }

    public function down(): void
    {
        Schema::table('foods', function (Blueprint $table) {
            $table->dropColumn(['package_registrar', 'package_valid_until', 'package_verified_at']);
        });
    }
};
