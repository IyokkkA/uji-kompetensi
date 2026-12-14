<?php

namespace App\Http\Controllers\Admin;

use App\Http\Controllers\Controller;
use App\Models\NutritionLog;
use Illuminate\Http\Request;

class TrackerController extends Controller
{
    /**
     * Daftar log makanan/minuman.
     *
     * Filter: kata kunci (nama user / nama makanan), rentang tanggal, dan meal_type.
     * Sebelumnya tabel hanya menampilkan semua data terbaru tanpa cara menyaring, jadi
     * mencari satu catatan user di antara ribuan baris tidak mungkin.
     */
    public function nutrition(Request $request)
    {
        $q = trim((string) $request->query('q'));
        $from = $request->query('from');
        $to = $request->query('to');
        $meal = $request->query('meal');

        $logs = NutritionLog::with('user')
            ->when($q !== '', fn ($query) => $query->where(function ($w) use ($q) {
                $w->where('food_name', 'like', "%{$q}%")
                    ->orWhereHas('user', fn ($u) => $u->where('name', 'like', "%{$q}%")
                        ->orWhere('email', 'like', "%{$q}%"));
            }))
            ->when($from, fn ($query) => $query->whereDate('log_date', '>=', $from))
            ->when($to, fn ($query) => $query->whereDate('log_date', '<=', $to))
            ->when($meal, fn ($query) => $query->where('meal_type', $meal))
            ->latest('log_date')->latest('id')
            ->paginate(12)->withQueryString();

        $meals = NutritionLog::query()->select('meal_type')->distinct()->orderBy('meal_type')
            ->pluck('meal_type')->filter()->values();

        return view('admin.nutrition', compact('logs', 'q', 'from', 'to', 'meal', 'meals'));
    }

    public function nutritionEdit(NutritionLog $log)
    {
        return view('admin.nutrition-edit', compact('log'));
    }

    public function nutritionUpdate(Request $request, NutritionLog $log)
    {
        $data = $request->validate([
            'log_date' => 'required|date',
            'meal_type' => 'required|string|max:50',
            'food_name' => 'required|string|max:255',
            'calories' => 'required|integer|min:0|max:10000',
            'protein_g' => 'nullable|numeric|min:0|max:500',
            'carbs_g' => 'nullable|numeric|min:0|max:500',
            'fat_g' => 'nullable|numeric|min:0|max:500',
            'water_ml' => 'nullable|integer|min:0|max:20000',
        ]);

        $log->update($data);

        return redirect('/admin/nutrition')->with('success', 'Log nutrisi berhasil diperbarui.');
    }

    public function nutritionDestroy(NutritionLog $log)
    {
        $log->delete();

        return back()->with('success', 'Log nutrisi berhasil dihapus.');
    }

}
