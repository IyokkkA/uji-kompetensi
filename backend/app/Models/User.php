<?php

namespace App\Models;

use Database\Factories\UserFactory;
use Illuminate\Database\Eloquent\Factories\HasFactory;
use Illuminate\Foundation\Auth\User as Authenticatable;
use Illuminate\Notifications\Notifiable;
use Laravel\Sanctum\HasApiTokens;

class User extends Authenticatable
{
    /** @use HasFactory<UserFactory> */
    use HasApiTokens, HasFactory, Notifiable;

    /**
     * The attributes that are mass assignable.
     *
     * @var list<string>
     */
    protected $fillable = [
        'name',
        'email',
        'google_id',
        'auth_provider',
        'phone',
        'password',
        'plan',
        'chat_banned',
        'chat_muted_until',
        'premium_until',
        'goal',
        'avatar',
        'height_cm',
        'weight_kg',
        'target_weight',
        'rate_kg_per_week',
        'target_calories',
        'water_target',
        'is_admin',
        'status',
        // Onboarding & hasil program
        'age',
        'gender',
        'profession',
        'exercise_days',
        'exercise_minutes',
        'diet_preference',
        'meals_per_day',
        'sleep_hours',
        'protein_target',
        'carbs_target',
        'fat_target',
        'step_target',
        'program_plan',
        'onboarded_at',
    ];

    /**
     * The attributes that should be hidden for serialization.
     *
     * @var list<string>
     */
    protected $hidden = [
        'password',
        'remember_token',
    ];

    /**
     * Get the attributes that should be cast.
     *
     * @return array<string, string>
     */
    protected function casts(): array
    {
        return [
            'email_verified_at' => 'datetime',
            'password' => 'hashed',
            'is_admin' => 'boolean',
            'program_plan' => 'array',
            'onboarded_at' => 'datetime',
            'premium_until' => 'date',
            'chat_banned' => 'boolean',
            'chat_muted_until' => 'datetime',
        ];
    }

    public function nutritionLogs()
    {
        return $this->hasMany(NutritionLog::class);
    }

    /**
     * Apakah data profil sudah lengkap (sudah melewati onboarding)?
     *
     * `onboarded_at` dulunya satu-satunya penanda. Akibatnya akun yang datanya sudah
     * lengkap tetapi penandanya kosong (mis. dibuat admin, atau penyimpanan profil saat
     * pendaftaran Google dulu gagal) terus-menerus diminta mengisi data lagi setiap
     * login. Sekarang kelengkapan data ikut dihitung.
     */
    public function isOnboarded(): bool
    {
        if ($this->onboarded_at !== null) {
            return true;
        }

        return (float) $this->height_cm > 0
            && (float) $this->weight_kg > 0
            && (float) $this->target_weight > 0;
    }

    public function planOrders(): \Illuminate\Database\Eloquent\Relations\HasMany
    {
        return $this->hasMany(PlanOrder::class);
    }

    public function weightLogs()
    {
        return $this->hasMany(WeightLog::class);
    }

    public function activityLogs()
    {
        return $this->hasMany(ActivityLog::class);
    }

    public function goalLabel(): string
    {
        return match ($this->goal) {
            'weight_loss' => 'Turun berat badan',
            'maintenance' => 'Jaga berat badan',
            'healthy_bulk' => 'Naik berat badan',
            default => ucfirst((string) $this->goal),
        };
    }
}
