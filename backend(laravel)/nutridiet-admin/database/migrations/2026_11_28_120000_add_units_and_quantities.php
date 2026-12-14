<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;

/**
 * Satuan & jumlah untuk pencatatan makanan.
 *
 * Sebelum ini `nutrition_logs` hanya menyimpan nama makanan dan total kalori, jadi tidak
 * ada cara memeriksa berapa gram yang sebenarnya dimakan — angka kalori tidak bisa diaudit.
 * Migrasi ini menambah:
 *
 *  - foods.basis_grams  : angka gizi pada baris foods berlaku untuk berapa gram.
 *  - foods.is_packaged  : produk pabrik (kemasan) yang porsinya sudah pasti.
 *  - food_units         : daftar satuan per makanan (gram, ons, kg, sdm, sdt, gelas, ...)
 *                         lengkap dengan berat gram tiap satuan.
 *  - nutrition_logs     : food_id, jumlah, satuan, gram, dan basis gram saat dicatat.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('foods', function (Blueprint $table) {
            $table->unsignedSmallInteger('basis_grams')->default(100)->after('serving_size_ml');
            $table->boolean('is_packaged')->default(false)->after('basis_grams');
            $table->string('package_label', 60)->nullable()->after('is_packaged');
            $table->string('package_code', 40)->nullable()->after('package_label');
            $table->string('package_code_type', 10)->nullable()->after('package_code');
        });

        Schema::create('food_units', function (Blueprint $table) {
            $table->id();
            $table->foreignId('food_id')->constrained('foods')->cascadeOnDelete();
            $table->string('label', 24);
            // massa = pasti (gram/ons/kg), rumah = takaran rumah tangga, sajian = 1 porsi/kemasan
            $table->enum('kind', ['massa', 'rumah', 'sajian'])->default('massa');
            $table->double('grams');
            // true = berat gram hasil perkiraan wajar, bukan angka baku
            $table->boolean('is_estimate')->default(false);
            $table->boolean('is_default')->default(false);
            $table->unsignedSmallInteger('sort_order')->default(0);
            $table->timestamps();
            $table->unique(['food_id', 'label']);
        });

        Schema::table('nutrition_logs', function (Blueprint $table) {
            $table->foreignId('food_id')->nullable()->after('user_id')
                ->constrained('foods')->nullOnDelete();
            $table->double('quantity')->nullable()->after('food_name');
            $table->string('unit_label', 24)->nullable()->after('quantity');
            $table->double('grams')->nullable()->after('unit_label');
            $table->string('unit_kind', 10)->nullable()->after('grams');
            $table->double('basis_grams')->nullable()->after('unit_kind');
        });

        // basis_grams = angka pada baris foods; selama ini disimpan di serving_size_ml.
        DB::table('foods')->update(['basis_grams' => DB::raw('COALESCE(serving_size_ml, 100)')]);
    }

    public function down(): void
    {
        Schema::table('nutrition_logs', function (Blueprint $table) {
            $table->dropConstrainedForeignId('food_id');
            $table->dropColumn(['quantity', 'unit_label', 'grams', 'unit_kind', 'basis_grams']);
        });
        Schema::dropIfExists('food_units');
        Schema::table('foods', function (Blueprint $table) {
            $table->dropColumn(['basis_grams', 'is_packaged', 'package_label', 'package_code', 'package_code_type']);
        });
    }
};
