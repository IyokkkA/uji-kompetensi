<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;

/**
 * Payment gateway pindah dari Midtrans ke Xendit.
 *
 * Kolom Midtrans diganti nama menjadi kolom netral gateway supaya riwayatnya jelas dan
 * tidak ada kolom bernama gateway yang tidak sesuai isinya:
 *
 *   midtrans_order_id  -> gateway_order_id  (`external_id` yang dikirim ke Xendit)
 *   snap_redirect_url  -> gateway_url       (halaman pembayaran yang dibuka aplikasi)
 *   midtrans_status    -> gateway_status    (status terakhir dari gateway: PAID/EXPIRED/...)
 *   snap_token         -> dibuang           (Xendit Invoice tidak memakai token)
 *
 * Data lama ikut dipindahkan, jadi pesanan yang masih menunggu pembayaran tidak hilang.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('plan_orders', function (Blueprint $table) {
            $table->string('gateway_order_id', 64)->nullable()->unique()->after('status');
            $table->text('gateway_url')->nullable()->after('gateway_order_id');
            $table->string('gateway_status', 32)->nullable()->after('gateway_url');
        });

        // Salin isi kolom lama (kalau ada) ke kolom baru.
        DB::table('plan_orders')->whereNotNull('midtrans_order_id')->update([
            'gateway_order_id' => DB::raw('midtrans_order_id'),
        ]);
        DB::table('plan_orders')->whereNotNull('snap_redirect_url')->update([
            'gateway_url' => DB::raw('snap_redirect_url'),
        ]);
        DB::table('plan_orders')->whereNotNull('midtrans_status')->update([
            'gateway_status' => DB::raw('midtrans_status'),
        ]);

        Schema::table('plan_orders', function (Blueprint $table) {
            $table->dropUnique(['midtrans_order_id']);
            $table->dropColumn(['midtrans_order_id', 'snap_token', 'snap_redirect_url', 'midtrans_status']);
        });
    }

    public function down(): void
    {
        Schema::table('plan_orders', function (Blueprint $table) {
            $table->string('midtrans_order_id', 64)->nullable()->unique()->after('status');
            $table->string('snap_token', 128)->nullable()->after('midtrans_order_id');
            $table->text('snap_redirect_url')->nullable()->after('snap_token');
            $table->string('midtrans_status', 32)->nullable()->after('snap_redirect_url');
        });

        DB::table('plan_orders')->whereNotNull('gateway_order_id')->update([
            'midtrans_order_id' => DB::raw('gateway_order_id'),
        ]);
        DB::table('plan_orders')->whereNotNull('gateway_url')->update([
            'snap_redirect_url' => DB::raw('gateway_url'),
        ]);
        DB::table('plan_orders')->whereNotNull('gateway_status')->update([
            'midtrans_status' => DB::raw('gateway_status'),
        ]);

        Schema::table('plan_orders', function (Blueprint $table) {
            $table->dropUnique(['gateway_order_id']);
            $table->dropColumn(['gateway_order_id', 'gateway_url', 'gateway_status']);
        });
    }
};
