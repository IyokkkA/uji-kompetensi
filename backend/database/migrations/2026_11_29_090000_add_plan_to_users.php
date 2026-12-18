<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Status langganan per akun.
 *
 * `plan` hanya boleh 'free' atau 'premium'. `premium_until` null berarti berlaku
 * tanpa batas waktu (diberikan admin). Aplikasi tidak pernah mengubah kolom ini
 * sendiri: hanya admin yang mengaktifkan lewat halaman pesanan.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('users', function (Blueprint $table) {
            $table->string('plan', 16)->default('free')->after('status');
            $table->date('premium_until')->nullable()->after('plan');
        });

        Schema::create('plan_orders', function (Blueprint $table) {
            $table->id();
            $table->foreignId('user_id')->constrained()->cascadeOnDelete();
            $table->string('plan_code', 24);
            $table->unsignedInteger('amount');
            $table->string('status', 16)->default('pending');
            $table->string('note')->nullable();
            $table->timestamp('decided_at')->nullable();
            $table->timestamps();
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('plan_orders');

        Schema::table('users', function (Blueprint $table) {
            $table->dropColumn(['plan', 'premium_until']);
        });
    }
};
