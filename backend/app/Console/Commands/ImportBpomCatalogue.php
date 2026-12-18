<?php

namespace App\Console\Commands;

use App\Models\BpomCatalogue;
use App\Models\Food;
use Illuminate\Console\Command;
use Illuminate\Support\Facades\DB;

/**
 * Impor katalog BPOM (fakta pendaftaran) dan cocokkan dengan makanan yang sudah ada.
 *
 * Dua langkah, dua tujuan berbeda:
 *
 *   1. `bpom:import` — menyimpan seluruh produk terdaftar BPOM hasil
 *      `scripts/harvest_bpom_foods.py` ke tabel `bpom_catalogue`.
 *   2. `bpom:match` — mencari produk kita (yang bernilai gizi dari label) di katalog itu.
 *      Kalau nama + merek cocok **kuat**, nomor izin diisi dari BPOM dan ditandai
 *      terverifikasi. Kalau tidak cocok, nomor dibiarkan apa adanya (tidak dikarang).
 *
 * Nilai gizi tidak pernah diambil dari BPOM, karena BPOM tidak menerbitkannya.
 */
class ImportBpomCatalogue extends Command
{
    protected $signature = 'bpom:import
        {--file=storage/app/bpom-catalogue.json : berkas hasil harvest}
        {--match : langsung jalankan pencocokan setelah impor}';

    protected $description = 'Impor katalog produk terdaftar BPOM dan cocokkan dengan makanan kita';

    /** Kata yang terlalu umum untuk dipakai sebagai bukti kecocokan. */
    private const STOP = ['dan', 'rasa', 'dengan', 'isi', 'dari', 'untuk', 'the', 'minuman', 'makanan'];

    public function handle(): int
    {
        $path = base_path($this->option('file'));
        if (! is_file($path)) {
            $this->error("Berkas tidak ditemukan: {$path}");
            $this->line('Jalankan dulu: python scripts/harvest_bpom_foods.py');

            return self::FAILURE;
        }

        $rows = json_decode(file_get_contents($path), true) ?: [];
        $this->info('Membaca ' . count($rows) . ' produk dari katalog BPOM');

        $inserted = 0;
        DB::transaction(function () use ($rows, &$inserted) {
            foreach ($rows as $row) {
                $code = trim((string) ($row['package_code'] ?? ''));
                $name = trim((string) ($row['name'] ?? ''));
                if ($code === '' || $name === '') {
                    continue;
                }

                BpomCatalogue::updateOrCreate(
                    ['package_code' => $code],
                    [
                        'name' => $name,
                        'brand' => $row['brand'] ?? null,
                        'registrar' => $row['registrar'] ?? null,
                        'valid_until' => $row['valid_until'] ?? null,
                        // Diisi hanya kalau skrip menemukan label gizi yang cocok.
                        'kcal_100g' => $row['kcal'] ?? null,
                        'protein_g' => $row['protein_g'] ?? null,
                        'carbs_g' => $row['carbs_g'] ?? null,
                        'fat_g' => $row['fat_g'] ?? null,
                    ]
                );
                $inserted++;
            }
        });

        $this->info("Katalog BPOM tersimpan: {$inserted} produk (total: " . BpomCatalogue::count() . ')');

        if ($this->option('match')) {
            return $this->call('bpom:match');
        }

        return self::SUCCESS;
    }

    /** Kata bermakna dari sebuah teks, dipakai untuk menilai kecocokan nama. */
    public static function tokens(string $text): array
    {
        $parts = preg_split('/[^a-z0-9]+/', strtolower($text)) ?: [];

        return array_values(array_unique(array_filter(
            $parts,
            fn ($w) => strlen($w) > 2 && ! in_array($w, self::STOP, true)
        )));
    }

    /** 0..1: seberapa besar irisan kata antara dua nama produk. */
    public static function similarity(string $a, string $b): float
    {
        $left = self::tokens($a);
        $right = self::tokens($b);
        if (! $left || ! $right) {
            return 0.0;
        }

        return count(array_intersect($left, $right)) / max(count($left), 1);
    }
}
