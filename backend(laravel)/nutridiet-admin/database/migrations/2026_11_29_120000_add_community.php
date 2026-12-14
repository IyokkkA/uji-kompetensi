<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Ruang komunitas global + laporan pelanggaran.
 *
 * Chat direset tiap 3 hari: pesan lama tidak dihapus paksa (supaya laporan masih bisa
 * diperiksa), tetapi tidak ditampilkan lagi setelah jendela 3 hari berganti.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::create('community_messages', function (Blueprint $table) {
            $table->id();
            $table->foreignId('user_id')->constrained()->cascadeOnDelete();
            $table->string('body', 500);
            $table->timestamps();
            $table->index('created_at');
        });

        Schema::create('community_reports', function (Blueprint $table) {
            $table->id();
            $table->foreignId('message_id')->constrained('community_messages')->cascadeOnDelete();
            $table->foreignId('reporter_id')->constrained('users')->cascadeOnDelete();
            $table->foreignId('reported_id')->constrained('users')->cascadeOnDelete();
            $table->string('reason', 40);
            $table->string('note', 300)->nullable();
            $table->string('status', 16)->default('open');
            $table->timestamp('decided_at')->nullable();
            $table->timestamps();
        });

        Schema::table('users', function (Blueprint $table) {
            $table->boolean('chat_banned')->default(false);
            $table->timestamp('chat_muted_until')->nullable();
        });

        Schema::table('plan_orders', function (Blueprint $table) {
            $table->string('gateway', 24)->nullable();
            $table->string('gateway_ref', 64)->nullable();
            $table->timestamp('paid_at')->nullable();
        });
    }

    public function down(): void
    {
        Schema::table('plan_orders', function (Blueprint $table) {
            $table->dropColumn(['gateway', 'gateway_ref', 'paid_at']);
        });

        Schema::table('users', function (Blueprint $table) {
            $table->dropColumn(['chat_banned', 'chat_muted_until']);
        });

        Schema::dropIfExists('community_reports');
        Schema::dropIfExists('community_messages');
    }
};
