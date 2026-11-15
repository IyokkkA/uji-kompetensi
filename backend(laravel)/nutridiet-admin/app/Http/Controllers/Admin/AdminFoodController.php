<?php

namespace App\Http\Controllers\Admin;

use App\Http\Controllers\Controller;
use App\Models\Food;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Auth;

class AdminFoodController extends Controller
{
    public function index(Request $request)
    {
        $search = $request->input('search');
        $category = $request->input('category');

        $foods = Food::query()
            ->when($search, fn ($q) => $q->where('name', 'like', '%' . $search . '%'))
            ->when($category, fn ($q) => $q->where('category', $category))
            ->orderBy('category')
            ->orderBy('name')
            ->paginate(15)
            ->withQueryString();

        $categories = Food::distinct()->pluck('category')->sort();

        return view('admin.foods.index', compact('foods', 'categories', 'search', 'category'));
    }

    public function create()
    {
        return view('admin.foods.create');
    }

    public function store(Request $request)
    {
        $data = $request->validate([
            'name' => 'required|string|max:255|unique:foods',
            'category' => 'required|string|max:50',
            'calories' => 'required|integer|min:0|max:2000',
            'protein_g' => 'required|numeric|min:0|max:100',
            'carbs_g' => 'required|numeric|min:0|max:200',
            'fat_g' => 'required|numeric|min:0|max:100',
            'fiber_g' => 'nullable|numeric|min:0|max:50',
            'serving_size_ml' => 'required|integer|min:1|max:1000',
            'description' => 'nullable|string|max:1000',
            'is_active' => 'boolean',
        ]);

        $data['created_by'] = Auth::id();
        $data['is_active'] = $request->boolean('is_active', true);

        Food::create($data);

        return redirect('/admin/foods')->with('success', 'Makanan berhasil ditambahkan.');
    }

    public function edit(Food $food)
    {
        return view('admin.foods.edit', compact('food'));
    }

    public function update(Request $request, Food $food)
    {
        $data = $request->validate([
            'name' => 'required|string|max:255|unique:foods,name,' . $food->id,
            'category' => 'required|string|max:50',
            'calories' => 'required|integer|min:0|max:2000',
            'protein_g' => 'required|numeric|min:0|max:100',
            'carbs_g' => 'required|numeric|min:0|max:200',
            'fat_g' => 'required|numeric|min:0|max:100',
            'fiber_g' => 'nullable|numeric|min:0|max:50',
            'serving_size_ml' => 'required|integer|min:1|max:1000',
            'description' => 'nullable|string|max:1000',
            'is_active' => 'boolean',
        ]);

        $data['is_active'] = $request->boolean('is_active', true);

        $food->update($data);

        return redirect('/admin/foods')->with('success', 'Makanan berhasil diperbarui.');
    }

    public function destroy(Food $food)
    {
        $food->delete();

        return redirect('/admin/foods')->with('success', 'Makanan berhasil dihapus.');
    }

    public function toggleStatus(Food $food)
    {
        $food->update(['is_active' => ! $food->is_active]);

        return redirect('/admin/foods')->with('success', 'Status makanan diperbarui.');
    }
}
