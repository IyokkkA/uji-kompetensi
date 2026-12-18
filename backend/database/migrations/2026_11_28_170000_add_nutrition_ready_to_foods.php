<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Menandai apakah nilai gizi sebuah makanan sudah lengkap.
 *
 * Produk dari katalog BPOM hanya membawa data pendaftaran (nama, nomor izin) tanpa nilai
 * gizi. Supaya katalog tetap bisa tampil banyak tanpa mengarang angka, produk seperti itu
 * disimpan dengan `nutrition_ready = false`: terlihat di aplikasi, tetapi belum bisa
 * dicatat sampai admin mengisi gizi dari label kemasan.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('foods', function (Blueprint $table) {
            $table->boolean('nutrition_ready')->default(true)->after('is_active');
        });
    }

    public function down(): void
    {
        Schema::table('foods', function (Blueprint $table) {
            $table->dropColumn('nutrition_ready');
        });
    }
};
