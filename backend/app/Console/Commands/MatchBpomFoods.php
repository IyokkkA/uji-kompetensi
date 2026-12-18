<?php

namespace App\Console\Commands;

use App\Models\BpomCatalogue;
use App\Models\Food;
use Illuminate\Console\Command;

/**
 * Cocokkan makanan kita dengan katalog BPOM.
 *
 * Aturan yang dipegang: **nomor kosong lebih baik daripada nomor salah.** Nomor izin hanya
 * diisi kalau nama produk dan merek benar-benar sama. Hasil "mirip" hanya dilaporkan,
 * tidak diterapkan — pencocokan longgar pernah menempelkan nomor produk yang salah
 * (mis. "Indomie Rasa Kari Ayam" menjadi es krim).
 */
class MatchBpomFoods extends Command
{
    protected $signature = 'bpom:match
        {--apply : benar-benar menulis hasil cocok ke tabel foods}
        {--limit=2000 : jumlah maksimum makanan yang diperiksa}';

    protected $description = 'Isi nomor izin BPOM untuk makanan kemasan yang cocok persis';

    public function handle(): int
    {
        $apply = (bool) $this->option('apply');
        $limit = (int) $this->option('limit');

        $catalogue = BpomCatalogue::query()->get();
        if ($catalogue->isEmpty()) {
            $this->error('Katalog BPOM kosong. Jalankan dulu: php artisan bpom:import');

            return self::FAILURE;
        }
        $this->info('Katalog BPOM: ' . $catalogue->count() . ' produk');

        $foods = Food::query()
            ->where('is_packaged', true)
            ->limit($limit)
            ->get();

        $exact = 0;
        $close = 0;
        $none = 0;

        $byCode = $catalogue->keyBy('package_code');

        foreach ($foods as $food) {
            // 1. Nomor izin kita sudah ada dan ada di katalog BPOM -> terverifikasi langsung.
            $ours = trim((string) $food->package_code);
            if ($ours !== '' && $byCode->has($ours)) {
                $exact++;
                $item = $byCode->get($ours);
                if ($apply) {
                    $food->forceFill([
                        'package_code_type' => str_starts_with($ours, 'ML') ? 'BPOM (ML)' : 'BPOM (MD)',
                        'package_registrar' => $item->registrar ?? $food->package_registrar,
                        'package_valid_until' => $item->valid_until ?? $food->package_valid_until,
                        'package_verified_at' => now(),
                    ])->save();
                    $item->forceFill(['food_id' => $food->id])->save();
                }
                $this->line(sprintf('  nomor  %-42s = %s', mb_substr($food->name, 0, 42), $ours));
                continue;
            }

            $best = null;
            $bestScore = 0.0;

            foreach ($catalogue as $item) {
                $score = ImportBpomCatalogue::similarity($food->name, $item->name);
                // Merek ikut dinilai: "Teh Botol" tanpa "Sosro" bukan produk yang sama.
                $brand = trim((string) $item->brand);
                if ($brand !== '' && stripos($food->name, $brand) !== false) {
                    $score += 0.25;
                }
                if ($score > $bestScore) {
                    $best = $item;
                    $bestScore = $score;
                }
            }

            /*
             * Dua jalan menuju "cocok persis":
             *   a. semua kata nama kita ada di nama BPOM, dan merek BPOM juga disebut
             *      (nama resmi BPOM memang lebih panjang, mis. "Sarden Dalam Saus Tomat
             *      Sardines In Tomato Sauce");
             *   b. skor kemiripan penuh.
             * Merek wajib ikut, supaya produk bermerek lain tidak ikut tertempel.
             */
            $subset = false;
            if ($best) {
                $ourTokens = ImportBpomCatalogue::tokens($food->name);
                $theirText = strtolower($best->name . ' ' . (string) $best->brand);
                $brand = strtolower(trim((string) $best->brand));
                $brandOk = $brand !== '' && str_contains(strtolower($food->name), $brand);
                $subset = count($ourTokens) >= 2
                    && $brandOk
                    && count(array_diff($ourTokens, ImportBpomCatalogue::tokens($theirText))) === 0;
            }

            // Ambang tinggi: hanya nama yang benar-benar sama yang diterapkan.
            if ($best && ($subset || $bestScore >= 1.0)) {
                $exact++;
                if ($apply) {
                    $food->forceFill([
                        'package_code' => $best->package_code,
                        'package_code_type' => str_starts_with($best->package_code, 'ML') ? 'BPOM (ML)' : 'BPOM (MD)',
                        'package_registrar' => $best->registrar,
                        'package_valid_until' => $best->valid_until,
                        'package_verified_at' => now(),
                    ])->save();

                    $best->forceFill(['food_id' => $food->id])->save();
                }
                $this->line(sprintf('  cocok  %-42s -> %s', mb_substr($food->name, 0, 42), $best->package_code));
            } elseif ($best && $bestScore >= 0.7) {
                $close++;
                $this->line(sprintf('  mirip  %-42s ~ %s (%s)', mb_substr($food->name, 0, 42), $best->name, $best->package_code));
            } else {
                $none++;
            }
        }

        $this->newLine();
        $this->info(sprintf(
            'Cocok persis: %d · mirip (tidak diterapkan): %d · tanpa pasangan: %d%s',
            $exact, $close, $none, $apply ? '' : ' (mode laporan — tambahkan --apply untuk menyimpan)'
        ));

        return self::SUCCESS;
    }
}
