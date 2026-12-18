<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\Food;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\Http;

/**
 * Cari produk dari barcode kemasan.
 *
 * Sumbernya Open Food Facts — basis data label kemasan yang bisa diperiksa publik per
 * barcode. Angka gizinya berasal dari label produk itu sendiri, bukan perkiraan kita.
 * Kalau produk tidak ada di sana, jawabannya jujur "tidak ditemukan" (404), bukan
 * angka karangan.
 */
class BarcodeController extends Controller
{
    /** GET /api/barcode/{code} */
    public function show(Request $request, string $code)
    {
        $code = preg_replace('/\D/', '', $code) ?? '';
        if (strlen($code) < 8 || strlen($code) > 14) {
            return response()->json(['message' => 'Barcode tidak valid.'], 422);
        }

        // 1. Produk yang sudah ada di katalog kita dan punya nomor yang sama.
        $local = Food::active()
            ->where('package_code', 'like', '%' . $code . '%')
            ->first();

        // 2. Open Food Facts (label kemasan).
        $product = $this->fromOpenFoodFacts($code);

        if (! $product && ! $local) {
            return response()->json([
                'message' => 'Produk dengan barcode ' . $code . ' belum ada di basis data label.',
            ], 404);
        }

        return response()->json([
            'barcode' => $code,
            'name' => $product['name'] ?? ($local->name ?? ''),
            'brand' => $product['brand'] ?? null,
            'kcal_100g' => $product['kcal_100g'] ?? null,
            'protein_g' => $product['protein_g'] ?? null,
            'carbs_g' => $product['carbs_g'] ?? null,
            'fat_g' => $product['fat_g'] ?? null,
            'quantity' => $product['quantity'] ?? null,
            'source' => $product ? 'Open Food Facts' : 'katalog Nutridiet',
            'food_id' => $local->id ?? null,
        ]);
    }

    /** @return array|null */
    private function fromOpenFoodFacts(string $code): ?array
    {
        $url = 'https://world.openfoodfacts.org/api/v2/product/' . $code
            . '.json?fields=product_name,product_name_en,brands,quantity,nutriments';

        try {
            $response = Http::timeout(12)->withHeaders([
                'User-Agent' => 'Nutridiet/1.0 (Android app; kontak: admin@nutridiet.app)',
            ])->get($url);
        } catch (\Throwable $e) {
            report($e);

            return null;
        }

        if (! $response->ok() || (int) $response->json('status') !== 1) {
            return null;
        }

        $item = $response->json('product') ?? [];
        $nutriments = $item['nutriments'] ?? [];
        $kcal = $nutriments['energy-kcal_100g'] ?? null;

        $name = $item['product_name'] ?? $item['product_name_en'] ?? '';
        if ($name === '') {
            return null;
        }

        $brands = $item['brands'] ?? null;
        if (is_array($brands)) {
            $brands = implode(', ', $brands);
        }

        return [
            'name' => $name,
            'brand' => $brands,
            'kcal_100g' => $kcal !== null ? round((float) $kcal, 1) : null,
            'protein_g' => isset($nutriments['proteins_100g']) ? round((float) $nutriments['proteins_100g'], 1) : null,
            'carbs_g' => isset($nutriments['carbohydrates_100g']) ? round((float) $nutriments['carbohydrates_100g'], 1) : null,
            'fat_g' => isset($nutriments['fat_100g']) ? round((float) $nutriments['fat_100g'], 1) : null,
            'quantity' => $item['quantity'] ?? null,
        ];
    }
}
