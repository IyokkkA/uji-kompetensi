<?php

namespace App\Models;

use Illuminate\Database\Eloquent\Model;

class FoodUnit extends Model
{
    protected $fillable = [
        'food_id', 'label', 'kind', 'grams', 'is_estimate', 'is_default', 'sort_order',
    ];

    protected $casts = [
        'grams' => 'float',
        'is_estimate' => 'boolean',
        'is_default' => 'boolean',
    ];

    public function food()
    {
        return $this->belongsTo(Food::class);
    }
}
