<?php

namespace App\Models;

use Illuminate\Database\Eloquent\Model;

class BpomCatalogue extends Model
{
    protected $table = 'bpom_catalogue';

    protected $fillable = [
        'package_code', 'name', 'brand', 'registrar', 'valid_until',
        'kcal_100g', 'protein_g', 'carbs_g', 'fat_g', 'food_id',
    ];

    protected $casts = [
        'kcal_100g' => 'float',
        'protein_g' => 'float',
        'carbs_g' => 'float',
        'fat_g' => 'float',
    ];

    public function food()
    {
        return $this->belongsTo(Food::class);
    }
}
