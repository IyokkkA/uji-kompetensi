<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Penghitung PIN salah + masa jeda pembayaran.
 *
 * Disimpan di database (bukan cache) karena sanksinya 24 jam: server bisa di-restart,
 * cache bisa dibersihkan, tetapi pesanan tetap harus terkunci. Panel admin juga bisa
 * melihat siapa yang sedang tertahan dan sampai kapan.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('plan_orders', function (Blueprint $table) {
            $table->unsignedTinyInteger('payment_pin_fails')->default(0)->after('payment_channel');
            $table->timestamp('payment_locked_until')->nullable()->after('payment_pin_fails');
        });
    }

    public function down(): void
    {
        Schema::table('plan_orders', function (Blueprint $table) {
            $table->dropColumn(['payment_pin_fails', 'payment_locked_until']);
        });
    }
};
