<?php

namespace App\Console\Commands;

use App\Models\BpomCatalogue;
use App\Models\Food;
use Illuminate\Console\Command;

/**
 * Memasukkan produk katalog BPOM ke katalog makanan aplikasi.
 *
 * Kenapa dipisah dari nilai gizi: BPOM hanya menerbitkan data pendaftaran. Jadi produk
 * dimasukkan dengan `nutrition_ready = false` — namanya, nomor izinnya, dan pendaftarnya
 * sudah benar dan bisa dilihat pengguna, tetapi **belum bisa dicatat** karena kalori dan
 * makronya belum ada. Admin melengkapi gizi dari label kemasan; setelah itu produk
 * otomatis bisa dipakai.
 *
 * Tidak ada angka gizi yang dikarang di sini: kalori dibiarkan 0 dan ditandai belum siap.
 */
class ImportBpomFoods extends Command
{
    protected $signature = 'bpom:as-foods
        {--limit=4000 : jumlah maksimum produk yang dimasukkan}
        {--dry-run : hanya melaporkan, tidak menulis}';

    protected $description = 'Masukkan produk BPOM ke katalog makanan (tanpa nilai gizi)';

    /** Tebakan kategori dari kata pada nama produk, dipakai untuk satuan & tampilan. */
    private const CATEGORY_HINTS = [
        'minuman' => ['minuman', 'teh', 'kopi', 'jus', 'susu', 'air', 'sirup', 'soda',
            'isotonik', 'sari', 'nektar', 'yogurt', 'kefir', 'jamu', 'energy drink'],
        'camilan' => ['biskuit', 'wafer', 'keripik', 'kue', 'permen', 'cokelat', 'snack',
            'kerupuk', 'kacang', 'puding', 'agar', 'es krim'],
        'makanan_pokok' => ['mie', 'mi ', 'nasi', 'bubur', 'sereal', 'tepung', 'roti',
            'pasta', 'bihun', 'kwetiau'],
        'lauk_pauk' => ['sarden', 'kornet', 'nugget', 'sosis', 'bakso', 'abon', 'dendeng',
            'ikan', 'ayam', 'telur', 'tahu', 'tempe', 'kembang tahu'],
        'bumbu' => ['bumbu', 'saus', 'sambal', 'kecap', 'gula', 'garam', 'kaldu', 'minyak',
            'margarin', 'selai'],
    ];

    public function handle(): int
    {
        $limit = (int) $this->option('limit');
        $dry = (bool) $this->option('dry-run');

        $items = BpomCatalogue::query()
            ->whereNull('food_id')
            ->orderBy('id')
            ->limit($limit)
            ->get();

        if ($items->isEmpty()) {
            $this->info('Tidak ada produk BPOM baru untuk dimasukkan.');

            return self::SUCCESS;
        }

        $created = 0;
        $skipped = 0;

        foreach ($items as $item) {
            // Sudah ada makanan dengan nama yang sama? Jangan gandakan.
            $exists = Food::query()
                ->whereRaw('LOWER(name) = ?', [mb_strtolower($item->name)])
                ->exists();
            if ($exists) {
                $skipped++;
                continue;
            }

            $category = $this->categoryFor($item->name);

            if ($dry) {
                $this->line(sprintf('  + %-50s %s', mb_substr($item->name, 0, 50), $item->package_code));
                $created++;
                continue;
            }

            $food = Food::create([
                'name' => mb_substr($item->name, 0, 190),
                'category' => $category,
                'calories' => 0,
                'protein_g' => 0,
                'carbs_g' => 0,
                'fat_g' => 0,
                'fiber_g' => 0,
                'serving_size_ml' => 100,
                'basis_grams' => 100,
                'is_packaged' => true,
                'package_label' => '1 bungkus (100 g)',
                'package_code' => $item->package_code,
                'package_code_type' => str_starts_with($item->package_code, 'ML') ? 'BPOM (ML)' : 'BPOM (MD)',
                'package_registrar' => $item->registrar,
                'package_valid_until' => $item->valid_until,
                'package_verified_at' => now(),
                'source' => 'BPOM',
                'description' => 'Terdaftar BPOM. Nilai gizi belum dilengkapi dari label kemasan.',
                'is_active' => true,
                'nutrition_ready' => false,
            ]);

            $item->forceFill(['food_id' => $food->id])->save();
            $created++;
        }

        $this->info(($dry ? '[uji coba] ' : '') . "Ditambahkan: {$created} makanan · dilewati (nama sama): {$skipped}");
        $this->info('Total makanan sekarang: ' . Food::count());
        $this->line('Lengkapi gizi di /admin/foods, lalu jalankan: php artisan foods:sync-units');

        return self::SUCCESS;
    }

    private function categoryFor(string $name): string
    {
        $lower = ' ' . mb_strtolower($name) . ' ';
        foreach (self::CATEGORY_HINTS as $category => $words) {
            foreach ($words as $word) {
                if (str_contains($lower, $word)) {
                    return $category;
                }
            }
        }

        return 'camilan';
    }
}
