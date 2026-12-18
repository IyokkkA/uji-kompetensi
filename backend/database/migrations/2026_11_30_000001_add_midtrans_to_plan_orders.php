<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Kolom khusus Midtrans pada pesanan paket.
 *
 * `midtrans_order_id` dipakai sebagai kunci saat webhook masuk (bukan id lokal, supaya
 * nomor pesanan tidak mudah ditebak), `snap_token`/`snap_redirect_url` untuk membuka
 * halaman pembayaran, dan `midtrans_status` menyimpan status terakhir dari gateway.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('plan_orders', function (Blueprint $table) {
            $table->string('midtrans_order_id', 64)->nullable()->unique()->after('status');
            $table->string('snap_token', 128)->nullable()->after('midtrans_order_id');
            $table->text('snap_redirect_url')->nullable()->after('snap_token');
            $table->string('midtrans_status', 32)->nullable()->after('snap_redirect_url');
        });
    }

    public function down(): void
    {
        Schema::table('plan_orders', function (Blueprint $table) {
            $table->dropColumn(['midtrans_order_id', 'snap_token', 'snap_redirect_url', 'midtrans_status']);
        });
    }
};
