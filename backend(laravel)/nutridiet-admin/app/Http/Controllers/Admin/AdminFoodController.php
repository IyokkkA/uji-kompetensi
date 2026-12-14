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

        $packaged = $request->input('packaged');
        $noCode = $request->boolean('no_code');

        // Hanya kolom yang dipakai tabel: tabel foods punya deskripsi panjang dan
        // kolom audit yang tidak ditampilkan di daftar. Mengambil seperlunya memangkas
        // data yang ditarik dari MySQL dan memori yang dipakai per halaman.
        $foods = Food::query()
            ->select([
                'id', 'name', 'category', 'calories', 'protein_g', 'carbs_g', 'fat_g',
                'is_active', 'is_packaged', 'package_label', 'package_code',
                'package_verified_at', 'package_valid_until',
            ])
            ->when($search, fn ($q) => $q->where('name', 'like', '%' . $search . '%'))
            ->when($category, fn ($q) => $q->where('category', $category))
            ->when($packaged === 'yes', fn ($q) => $q->where('is_packaged', true))
            ->when($packaged === 'no', fn ($q) => $q->where('is_packaged', false))
            ->when($noCode, fn ($q) => $q->where('is_packaged', true)->whereNull('package_code'))
            ->orderBy('category')
            ->orderBy('name')
            ->paginate(15)
            ->withQueryString();

        // Daftar kategori hampir tidak pernah berubah: cukup diambil sekali per 5 menit.
        $categories = \Illuminate\Support\Facades\Cache::remember(
            'admin:food-categories',
            300,
            fn () => Food::query()->select('category')->distinct()->orderBy('category')->pluck('category')
        );

        return view('admin.foods.index', compact(
            'foods', 'categories', 'search', 'category', 'packaged', 'noCode'
        ));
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
            'basis_grams' => 'nullable|integer|min:1|max:5000',
            'is_packaged' => 'boolean',
            'package_label' => 'nullable|string|max:60',
            'package_code' => 'nullable|string|max:40',
            'package_code_type' => 'nullable|in:bpom,sni,halal,lainnya',
            'description' => 'nullable|string|max:1000',
            'is_active' => 'boolean',
        ]);

        $data['created_by'] = Auth::id();
        // Checkbox tidak mengirim apa pun saat tidak dicentang, jadi default harus
        // false. Sebelumnya default true membuat centang "Aktif" tidak bisa dimatikan.
        $data['is_active'] = $request->boolean('is_active');
        $data['is_packaged'] = $request->boolean('is_packaged');
        $data['basis_grams'] = $data['basis_grams'] ?? $data['serving_size_ml'];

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
            'basis_grams' => 'nullable|integer|min:1|max:5000',
            'is_packaged' => 'boolean',
            'package_label' => 'nullable|string|max:60',
            'package_code' => 'nullable|string|max:40',
            'package_code_type' => 'nullable|in:bpom,sni,halal,lainnya',
            'description' => 'nullable|string|max:1000',
            'is_active' => 'boolean',
        ]);

        // Checkbox tidak mengirim apa pun saat tidak dicentang, jadi default harus
        // false. Sebelumnya default true membuat centang "Aktif" tidak bisa dimatikan.
        $data['is_active'] = $request->boolean('is_active');
        $data['is_packaged'] = $request->boolean('is_packaged');
        $data['basis_grams'] = $data['basis_grams'] ?? $data['serving_size_ml'];

        $food->update($data);

        return redirect('/admin/foods')->with('success', 'Makanan berhasil diperbarui.');
    }

    public function destroy(Food $food)
    {
        // Catatan pengguna menyimpan `food_id` tanpa foreign key, jadi menghapus makanan
        // akan meninggalkan id yang menggantung. Jika makanan ini sudah pernah dicatat,
        // arahkan admin menonaktifkannya saja supaya riwayat pengguna tetap utuh.
        $used = \App\Models\NutritionLog::where('food_id', $food->id)->count();
        if ($used > 0) {
            return back()->with('error', "\"{$food->name}\" sudah dipakai di {$used} catatan pengguna. "
                . 'Nonaktifkan saja agar riwayat pengguna tidak rusak.');
        }

        $food->delete();

        return redirect('/admin/foods')->with('success', 'Makanan berhasil dihapus.');
    }

    public function toggleStatus(Food $food)
    {
        $food->update(['is_active' => ! $food->is_active]);

        return redirect('/admin/foods')->with('success', 'Status makanan diperbarui.');
    }
}
