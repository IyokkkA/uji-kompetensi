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
        $limit = (int) $request->input('limit', 20);

        $foods = Food::active()
            ->when($search, fn ($q) => $q->where('name', 'like', '%' . $search . '%'))
            ->when($category, fn ($q) => $q->where('category', $category))
            ->orderBy('category')
            ->orderBy('name')
            ->limit($limit)
            ->get();

        return response()->json([
            'success' => true,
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
            'data' => $food,
        ]);
    }
}
