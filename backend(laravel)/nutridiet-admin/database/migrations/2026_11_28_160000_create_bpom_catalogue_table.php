<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Katalog produk terdaftar BPOM sebagai rujukan fakta.
 *
 * BPOM hanya menerbitkan data pendaftaran (nama, merek, nomor izin, pendaftar, masa
 * berlaku) — **bukan** nilai gizi. Karena itu katalog ini dipisah dari `foods`: nilai gizi
 * tetap hanya berasal dari label kemasan. Dengan pemisahan ini tidak ada angka gizi
 * karangan yang menempel pada produk hanya karena nomornya terdaftar.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::create('bpom_catalogue', function (Blueprint $table) {
            $table->id();
            $table->string('package_code', 40)->unique();
            $table->string('name');
            $table->string('brand')->nullable();
            $table->string('registrar')->nullable();
            $table->string('valid_until', 20)->nullable();
            $table->decimal('kcal_100g', 7, 1)->nullable();
            $table->decimal('protein_g', 5, 1)->nullable();
            $table->decimal('carbs_g', 5, 1)->nullable();
            $table->decimal('fat_g', 5, 1)->nullable();
            // Diisi kalau produk sudah dipakai sebagai bahan makanan di aplikasi.
            // Nama tabel ditulis eksplisit: `constrained()` menebak dari nama kolom
            // (food_id -> "food"), sehingga foreign key menunjuk tabel yang tidak ada.
            $table->foreignId('food_id')->nullable()->constrained('foods')->nullOnDelete();
            $table->timestamps();

            $table->index('brand');
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('bpom_catalogue');
    }
};
