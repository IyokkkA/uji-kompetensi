package com.example.nutridietapp.data

import kotlin.math.roundToInt

/**
 * Pure nutrition maths. No Android imports, so it can be unit tested on the JVM.
 *
 * Sources:
 *  - BMR: Mifflin-St Jeor (1990), the equation recommended for adults in clinical practice.
 *  - TDEE: BMR x activity factor.
 *  - Energy density of body mass: ~7700 kcal per kg (used for both the goal delta and the
 *    adaptive expenditure estimate).
 *  - Protein targets per kg body weight follow common sports-nutrition guidance for a
 *    deficit (1.6-2.2 g/kg) vs maintenance.
 */
object NutritionMath {

    const val KCAL_PER_KG = 7700.0

    /** Mifflin-St Jeor basal metabolic rate in kcal/day. */
    fun bmr(p: UserProfile): Double =
        (10.0 * p.weightKg) + (6.25 * p.heightCm) - (5.0 * p.age) +
            if (p.sex == Sex.MALE) 5.0 else -161.0

    /** Total daily energy expenditure before any logged exercise. */
    fun tdee(p: UserProfile): Double = bmr(p) * p.activity.factor

    /** Daily kcal delta implied by the chosen goal and rate. */
    fun goalDeltaKcal(p: UserProfile): Double = when (p.goal) {
        Goal.MAINTAIN -> 0.0
        Goal.LOSE -> -(KCAL_PER_KG * p.rateKgPerWeek) / 7.0
        Goal.GAIN -> (KCAL_PER_KG * p.rateKgPerWeek) / 7.0
    }

    /** Never let a target fall into crash-diet territory. */
    private fun floorKcal(p: UserProfile): Double =
        if (p.sex == Sex.MALE) 1500.0 else 1200.0

    /** The calorie budget the user should eat to. */
    fun calorieTarget(p: UserProfile): Int {
        // Target pilihan sendiri (dari analisis adaptif) dipakai apa adanya, tetapi
        // tetap dijepit di rentang yang aman supaya tidak bisa turun ke mode kelaparan.
        if (p.customKcal > 0) {
            return p.customKcal.coerceIn(floorKcal(p).toInt(), 6000)
        }
        // Defisit maksimal 25% dan surplus maksimal 20% dari TDEE: batas yang sama
        // dipakai layar Program, Beranda, dan grafik supaya angkanya tidak berbeda.
        val tdee = tdee(p)
        val delta = goalDeltaKcal(p).coerceIn(-tdee * 0.25, tdee * 0.20)
        val raw = tdee + delta
        return maxOf(raw, floorKcal(p)).roundToInt().coerceAtMost(6000)
    }

    /**
     * Target kalori yang disarankan dari hasil sesungguhnya (pengeluaran adaptif),
     * bukan dari rumus. Dijepit di rentang aman yang sama seperti target biasa.
     */
    fun suggestedTargetKcal(p: UserProfile, adaptiveTdee: Int): Int {
        val delta = goalDeltaKcal(p)
        return maxOf(adaptiveTdee + delta, floorKcal(p)).roundToInt().coerceAtMost(6000)
    }

    /**
     * Perkiraan tanggal berat tujuan tercapai bila pola 2 minggu terakhir berlanjut.
     * Null kalau arah perubahan berat tidak menuju tujuan (mis. berat justru naik).
     */
    fun projectedGoalDate(
        currentKg: Double,
        goalKg: Double,
        weeklyChangeKg: Double,
        today: java.time.LocalDate = java.time.LocalDate.now()
    ): java.time.LocalDate? {
        if (weeklyChangeKg == 0.0) return null
        val diff = goalKg - currentKg
        if (kotlin.math.abs(diff) < 0.1) return today
        // Arah harus sejalan: turun butuh perubahan negatif, naik butuh positif.
        if (diff < 0 && weeklyChangeKg > 0) return null
        if (diff > 0 && weeklyChangeKg < 0) return null
        val weeks = kotlin.math.ceil(kotlin.math.abs(diff) / kotlin.math.abs(weeklyChangeKg))
        if (weeks > 260) return null
        return today.plusWeeks(weeks.toLong())
    }

    /** Grams of protein, carbs and fat that add up to the calorie target. */
    fun macroTargets(p: UserProfile): MacroTargets {
        val kcal = calorieTarget(p).toDouble()
        // Pola makan menentukan protein dan lemak; tanpa ini layar Program dan Beranda
        // memakai rasio berbeda dan menampilkan makro yang tidak sama.
        val proteinPerKg = when (p.diet) {
            DietPreference.HIGH_PROTEIN -> 2.2
            DietPreference.VEGETARIAN, DietPreference.VEGAN -> 1.5
            DietPreference.TIDAK_SEIMBANG, DietPreference.BEBAS -> 1.6
            else -> if (p.goal == Goal.MAINTAIN) 1.6 else 1.8
        }
        var proteinG = p.weightKg * proteinPerKg
        // Keep protein inside 35% of the budget so carbs never go negative.
        proteinG = minOf(proteinG, (kcal * 0.35) / 4.0)
        val fatRatio = when (p.diet) {
            DietPreference.LOW_CARB -> 0.33
            DietPreference.HIGH_PROTEIN -> 0.25
            else -> 0.27
        }
        val fatG = (kcal * fatRatio) / 9.0
        val carbsG = maxOf(0.0, (kcal - proteinG * 4.0 - fatG * 9.0) / 4.0)
        return MacroTargets(
            kcal = kcal.roundToInt(),
            proteinG = proteinG.roundToInt(),
            carbsG = carbsG.roundToInt(),
            fatG = fatG.roundToInt()
        )
    }

    fun bmi(weightKg: Double, heightCm: Double): Double {
        if (heightCm <= 0) return 0.0
        val m = heightCm / 100.0
        return weightKg / (m * m)
    }

    fun bmiCategory(bmi: Double): String = when {
        bmi < 18.5 -> "KURANG"
        bmi < 23.0 -> "NORMAL"
        bmi < 25.0 -> "BERISIKO"
        bmi < 30.0 -> "OBESITAS I"
        else -> "OBESITAS II"
    }

    /** Versi yang bisa diterjemahkan: kategori BMI sebagai id string. */
    fun bmiCategoryRes(bmi: Double): Int = when {
        bmi < 18.5 -> com.example.nutridietapp.R.string.bmi_kurang
        bmi < 23.0 -> com.example.nutridietapp.R.string.bmi_normal
        bmi < 25.0 -> com.example.nutridietapp.R.string.bmi_berisiko
        bmi < 30.0 -> com.example.nutridietapp.R.string.bmi_obesitas_1
        else -> com.example.nutridietapp.R.string.bmi_obesitas_2
    }

    /**
     * Weight trend in kg/week from a series of weighings, using least squares on
     * day index. Raw scale weight swings 1-2 kg a day from water and food mass, so a
     * trend is the honest signal - this is why every serious tracker shows one.
     *
     * @param points pairs of (dayIndexFromFirst, kg), at least two points.
     */
    fun weightTrendKgPerWeek(points: List<Pair<Double, Double>>): Double? {
        if (points.size < 2) return null
        val n = points.size.toDouble()
        val sumX = points.sumOf { it.first }
        val sumY = points.sumOf { it.second }
        val sumXY = points.sumOf { it.first * it.second }
        val sumXX = points.sumOf { it.first * it.first }
        val denom = n * sumXX - sumX * sumX
        if (denom == 0.0) return null
        val slopePerDay = (n * sumXY - sumX * sumY) / denom
        return slopePerDay * 7.0
    }

    /**
     * Expenditure estimated from what actually happened, instead of from a formula.
     *
     * energy in - energy out = change in stored energy, therefore
     *   expenditure ~= average intake - (weight change x 7700) / days
     * Losing weight (negative change) means expenditure was ABOVE intake.
     *
     * Needs at least [minLoggedDays] days with intake and a measurable weight change;
     * returns null when the data is too thin, so the UI can say "keep logging".
     */
    fun adaptiveTdee(
        intakeByDay: List<Int?>,
        weightChangeKg: Double?,
        minLoggedDays: Int = 7
    ): Int? {
        val logged = intakeByDay.filterNotNull()
        if (logged.size < minLoggedDays) return null
        if (weightChangeKg == null) return null
        val avgIntake = logged.average()
        val days = intakeByDay.size.toDouble()
        if (days <= 0) return null
        val storedEnergyPerDay = (weightChangeKg * KCAL_PER_KG) / days
        val estimate = avgIntake - storedEnergyPerDay
        if (estimate.isNaN() || estimate <= 0) return null
        return estimate.roundToInt()
    }

    /** How many weeks until the goal weight, at the chosen rate. */
    fun weeksToGoal(currentKg: Double, goalKg: Double, rateKgPerWeek: Double): Int? {
        if (rateKgPerWeek <= 0) return null
        val diff = kotlin.math.abs(goalKg - currentKg)
        if (diff < 0.1) return 0
        return kotlin.math.ceil(diff / rateKgPerWeek).toInt()
    }
}

data class MacroTargets(val kcal: Int, val proteinG: Int, val carbsG: Int, val fatG: Int)
