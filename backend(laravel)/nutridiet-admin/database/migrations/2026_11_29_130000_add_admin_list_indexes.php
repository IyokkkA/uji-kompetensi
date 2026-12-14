<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Index untuk halaman daftar di panel admin.
 *
 * Halaman Katalog BPOM mengurutkan seluruh katalog berdasarkan nama, sementara tabel
 * `bpom_catalogue` hanya punya PRIMARY KEY sehingga MySQL melakukan full scan + filesort
 * (2.700 baris) pada setiap halaman. Halaman Kelola Makanan menyaring per kategori lalu
 * mengurutkan nama, jadi butuh index gabungan.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('bpom_catalogue', function (Blueprint $table) {
            $table->index('name');
        });

        Schema::table('foods', function (Blueprint $table) {
            $table->index(['category', 'name']);
        });
    }

    public function down(): void
    {
        Schema::table('bpom_catalogue', function (Blueprint $table) {
            $table->dropIndex(['name']);
        });

        Schema::table('foods', function (Blueprint $table) {
            $table->dropIndex(['category', 'name']);
        });
    }
};
