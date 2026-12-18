<?php

namespace App\Console\Commands;

use App\Models\Food;
use App\Models\FoodUnit;
use Illuminate\Console\Command;
use Illuminate\Support\Facades\DB;

/**
 * Mengisi tabel `food_units` untuk semua makanan.
 *
 * Prinsipnya: jangan mengarang angka.
 *
 * - Satuan massa (gram, ons, kilogram) selalu ada dan pasti. 1 ons = 100 g, 1 kg = 1000 g.
 * - Satuan rumah tangga (sdm, sdt, gelas, centong, potong) diberi tanda `is_estimate`
 *   karena beratnya bergantung pada jenis dan kepadatan makanan. Aplikasi menampilkan
 *   tanda "≈" untuk satuan ini supaya pengguna tahu itu perkiraan.
 * - Buah memakai berat rata-rata bagian yang bisa dimakan (bukan berat utuh).
 * - Produk kemasan memakai berat sajian dari baris `foods` itu sendiri (basis_grams),
 *   jadi tidak perlu memilih satuan lagi.
 */
class SyncFoodUnits extends Command
{
    protected $signature = 'foods:sync-units';
    protected $description = 'Isi satuan (gram/ons/kg/sdm/sdt/gelas/dll) untuk semua makanan';

    /** Berat rata-rata bagian buah yang bisa dimakan, dalam gram. */
    private const FRUIT_GRAMS = [
        'apel' => 182, 'pir' => 178, 'jeruk' => 131, 'pisang' => 118, 'mangga' => 200,
        'pepaya' => 145, 'semangka' => 280, 'melon' => 160, 'alpukat' => 150, 'salak' => 65,
        'rambutan' => 25, 'duku' => 20, 'manggis' => 100, 'jambu' => 90, 'kiwi' => 75,
        'stroberi' => 12, 'anggur' => 5, 'tomat' => 123, 'nangka' => 165, 'sawo' => 100,
        'markisa' => 18, 'lemon' => 84, 'kurma' => 8, 'kelengkeng' => 10,
    ];

    /** Kata kunci merek/produk kemasan yang gizi dan porsinya tercantum di kemasan. */
    private const PACKAGED_KEYWORDS = [
        'indomie', 'sarimi', 'sedaap', 'pop mie', 'supermi', 'wai wai',
        'oreo', 'chitato', 'lays', 'taro', 'qtela', 'tango', 'beng beng', 'astor',
        'silverqueen', 'cadbury', 'nabati', 'richeese', 'biskuat', 'prochiz', 'gery',
        'teh botol', 'ultra', 'milo', 'dancow', 'kapal api', 'good day', 'kopiko',
        'nescafe', 'pocari', 'aqua', 'cimory', 'yakult', 'frestea', 'floridana',
        'hilo', 'bear brand', 'hydro coco', 'ale-ale', 'tebs', 'sosro', 'coca-cola',
        'fanta', 'sprite', 'pepsi', 'red bull', 'kratingdaeng', 'mizone', 'isoplus',
        'you c1000', 'buavita', 'pulpy',
    ];

    public function handle(): int
    {
        DB::table('food_units')->delete();

        $packaged = 0;
        $created = 0;

        Food::query()->orderBy('id')->chunk(200, function ($foods) use (&$packaged, &$created) {
            foreach ($foods as $food) {
                $basis = (int) ($food->basis_grams ?: ($food->serving_size_ml ?: 100));
                // Produk hasil impor sudah ditandai kemasan beserta porsinya: hormati itu.
                $isPackaged = $food->is_packaged
                    || ($this->looksPackaged($food)
                        && in_array($food->category, ['minuman', 'junkfood', 'camilan', 'makanan_pokok'], true));

                if ($basis !== (int) $food->basis_grams) {
                    $food->forceFill(['basis_grams' => $basis])->saveQuietly();
                }

                $units = [];
                // ---- pasti ----
                $isDrink = $food->category === 'minuman';
                // Gram hanya jadi pilihan awal kalau tidak ada satuan porsi/gelas yang wajar.
                $portion = $this->portionGrams($food);
                $hasHousehold = $portion !== null || in_array($food->category, ['buah', 'bumbu'], true);
                $units[] = ['gram', 'massa', 1, false, ! $isDrink && ! $isPackaged && ! $hasHousehold, 10];
                $units[] = ['ons', 'massa', 100, false, false, 20];
                $units[] = ['kg', 'massa', 1000, false, false, 30];
                if ($isDrink) {
                    // Minuman diukur per gelas (240 ml) seperti kebiasaan di rumah;
                    // ml tetap tersedia untuk angka presisi.
                    $units[] = ['ml', 'massa', 1, true, false, 5];
                    if (! $isPackaged) {
                        $units[] = ['gelas', 'rumah', 240, true, true, 45];
                        $units[] = ['gelas besar', 'rumah', 350, true, false, 46];
                        $units[] = ['botol', 'rumah', 450, true, false, 47];
                    }
                }

                // ---- takaran rumah tangga ----
                foreach ($this->householdUnits($food, $basis) as $unit) {
                    // Produk kemasan: "potong" bentrok dengan "bungkus", jadi dilewati.
                    if ($isPackaged && in_array($unit[0], ['potong'], true)) {
                        continue;
                    }
                    $units[] = $unit;
                }

                // ---- kemasan ----
                if ($isPackaged) {
                    $label = $food->package_label
                        ? preg_replace('/^1\s+(\S+).*$/u', '$1', $food->package_label)
                        : $this->packageLabel($food);
                    $label = $label ?: 'bungkus';
                    $units[] = [$label, 'sajian', $basis, false, true, 5];
                    $food->forceFill([
                        'is_packaged' => true,
                        'package_label' => '1 '.$label.' ('.$basis.($isDrink ? ' ml' : ' g').')',
                    ])->saveQuietly();
                    $packaged++;
                } elseif ($portion !== null) {
                    // Satu porsi wajar menurut jenis masakannya (lihat portionGrams()).
                    $units[] = ['porsi', 'sajian', $portion, true, ! $isPackaged, 40];
                }

                foreach ($units as [$label, $kind, $grams, $estimate, $default, $order]) {
                    FoodUnit::updateOrCreate(
                        ['food_id' => $food->id, 'label' => $label],
                        [
                            'kind' => $kind,
                            'grams' => $grams,
                            'is_estimate' => $estimate,
                            'is_default' => $default,
                            'sort_order' => $order,
                        ]
                    );
                    $created++;
                }
            }
        });

        $this->info("Satuan dibuat: {$created} baris untuk ".Food::count()." makanan.");
        $this->info("Ditandai sebagai produk kemasan: {$packaged}.");

        return self::SUCCESS;
    }

    /** Satuan rumah tangga yang wajar untuk kategori makanan ini. */
    private function householdUnits(Food $food, int $basis): array
    {
        return match (true) {
            $food->category === 'minuman' => [],
            $food->category === 'bumbu' => [
                ['sdm', 'rumah', 15, true, false, 50],
                ['sdt', 'rumah', 5, true, false, 60],
            ],
            $food->category === 'makanan_pokok' => [
                ['centong', 'rumah', 100, true, false, 50],
                ['piring', 'rumah', 200, true, false, 60],
            ],
            $food->category === 'sayur' => [
                ['mangkuk', 'rumah', 100, true, false, 50],
                ['sdm', 'rumah', 15, true, false, 60],
            ],
            $food->category === 'lauk_pauk' => [
                ['potong', 'rumah', 50, true, false, 50],
                ['sdm', 'rumah', 15, true, false, 60],
            ],
            $food->category === 'buah' => $this->fruitUnits($food),
            in_array($food->category, ['camilan', 'junkfood'], true) => [
                ['potong', 'rumah', 30, true, false, 50],
            ],
            default => [],
        };
    }

    /**
     * Perkiraan berat satu porsi menurut jenis makanan.
     *
     * Angka ini perkiraan (ditandai "≈" di aplikasi), tetapi urutannya masuk akal:
     * sepiring nasi jauh lebih berat daripada satu potong lauk. Untuk hidangan yang
     * barisnya memang sudah satu sajian (fastfood, western, japanese, korean, chinese),
     * berat porsi diambil dari `basis_grams` baris itu sendiri.
     */
    private function portionGrams(Food $food): ?int
    {
        return match (true) {
            $food->category === 'makanan_pokok' => 200,
            $food->category === 'lauk_pauk' => 100,
            $food->category === 'sayur' => 100,
            $food->category === 'buah' => 150,
            in_array($food->category, ['camilan', 'junkfood'], true) => 50,
            $food->category === 'bumbu' => null,
            $food->category === 'minuman' => null,
            str_starts_with((string) $food->category, 'fastfood') => (int) ($food->basis_grams ?: 250),
            in_array($food->category, ['western', 'japanese', 'korean', 'chinese'], true) => (int) ($food->basis_grams ?: 250),
            default => null,
        };
    }

    /** Buah: pakai berat bagian yang bisa dimakan kalau namanya dikenali. */
    private function fruitUnits(Food $food): array
    {
        $name = mb_strtolower($food->name);
        foreach (self::FRUIT_GRAMS as $fruit => $grams) {
            if (str_contains($name, $fruit)) {
                return [['buah', 'rumah', $grams, true, false, 50]];
            }
        }

        return [['potong', 'rumah', 100, true, false, 50]];
    }

    private function looksPackaged(Food $food): bool
    {
        $name = mb_strtolower($food->name);
        foreach (self::PACKAGED_KEYWORDS as $keyword) {
            if (str_contains($name, $keyword)) {
                return true;
            }
        }

        return false;
    }

    private function packageLabel(Food $food): string
    {
        $name = mb_strtolower($food->name);

        return match (true) {
            $food->category === 'minuman' => 'botol',
            str_contains($name, 'mie') => 'sachet',
            str_contains($name, 'biskuit') || str_contains($name, 'oreo')
                || str_contains($name, 'beng beng') => 'bungkus',
            default => 'bungkus',
        };
    }
}
