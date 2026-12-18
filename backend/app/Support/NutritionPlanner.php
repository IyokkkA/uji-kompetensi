<?php

namespace App\Support;

/**
 * Mesin perhitungan program diet & latihan.
 *
 * Semua angka berasal dari rumus baku, bukan tebakan:
 *  - BMR  : Mifflin-St Jeor (1990) - rumus yang direkomendasikan untuk orang dewasa.
 *  - NEAT : faktor aktivitas harian menurut pekerjaan (pola FAO/WHO ringan-sedang-berat).
 *  - EAT  : kalori latihan = hari x menit x 6,5 kcal/menit (jalan/bersepeda santai),
 *           dirata-ratakan per hari.
 *  - 1 kg jaringan tubuh ~ 7.700 kcal, dipakai untuk menghitung target & estimasi waktu.
 *
 * Batas keamanan yang dipaksakan: defisit maksimal 25% TDEE, surplus maksimal 20%,
 * kalori minimal 1.200 (wanita) / 1.500 (pria), laju turun maksimal 1% berat per minggu.
 */
class NutritionPlanner
{
    public const KCAL_PER_KG = 7700;

    /** Faktor NEAT per pekerjaan (seberapa banyak bergerak sepanjang hari). */
    private const PROFESSION_FACTOR = [
        'office' => 1.25,
        'wfh' => 1.25,
        'driver' => 1.30,
        'shift' => 1.30,
        'other' => 1.30,
        'student' => 1.35,
        'homemaker' => 1.45,
        'teacher' => 1.45,
        'sales' => 1.55,
        'physical' => 1.70,
    ];

    private const KCAL_PER_EXERCISE_MINUTE = 6.5;

    /**
     * @param  array{gender:string, age:int, height_cm:float, weight_kg:float, target_weight:float,
     *               goal:string, profession:string, exercise_days:int, exercise_minutes:int,
     *               diet_preference:string, meals_per_day:int, sleep_hours:float}  $input
     * @return array<string, mixed>
     */
    public static function build(array $input): array
    {
        $gender = $input['gender'] === 'female' ? 'female' : 'male';
        $age = max(13, min(100, (int) $input['age']));
        $height = max(100.0, min(250.0, (float) $input['height_cm']));
        $weight = max(25.0, min(300.0, (float) $input['weight_kg']));
        $goalWeight = max(25.0, min(300.0, (float) $input['target_weight']));
        $goal = in_array($input['goal'] ?? 'weight_loss', ['weight_loss', 'maintenance', 'healthy_bulk'], true)
            ? $input['goal'] : 'weight_loss';
        $profession = isset(self::PROFESSION_FACTOR[$input['profession'] ?? '']) ? $input['profession'] : 'office';
        $days = max(0, min(7, (int) ($input['exercise_days'] ?? 3)));
        $minutes = max(0, min(180, (int) ($input['exercise_minutes'] ?? 45)));
        $meals = max(3, min(5, (int) ($input['meals_per_day'] ?? 3)));
        $diet = in_array($input['diet_preference'] ?? 'normal', ['normal', 'high_protein', 'low_carb', 'vegetarian'], true)
            ? $input['diet_preference'] : 'normal';

        // 1. BMR - Mifflin-St Jeor
        $bmr = 10 * $weight + 6.25 * $height - 5 * $age + ($gender === 'male' ? 5 : -161);

        // 2. TDEE = NEAT dari pekerjaan + rata-rata kalori latihan per hari
        $neat = $bmr * self::PROFESSION_FACTOR[$profession];
        $exerciseKcalPerDay = ($days * $minutes * self::KCAL_PER_EXERCISE_MINUTE) / 7;
        $tdee = $neat + $exerciseKcalPerDay;

        // 3. Laju perubahan berat: maksimal 1% berat badan per minggu
        $maxRate = max(0.25, round($weight * 0.01, 2));
        $rate = match (true) {
            $goal === 'weight_loss' => min($maxRate, 0.5),
            $goal === 'healthy_bulk' => min(0.35, $maxRate),
            default => 0.0,
        };
        $deltaKcal = match ($goal) {
            'weight_loss' => -(self::KCAL_PER_KG * $rate) / 7,
            'healthy_bulk' => (self::KCAL_PER_KG * $rate) / 7,
            default => 0.0,
        };

        // 4. Target kalori dengan pagar keamanan
        $maxDeficit = $tdee * 0.25;
        $maxSurplus = $tdee * 0.20;
        $deltaKcal = max(-$maxDeficit, min($maxSurplus, $deltaKcal));
        $floor = $gender === 'male' ? 1500 : 1200;
        $calories = (int) round(max($tdee + $deltaKcal, $floor));

        // 5. Makronutrien
        $proteinPerKg = match ($diet) {
            'high_protein' => 2.2,
            'vegetarian' => 1.5,
            default => $goal === 'maintenance' ? 1.6 : 1.8,
        };
        $protein = min($weight * $proteinPerKg, ($calories * 0.35) / 4);
        $fatRatio = match ($diet) {
            'low_carb' => 0.33,
            'high_protein' => 0.25,
            default => 0.27,
        };
        $fat = ($calories * $fatRatio) / 9;
        $carbs = max(0, ($calories - $protein * 4 - $fat * 9) / 4);

        // 6. Air & langkah kaki
        $water = (int) (round(($weight * 35 + ($days >= 3 ? 300 : 0)) / 100) * 100);
        $steps = match ($profession) {
            'physical' => 12000,
            'sales' => 10000,
            'office', 'wfh', 'driver', 'shift' => 8000,
            default => 9000,
        };

        // 7. Estimasi waktu mencapai target
        $diff = abs($weight - $goalWeight);
        $weeks = ($goal === 'maintenance' || $rate <= 0)
            ? null
            : (int) max(1, ceil($diff / $rate));

        return [
            'bmr' => (int) round($bmr),
            'tdee' => (int) round($tdee),
            'calories' => $calories,
            'protein_g' => (int) round($protein),
            'carbs_g' => (int) round($carbs),
            'fat_g' => (int) round($fat),
            'water_ml' => $water,
            'step_target' => $steps,
            'bmi' => round($weight / (($height / 100) ** 2), 1),
            'rate_kg_per_week' => $rate,
            'weeks_to_goal' => $weeks,
            'meals' => self::meals($calories, $meals, $goal),
            'workouts' => self::workouts($goal, $days, $minutes),
            'insights' => self::insights([
                'bmi' => round($weight / (($height / 100) ** 2), 1),
                'goal' => $goal,
                'profession' => $profession,
                'diet' => $diet,
                'sleep_hours' => (float) ($input['sleep_hours'] ?? 7),
                'protein_g' => (int) round($protein),
                'water_ml' => $water,
                'step_target' => $steps,
                'rate' => $rate,
                'weeks' => $weeks,
                'exercise_days' => $days,
            ]),
        ];
    }

    /**
     * Pembagian kalori ke waktu makan, jam disesuaikan dengan jumlah makan per hari.
     *
     * @return array<int, array{name:string, time:string, kcal:int, protein_g:int, note:string}>
     */
    private static function meals(int $calories, int $count, string $goal): array
    {
        $template = match ($count) {
            4 => [
                ['Sarapan', '07.00', 0.25], ['Makan Siang', '12.30', 0.35],
                ['Camilan Sore', '16.30', 0.15], ['Makan Malam', '19.30', 0.25],
            ],
            5 => [
                ['Sarapan', '06.30', 0.20], ['Camilan Pagi', '10.00', 0.10],
                ['Makan Siang', '12.30', 0.30], ['Camilan Sore', '16.30', 0.15],
                ['Makan Malam', '19.30', 0.25],
            ],
            default => [
                ['Sarapan', '07.00', 0.30], ['Makan Siang', '12.30', 0.40], ['Makan Malam', '19.00', 0.30],
            ],
        };

        $notes = [
            'Sarapan' => 'Sertakan protein 20-30 g (telur, tempe, susu) agar kenyang lebih lama.',
            'Camilan Pagi' => 'Buah + kacang, hindari gorengan.',
            'Makan Siang' => 'Setengah piring sayur, seperempat protein, seperempat karbo.',
            'Camilan Sore' => 'Yoghurt atau buah untuk menahan makan berlebih malam.',
            'Makan Malam' => $goal === 'weight_loss'
                ? 'Porsi karbo lebih kecil, protein dan sayur lebih banyak.'
                : 'Tambahkan karbo berkualitas untuk mendukung latihan besok.',
        ];

        $meals = [];
        foreach ($template as [$name, $time, $share]) {
            $meals[] = [
                'name' => $name,
                'time' => $time,
                'kcal' => (int) round($calories * $share),
                'protein_g' => (int) round($calories * $share * 0.30 / 4),
                'note' => $notes[$name] ?? '',
            ];
        }

        return $meals;
    }

    /**
     * Jadwal latihan 7 hari; hari yang melebihi jumlah hari olahraga pengguna
     * otomatis jadi istirahat aktif.
     *
     * @return array<int, array{day:string, type:string, minutes:int, intensity:string, detail:string, rest:bool}>
     */
    private static function workouts(string $goal, int $days, int $minutes): array
    {
        $week = match ($goal) {
            'healthy_bulk' => [
                ['Upper Body', 'Beban', 'sedang-berat', 'Push-up/bench, rowing, shoulder press, plank.'],
                ['Lower Body', 'Beban', 'sedang-berat', 'Squat, lunge, hip thrust, calf raise.'],
                ['Istirahat', '-', '-', 'Jalan santai 20-30 menit, fokus tidur cukup.'],
                ['Upper Body', 'Beban', 'sedang-berat', 'Variasi grip & sudut, tambah beban 2,5% bila mampu.'],
                ['Lower Body', 'Beban', 'sedang-berat', 'Deadlift ringan, leg press, core.'],
                ['Kardio Ringan', 'Kardio', 'ringan', '20 menit sepeda/jalan cepat + peregangan.'],
                ['Istirahat', '-', '-', 'Recovery penuh, jangan latihan beban.'],
            ],
            'maintenance' => [
                ['Full Body', 'Beban', 'sedang', 'Sirkuit 3 putaran: squat, push-up, row, plank.'],
                ['Kardio Zona 2', 'Kardio', 'sedang', 'Jalan cepat/bersepeda 30 menit, bisa mengobrol.'],
                ['Mobilitas', 'Fleksibilitas', 'ringan', 'Yoga/peregangan 20 menit.'],
                ['Full Body', 'Beban', 'sedang', 'Sirkuit 3 putaran dengan beban tubuh.'],
                ['Kardio Interval', 'Kardio', 'sedang-berat', '1 menit cepat : 2 menit santai, 8 putaran.'],
                ['Aktivitas Seru', 'Rekreasi', 'ringan', 'Badminton/futsal/jalan jauh 40 menit.'],
                ['Istirahat', '-', '-', 'Recovery.'],
            ],
            default => [
                ['Latihan Beban Full Body', 'Beban', 'sedang', 'Squat, push-up, row, plank - 3 set x 10-12.'],
                ['Kardio Zona 2', 'Kardio', 'sedang', 'Jalan cepat/bersepeda 35 menit (bisa mengobrol).'],
                ['Istirahat Aktif', '-', 'ringan', 'Jalan 20 menit, target langkah harian.'],
                ['Latihan Beban Full Body', 'Beban', 'sedang', 'Fokus otot besar, tambah 1 repetisi dari Senin.'],
                ['HIIT', 'Kardio', 'berat', 'Pemanasan 5 menit + 8 x (20 detik cepat : 40 detik santai).'],
                ['Kardio Panjang', 'Kardio', 'sedang', 'Jalan/bersepeda 45-60 menit santai.'],
                ['Istirahat', '-', '-', 'Recovery penuh, tidur 7-8 jam.'],
            ],
        };

        $names = ['Senin', 'Selasa', 'Rabu', 'Kamis', 'Jumat', 'Sabtu', 'Minggu'];
        $out = [];
        $trainingLeft = $days;

        foreach ($week as $i => [$type, $kind, $intensity, $detail]) {
            $isRest = $type === 'Istirahat' || $type === 'Istirahat Aktif';
            if (! $isRest) {
                if ($trainingLeft <= 0) {
                    $type = 'Istirahat';
                    $kind = '-';
                    $intensity = '-';
                    $detail = 'Jadwal olahraga kamu ' . $days . ' hari/minggu, jadi hari ini recovery.';
                    $isRest = true;
                } else {
                    $trainingLeft--;
                }
            }
            $out[] = [
                'day' => $names[$i],
                'type' => $type,
                'minutes' => $isRest ? 0 : $minutes,
                'intensity' => $intensity,
                'detail' => $detail,
                'rest' => $isRest,
            ];
        }

        return $out;
    }

    /**
     * Catatan personal (aturan pakar) yang ditampilkan sebagai "analisis AI".
     *
     * @param  array<string, mixed>  $c
     * @return array<int, string>
     */
    private static function insights(array $c): array
    {
        $tips = [];
        $bmi = (float) $c['bmi'];

        $tips[] = match (true) {
            $bmi < 18.5 => "BMI {$bmi} (kurang). Program diarahkan ke surplus kalori ringan, bukan defisit.",
            $bmi < 23.0 => "BMI {$bmi} (normal). Fokus pada komposisi tubuh, bukan sekadar turun berat.",
            $bmi < 25.0 => "BMI {$bmi} (berisiko). Defisit ringan + latihan beban sudah cukup efektif.",
            $bmi < 30.0 => "BMI {$bmi} (obesitas I). Turun 5-10% berat badan sudah memperbaiki tekanan darah dan gula darah.",
            default => "BMI {$bmi} (obesitas II). Mulai dari jalan 20-30 menit/hari sebelum menambah intensitas.",
        };

        $tips[] = match ($c['profession']) {
            'office', 'wfh' => 'Kerja banyak duduk: berdiri 5 menit tiap jam dan kejar target ' . $c['step_target'] . ' langkah/hari.',
            'driver' => 'Banyak duduk di kendaraan: siapkan bekal sehat, hindari jajanan pom bensin, jalan kaki saat istirahat.',
            'shift' => 'Kerja shift: jaga jam makan tetap 3x dan beri jeda 3 jam antara makan terakhir dan tidur.',
            'physical' => 'Pekerjaan fisik sudah membakar banyak kalori - jangan defisit terlalu dalam, prioritaskan protein dan hidrasi.',
            'student' => 'Siapkan bekal dari rumah supaya tidak bergantung pada kantin atau makanan kemasan.',
            'sales' => 'Banyak berjalan tapi sering makan di luar: pilih menu dengan protein jelas dan sayur, batasi gorengan.',
            'teacher' => 'Bawa botol minum ke kelas dan camilan buah untuk jeda antar jam mengajar.',
            'homemaker' => 'Aktivitas rumah sudah tinggi; sisipkan latihan beban 2x/minggu untuk menjaga massa otot.',
            default => 'Jaga aktivitas harian stabil dan kejar target ' . $c['step_target'] . ' langkah/hari.',
        };

        $tips[] = 'Target protein ' . $c['protein_g'] . ' g/hari - bagi rata ke setiap waktu makan agar rasa kenyang lebih lama.';
        $tips[] = 'Minum ' . number_format($c['water_ml'] / 1000, 1, ',', '.') . ' L/hari; tambah 500 ml setiap sesi olahraga.';

        if ((float) $c['sleep_hours'] < 6.5) {
            $tips[] = 'Tidur kurang dari 6,5 jam menaikkan hormon lapar (ghrelin) - target 7-8 jam untuk hasil yang stabil.';
        }
        $tips[] = match ($c['diet']) {
            'vegetarian' => 'Protein nabati perlu dikombinasikan (tempe + nasi, tahu + kacang) agar asam amino lengkap.',
            'low_carb' => 'Batasi karbohidrat olahan, bukan karbohidrat total - sayur dan biji-bijian utuh tetap penting untuk serat.',
            'high_protein' => 'Sebar protein 25-35 g per waktu makan; tubuh hanya memakai optimal ~35 g sekali makan.',
            default => 'Isi setengah piring dengan sayur di setiap makan utama untuk serat dan volume.',
        };

        if ($c['weeks'] !== null) {
            $tips[] = 'Dengan laju ' . number_format((float) $c['rate'], 2, ',', '.') . ' kg/minggu, target tercapai dalam ± ' . $c['weeks'] . ' minggu.';
        }
        $tips[] = 'Minggu pertama cukup catat 3 hari tanpa mengubah pola drastis - data yang jujur lebih berguna daripada program sempurna.';

        return $tips;
    }
}
