<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Kolom `source` menandai asal nilai gizi:
 *  - "tkpi"     : nilai resmi TKPI 2017 (Kemenkes)
 *  - "estimasi" : perkiraan dari nilai rujukan umum
 *
 * Aplikasi memakai kolom ini untuk menampilkan keterangan sumber di detail makanan,
 * supaya pengguna tahu mana angka resmi dan mana perkiraan.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('foods', function (Blueprint $table) {
            $table->string('source', 20)->nullable()->after('fiber_g')->index();
        });
    }

    public function down(): void
    {
        Schema::table('foods', function (Blueprint $table) {
            $table->dropIndex(['source']);
            $table->dropColumn('source');
        });
    }
};
