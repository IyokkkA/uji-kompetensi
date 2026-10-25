<?php

namespace App\Http\Controllers\Admin;

use App\Http\Controllers\Controller;
use App\Models\ActivityLog;
use App\Models\NutritionLog;
use Illuminate\Http\Request;

class TrackerController extends Controller
{
    public function nutrition(Request $request)
    {
        $logs = NutritionLog::with('user')->latest('log_date')->latest()
            ->paginate(12)->withQueryString();

        return view('admin.nutrition', compact('logs'));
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

    public function activities(Request $request)
    {
        $logs = ActivityLog::with('user')->latest('log_date')->latest()
            ->paginate(12)->withQueryString();

        return view('admin.activities', compact('logs'));
    }

    public function activitiesEdit(ActivityLog $log)
    {
        return view('admin.activities-edit', compact('log'));
    }

    public function activitiesUpdate(Request $request, ActivityLog $log)
    {
        $data = $request->validate([
            'log_date' => 'required|date',
            'activity_type' => 'required|string|max:100',
            'duration_min' => 'required|integer|min:0|max:1440',
            'calories_burned' => 'required|integer|min:0|max:10000',
            'steps' => 'nullable|integer|min:0|max:100000',
            'notes' => 'nullable|string|max:1000',
        ]);

        $log->update($data);

        return redirect('/admin/activities')->with('success', 'Log aktivitas berhasil diperbarui.');
    }

    public function activitiesDestroy(ActivityLog $log)
    {
        $log->delete();

        return back()->with('success', 'Log aktivitas berhasil dihapus.');
    }
}
