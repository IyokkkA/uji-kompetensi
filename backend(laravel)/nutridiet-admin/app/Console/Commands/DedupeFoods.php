<?php

namespace App\Console\Commands;

use App\Models\Food;
use Illuminate\Console\Command;

/**
 * Merapikan nama ganda di katalog makanan.
 *
 * Masalah yang diperbaiki:
 *  - Katalog restoran cepat saji menyimpan "Cheeseburger" empat kali (McDonald's,
 *    Burger King, A&W, Wendy's). Di aplikasi keempatnya tampil dengan nama sama
 *    tetapi kalori berbeda, jadi pengguna tidak tahu mana yang dipilih.
 *    Solusi: nama diberi merek, mis. "Cheeseburger McDonald's".
 *  - Baris yang benar-benar kembar (nama, kalori, dan gizi sama) dihapus, sisakan
 *    yang paling awal.
 *
 * Pemakaian:
 *   php artisan foods:dedupe --dry-run
 *   php artisan foods:dedupe
 */
class DedupeFoods extends Command
{
    protected $signature = 'foods:dedupe {--dry-run : Tampilkan rencana tanpa mengubah data}';

    protected $description = 'Beri merek pada nama ganda restoran cepat saji dan hapus baris kembar';

    private const BRANDS = [
        'fastfood_mcdonalds' => "McDonald's",
        'fastfood_burgerking' => 'Burger King',
        'fastfood_kfc' => 'KFC',
        'fastfood_aw' => 'A&W',
        'fastfood_wendys' => "Wendy's",
        'fastfood_texaschicken' => 'Texas Chicken',
        'fastfood_popeyes' => 'Popeyes',
        'fastfood_pizzahut' => 'Pizza Hut',
        'fastfood_dominos' => "Domino's",
        'fastfood_starbucks' => 'Starbucks',
        'fastfood_dunkin' => "Dunkin'",
    ];

    public function handle(): int
    {
        $dryRun = (bool) $this->option('dry-run');
        $renamed = $deleted = 0;

        $duplicateNames = Food::query()
            ->select('name')
            ->groupBy('name')
            ->havingRaw('COUNT(*) > 1')
            ->pluck('name');

        foreach ($duplicateNames as $name) {
            $rows = Food::where('name', $name)->orderBy('id')->get();

            // Kelompokkan baris kembar persis (gizi sama) supaya hanya satu yang bertahan.
            $seen = [];
            foreach ($rows as $row) {
                $signature = $row->calories . '|' . $row->protein_g . '|' . $row->carbs_g . '|' . $row->fat_g;
                if (isset($seen[$signature])) {
                    if (! $dryRun) {
                        $row->delete();
                    }
                    $deleted++;
                    continue;
                }
                $seen[$signature] = true;
            }

            $survivors = Food::where('name', $name)->orderBy('id')->get();
            if ($survivors->count() < 2) {
                continue;
            }

            // Masih ganda => berasal dari merek berbeda. Beri merek pada namanya.
            foreach ($survivors as $row) {
                $brand = self::BRANDS[$row->category] ?? null;
                if ($brand === null || str_contains($row->name, $brand)) {
                    continue;
                }
                $newName = $row->name . ' ' . $brand;
                if (Food::where('name', $newName)->exists()) {
                    continue;
                }
                if (! $dryRun) {
                    $row->forceFill(['name' => $newName])->save();
                }
                if ($renamed < 10) {
                    $this->line('  ' . $row->name . ' -> ' . $newName);
                }
                $renamed++;
            }
        }

        $this->info(sprintf(
            '%s %d nama diberi merek, %d baris kembar dihapus.',
            $dryRun ? '[dry-run]' : 'Selesai:',
            $renamed,
            $deleted
        ));

        return self::SUCCESS;
    }
}
