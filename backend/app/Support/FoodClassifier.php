<?php

namespace App\Support;

/**
 * Menebak kategori sebuah makanan dari namanya + profil gizinya.
 *
 * Dipakai FoodBulkSeeder supaya dataset besar tidak perlu diberi kategori
 * manual, dan dipakai `php artisan foods:reclassify` untuk menghitung ulang.
 *
 * Tiga tahap, dari yang paling pasti:
 *   1. PREFIX_RULES  - kata kunci di AWAL nama ("Es Campur" = minuman,
 *                      "Risoles"/"Kentang Wedges" jangan ikut jadi minuman).
 *   2. CONTAINS_RULES - kata kunci di mana pun di dalam nama.
 *   3. fromNutrition - cadangan terakhir dari komposisi gizi per 100 g.
 */
class FoodClassifier
{
    /** Kategori yang dikenal aplikasi Android (lihat FoodsActivity#groupOrder). */
    public const CATEGORIES = [
        'makanan_pokok', 'lauk_pauk', 'sayur', 'buah', 'minuman',
        'camilan', 'bumbu', 'japanese', 'korean', 'chinese', 'western', 'junkfood',
    ];

    /**
     * Aturan awalan nama, dievaluasi berurutan.
     *
     * @var array<int, array{0: string, 1: array<int, string>}>
     */
    private const PREFIX_RULES = [
        // Sambal goreng = lauk, bukan bumbu.
        ['lauk_pauk', ['sambal goreng']],
        // Bahan dapur yang namanya mirip makanan lain.
        ['bumbu', [
            'air asam jawa', 'jeruk nipis peras', 'bawang merah goreng',
            'daun salam', 'daun jeruk', 'kelapa sangrai', 'kelapa kering',
            'susu evaporasi', 'susu bubuk', 'susu kental manis', 'susu skim',
            'serbuk', 'tepung ', 'selai ', 'sambal ', 'saus ', 'minyak ', 'kaldu ',
        ]],
        // Hidangan penutup / gorengan yang namanya diawali bahan buah.
        ['camilan', [
            'es krim', 'ice cream', 'gelato', 'soft serve', 'es potong',
            'pisang goreng', 'pisang molen', 'pisang nugget', 'pisang coklat',
            'pisang split', 'nugget pisang', 'lumpia', 'kacang sukun', 'kismis coklat',
            'kue ', 'keripik', 'kripik', 'biskuit', 'wafer', 'puding', 'bolen',
            'pie ', 'pancake', 'muffin', 'serundeng',
        ]],
        ['japanese', ['nasi sushi']],
        // Minuman: harus di awal nama, karena "Risoles" & "Wedges" juga berakhiran "es ".
        ['minuman', ['es ', 'iced', 'electrolyte', 'air ', 'air kelapa', 'jamu ']],
        ['makanan_pokok', ['nasi ', 'bakmi', 'mie ', 'bihun ', 'kwetiau', 'lontong', 'ketupat']],
        ['lauk_pauk', [
            'ikan ', 'sate ', 'sapi ', 'daging ', 'kambing ', 'bebek ', 'tongkol', 'suwir',
        ]],
        ['sayur', [
            'daun ', 'tomat', 'gulai nangka', 'lodeh nangka', 'sayur nangka',
            'nangka muda', 'sukun muda', 'pisang muda', 'jantung pisang', 'kacang polong',
        ]],
        ['buah', ['pir ']],
    ];

    /**
     * Aturan kata kunci di mana pun, dievaluasi berurutan. Yang pertama cocok menang.
     *
     * @var array<int, array{0: string, 1: array<int, string>}>
     */
    private const CONTAINS_RULES = [
        // Sayuran yang mengandung kata "kacang"/"tauge" - harus dicek sebelum
        // aturan camilan yang menangkap "kacang ".
        ['sayur', ['kacang panjang', 'kacang kapri', 'tauge', 'tumis', 'cah ']],

        // --- minuman --------------------------------------------------------
        ['minuman', [
            'jus ', 'smoothie', 'milkshake', 'shake ', 'boba', 'latte', 'kopi', 'teh',
            'susu', 'yoghurt', 'yogurt', 'kefir', 'yakult', 'wedang',
            'bandrek', 'sekoteng', 'sarabba', 'saraba', 'cendol', 'dawet', 'soda',
            'cola', 'sprite', 'fanta', 'pepsi', 'mountain dew', 'tonic', 'ginger ale',
            'lassi', 'ayran', 'sari ', 'infused', 'matcha', 'mocha', 'cappuccino',
            'espresso', 'americano', 'affogato', 'cold brew', 'frappe', 'isotonik',
            'elektrolit', 'energy drink', 'sparkling', 'aloe vera', 'coconut water',
            'kolak', 'horlicks', 'ovomaltine', 'milo', 'skm', 'frambozen', 'kopyor',
            'cincau', 'kolang', 'rumput laut', 'sagu mutiara', 'soda gembira',
        ]],

        // --- buah -----------------------------------------------------------
        ['buah', [
            'apel', 'pear', 'jeruk', 'lemon', 'grapefruit', 'sunkist', 'keprok',
            'anggur', 'pisang', 'salak', 'rambutan', 'duku', 'langsat', 'manggis',
            'nanas', 'pepaya', 'semangka', 'melon', 'blewah', 'kedondong', 'jambu',
            'sawo', 'sukun', 'nangka', 'cempedak', 'sirsak', 'buah naga', 'markisa',
            'kiwi', 'stroberi', 'blueberry', 'raspberry', 'blackberry', 'cranberry',
            'cherry', 'ceri', 'persik', 'nektarin', 'plum', 'aprikot', 'delima',
            'buah tin', 'kurma', 'kismis', 'prune', 'kelengkeng', 'alpukat',
            'kelapa', 'duwet', 'kersen', 'matoa', 'namnam', 'kesemek', 'srikaya',
            'mangga', 'goji', 'buah kering',
        ]],

        // --- cepat saji / junk food -----------------------------------------
        ['junkfood', [
            'burger', 'cheeseburger', 'hamburger', 'pizza', 'fries', 'wedges bumbu',
            'hash brown', 'nugget', 'hot dog', 'corn dog', 'nachos', 'taco',
            'burrito', 'shawarma', 'kebab', 'quesadilla', 'mozzarella stick',
            'jalapeno', 'popcorn chicken', 'popcorn ayam', 'chicken strip',
            'chicken tender', 'fish stick', 'onion rings', 'donat', 'donut',
            'sundae', 'churros', 'pretzel', 'corn chips', 'tortilla chips',
            'cheese puff', 'snack ', 'granola bar', 'protein bar', 'cereal bar',
            'energy bar', 'muffin', 'cupcake', 'pancake', 'waffle', 'french toast',
            'bomboloni', 'cinnamon roll', 'cinnamon pretzel', 'twist',
        ]],

        // --- masakan internasional ------------------------------------------
        ['japanese', [
            'sushi', 'sashimi', 'ramen', 'udon', 'soba', 'tempura', 'onigiri',
            'donburi', 'gyudon', 'oyakodon', 'katsudon', 'teriyaki', 'okonomiyaki',
            'takoyaki', 'yakisoba', 'hiyashi', 'oden', 'dengaku', 'agedashi',
            'chawanmushi', 'tamagoyaki', 'korokke', 'tonkatsu', 'kakiage', 'gyoza',
            'natto', 'edamame', 'tsukemono', 'jepang', 'karaage',
        ]],
        ['korean', [
            'kimchi', 'bibimbap', 'bulgogi', 'japchae', 'tteokbokki', 'jjigae',
            'kimbap', 'samgyeopsal', 'galbi', 'jjajangmyeon', 'jjamppong', 'mandu',
            'hotteok', 'bungeoppang', 'dakgalbi', 'samgyetang', 'korea', 'yangnyeom',
            'doenjang', 'odeng',
        ]],
        ['chinese', [
            'yangzhou', 'hokkien', 'capcay', 'cap cay', 'fuyunghai', 'kuluyuk',
            'sapo', 'kung pao', 'mapo', 'char siu', 'chasio', 'siu', 'peking',
            'hakau', 'dimsum', 'wonton', 'bakpao', 'cakwe', 'congee', 'hainan',
            'sichuan', 'tionghoa', 'chinese', 'tahu pong', 'chasiu',
        ]],
        ['western', [
            'steak', 'sirloin', 'tenderloin', 'cordon bleu', 'schnitzel',
            'fish and chips', 'shepherd pie', 'meatloaf', 'wellington', 'caesar',
            'club sandwich', 'blt', 'sandwich', 'croissant', 'pain au chocolat',
            'garlic bread', 'bagel', 'scone', 'quiche', 'frittata', 'caprese',
            'coleslaw', 'goulash', 'pot pie', 'chowder', 'mushroom soup',
            'minestrone', 'bruschetta', 'gratin', 'spaghetti', 'penne',
            'fettuccine', 'lasagna', 'risotto', 'mac and cheese', 'macaroni',
            'bolognese', 'carbonara', 'aglio olio', 'arrabbiata', 'tartufo',
            'calzone', 'english muffin', 'meatball', 'buffalo wings', 'poutine',
            'chicken parmesan',
        ]],

        // --- camilan, kue, jajanan ------------------------------------------
        ['camilan', [
            'kue ', 'bolu', 'biskuit', 'wafer', 'permen', 'coklat', 'puding',
            'agar-agar', 'jelly', 'keripik', 'kripik', 'kerupuk', 'krupuk',
            'rempeyek', 'peyek', 'emping', 'basreng', 'makaron', 'slondok',
            'rengginang', 'opak', 'semprong', 'kembang goyang', 'akar kelapa',
            'geplak', 'dodol', 'jenang', 'wingko', 'bakpia', 'pia ', 'sagon',
            'gapit', 'ampyang', 'gemblong', 'jadah', 'wajik', 'cenil', 'lupis',
            'klepon', 'onde-onde', 'mochi', 'nagasari', 'talam', 'lapis', 'pukis',
            'cubit', 'ape ', 'apem', 'serabi', 'bandros', 'rangi', 'cucur', 'putu',
            'bika', 'bolang baling', 'koci', 'bugis', 'lemper', 'arem-arem',
            'sosis solo', 'risoles', 'pastel', 'panada', 'kroket', 'bitterballen',
            'pangsit', 'siomay', 'batagor', 'pempek', 'otak-otak', 'cilok', 'cimol',
            'cilor', 'cireng', 'tahu ', 'tempe', 'bakwan', 'bala-bala', 'perkedel',
            'mendoan', 'combro', 'misro', 'seblak', 'ubi goreng', 'talas goreng',
            'tahu aci', 'tahu cibay', 'kacang ', 'kuaci', 'kwaci', 'trail mix',
            'granola', 'marshmallow', 'lollipop', 'tiramisu', 'panna cotta',
            'brulee', 'macaron', 'eclair', 'profiterole', 'danish', 'cheesecake',
            'pie ', 'tart ', 'soes', 'sus ', 'brownies', 'chiffon', 'red velvet',
            'black forest', 'swiss roll', 'getuk', 'gethuk', 'tiwul', 'gatot',
            'jongkong', 'keranjang', 'kemojo', 'meranti', 'pelangi', 'bingka',
            'laklak', 'pisang rai', 'sumping', 'carabikang', 'nastar', 'kastengel',
            'semprit', 'lidah kucing', 'bangkit', 'putri salju', 'kembang tahu',
            'popcorn', 'sereal', 'cookies', 'biji chia', 'biji labu',
            'biji bunga matahari', 'energi bar',
        ]],

        // --- sayur & olahan sayur -------------------------------------------
        ['sayur', [
            'bayam', 'kangkung', 'sawi', 'pakcoy', 'pokcoy', 'kailan', 'caisim',
            'selada', 'kol ', 'kubis', 'brokoli', 'kembang kol', 'wortel', 'buncis',
            'kacang panjang', 'kapri', 'terong', 'terung', 'labu ', 'oyong',
            'gambas', 'pare', 'timun', 'zucchini', 'paprika', 'cabe ', 'tomat',
            'bawang merah', 'bawang putih', 'bawang bombay', 'bawang daun', 'prei',
            'seledri', 'ketumbar', 'peterseli', 'kemangi', 'mint', 'jamur',
            'rebung', 'asparagus', 'bit ', 'lobak', 'kecipir', 'turi', 'daun ',
            'tauge', 'toge', 'melinjo', 'jengkol', 'petai', 'tumis', 'cah ',
            'oseng', 'sayur', 'lodeh', 'bobor', 'urap', 'pecel', 'karedok',
            'lalapan', 'asinan', 'acar', 'gudeg', 'brongkos', 'kimlo', 'pakis',
            'manisa',
        ]],

        // --- makanan pokok ---------------------------------------------------
        ['makanan_pokok', [
            'nasi', 'beras', 'mie', 'bihun', 'kwetiaw', 'soun', 'lontong',
            'ketupat', 'kupat', 'roti', 'pasta', 'spaghetti', 'makaroni', 'oatmeal',
            'oat', 'muesli', 'granola', 'havermut', 'kentang', 'ubi ', 'ubi jalar',
            'singkong', 'talas', 'jagung', 'ganyong', 'garut', 'bubur', 'cornflakes',
            'bun', 'baguette', 'tortilla', 'pita', 'sourdough', 'ciabatta', 'noodle',
            'burgo', 'laksa', 'tekwan', 'model ikan', 'celimpungan',
        ]],

        // --- lauk pauk -------------------------------------------------------
        ['lauk_pauk', [
            'sapi', 'kambing', 'domba', 'kerbau', 'babi', 'ayam', 'bebek', 'itik',
            'puyuh', 'kelinci', 'ikan', 'udang', 'cumi', 'sotong', 'kerang',
            'kepiting', 'rajungan', 'lobster', 'gurita', 'teripang', 'belut',
            'tiram', 'scallop', 'telur', 'tahu', 'tempe', 'oncom', 'kedelai', 'sate',
            'gulai', 'rendang', 'semur', 'opor', 'sop', 'sup', 'soto', 'coto',
            'bakso', 'sosis', 'kornet', 'ham ', 'smoked beef', 'patty', 'daging',
            'dendeng', 'abon', 'bacem', 'pepes', 'botok', 'bothok', 'mangut',
            'pindang', 'arsik', 'padeh', 'konro', 'pallubasa', 'palumara',
            'tongseng', 'kalio', 'empal', 'serundeng', 'orek', 'kering tempe',
            'mustofa', 'terik', 'krecek', 'balado', 'rica', 'woku', 'betutu',
            'kremes', 'koloke', 'pesmol', 'lodho', 'pop ', 'penyet', 'taichan',
            'nasu palekko', 'habang', 'cincane', 'tuturuga', 'rarang', 'nyatnyat',
            'asam manis', 'lada hitam', 'bumbu bali', 'geprek', 'fillet', 'katsu',
            'nugget ikan', 'dimsum siomay',
        ]],
    ];

    /**
     * Bahan dapur yang aman dikenali dari awalan nama saja, dicek setelah
     * CONTAINS_RULES: "Saus Tomat" -> bumbu, tetapi "Sate Ayam Bumbu Kacang"
     * tetap lauk.
     *
     * @var array<int, string>
     */
    private const BUMBU_PREFIX = [
        'saus', 'kecap', 'sambal', 'bumbu', 'kaldu', 'minyak', 'mentega',
        'margarin', 'keju', 'santan', 'gula', 'garam', 'merica', 'lada', 'ketumbar',
        'jintan', 'kayu manis', 'pala', 'cengkeh', 'kapulaga', 'kunyit', 'jahe bubuk',
        'cuka', 'ragi', 'baking', 'soda kue', 'kemiri', 'wijen', 'selai', 'madu',
        'pasta tomat', 'pasta kari', 'mayones', 'mayonnaise', 'dressing',
        'krem kental', 'cream kental', 'daun pandan', 'temulawak', 'lengkuas',
        'kencur', 'sereh',
    ];

    /**
     * @param  array{calories?: int|float, protein_g?: float, carbs_g?: float, fat_g?: float, fiber_g?: float|null}  $nutrition
     */
    public static function classify(string $name, array $nutrition = []): string
    {
        $plain = mb_strtolower(trim($name), 'UTF-8');
        $haystack = ' '.$plain.' ';

        foreach (self::PREFIX_RULES as [$category, $prefixes]) {
            foreach ($prefixes as $prefix) {
                if (str_starts_with($plain, $prefix)) {
                    return $category;
                }
            }
        }

        foreach (self::CONTAINS_RULES as [$category, $keywords]) {
            foreach ($keywords as $keyword) {
                if (str_contains($haystack, $keyword)) {
                    return $category;
                }
            }
        }

        foreach (self::BUMBU_PREFIX as $prefix) {
            if (str_starts_with($plain, $prefix)) {
                return 'bumbu';
            }
        }

        return self::fromNutrition($nutrition);
    }

    /**
     * Cadangan terakhir: tebak dari komposisi gizi per 100 g.
     *
     * @param  array{calories?: int|float, protein_g?: float, carbs_g?: float, fat_g?: float, fiber_g?: float|null}  $n
     */
    private static function fromNutrition(array $n): string
    {
        $kcal = (float) ($n['calories'] ?? 0);
        $protein = (float) ($n['protein_g'] ?? 0);
        $carbs = (float) ($n['carbs_g'] ?? 0);
        $fat = (float) ($n['fat_g'] ?? 0);

        return match (true) {
            $kcal <= 60 && $protein < 5 && $fat < 4 => 'sayur',
            $kcal >= 150 && $protein >= 10 && $carbs < 40 => 'lauk_pauk',
            $kcal >= 250 && $carbs >= 45 => 'makanan_pokok',
            $kcal >= 150 && $fat >= 20 && $protein >= 10 => 'lauk_pauk',
            $kcal >= 100 && $protein >= 8 => 'lauk_pauk',
            default => 'camilan',
        };
    }
}
