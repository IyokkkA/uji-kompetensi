<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    /**
     * Run the migrations.
     */
    public function up(): void
    {
        Schema::table('users', function (Blueprint $table) {
            // Kecepatan turun/naik berat yang dipilih pengguna (kg per minggu).
            // Aplikasi sudah memakainya untuk menghitung target kalori, tapi sebelumnya
            // tidak pernah tersimpan, sehingga program tidak bisa direproduksi dari DB.
            $table->float('rate_kg_per_week')->default(0.5)->after('target_weight');
        });
    }

    /**
     * Reverse the migrations.
     */
    public function down(): void
    {
        Schema::table('users', function (Blueprint $table) {
            $table->dropColumn('rate_kg_per_week');
        });
    }
};
