<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Kanal pembayaran yang dipilih pengguna.
 *
 * Diisi untuk dua driver: `dummy` (ShopeePay/GoPay/M-Banking yang dipilih di halaman
 * simulasi) dan `xendit` (kolom `payment_method` dari callback, mis. EWALLET/VA).
 * Dipakai panel admin untuk melihat lewat mana pembayaran dilakukan.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('plan_orders', function (Blueprint $table) {
            $table->string('payment_channel', 32)->nullable()->after('gateway_status');
        });
    }

    public function down(): void
    {
        Schema::table('plan_orders', function (Blueprint $table) {
            $table->dropColumn('payment_channel');
        });
    }
};
