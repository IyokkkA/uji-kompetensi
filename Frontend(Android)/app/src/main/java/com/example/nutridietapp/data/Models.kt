package com.example.nutridietapp.data

/** Sex is only used for the BMR constant, as in the Mifflin-St Jeor equation. */
enum class Sex { MALE, FEMALE }

/** Why the user is tracking. Drives the calorie delta and the macro split. */
enum class Goal { LOSE, MAINTAIN, GAIN }

/**
 * Pekerjaan menentukan seberapa banyak bergerak sepanjang hari (NEAT).
 * Angka faktor mengikuti rentang aktivitas FAO/WHO: ringan 1,25 - berat 1,7.
 */
enum class Profession(val label: String, val factor: Double) {
    STUDENT("Pelajar / mahasiswa", 1.35),
    OFFICE("Kerja kantor (banyak duduk)", 1.25),
    WFH("Kerja dari rumah", 1.25),
    TEACHER("Guru / mengajar", 1.45),
    SALES("Sales / banyak berjalan", 1.55),
    PHYSICAL("Pekerja fisik / lapangan", 1.70),
    DRIVER("Driver / sopir", 1.30),
    SHIFT("Kerja shift malam", 1.30),
    HOMEMAKER("Ibu rumah tangga", 1.45),
    OTHER("Lainnya", 1.30)
}

/** Pola makan memengaruhi pembagian protein, lemak dan karbohidrat. */
/**
 * Pola makan pengguna.
 *
 * `label` dipakai sebagai judul pilihan, `hint` menjelaskan isinya supaya pengguna baru
 * tidak bingung memilih. Nama enum tidak boleh diubah karena tersimpan di profil (JSON);
 * tambahan baru diletakkan di akhir.
 */
enum class DietPreference(val label: String, val hint: String) {
    NORMAL("Seimbang", "Nasi, lauk, sayur dalam porsi wajar tiap hari"),
    HIGH_PROTEIN("Tinggi protein", "Banyak telur, ayam, ikan, tempe, tahu"),
    LOW_CARB("Rendah karbohidrat", "Nasi/roti dikurangi, lebih banyak lauk & sayur"),
    VEGETARIAN("Vegetarian", "Tanpa daging, masih makan telur dan susu"),
    TIDAK_SEIMBANG("Tidak seimbang", "Sering gorengan, cepat saji, jarang sayur"),
    TINGGI_SERAT("Banyak sayur & serat", "Sayur, buah, dan biji-bijian jadi menu utama"),
    VEGAN("Vegan", "Tanpa semua produk hewani, termasuk telur & susu"),
    BEBAS("Campur / belum tahu", "Makan apa saja, belum ada pola tetap")
}

/** How active the user is outside of logged workouts (Harris-Benedict activity factors). */
enum class ActivityLevel(val factor: Double) {
    SEDENTARY(1.2),
    LIGHT(1.375),
    MODERATE(1.55),
    ACTIVE(1.725),
    VERY_ACTIVE(1.9)
}

/**
 * Everything the nutrition engine needs. Stored as JSON so the app works fully
 * offline and survives reinstalls of the daily log.
 */
data class UserProfile(
    val name: String = "Pengguna Nutridiet",
    /** Filled from the account when the user signs in. */
    val phone: String = "",
    val sex: Sex = Sex.MALE,
    val age: Int = 29,
    val heightCm: Double = 175.0,
    val weightKg: Double = 68.5,
    val activity: ActivityLevel = ActivityLevel.LIGHT,
    val goal: Goal = Goal.LOSE,
    /** Wanted loss/gain speed in kg per week. Ignored when the goal is MAINTAIN. */
    val rateKgPerWeek: Double = 0.5,
    /** The weight the user is working towards, used for the ETA. */
    val goalWeightKg: Double = 65.0,
    /** Daily step goal, used by the activity card. */
    val stepGoal: Int = 10000,
    /** Daily water goal in millilitres. */
    val waterGoalMl: Int = 2500,
    /** Konteks pekerjaan - dipakai menghitung NEAT dan saran harian. */
    val profession: Profession = Profession.OFFICE,
    /** Berapa hari per minggu user benar-benar berolahraga. */
    val exerciseDays: Int = 3,
    /** Durasi satu sesi olahraga, dalam menit. */
    val exerciseMinutes: Int = 45,
    val diet: DietPreference = DietPreference.NORMAL,
    /** 3, 4 atau 5 kali makan sehari. */
    val mealsPerDay: Int = 3,
    val sleepHours: Double = 7.0,
    /**
     * Target kalori yang dipilih sendiri (fitur premium "target adaptif").
     * 0 berarti target dihitung otomatis dari rumus + tujuan.
     */
    val customKcal: Int = 0,
    /** true setelah wizard onboarding selesai. */
    val onboarded: Boolean = false
) {
    /** Real JSON writer: the previous string template stripped spaces from names. */
    fun toJson(): String = org.json.JSONObject().apply {
        put("name", name)
        put("phone", phone)
        put("sex", sex.name)
        put("age", age)
        put("heightCm", heightCm)
        put("weightKg", weightKg)
        put("activity", activity.name)
        put("goal", goal.name)
        put("rateKgPerWeek", rateKgPerWeek)
        put("goalWeightKg", goalWeightKg)
        put("stepGoal", stepGoal)
        put("waterGoalMl", waterGoalMl)
        put("profession", profession.name)
        put("exerciseDays", exerciseDays)
        put("exerciseMinutes", exerciseMinutes)
        put("diet", diet.name)
        put("mealsPerDay", mealsPerDay)
        put("sleepHours", sleepHours)
        put("customKcal", customKcal)
        put("onboarded", onboarded)
    }.toString()

    companion object {
        fun fromJson(raw: String?): UserProfile {
            if (raw.isNullOrBlank()) return UserProfile()
            return try {
                val o = org.json.JSONObject(raw)
                UserProfile(
                    name = o.optString("name", "Pengguna Nutridiet"),
                    phone = o.optString("phone", ""),
                    sex = runCatching { Sex.valueOf(o.getString("sex")) }.getOrDefault(Sex.MALE),
                    age = o.optInt("age", 29),
                    heightCm = o.optDouble("heightCm", 175.0),
                    weightKg = o.optDouble("weightKg", 68.5),
                    activity = runCatching { ActivityLevel.valueOf(o.getString("activity")) }
                        .getOrDefault(ActivityLevel.LIGHT),
                    goal = runCatching { Goal.valueOf(o.getString("goal")) }
                        .getOrDefault(Goal.LOSE),
                    rateKgPerWeek = o.optDouble("rateKgPerWeek", 0.5),
                    goalWeightKg = o.optDouble("goalWeightKg", 65.0),
                    stepGoal = o.optInt("stepGoal", 10000),
                    waterGoalMl = o.optInt("waterGoalMl", 2500),
                    profession = runCatching { Profession.valueOf(o.getString("profession")) }
                        .getOrDefault(Profession.OFFICE),
                    exerciseDays = o.optInt("exerciseDays", 3),
                    exerciseMinutes = o.optInt("exerciseMinutes", 45),
                    diet = runCatching { DietPreference.valueOf(o.getString("diet")) }
                        .getOrDefault(DietPreference.NORMAL),
                    mealsPerDay = o.optInt("mealsPerDay", 3),
                    sleepHours = o.optDouble("sleepHours", 7.0),
                    customKcal = o.optInt("customKcal", 0),
                    onboarded = o.optBoolean("onboarded", false)
                )
            } catch (e: Exception) {
                UserProfile()
            }
        }
    }
}

/** A food eaten on a given day. Macros are per logged portion. */
data class FoodEntry(
    val id: String,
    val dayKey: String,
    val foodId: String,
    val name: String,
    val portions: Double = 1.0,
    /** Berapa banyak satuan yang dicatat, mis. 1.5 piring. */
    val quantity: Double = 1.0,
    /** Nama satuan yang dipilih, mis. "piring" atau "gram". */
    val unitLabel: String? = null,
    /** Berat total dalam gram, hasil quantity x berat satuan. */
    val grams: Double? = null,
    val kcal: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val meal: String = "Sarapan",
    val createdAt: Long = System.currentTimeMillis()
)

/** A workout logged on a given day. */
data class ActivityEntry(
    val id: String,
    val dayKey: String,
    val type: String,
    val minutes: Int,
    val kcal: Int,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/** One weighing. The app draws a 7-day moving average instead of the raw value. */
data class WeightEntry(val dayKey: String, val kg: Double, val createdAt: Long)

/** Aggregated numbers for one day, computed from the entries above. */
/** Aggregated numbers for the whole programme, from the first logged day until today. */
data class ProgramSummary(
    val loggedDays: Int,
    val onTargetDays: Int,
    val programDays: Int,
    val avgKcal: Int,
    val avgKcalOut: Int,
    val avgProteinG: Double,
    val avgCarbsG: Double,
    val avgFatG: Double,
    val totalKcal: Int
) {
    /** Share of logged days that stayed within 10% of the goal. */
    val adherence: Int
        get() = if (loggedDays == 0) 0 else (onTargetDays * 100.0 / loggedDays).toInt()
}

data class DayTotals(
    val dayKey: String,
    val kcalIn: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val kcalOut: Int,
    val waterMl: Int
) {
    /** Net energy: eaten minus burned by workouts. */
    val netKcal: Int get() = kcalIn - kcalOut
    fun hasAnyEntry(): Boolean = kcalIn > 0 || kcalOut > 0 || waterMl > 0
}
