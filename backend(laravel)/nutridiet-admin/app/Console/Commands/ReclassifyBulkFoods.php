<?php

namespace App\Console\Commands;

use App\Models\Food;
use App\Support\FoodClassifier;
use Illuminate\Console\Command;

/**
 * Menghitung ulang kategori makanan memakai FoodClassifier.
 *
 * Tanpa opsi, hanya makanan yang namanya ada di database/data/foods_bulk.csv
 * yang disentuh, sehingga data lama (mis. kategori brand fast food) tetap utuh.
 */
class ReclassifyBulkFoods extends Command
{
    protected $signature = 'foods:reclassify {--all : Hitung ulang semua makanan} {--dry-run : Tampilkan perubahan tanpa menyimpan}';

    protected $description = 'Hitung ulang kategori makanan dengan aturan FoodClassifier';

    public function handle(): int
    {
        $query = Food::query();

        if (! $this->option('all')) {
            $names = [];
            foreach (file(base_path('database/data/foods_bulk.csv')) as $line) {
                $line = trim($line);
                if ($line === '') {
                    continue;
                }
                $names[] = mb_strtolower(trim(explode('|', $line)[0]), 'UTF-8');
            }
            $query->whereIn(Food::raw('LOWER(name)'), $names);
        }

        $changed = 0;
        $total = 0;

        $query->orderBy('id')->chunkById(300, function ($foods) use (&$changed, &$total, &$rows) {
            foreach ($foods as $food) {
                $total++;
                $category = FoodClassifier::classify($food->name, [
                    'calories' => $food->calories,
                    'protein_g' => $food->protein_g,
                    'carbs_g' => $food->carbs_g,
                    'fat_g' => $food->fat_g,
                    'fiber_g' => $food->fiber_g,
                ]);

                // Kategori brand (fastfood_mcdonalds, dst) hanya ada di data lama;
                // jangan ditimpa classifier yang tidak mengenal brand.
                if ($category === $food->category || str_starts_with($food->category, 'fastfood_')) {
                    continue;
                }

                if ($this->option('dry-run')) {
                    $this->line(sprintf('%s: %s -> %s', $food->name, $food->category, $category));
                } else {
                    $food->forceFill(['category' => $category])->save();
                }
                $changed++;
            }
        });

        $this->info(sprintf('%d dari %d makanan dihitung ulang%s.', $changed, $total, $this->option('dry-run') ? ' (dry run)' : ''));

        $summary = Food::query()
            ->selectRaw('category, COUNT(*) AS total')
            ->groupBy('category')
            ->orderByDesc('total')
            ->pluck('total', 'category');

        foreach ($summary as $category => $total) {
            $this->line(sprintf('  %-22s %5d', $category, $total));
        }

        return self::SUCCESS;
    }
}
