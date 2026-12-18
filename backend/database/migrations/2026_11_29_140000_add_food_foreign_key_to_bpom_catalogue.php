<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Menambahkan foreign key `bpom_catalogue.food_id -> foods.id` yang hilang.
 *
 * Migrasi pembuat tabel memakai `constrained()` tanpa nama tabel, sehingga Laravel
 * menebak tabel "food" (bukan "foods"). Di MySQL akhirnya tidak ada foreign key sama
 * sekali: produk BPOM bisa menunjuk id makanan yang sudah dihapus tanpa peringatan.
 */
return new class extends Migration
{
    public function up(): void
    {
        // Bersihkan tautan yang menunjuk makanan yang tidak ada sebelum FK dipasang.
        \Illuminate\Support\Facades\DB::table('bpom_catalogue')
            ->whereNotNull('food_id')
            ->whereNotIn('food_id', \Illuminate\Support\Facades\DB::table('foods')->select('id'))
            ->update(['food_id' => null]);

        Schema::table('bpom_catalogue', function (Blueprint $table) {
            $table->foreign('food_id')->references('id')->on('foods')->nullOnDelete();
        });
    }

    public function down(): void
    {
        Schema::table('bpom_catalogue', function (Blueprint $table) {
            $table->dropForeign(['food_id']);
        });
    }
};
