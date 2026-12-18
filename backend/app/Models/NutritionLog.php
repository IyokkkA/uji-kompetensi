<?php

namespace App\Models;

use Illuminate\Database\Eloquent\Factories\HasFactory;
use Illuminate\Database\Eloquent\Model;

class NutritionLog extends Model
{
    use HasFactory;

    protected $fillable = [
        'user_id', 'food_id', 'log_date', 'meal_type', 'food_name',
        'quantity', 'unit_label', 'grams', 'unit_kind', 'basis_grams',
        'calories', 'protein_g', 'carbs_g', 'fat_g', 'water_ml',
    ];

    protected $casts = [
        'log_date' => 'date',
    ];

    public function food()
    {
        return $this->belongsTo(Food::class);
    }

    public function user()
    {
        return $this->belongsTo(User::class);
    }
}
