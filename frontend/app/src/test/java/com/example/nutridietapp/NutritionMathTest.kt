package com.example.nutridietapp

import com.example.nutridietapp.data.ActivityLevel
import com.example.nutridietapp.data.Goal
import com.example.nutridietapp.data.NutritionMath
import com.example.nutridietapp.data.Sex
import com.example.nutridietapp.data.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The nutrition engine is the part that must not lie to the user, so it is pinned
 * down with numbers computed by hand from the published equations.
 */
class NutritionMathTest {

    private val male = UserProfile(
        sex = Sex.MALE, age = 29, heightCm = 175.0, weightKg = 68.5,
        activity = ActivityLevel.LIGHT, goal = Goal.LOSE, rateKgPerWeek = 0.5
    )

    @Test
    fun `BMR follows Mifflin-St Jeor for men`() {
        // 10*68.5 + 6.25*175 - 5*29 + 5 = 1638.75
        assertEquals(1638.75, NutritionMath.bmr(male), 0.01)
    }

    @Test
    fun `BMR follows Mifflin-St Jeor for women`() {
        val female = male.copy(sex = Sex.FEMALE)
        // same input, constant -161 instead of +5
        assertEquals(1472.75, NutritionMath.bmr(female), 0.01)
    }

    @Test
    fun `calorie target subtracts the weekly rate from TDEE`() {
        // TDEE = 1638.75 * 1.375 = 2253.28 ; minus 7700*0.5/7 = 550 -> 1703.28
        assertEquals(1703, NutritionMath.calorieTarget(male))
    }

    @Test
    fun `maintaining ignores the rate`() {
        val maintain = male.copy(goal = Goal.MAINTAIN, rateKgPerWeek = 0.75)
        assertEquals(2253, NutritionMath.calorieTarget(maintain))
    }

    @Test
    fun `target never drops below the safety floor`() {
        val aggressive = male.copy(weightKg = 45.0, goal = Goal.LOSE, rateKgPerWeek = 0.75)
        assertTrue(NutritionMath.calorieTarget(aggressive) >= 1500)
        val femaleAggressive = aggressive.copy(sex = Sex.FEMALE)
        assertTrue(NutritionMath.calorieTarget(femaleAggressive) >= 1200)
    }

    @Test
    fun `macro grams add up to the calorie target`() {
        val m = NutritionMath.macroTargets(male)
        val fromMacros = m.proteinG * 4 + m.carbsG * 4 + m.fatG * 9
        assertTrue("macros $fromMacros vs target ${m.kcal}", abs(fromMacros - m.kcal) < 60)
        assertTrue(m.proteinG > 0 && m.carbsG >= 0 && m.fatG > 0)
    }

    @Test
    fun `bmi and its category`() {
        assertEquals(22.37, NutritionMath.bmi(68.5, 175.0), 0.01)
        assertEquals("NORMAL", NutritionMath.bmiCategory(22.37))
        assertEquals("OBESITAS I", NutritionMath.bmiCategory(28.0))
        assertEquals("KURANG", NutritionMath.bmiCategory(17.5))
    }

    @Test
    fun `weight trend recovers a known slope`() {
        // losing exactly 0.5 kg per week for four weeks
        val points = listOf(
            0.0 to 70.0, 7.0 to 69.5, 14.0 to 69.0, 21.0 to 68.5, 28.0 to 68.0
        )
        assertEquals(-0.5, NutritionMath.weightTrendKgPerWeek(points)!!, 0.001)
        assertNull(NutritionMath.weightTrendKgPerWeek(listOf(0.0 to 70.0)))
    }

    @Test
    fun `adaptive expenditure adds the energy stored or released`() {
        // eating 2000 a day while losing 1 kg over 14 days means burning ~2550
        val intake = List(14) { 2000 }
        assertEquals(2550, NutritionMath.adaptiveTdee(intake, -1.0)!!)
        // gaining 1 kg means burning less than intake
        assertEquals(1450, NutritionMath.adaptiveTdee(intake, 1.0)!!)
    }

    @Test
    fun `adaptive expenditure needs enough logged days`() {
        assertNull(NutritionMath.adaptiveTdee(listOf(2000, null, 2100), -0.2))
    }

    @Test
    fun `weeks to goal`() {
        assertEquals(4, NutritionMath.weeksToGoal(70.0, 68.0, 0.5))
        assertEquals(0, NutritionMath.weeksToGoal(68.0, 68.0, 0.5))
    }
    // ------------------------------------------------ program progress numbers

    @Test
    fun `adherence is zero before any day is logged`() {
        val summary = com.example.nutridietapp.data.ProgramSummary(0, 0, 0, 0, 0, 0.0, 0.0, 0.0, 0)
        assertEquals(0, summary.adherence)
    }

    @Test
    fun `adherence counts days within target`() {
        // 3 of 4 logged days stayed on target.
        val summary = com.example.nutridietapp.data.ProgramSummary(
            loggedDays = 4, onTargetDays = 3, programDays = 6,
            avgKcal = 1700, avgKcalOut = 240, avgProteinG = 120.0,
            avgCarbsG = 190.0, avgFatG = 48.0, totalKcal = 6800
        )
        assertEquals(75, summary.adherence)
    }

    @Test
    fun `adherence never exceeds one hundred percent`() {
        val summary = com.example.nutridietapp.data.ProgramSummary(
            loggedDays = 2, onTargetDays = 2, programDays = 2,
            avgKcal = 1690, avgKcalOut = 0, avgProteinG = 120.0,
            avgCarbsG = 190.0, avgFatG = 48.0, totalKcal = 3380
        )
        assertEquals(100, summary.adherence)
    }

    @Test
    fun `program plan and home screen agree on the same profile`() {
        // Dulu layar Program memakai NEAT+EAT sementara Beranda memakai ActivityLevel,
        // sehingga target kalori bisa berbeda (1.630 vs 1.703 kcal). Test ini menjaga
        // agar keduanya memakai satu mesin hitung.
        val profile = com.example.nutridietapp.data.UserProfile()
        val plan = com.example.nutridietapp.data.ProgramPlanner.build(profile)
        val targets = NutritionMath.macroTargets(profile)

        assertEquals(NutritionMath.calorieTarget(profile), plan.calories)
        assertEquals(targets.proteinG, plan.proteinG)
        assertEquals(targets.carbsG, plan.carbsG)
        assertEquals(targets.fatG, plan.fatG)
    }
}
