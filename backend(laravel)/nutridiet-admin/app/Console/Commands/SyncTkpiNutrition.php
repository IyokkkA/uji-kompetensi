<?php

namespace App\Console\Commands;

use App\Models\Food;
use Illuminate\Console\Command;

/**
 * Menyelaraskan nilai gizi dengan Tabel Komposisi Pangan Indonesia (TKPI) 2017,
 * Kementerian Kesehatan RI.
 *
 * Kenapa perlu: sebagian besar katalog awal diisi dari nilai rujukan umum (perkiraan),
 * sehingga untuk makanan Indonesia bisa meleset cukup jauh. TKPI adalah acuan resmi,
 * jadi baris yang punya padanan di TKPI ditimpa dengan nilai resmi tersebut.
 *
 * Kehati-hatian:
 *  - Hanya nama yang SAMA makanan yang dipakai (persis, atau persis + kata metode
 *    masak: segar/goreng/kukus/rebus/tumis/masakan), ditambah daftar alias manual
 *    yang sudah diperiksa satu per satu.
 *  - Tidak ada pencocokan "mirip" otomatis: "Ayam Rebus" tidak boleh mengambil nilai
 *    "Bayam Rebus", dan "Kelapa Muda" tidak boleh mengambil "Air Kelapa Muda".
 *  - Baris yang tidak punya padanan ditandai `source = estimasi`.
 *
 * Pemakaian:
 *   php artisan foods:sync-tkpi --dry-run    # lihat perubahan
 *   php artisan foods:sync-tkpi              # simpan
 */
class SyncTkpiNutrition extends Command
{
    protected $signature = 'foods:sync-tkpi {--dry-run : Tampilkan perubahan tanpa menyimpan}';

    protected $description = 'Selaraskan nilai gizi katalog dengan TKPI 2017 (Kemenkes)';

    private const REFERENCE = 'database/data/tkpi_reference.csv';

    /**
     * Kata metode pengolahan yang boleh ditambahkan pada nama dasar.
     * "Tempe Goreng" = TKPI "tempe goreng"; keduanya makanan yang sama.
     */
    /**
     * Kata tambahan yang aman: hanya yang tidak mengubah identitas makanan.
     * "Rawon" = "Rawon masakan" boleh; "Kacang Kapri" BUKAN "Kacang Kapri goreng",
     * dan "Kacang Kedelai" (kering) BUKAN "Kacang kedelai segar" (basah) — jadi
     * kata goreng/rebus/kukus/tumis/mentah/segar tidak dipakai otomatis.
     */
    private const METHOD_SUFFIXES = ['masakan', 'masak'];

    /**
     * Entri TKPI yang diukur dalam keadaan BERBEDA dari yang kita tampilkan, sehingga
     * tidak boleh dipakai menimpa nilai masakan siap saji:
     *  - "Mie Goreng" 468 kkal/100 g = mie kering/instan, bukan mie goreng matang.
     *  - "Nasi Jagung" 357 kkal/100 g = jagung kering, bukan nasi jagung matang.
     *  - "Kembang Tahu" 380 kkal/100 g = kembang tahu kering.
     */
    private const SKIP_REFERENCE = ['mie goreng', 'nasi jagung', 'kembang tahu'];

    /**
     * Alias yang diperiksa manual: nama di aplikasi => nama di TKPI.
     * Hanya diisi kalau memang makanan yang sama, bukan sekadar mirip ejaan.
     */
    private const ALIASES = [
        'nasi putih' => 'nasi',
        'nasi merah' => 'nasi beras merah',
        'nasi ketan' => 'nasi ketan',
        'nasi uduk' => 'nasi uduk',
        'nasi kuning' => 'nasi kuning',
        'nasi goreng' => 'nasi goreng',
        'nasi rames' => 'nasi rames',
        'bubur nasi' => 'bubur',
        'bubur ayam' => 'bubur ayam',
        'lontong' => 'lontong',
        'ketupat' => 'ketupat',
        'roti tawar' => 'roti putih',
        'mie basah' => 'mie basah',
        'mie ayam' => 'mie ayam',
        'mie goreng' => 'mie goreng',
        'bihun' => 'bihun',
        'bihun goreng' => 'bihun goreng',
        'kentang' => 'kentang',
        'kentang rebus' => 'kentang rebus',
        'ubi jalar rebus' => 'ubi jalar kuning kukus',
        'ubi jalar kukus' => 'ubi jalar kuning kukus',
        'ubi jalar merah' => 'ubi jalar merah',
        'ubi cilembu bakar' => 'ubi cilembu',
        'singkong rebus' => 'singkong kukus',
        'singkong goreng' => 'singkong goreng',
        'talas kukus' => 'talas bogor kukus',
        'jagung rebus' => 'jagung kuning pipil rebus',
        'jagung pipil rebus' => 'jagung kuning pipil rebus',
        'telur ayam rebus' => 'telur ayam',
        'telur rebus' => 'telur ayam',
        'telur dadar' => 'telur ayam dadar',
        'telur mata sapi' => 'telur ayam ceplok',
        'telur kampung rebus' => 'telur ayam kampung',
        'telur bebek rebus' => 'telur bebek tambak segar',
        'telur putih rebus' => 'telur ayam bagian putih',
        'telur kuning' => 'telur ayam bagian kuning',
        'tahu putih' => 'tahu',
        'tahu goreng' => 'tahu goreng',
        'tahu telur' => 'tahu telur',
        'tempe goreng' => 'tempe goreng',
        'oncom' => 'oncom',
        'daging ayam' => 'ayam',
        'dada ayam fillet' => 'ayam',
        'daging sapi' => 'daging sapi',
        'daging kambing' => 'daging kambing',
        'ikan mas goreng' => 'ikan mas goreng',
        'ikan bandeng presto' => 'ikan bandeng presto masakan',
        'susu sapi full cream' => 'susu sapi',
        'susu bubuk full cream' => 'susu bubuk',
        'susu kedelai manis' => 'susu kedelai',
        'susu kental manis' => 'susu kental manis',
        'susu kambing' => 'susu kambing',
        'gula pasir' => 'gula putih',
        'gula merah' => 'gula aren',
        'minyak goreng sawit' => 'minyak kelapa sawit',
        'minyak zaitun' => 'minyak zaitun',
        'minyak kelapa' => 'minyak kelapa',
        'minyak wijen' => 'minyak wijen',
        'daging kelapa segar' => 'kelapa setengah tua daging',
        'bayam segar' => 'bayam segar',
        'bayam merah' => 'bayam merah segar',
        'kangkung' => 'kangkung',
        'sawi hijau' => 'sawi',
        'sawi putih' => 'sawi putih pecai segar',
        'wortel' => 'wortel segar',
        'tomat merah' => 'tomat merah segar',
        'terong ungu' => 'terong',
        'labu siam' => 'labu siam',
        'labu kuning' => 'labu kuning segar',
        'labu air' => 'labu air',
        'buncis' => 'buncis',
        'bawang merah' => 'bawang merah',
        'bawang putih' => 'bawang putih',
        'bawang bombay' => 'bawang bombay',
        'bawang daun' => 'daun bawang',
        'cabe rawit' => 'cabai rawit segar',
        'cabe merah besar' => 'cabai merah segar',
        'cabe hijau besar' => 'cabai hijau segar',
        'daun bawang' => 'daun bawang',
        'pisang ambon' => 'pisang ambon',
        'pisang kepok' => 'pisang kepok segar',
        'pisang mas kirana' => 'pisang mas',
        'pisang raja' => 'pisang raja',
        'salak pondoh' => 'salak pondoh segar',
        'apel merah' => 'apel',
        'apel hijau' => 'apel malang segar',
        'jeruk manis' => 'jeruk manis',
        'jeruk nipis' => 'jeruk nipis',
        'mangga harum manis' => 'mangga harum manis',
        'pepaya california' => 'pepaya segar',
        'semangka merah' => 'semangka',
        'alpukat mentega' => 'alpukat segar',
        'nanas madu' => 'nanas palembang segar',
        'buah naga merah' => 'buah naga merah segar',
        'buah naga putih' => 'buah naga putih segar',
        'jambu biji merah' => 'jambu biji',
        'kedondong' => 'kedondong segar',
        'sirsak' => 'sirsak',
        'duku langsat' => 'duku',
        'manggis' => 'manggis',
        'rambutan' => 'rambutan',
        'markisa ungu' => 'markisa segar',
        'sawo' => 'sawo manila segar',
        'sukun' => 'sukun tua segar',
        'nangka matang' => 'nangka masak di pohon',
    ];

    public function handle(): int
    {
        $path = base_path(self::REFERENCE);
        if (! is_file($path)) {
            $this->error('Berkas rujukan TKPI tidak ada: ' . self::REFERENCE);

            return self::FAILURE;
        }

        $reference = $this->loadReference($path);
        $this->info('Baris rujukan TKPI: ' . count($reference));

        $dryRun = (bool) $this->option('dry-run');
        $updated = $skipped = $changedTotal = 0;
        $examples = [];

        Food::query()->orderBy('id')->chunkById(300, function ($foods) use (
            $reference, $dryRun, &$updated, &$skipped, &$changedTotal, &$examples
        ) {
            foreach ($foods as $food) {
                $hit = $this->lookup($reference, $food->name);

                if ($hit === null) {
                    // Tandai sebagai perkiraan supaya aplikasi bisa memberi keterangan.
                    if ($food->source !== 'estimasi') {
                        if (! $dryRun) {
                            $food->forceFill(['source' => 'estimasi'])->save();
                        }
                    }
                    $skipped++;
                    continue;
                }

                [$kcal, $protein, $carbs, $fat, $fiber, $refName] = $hit;

                $same = (int) round($kcal) === (int) $food->calories
                    && abs($protein - (float) $food->protein_g) < 0.11
                    && abs($carbs - (float) $food->carbs_g) < 0.11
                    && abs($fat - (float) $food->fat_g) < 0.11;

                if ($same && $food->source === 'tkpi') {
                    continue;
                }

                if (abs((int) round($kcal) - (int) $food->calories) >= 20) {
                    $changedTotal++;
                    if (count($examples) < 15) {
                        $examples[] = sprintf(
                            '%-28s %5d -> %4d kcal  (%s)',
                            mb_substr($food->name, 0, 28),
                            $food->calories,
                            (int) round($kcal),
                            $refName
                        );
                    }
                }

                if (! $dryRun) {
                    $food->forceFill([
                        'calories' => (int) round($kcal),
                        'protein_g' => round($protein, 1),
                        'carbs_g' => round($carbs, 1),
                        'fat_g' => round($fat, 1),
                        'fiber_g' => $fiber !== null ? round($fiber, 1) : $food->fiber_g,
                        // TKPI selalu per 100 g, jadi porsi saji ikut diseragamkan.
                        'serving_size_ml' => 100,
                        'description' => mb_substr($refName, 0, 1) . mb_substr($refName, 1) . ' per 100 g (TKPI 2017)',
                        'source' => 'tkpi',
                    ])->save();
                }
                $updated++;
            }
        });

        foreach ($examples as $line) {
            $this->line('  ' . $line);
        }

        $this->info(sprintf(
            '%s %d baris diselaraskan dengan TKPI, %d baris tetap estimasi, %d berubah >= 20 kcal.',
            $dryRun ? '[dry-run]' : 'Selesai:',
            $updated,
            $skipped,
            $changedTotal
        ));

        return self::SUCCESS;
    }

    /**
     * @return array<string, array{0: float, 1: float, 2: float, 3: float, 4: ?float, 5: string}>
     */
    private function loadReference(string $path): array
    {
        $ref = [];
        $handle = fopen($path, 'r');
        fgetcsv($handle);   // header: name,kcal,protein_g,carbs_g,fat_g,fiber_g

        while (($row = fgetcsv($handle)) !== false) {
            if (count($row) < 5 || trim((string) $row[0]) === '') {
                continue;
            }
            $key = $this->normalize($row[0]);
            $ref[$key] = [
                (float) $row[1], (float) $row[2], (float) $row[3], (float) $row[4],
                isset($row[5]) && $row[5] !== '' ? (float) $row[5] : null,
                trim((string) $row[0]),
            ];
        }
        fclose($handle);

        return $ref;
    }

    /**
     * Cari padanan TKPI untuk satu nama, dari yang paling pasti ke yang longgar.
     *
     * @param  array<string, array{0: float, 1: float, 2: float, 3: float, 4: ?float, 5: string}>  $reference
     * @return array{0: float, 1: float, 2: float, 3: float, 4: ?float, 5: string}|null
     */
    private function lookup(array $reference, string $name): ?array
    {
        $key = $this->normalize($name);

        if (in_array($key, self::SKIP_REFERENCE, true)) {
            return null;
        }

        if (isset($reference[$key])) {
            return $reference[$key];
        }

        $alias = self::ALIASES[$key] ?? null;
        if ($alias !== null && isset($reference[$this->normalize($alias)])) {
            return $reference[$this->normalize($alias)];
        }

        // Sama makanan, hanya berbeda penanda metode masak (mis. "Tempe" -> "tempe goreng").
        // Arah sebaliknya SENGAJA tidak dipakai: "Bihun Rebus" bukan "Bihun" (yang di TKPI
        // adalah bihun kering), dan "Ayam Goreng" bukan "ayam" (daging mentah).
        foreach (self::METHOD_SUFFIXES as $suffix) {
            $candidate = $key . ' ' . $suffix;
            if (isset($reference[$candidate])) {
                return $reference[$candidate];
            }
        }

        return null;
    }

    private function normalize(string $value): string
    {
        $value = mb_strtolower(trim($value), 'UTF-8');
        $value = str_replace(['-', '/', ',', '.', '(', ')'], ' ', $value);
        $value = preg_replace('/\s+/', ' ', $value) ?? $value;

        return trim($value);
    }
}
