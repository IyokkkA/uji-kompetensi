<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\Food;
use Illuminate\Http\Request;

class FoodController extends Controller
{
    public function index(Request $request)
    {
        $search = $request->input('search');
        $category = $request->input('category');
        // Katalog sekarang >3.800 baris; batas atas dinaikkan supaya aplikasi bisa
        // mengambil semuanya sekali dan filter tetap jalan tanpa jaringan.
        $limit = min(max((int) $request->input('limit', 20), 1), 8000);

        // Hanya kolom yang dibaca aplikasi. Sebelumnya seluruh model dikirim
        // (termasuk `description` yang panjang dan kolom audit), sehingga satu kali
        // muat katalog berukuran ±2,4 MB. Dengan daftar kolom ini isinya jauh lebih
        // kecil dan waktu parsing di HP ikut turun.
        $columns = [
            'id', 'name', 'category', 'calories', 'protein_g', 'carbs_g', 'fat_g',
            'serving_size_ml', 'basis_grams', 'source', 'is_packaged',
            'package_label', 'package_code', 'package_code_type', 'nutrition_ready',
        ];

        $foods = Food::active()
            ->select($columns)
            ->when($search, fn ($q) => $q->where('name', 'like', '%' . $search . '%'))
            ->when($category, fn ($q) => $q->where('category', $category))
            ->orderBy('category')
            ->orderBy('name')
            ->limit($limit)
            ->get();

        return response()->json([
            'success' => true,
            'total' => $foods->count(),
            'data' => $foods->values(),
        ]);
    }

    public function show(Food $food)
    {
        if (! $food->is_active) {
            return response()->json([
                'success' => false,
                'message' => 'Makanan tidak tersedia.',
            ], 404);
        }

        return response()->json([
            'success' => true,
            'data' => array_merge($food->toArray(), [
                'units' => $food->units->map(fn ($u) => [
                    'id' => $u->id,
                    'label' => $u->label,
                    'kind' => $u->kind,
                    'grams' => $u->grams,
                    'is_estimate' => $u->is_estimate,
                    'is_default' => $u->is_default,
                ])->values(),
            ]),
        ]);
    }
}
