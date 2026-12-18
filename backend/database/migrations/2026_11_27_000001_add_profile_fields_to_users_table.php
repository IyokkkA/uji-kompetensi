<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

/**
 * Data yang dikumpulkan saat onboarding (umur, jenis kelamin, profesi, kebiasaan
 * olahraga, pola makan) plus hasil perhitungan program yang disimpan supaya
 * panel admin dan aplikasi melihat angka yang sama.
 */
return new class extends Migration
{
    public function up(): void
    {
        Schema::table('users', function (Blueprint $table) {
            $table->unsignedTinyInteger('age')->nullable()->after('phone');
            $table->string('gender', 10)->nullable()->after('age');          // male | female
            $table->string('profession', 30)->nullable()->after('gender');    // office, student, ...
            $table->unsignedTinyInteger('exercise_days')->nullable()->after('profession');
            $table->unsignedSmallInteger('exercise_minutes')->nullable()->after('exercise_days');
            $table->string('diet_preference', 20)->nullable()->after('exercise_minutes');
            $table->unsignedTinyInteger('meals_per_day')->nullable()->after('diet_preference');
            $table->decimal('sleep_hours', 3, 1)->nullable()->after('meals_per_day');

            // Hasil perhitungan program (gram), supaya tidak perlu dihitung ulang tiap request.
            $table->unsignedSmallInteger('protein_target')->nullable();
            $table->unsignedSmallInteger('carbs_target')->nullable();
            $table->unsignedSmallInteger('fat_target')->nullable();
            $table->unsignedSmallInteger('step_target')->nullable();
            $table->json('program_plan')->nullable();
            $table->timestamp('onboarded_at')->nullable();
        });
    }

    public function down(): void
    {
        Schema::table('users', function (Blueprint $table) {
            $table->dropColumn([
                'age', 'gender', 'profession', 'exercise_days', 'exercise_minutes',
                'diet_preference', 'meals_per_day', 'sleep_hours', 'protein_target',
                'carbs_target', 'fat_target', 'step_target', 'program_plan', 'onboarded_at',
            ]);
        });
    }
};
