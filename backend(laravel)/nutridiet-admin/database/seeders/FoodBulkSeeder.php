<?php

namespace Database\Seeders;

use App\Models\Food;
use App\Models\User;
use App\Support\FoodClassifier;
use Illuminate\Database\Seeder;

/**
 * Menambahkan 1.500 makanan & minuman baru dari database/data/foods_bulk.csv.
 *
 * CSV berformat: nama|kalori|protein|karbo|lemak|serat|sajian(ml/gram)|deskripsi
 * Kolom kategori tidak ada — kategori ditebak otomatis oleh FoodClassifier
 * memakai nama dan profil gizinya, jadi data mentah tetap ringkas.
 *
 * Seeder aman dijalankan berkali-kali: nama yang sudah ada dilewati.
 */
class FoodBulkSeeder extends Seeder
{
    /** Berapa item dari CSV ini yang seharusnya ada di database. */
    private const TARGET = 1500;

    private const CSV = 'database/data/foods_bulk.csv';

    public function run(): void
    {
        $path = base_path(self::CSV);
        if (! is_file($path)) {
            $this->command?->error("Berkas data tidak ditemukan: " . self::CSV);

            return;
        }

        $admin = User::where('is_admin', true)->first();

        // Nama yang sudah ada di database, huruf kecil semua, untuk cegah duplikat.
        $existing = Food::query()->pluck('name')
            ->map(fn ($name) => mb_strtolower(trim($name), 'UTF-8'))
            ->flip();

        // Hitung dulu berapa baris CSV yang sudah masuk, supaya menjalankan ulang
        // seeder hanya menambah kekurangannya sampai total 1.500 item dari CSV.
        $all = iterator_to_array($this->readCsv($path), false);
        $present = 0;
        foreach ($all as $row) {
            if ($existing->has(mb_strtolower($row['name'], 'UTF-8'))) {
                $present++;
            }
        }

        $needed = max(0, self::TARGET - $present);
        $rows = [];
        $skipped = 0;

        foreach ($all as $row) {
            $key = mb_strtolower($row['name'], 'UTF-8');
            if ($existing->has($key)) {
                continue;
            }
            if (count($rows) >= $needed) {
                $skipped++;
                continue;
            }
            $existing[$key] = true;
            $rows[] = $row;
        }

        $now = now();
        $rows = array_map(static function (array $row) use ($admin, $now) {
            return [
                'category' => $row['category'],
                'name' => $row['name'],
                'calories' => $row['calories'],
                'protein_g' => $row['protein_g'],
                'carbs_g' => $row['carbs_g'],
                'fat_g' => $row['fat_g'],
                'fiber_g' => $row['fiber_g'],
                'serving_size_ml' => $row['serving_size_ml'],
                'description' => $row['description'],
                'is_active' => true,
                'created_by' => $admin?->id,
                'created_at' => $now,
                'updated_at' => $now,
            ];
        }, $rows);

        foreach (array_chunk($rows, 250) as $chunk) {
            Food::insert($chunk);
        }

        $this->command?->info(sprintf(
            'Ditambahkan %d makanan baru (%d dilewati karena sudah ada). Total di database: %d',
            count($rows),
            $skipped,
            Food::count()
        ));

        $summary = Food::query()
            ->selectRaw('category, COUNT(*) AS total')
            ->groupBy('category')
            ->orderByDesc('total')
            ->pluck('total', 'category');

        foreach ($summary as $category => $total) {
            $this->command?->line(sprintf('  %-16s %5d', $category, $total));
        }
    }

    /**
     * @return \Generator<int, array<string, mixed>>
     */
    private function readCsv(string $path): \Generator
    {
        $handle = fopen($path, 'r');
        if ($handle === false) {
            return;
        }

        try {
            while (($line = fgets($handle)) !== false) {
                $line = trim($line);
                if ($line === '' || str_starts_with($line, '#')) {
                    continue;
                }

                $parts = explode('|', $line);
                if (count($parts) < 7) {
                    continue;
                }

                [$name, $calories, $protein, $carbs, $fat, $fiber, $serving] = $parts;
                $description = $parts[7] ?? null;

                $nutrition = [
                    'calories' => (int) round((float) $calories),
                    'protein_g' => round((float) $protein, 1),
                    'carbs_g' => round((float) $carbs, 1),
                    'fat_g' => round((float) $fat, 1),
                    'fiber_g' => round((float) $fiber, 1),
                ];

                yield [
                    'name' => trim($name),
                    'category' => FoodClassifier::classify($name, $nutrition),
                    'calories' => $nutrition['calories'],
                    'protein_g' => $nutrition['protein_g'],
                    'carbs_g' => $nutrition['carbs_g'],
                    'fat_g' => $nutrition['fat_g'],
                    'fiber_g' => $nutrition['fiber_g'] > 0 ? $nutrition['fiber_g'] : null,
                    'serving_size_ml' => (int) round((float) $serving) ?: 100,
                    'description' => $description !== null ? trim($description) : null,
                ];
            }
        } finally {
            fclose($handle);
        }
    }
}
