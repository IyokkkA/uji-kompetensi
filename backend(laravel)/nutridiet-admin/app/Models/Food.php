<?php

namespace App\Models;

use Illuminate\Database\Eloquent\Factories\HasFactory;
use Illuminate\Database\Eloquent\Model;

class Food extends Model
{
    use HasFactory;

    protected $table = 'foods';

    protected $fillable = [
        'name', 'category', 'calories', 'protein_g', 'carbs_g',
        'fat_g', 'fiber_g', 'serving_size_ml', 'description',
        'is_active', 'created_by',
        'basis_grams', 'is_packaged', 'package_label', 'package_code', 'package_code_type',
        'source', 'package_registrar', 'package_valid_until', 'package_verified_at',
        'nutrition_ready',
    ];

    protected $casts = [
        'calories' => 'integer',
        'basis_grams' => 'integer',
        'is_packaged' => 'boolean',
        'nutrition_ready' => 'boolean',
        'package_valid_until' => 'date',
        'package_verified_at' => 'datetime',
        'protein_g' => 'float',
        'carbs_g' => 'float',
        'fat_g' => 'float',
        'fiber_g' => 'float',
        'serving_size_ml' => 'integer',
        'is_active' => 'boolean',
    ];

    public function creator()
    {
        return $this->belongsTo(User::class, 'created_by');
    }

    public function scopeActive($query)
    {
        return $query->where('is_active', true);
    }

    public function scopeSearch($query, $search)
    {
        if (! $search) {
            return $query;
        }
        return $query->where('name', 'like', '%' . $search . '%')
            ->orWhere('category', 'like', '%' . $search . '%');
    }

    /** Satuan yang bisa dipakai saat mencatat makanan ini. */
    public function units()
    {
        return $this->hasMany(FoodUnit::class)->orderBy('sort_order');
    }
}
