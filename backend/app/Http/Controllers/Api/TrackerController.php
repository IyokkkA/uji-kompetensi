<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\Food;
use App\Models\WeightLog;
use Illuminate\Http\Request;

class TrackerController extends Controller
{
    public function nutritionIndex(Request $request)
    {
        $logs = $request->user()->nutritionLogs()
            ->orderByDesc('log_date')->orderByDesc('id')
            ->limit(50)->get();

        return response()->json($logs);
    }

    /**
     * POST /api/nutrition
     *
     * Dua bentuk:
     *  1. Dari katalog (disarankan): food_id + quantity + unit_id (atau unit).
     *     Server yang menghitung gram dan gizinya, jadi angka di aplikasi dan di database
     *     tidak mungkin berbeda. quantity/satuan/gram ikut disimpan supaya bisa diaudit.
     *  2. Catatan bebas (air, entri lama): food_name + calories seperti sebelumnya.
     */
    public function nutritionStore(Request $request)
    {
        $data = $request->validate([
            'log_date' => 'nullable|date',
            'meal_type' => 'nullable|string|max:30',
            'food_id' => 'nullable|integer|exists:foods,id',
            'quantity' => 'nullable|numeric|min:0.01|max:10000',
            'unit_id' => 'nullable|integer|exists:food_units,id',
            'unit' => 'nullable|string|max:24',
            'food_name' => 'required_without:food_id|string|max:255',
            'grams' => 'nullable|numeric|min:0|max:10000',
            'calories' => 'nullable|integer|min:0',
            'protein_g' => 'nullable|numeric|min:0',
            'carbs_g' => 'nullable|numeric|min:0',
            'fat_g' => 'nullable|numeric|min:0',
            'water_ml' => 'nullable|integer|min:0',
        ], [
            'quantity.min' => 'Jumlah harus lebih dari 0.',
        ]);

        $logDate = $data['log_date'] ?? now()->toDateString();

        // ---------- jalur katalog: hitung sendiri dari satuan ----------
        if (! empty($data['food_id'])) {
            $food = Food::findOrFail($data['food_id']);
            $basis = (float) ($food->basis_grams ?: ($food->serving_size_ml ?: 100));

            $unit = null;
            if (! empty($data['unit_id'])) {
                $unit = $food->units()->whereKey($data['unit_id'])->first();
            } elseif (! empty($data['unit'])) {
                $unit = $food->units()->where('label', $data['unit'])->first();
            }
            if (! $unit) {
                return response()->json([
                    'message' => 'Satuan tidak dikenal untuk makanan ini.',
                ], 422);
            }

            $quantity = (float) ($data['quantity'] ?? 1);
            $grams = $quantity * (float) $unit->grams;
            $factor = $grams / $basis;

            $log = $request->user()->nutritionLogs()->create([
                'food_id' => $food->id,
                'log_date' => $logDate,
                'meal_type' => $data['meal_type'] ?? $this->mealForNow(),
                'food_name' => $food->name,
                'quantity' => $quantity,
                'unit_label' => $unit->label,
                'grams' => round($grams, 1),
                'unit_kind' => $unit->kind,
                'basis_grams' => $basis,
                'calories' => (int) round($food->calories * $factor),
                'protein_g' => round($food->protein_g * $factor, 1),
                'carbs_g' => round($food->carbs_g * $factor, 1),
                'fat_g' => round($food->fat_g * $factor, 1),
                'water_ml' => $data['water_ml'] ?? 0,
            ]);

            return response()->json($log, 201);
        }

        // ---------- jalur catatan bebas ----------
        $log = $request->user()->nutritionLogs()->create([
            'log_date' => $logDate,
            'meal_type' => $data['meal_type'] ?? $this->mealForNow(),
            'food_name' => $data['food_name'],
            'quantity' => $data['quantity'] ?? null,
            'unit_label' => $data['unit'] ?? null,
            'grams' => $data['grams'] ?? null,
            'calories' => $data['calories'] ?? 0,
            'protein_g' => $data['protein_g'] ?? 0,
            'carbs_g' => $data['carbs_g'] ?? 0,
            'fat_g' => $data['fat_g'] ?? 0,
            // Kolom ini NOT NULL di database; catatan makanan biasa tidak mengisinya.
            'water_ml' => $data['water_ml'] ?? 0,
        ]);

        return response()->json($log, 201);
    }

    /**
     * DELETE /api/nutrition/{id}
     *
     * Menghapus satu catatan makanan milik akun sendiri. Dipakai tombol "Hapus" di
     * aplikasi saat pengguna salah mencatat.
     */
    public function nutritionDestroy(Request $request, int $id)
    {
        $log = $request->user()->nutritionLogs()->find($id);

        if (! $log) {
            return response()->json(['message' => 'Catatan tidak ditemukan.'], 404);
        }

        $log->delete();

        return response()->json(['message' => 'Catatan dihapus.']);
    }

    /** GET /api/weights - riwayat berat badan milik akun. */
    public function weightIndex(Request $request)
    {
        return response()->json(
            $request->user()->weightLogs()
                ->orderByDesc('log_date')
                ->limit(365)
                ->get(['id', 'log_date', 'weight_kg'])
        );
    }

    /**
     * POST /api/weights { log_date, weight_kg }
     *
     * Satu timbangan per hari: mengirim tanggal yang sama akan memperbarui angkanya.
     * Berat terbaru juga disalin ke profil supaya target kalori ikut menyesuaikan.
     */
    public function weightStore(Request $request)
    {
        $data = $request->validate([
            'log_date' => 'nullable|date',
            'weight_kg' => 'required|numeric|min:20|max:400',
        ]);

        $date = $data['log_date'] ?? now()->toDateString();

        $log = WeightLog::updateOrCreate(
            ['user_id' => $request->user()->id, 'log_date' => $date],
            ['weight_kg' => $data['weight_kg']]
        );

        $latest = $request->user()->weightLogs()->orderByDesc('log_date')->first();
        if ($latest) {
            $request->user()->forceFill(['weight_kg' => $latest->weight_kg])->save();
        }

        return response()->json($log, 201);
    }

    /** Waktu makan menurut jam server, dipakai kalau aplikasi tidak mengirim meal_type. */
    private function mealForNow(): string
    {
        $hour = (int) now()->format('G');

        return match (true) {
            $hour < 11 => 'breakfast',
            $hour < 15 => 'lunch',
            $hour < 21 => 'dinner',
            default => 'snack',
        };
    }

    public function activityIndex(Request $request)
    {
        $logs = $request->user()->activityLogs()
            ->orderByDesc('log_date')->orderByDesc('id')
            ->limit(50)->get();

        return response()->json($logs);
    }

    public function activityStore(Request $request)
    {
        $data = $request->validate([
            'log_date' => 'nullable|date',
            'activity_type' => 'required|string|max:50',
            'duration_min' => 'nullable|integer|min:1',
            'calories_burned' => 'nullable|integer|min:0',
            'steps' => 'nullable|integer|min:0',
            'notes' => 'nullable|string',
        ]);

        $log = $request->user()->activityLogs()->create([
            ...$data,
            'log_date' => $data['log_date'] ?? now()->toDateString(),
        ]);

        return response()->json($log, 201);
    }
}
