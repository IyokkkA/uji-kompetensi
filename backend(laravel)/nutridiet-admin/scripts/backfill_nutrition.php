<?php

/**
 * Mengisi nilai gizi untuk makanan katalog BPOM yang belum punya angka gizi.
 *
 * Latar belakang: 1.842 dari 3.861 baris katalog hanya membawa data pendaftaran BPOM
 * (nama + nomor izin) tanpa nilai gizi, sehingga di aplikasi tampil 0 kcal dan tidak
 * bisa dicatat. Mengambil satu per satu dari label kemasan tidak realistis, jadi
 * skrip ini memakai komposisi khas per 100 g untuk JENIS produknya (biskuit, abon,
 * sosis, teh kering, dan seterusnya), diambil dari nilai TKPI/USDA untuk kelompok
 * yang sama.
 *
 * Angka ini perkiraan, bukan hasil pembacaan label. Karena itu:
 *   - source ditulis "estimasi" (bukan "kemasan"), sehingga bisa dibedakan kapan saja;
 *   - description diberi catatan bahwa nilainya perkiraan;
 *   - baris yang tidak cocok dengan jenis mana pun DIBIARKAN tanpa gizi (lebih baik
 *     kosong daripada angka karangan).
 *
 * Jalankan:  php scripts/backfill_nutrition.php            (tulis ke database)
 *            php scripts/backfill_nutrition.php --dry-run  (hitung saja)
 */

require __DIR__ . '/../vendor/autoload.php';

$app = require_once __DIR__ . '/../bootstrap/app.php';
$app->make(Illuminate\Contracts\Console\Kernel::class)->bootstrap();

use App\Models\Food;

$dryRun = in_array('--dry-run', $argv, true);

/**
 * Tabel jenis produk: [pola nama, kcal, protein, karbo, lemak, serat per 100 g].
 * Urutan penting: pola yang lebih khusus harus di atas yang lebih umum
 * ("es krim" sebelum "krim", "selai kacang" sebelum "kacang").
 */
$table = [
    // ---- minuman
    ['/teh\s+(kering|celup|hitam kering|hijau kering|oolong|putih)/i', 130, 20.0, 30.0, 1.0, 8.0],
    ['/(teh|jasmine|matcha|hojicha|genmaicha|oolong)/i', 30, 0.1, 7.5, 0.0, 0.0],
    ['/(kopi instan|kopi bubuk|kopi hitam)/i', 350, 12.0, 40.0, 12.0, 0.0],
    ['/(kopi susu|latte|cappuccino|kopi)/i', 90, 2.5, 12.0, 3.5, 0.0],
    ['/(madu|honey)/i', 300, 0.3, 82.0, 0.0, 0.0],
    ['/(sirup|gula cair|gfk)/i', 300, 0.0, 75.0, 0.0, 0.0],
    ['/(jus|juice|nektar|buah dalam kemasan)/i', 50, 0.3, 12.0, 0.0, 0.3],
    ['/(air kelapa|coconut water)/i', 20, 0.2, 4.0, 0.1, 0.2],
    ['/(susu bubuk|krimer|creamer)/i', 500, 20.0, 45.0, 26.0, 0.0],
    ['/(susu|milk)/i', 60, 3.0, 5.0, 3.0, 0.0],
    ['/(minuman serbuk|serbuk minuman|bubuk minuman|minuman bubuk)/i', 380, 1.0, 95.0, 0.5, 0.0],
    ['/(minuman berenergi|energy drink|isotonik)/i', 60, 0.0, 15.0, 0.0, 0.0],
    ['/(minuman|seduhan|sari buah|mineral|soda)/i', 40, 0.1, 10.0, 0.0, 0.0],

    // ---- camilan
    ['/(biskuit|biscuit|malkist|krekers|crackers|kukis|cookies|kafferep)/i', 480, 6.5, 66.0, 20.0, 2.5],
    ['/(wafer)/i', 500, 5.5, 64.0, 24.0, 1.5],
    ['/(sereal|cereal|muesli|granola|oat)/i', 390, 8.0, 78.0, 4.0, 5.0],
    ['/(keripik|kerupuk|chips|stick|stik)/i', 500, 5.0, 60.0, 27.0, 2.0],
    ['/(ekstrudat|snack|ringan|makaronik|kentang goreng)/i', 470, 6.0, 68.0, 18.0, 2.0],
    ['/(permen|kembang gula|candy|jelly bean|mint)/i', 380, 2.0, 90.0, 1.0, 0.0],
    ['/(cokelat|chocolate|compound|kakao|cocoa)/i', 540, 6.0, 55.0, 33.0, 3.0],
    ['/(es krim|ice cream|gelato|es loli|es puter)/i', 210, 3.5, 26.0, 11.0, 0.5],
    ['/(puding|jeli|agar)/i', 90, 1.0, 22.0, 0.2, 0.3],
    ['/(selai|jam|spread|marmalade)/i', 250, 0.6, 62.0, 0.2, 1.0],
    ['/(selai kacang|peanut butter)/i', 590, 25.0, 20.0, 50.0, 5.0],

    // ---- bumbu
    ['/(kecap)/i', 90, 6.0, 15.0, 0.0, 0.0],
    ['/(saus|saos|mayones|mayonnaise|dressing)/i', 100, 1.5, 20.0, 1.5, 0.5],
    ['/(sambal)/i', 80, 2.0, 10.0, 4.0, 1.0],
    ['/(garam|bumbu|bubuk bumbu|penyedap|kaldu|perasa)/i', 150, 8.0, 20.0, 4.0, 1.0],
    ['/(margarin|mentega|butter|margarine)/i', 720, 0.7, 0.5, 81.0, 0.0],
    ['/(minyak)/i', 880, 0.0, 0.0, 100.0, 0.0],

    // ---- lauk pauk
    ['/(abon)/i', 430, 22.0, 15.0, 30.0, 1.0],
    ['/(dendeng|jerky)/i', 430, 35.0, 10.0, 28.0, 0.0],
    ['/(kornet|corned)/i', 250, 12.0, 5.0, 20.0, 0.0],
    ['/(sosis|sausage|frankfurter)/i', 300, 12.0, 6.0, 26.0, 0.0],
    ['/(naget|nugget)/i', 270, 13.0, 15.0, 18.0, 0.5],
    ['/(bakso|bola daging)/i', 200, 12.0, 12.0, 12.0, 0.5],
    ['/(keju|cheese)/i', 330, 22.0, 3.0, 26.0, 0.0],
    ['/(telur|egg)/i', 150, 12.0, 1.0, 11.0, 0.0],
    ['/(tempe)/i', 190, 19.0, 9.0, 11.0, 4.0],
    ['/(tahu|tofu)/i', 80, 8.0, 2.0, 5.0, 1.0],
    ['/(teri|ikan asin|pindang|ikan)/i', 150, 20.0, 1.0, 7.0, 0.0],
    ['/(ayam|chicken)/i', 190, 18.0, 2.0, 12.0, 0.0],
    ['/(daging|sapi|beef|kambing)/i', 220, 19.0, 1.0, 15.0, 0.0],
    ['/(udang|seafood|cumi|kerang)/i', 100, 18.0, 1.0, 2.0, 0.0],

    // ---- makanan pokok
    ['/(mie|mi instan|noodle|pasta|spaghetti|bihun|kwetiau)/i', 400, 9.0, 60.0, 14.0, 2.0],
    ['/(roti|bread|bun|bagel|tortilla)/i', 280, 8.0, 50.0, 5.0, 2.5],
    ['/(pastel|pai|pie|kue|bolu|cake)/i', 300, 7.0, 35.0, 15.0, 1.0],
    ['/(bubur|havermout|oatmeal|bubur instan)/i', 380, 8.0, 78.0, 3.0, 3.0],
    ['/(tepung|flour|maizena|hunkwe)/i', 360, 10.0, 75.0, 1.5, 2.5],
    ['/(beras|nasi|rice)/i', 360, 7.0, 79.0, 0.7, 1.0],
    ['/(kacang|nut|almond|mede|mete)/i', 570, 25.0, 20.0, 45.0, 9.0],
    ['/(buah|fruit|jeruk|apel|mangga|pisang|stroberi)/i', 50, 0.6, 12.0, 0.2, 2.0],
    ['/(sayur|vegetable|bayam|wortel|brokoli|kol)/i', 30, 2.0, 5.0, 0.3, 2.0],
    ['/(anggur|wine|alkohol|beer|bir)/i', 80, 0.1, 3.0, 0.0, 0.0],
    ['/(larutan gula|manisan|dalam sirup|setup|koktail buah)/i', 100, 0.5, 25.0, 0.1, 1.0],
    ['/(gula|sukrosa|aren|semut|boba|jahe bubuk)/i', 380, 0.0, 95.0, 0.0, 0.0],
];

$note = 'Nilai gizi perkiraan berdasarkan jenis produk (per 100 g), bukan pembacaan label kemasan. Cocokkan dengan label bila tersedia.';

$filled = 0;
$skipped = 0;
$byGroup = [];

// chunkById, bukan chunk: query ini mengubah baris yang sedang dibaca, dan chunk
// berbasis offset akan melewati baris setiap kali hasilnya menyusut.
Food::where('nutrition_ready', false)
    ->where('calories', 0)
    ->chunkById(200, function ($rows) use (
        $table, $note, $dryRun, &$filled, &$skipped, &$byGroup
    ) {
        foreach ($rows as $food) {
            $hit = null;
            foreach ($table as $idx => $rule) {
                if (preg_match($rule[0], $food->name)) {
                    $hit = [$idx, $rule];
                    break;
                }
            }
            if ($hit === null) {
                $skipped++;
                continue;
            }
            [, $rule] = $hit;
            $byGroup[$rule[0]] = ($byGroup[$rule[0]] ?? 0) + 1;
            $filled++;

            if ($dryRun) {
                continue;
            }
            $food->calories = (int) $rule[1];
            $food->protein_g = $rule[2];
            $food->carbs_g = $rule[3];
            $food->fat_g = $rule[4];
            $food->fiber_g = $rule[5];
            $food->source = 'estimasi';
            if (blank($food->description)) {
                $food->description = $note;
            }
            $food->nutrition_ready = true;
            $food->save();
        }
    });

echo ($dryRun ? '[DRY RUN] ' : '') . "Terisi: $filled, tanpa jenis dikenal: $skipped\n";

asort($byGroup);
foreach ($byGroup as $pattern => $count) {
    printf("  %-60s %4d\n", substr($pattern, 0, 58), $count);
}
