package com.example.nutridietapp.data

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Mesin perhitungan program diet & latihan.
 *
 * Sama persis dengan `App\Support\NutritionPlanner` di backend, jadi angka di aplikasi
 * (offline) dan di server tidak pernah berbeda. Dasar perhitungannya rumus baku:
 *
 *  - BMR  : Mifflin-St Jeor (1990) - lihat [NutritionMath].
 *  - NEAT : faktor aktivitas harian menurut pekerjaan (1,25 duduk - 1,70 pekerja fisik).
 *  - EAT  : hari x menit x 6,5 kcal/menit, dirata-ratakan per hari.
 *  - 1 kg jaringan tubuh ~ 7.700 kcal untuk target dan estimasi waktu.
 *
 * Batas keamanan yang dipaksakan: defisit maksimal 25% TDEE, surplus maksimal 20%,
 * kalori minimal 1.200 (wanita) / 1.500 (pria), laju turun maksimal 1% berat/minggu.
 */
object ProgramPlanner {

    private const val KCAL_PER_KG = 7700.0
    private const val KCAL_PER_EXERCISE_MINUTE = 6.5
    private const val FAT_KCAL_PER_G = 9.0
    private const val PROTEIN_KCAL_PER_G = 4.0
    private const val CARB_KCAL_PER_G = 4.0

    data class PlanMeal(
        val name: String,
        val time: String,
        val kcal: Int,
        val proteinG: Int,
        val note: String
    )

    data class PlanWorkout(
        val day: String,
        val type: String,
        val minutes: Int,
        val intensity: String,
        val detail: String,
        val rest: Boolean
    )

    data class ProgramPlan(
        val bmr: Int,
        val tdee: Int,
        val calories: Int,
        val proteinG: Int,
        val carbsG: Int,
        val fatG: Int,
        val waterMl: Int,
        val stepTarget: Int,
        val bmi: Double,
        val bmiLabel: String,
        val rateKgPerWeek: Double,
        val weeksToGoal: Int?,
        val goal: Goal,
        val meals: List<PlanMeal>,
        val workouts: List<PlanWorkout>,
        val insights: List<String>
    ) {
        val mealsKcal: Int get() = meals.sumOf { it.kcal }
        val trainingDays: Int get() = workouts.count { !it.rest }
    }

    fun build(p: UserProfile): ProgramPlan {
        val weight = p.weightKg.coerceIn(25.0, 300.0)
        val height = p.heightCm.coerceIn(100.0, 250.0)
        val age = p.age.coerceIn(13, 100)
        val goal = p.goal

        // 1. BMR (Mifflin-St Jeor) memakai data terbaru.
        val bmr = NutritionMath.bmr(
            p.copy(weightKg = weight, heightCm = height, age = age)
        )

        // 2. TDEE dari satu sumber yang sama dengan Beranda. Dulu layar ini memakai
        //    NEAT + EAT sementara Beranda memakai faktor ActivityLevel, sehingga dua
        //    layar memberi target kalori berbeda untuk profil yang sama.
        val tdee = NutritionMath.tdee(p)

        // 3. Laju aman: maksimal 1% berat badan per minggu.
        val maxRate = max(0.25, (weight * 0.01 * 100).roundToInt() / 100.0)
        val rate = when (goal) {
            Goal.LOSE -> min(maxRate, p.rateKgPerWeek.coerceIn(0.25, 0.75))
            Goal.GAIN -> min(0.35, maxRate)
            Goal.MAINTAIN -> 0.0
        }
        val deltaKcal = when (goal) {
            Goal.LOSE -> -(KCAL_PER_KG * rate) / 7.0
            Goal.GAIN -> (KCAL_PER_KG * rate) / 7.0
            Goal.MAINTAIN -> 0.0
        }

        // 4. Target kalori + pagar keamanan (fungsi yang sama dipakai Beranda).
        val calories = NutritionMath.calorieTarget(p)

        // 5. Makronutrien sesuai tujuan & pola makan (juga satu sumber).
        val macros = NutritionMath.macroTargets(p)
        val proteinG = macros.proteinG.toDouble()
        val carbsG = macros.carbsG.toDouble()
        val fatG = macros.fatG.toDouble()

        // 6. Air & target langkah kaki.
        val water = (((weight * 35 + if (p.exerciseDays >= 3) 300 else 0) / 100).roundToInt()) * 100
        val steps = when (p.profession) {
            Profession.PHYSICAL -> 12000
            Profession.SALES -> 10000
            Profession.OFFICE, Profession.WFH, Profession.DRIVER, Profession.SHIFT -> 8000
            else -> 9000
        }

        // 7. Estimasi waktu.
        val diff = abs(weight - p.goalWeightKg)
        val weeks = if (goal == Goal.MAINTAIN || rate <= 0.0) null
        else max(1, ceil(diff / rate).toInt())

        val bmi = NutritionMath.bmi(weight, height)

        return ProgramPlan(
            bmr = bmr.roundToInt(),
            tdee = tdee.roundToInt(),
            calories = calories,
            proteinG = proteinG.roundToInt(),
            carbsG = carbsG.roundToInt(),
            fatG = fatG.roundToInt(),
            waterMl = water,
            stepTarget = steps,
            bmi = (bmi * 10).roundToInt() / 10.0,
            bmiLabel = NutritionMath.bmiCategory(bmi),
            rateKgPerWeek = rate,
            weeksToGoal = weeks,
            goal = goal,
            meals = meals(calories, p.mealsPerDay, goal),
            workouts = workouts(goal, p.exerciseDays, p.exerciseMinutes),
            insights = insights(p, bmi, proteinG.roundToInt(), water, steps, rate, weeks)
        )
    }

    /** Pembagian kalori ke waktu makan; jam ikut jumlah makan per hari. */
    private fun meals(calories: Int, count: Int, goal: Goal): List<PlanMeal> {
        // name, time, share
        val template: List<Triple<String, String, Double>> = when (count) {
            4 -> listOf(
                Triple("Sarapan", "07.00", 0.25),
                Triple("Makan Siang", "12.30", 0.35),
                Triple("Camilan Sore", "16.30", 0.15),
                Triple("Makan Malam", "19.30", 0.25)
            )
            5 -> listOf(
                Triple("Sarapan", "06.30", 0.20),
                Triple("Camilan Pagi", "10.00", 0.10),
                Triple("Makan Siang", "12.30", 0.30),
                Triple("Camilan Sore", "16.30", 0.15),
                Triple("Makan Malam", "19.30", 0.25)
            )
            else -> listOf(
                Triple("Sarapan", "07.00", 0.30),
                Triple("Makan Siang", "12.30", 0.40),
                Triple("Makan Malam", "19.00", 0.30)
            )
        }

        return template.map { (name, time, share) ->
            val kcal = (calories * share).roundToInt()
            PlanMeal(
                name = name,
                time = time,
                kcal = kcal,
                proteinG = (kcal * 0.30 / PROTEIN_KCAL_PER_G).roundToInt(),
                note = when (name) {
                    "Sarapan" -> "Sertakan protein 20-30 g (telur, tempe, susu) agar kenyang lebih lama."
                    "Camilan Pagi" -> "Buah + kacang, hindari gorengan."
                    "Makan Siang" -> "Setengah piring sayur, seperempat protein, seperempat karbo."
                    "Camilan Sore" -> "Yoghurt atau buah untuk menahan makan berlebih malam."
                    else -> if (goal == Goal.LOSE)
                        "Porsi karbo lebih kecil, protein dan sayur lebih banyak."
                    else "Tambahkan karbo berkualitas untuk mendukung latihan besok."
                }
            )
        }
    }

    /** Jadwal 7 hari; hari yang melebihi jumlah hari olahraga jadi recovery. */
    private fun workouts(goal: Goal, days: Int, minutes: Int): List<PlanWorkout> {
        // type, minutes, intensity, detail
        val week: List<List<String>> = when (goal) {
            Goal.GAIN -> listOf(
                listOf("Upper Body", "Beban", "sedang-berat", "Push-up/bench, rowing, shoulder press, plank."),
                listOf("Lower Body", "Beban", "sedang-berat", "Squat, lunge, hip thrust, calf raise."),
                listOf("Istirahat", "-", "-", "Jalan santai 20-30 menit, fokus tidur cukup."),
                listOf("Upper Body", "Beban", "sedang-berat", "Variasi grip & sudut, tambah beban 2,5% bila mampu."),
                listOf("Lower Body", "Beban", "sedang-berat", "Deadlift ringan, leg press, core."),
                listOf("Kardio Ringan", "Kardio", "ringan", "20 menit sepeda/jalan cepat + peregangan."),
                listOf("Istirahat", "-", "-", "Recovery penuh, jangan latihan beban.")
            )
            Goal.MAINTAIN -> listOf(
                listOf("Full Body", "Beban", "sedang", "Sirkuit 3 putaran: squat, push-up, row, plank."),
                listOf("Kardio Zona 2", "Kardio", "sedang", "Jalan cepat/bersepeda 30 menit, bisa mengobrol."),
                listOf("Mobilitas", "Fleksibilitas", "ringan", "Yoga/peregangan 20 menit."),
                listOf("Full Body", "Beban", "sedang", "Sirkuit 3 putaran dengan beban tubuh."),
                listOf("Kardio Interval", "Kardio", "sedang-berat", "1 menit cepat : 2 menit santai, 8 putaran."),
                listOf("Aktivitas Seru", "Rekreasi", "ringan", "Badminton/futsal/jalan jauh 40 menit."),
                listOf("Istirahat", "-", "-", "Recovery.")
            )
            Goal.LOSE -> listOf(
                listOf("Latihan Beban Full Body", "Beban", "sedang", "Squat, push-up, row, plank - 3 set x 10-12."),
                listOf("Kardio Zona 2", "Kardio", "sedang", "Jalan cepat/bersepeda 35 menit (bisa mengobrol)."),
                listOf("Istirahat Aktif", "-", "ringan", "Jalan 20 menit, target langkah harian."),
                listOf("Latihan Beban Full Body", "Beban", "sedang", "Fokus otot besar, tambah 1 repetisi dari Senin."),
                listOf("HIIT", "Kardio", "berat", "Pemanasan 5 menit + 8 x (20 detik cepat : 40 detik santai)."),
                listOf("Kardio Panjang", "Kardio", "sedang", "Jalan/bersepeda 45-60 menit santai."),
                listOf("Istirahat", "-", "-", "Recovery penuh, tidur 7-8 jam.")
            )
        }

        val names = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
        var trainingLeft = days

        return week.mapIndexed { i, row ->
            var type = row[0]
            val intensity = row[2]
            var detail = row[3]
            var rest = type == "Istirahat" || type == "Istirahat Aktif"

            if (!rest) {
                if (trainingLeft <= 0) {
                    type = "Istirahat"
                    detail = "Jadwal olahraga kamu $days hari/minggu, jadi hari ini recovery."
                    rest = true
                } else {
                    trainingLeft--
                }
            }

            PlanWorkout(
                day = names[i],
                type = type,
                minutes = if (rest) 0 else minutes,
                intensity = if (rest) "-" else intensity,
                detail = detail,
                rest = rest
            )
        }
    }

    /** Catatan personal berbasis aturan pakar - bagian "analisis" untuk pengguna. */
    private fun insights(
        p: UserProfile,
        bmi: Double,
        proteinG: Int,
        water: Int,
        steps: Int,
        rate: Double,
        weeks: Int?
    ): List<String> {
        val tips = mutableListOf<String>()

        tips += when {
            bmi < 18.5 -> "BMI ${oneDecimal(bmi)} (kurang). Program diarahkan ke surplus kalori ringan, bukan defisit."
            bmi < 23.0 -> "BMI ${oneDecimal(bmi)} (normal). Fokus pada komposisi tubuh, bukan sekadar turun berat."
            bmi < 25.0 -> "BMI ${oneDecimal(bmi)} (berisiko). Defisit ringan + latihan beban sudah cukup efektif."
            bmi < 30.0 -> "BMI ${oneDecimal(bmi)} (obesitas I). Turun 5-10% berat badan sudah memperbaiki tekanan darah dan gula darah."
            else -> "BMI ${oneDecimal(bmi)} (obesitas II). Mulai dari jalan 20-30 menit/hari sebelum menambah intensitas."
        }

        tips += when (p.profession) {
            Profession.OFFICE, Profession.WFH ->
                "Kerja banyak duduk: berdiri 5 menit tiap jam dan kejar target $steps langkah/hari."
            Profession.DRIVER ->
                "Banyak duduk di kendaraan: siapkan bekal sehat, hindari jajanan pom bensin, jalan kaki saat istirahat."
            Profession.SHIFT ->
                "Kerja shift: jaga jam makan tetap 3x dan beri jeda 3 jam antara makan terakhir dan tidur."
            Profession.PHYSICAL ->
                "Pekerjaan fisik sudah membakar banyak kalori - jangan defisit terlalu dalam, prioritaskan protein dan hidrasi."
            Profession.STUDENT ->
                "Siapkan bekal dari rumah supaya tidak bergantung pada kantin atau makanan kemasan."
            Profession.SALES ->
                "Banyak berjalan tapi sering makan di luar: pilih menu dengan protein jelas dan sayur, batasi gorengan."
            Profession.TEACHER ->
                "Bawa botol minum ke kelas dan camilan buah untuk jeda antar jam mengajar."
            Profession.HOMEMAKER ->
                "Aktivitas rumah sudah tinggi; sisipkan latihan beban 2x/minggu untuk menjaga massa otot."
            Profession.OTHER ->
                "Jaga aktivitas harian stabil dan kejar target $steps langkah/hari."
        }

        tips += "Target protein $proteinG g/hari - bagi rata ke setiap waktu makan agar rasa kenyang lebih lama."
        tips += "Minum ${oneDecimal(water / 1000.0)} L/hari; tambah 500 ml setiap sesi olahraga."

        if (p.sleepHours < 6.5) {
            tips += "Tidur kurang dari 6,5 jam menaikkan hormon lapar (ghrelin) - target 7-8 jam untuk hasil yang stabil."
        }

        tips += when (p.diet) {
            DietPreference.VEGETARIAN ->
                "Protein nabati perlu dikombinasikan (tempe + nasi, tahu + kacang) agar asam amino lengkap."
            DietPreference.LOW_CARB ->
                "Batasi karbohidrat olahan, bukan karbohidrat total - sayur dan biji-bijian utuh tetap penting untuk serat."
            DietPreference.HIGH_PROTEIN ->
                "Sebar protein 25-35 g per waktu makan; tubuh hanya memakai optimal ~35 g sekali makan."
            DietPreference.NORMAL ->
                "Isi setengah piring dengan sayur di setiap makan utama untuk serat dan volume."
            DietPreference.TIDAK_SEIMBANG ->
                "Mulai dari satu perubahan: ganti satu gorengan harian dengan lauk bakar/kukus, dan tambah satu porsi sayur."
            DietPreference.TINGGI_SERAT ->
                "Naikkan serat bertahap (5 g per minggu) dan minum lebih banyak air agar pencernaan tidak kaget."
            DietPreference.VEGAN ->
                "Pantau vitamin B12, zat besi, dan omega-3; kombinasikan kacang-kacangan dengan biji-bijian tiap makan."
            DietPreference.BEBAS ->
                "Catat dulu apa yang kamu makan selama seminggu - polanya akan terlihat dan lebih mudah diperbaiki."
        }

        if (weeks != null) {
            tips += "Dengan laju ${oneDecimal(rate)} kg/minggu, target tercapai dalam ± $weeks minggu."
        }

        tips += "Minggu pertama cukup catat 3 hari tanpa mengubah pola drastis - data yang jujur lebih berguna daripada program sempurna."

        return tips
    }

    private fun oneDecimal(value: Double): String =
        String.format(java.util.Locale.US, "%.1f", value).replace('.', ',')
}
