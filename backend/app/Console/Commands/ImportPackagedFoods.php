<?php

namespace App\Console\Commands;

use App\Models\Food;
use App\Models\FoodUnit;
use Illuminate\Console\Command;
use Illuminate\Support\Facades\DB;

/**
 * Impor produk kemasan (jajanan minimarket, minuman, mie instan) ke tabel `foods`.
 *
 * Sumber data: berkas JSON hasil pengambilan dari halaman produk publik
 * (eresep.com untuk nomor BPOM + tabel gizi per sajian, Open Food Facts untuk label
 * kemasan). URL sumber disimpan di kolom `description` supaya tiap angka bisa dicek ulang.
 *
 * Tidak ada angka yang dikarang: baris tanpa takaran saji atau tanpa kalori dilewati.
 */
class ImportPackagedFoods extends Command
{
    protected $signature = 'foods:import-packaged {file=.logs/source/import.json}';
    protected $description = 'Impor produk kemasan populer beserta nomor BPOM dan gizi per sajian';

    public function handle(): int
    {
        $path = $this->argument('file');
        if (! is_file($path)) {
            $this->error("Berkas tidak ditemukan: {$path}");

            return self::FAILURE;
        }

        $items = json_decode(file_get_contents($path), true) ?: [];
        $created = 0;
        $skipped = 0;
        $withCode = 0;

        foreach ($items as $item) {
            $name = html_entity_decode(trim($item['name'] ?? ''), ENT_QUOTES, 'UTF-8');
            $kcal = (int) ($item['kcal'] ?? 0);
            $serving = (float) ($item['serving_value'] ?? 0);

            if ($name === '' || $kcal <= 0 || $serving <= 0) {
                $skipped++;
                continue;
            }
            if (Food::whereRaw('LOWER(name) = ?', [mb_strtolower($name)])->exists()) {
                $skipped++;
                continue;
            }

            $label = $item['package_label'] ?? 'bungkus';
            $unitWord = ($item['serving_unit'] ?? 'g') === 'ml' ? 'ml' : 'g';

            // basis_grams disimpan sebagai bilangan bulat, jadi gizi diskalakan ke basis
            // bulat itu (mis. takaran 8,8 g menjadi 9 g). Dengan begitu
            // kalori_per_basis / basis_grams tetap menghasilkan angka yang benar.
            $basis = max(1, (int) round($serving));
            $scale = $basis / $serving;

            $food = Food::create([
                'name' => mb_substr($name, 0, 255),
                'category' => $item['category'] ?? 'camilan',
                'calories' => (int) round($kcal * $scale),
                'protein_g' => round((float) ($item['protein_g'] ?? 0) * $scale, 1),
                'carbs_g' => round((float) ($item['carbs_g'] ?? 0) * $scale, 1),
                'fat_g' => round((float) ($item['fat_g'] ?? 0) * $scale, 1),
                'fiber_g' => null,
                'serving_size_ml' => $basis,
                'basis_grams' => $basis,
                'source' => 'kemasan',
                'is_active' => true,
                'is_packaged' => true,
                'package_label' => "1 {$label} ({$basis} {$unitWord})",
                'package_code' => $item['package_code'] ?? null,
                'package_code_type' => $item['package_code_type'] ?? null,
                'description' => trim(sprintf(
                    'Produk kemasan. Nilai gizi per %s %s. Sumber: %s%s',
                    $basis,
                    $unitWord,
                    $item['source'] ?? '-',
                    ! empty($item['producer']) ? ' · Produsen: ' . $item['producer'] : ''
                )),
            ]);

            // Satuan: kemasan (bungkus/sachet/botol) + gram/ml + ons.
            FoodUnit::updateOrCreate(
                ['food_id' => $food->id, 'label' => $label],
                ['kind' => 'sajian', 'grams' => $basis, 'is_estimate' => false,
                    'is_default' => true, 'sort_order' => 5]
            );
            FoodUnit::updateOrCreate(
                ['food_id' => $food->id, 'label' => $unitWord],
                ['kind' => 'massa', 'grams' => 1, 'is_estimate' => false,
                    'is_default' => false, 'sort_order' => 10]
            );
            FoodUnit::updateOrCreate(
                ['food_id' => $food->id, 'label' => 'ons'],
                ['kind' => 'massa', 'grams' => 100, 'is_estimate' => false,
                    'is_default' => false, 'sort_order' => 20]
            );

            $created++;
            if (! empty($item['package_code'])) {
                $withCode++;
            }
        }

        $this->info("Produk kemasan ditambahkan: {$created} (dengan nomor BPOM: {$withCode}), dilewati: {$skipped}.");
        $this->info('Total makanan sekarang: ' . Food::count() . ' · produk kemasan: '
            . Food::where('is_packaged', true)->count());

        return self::SUCCESS;
    }
}
