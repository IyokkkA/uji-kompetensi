package com.example.nutridietapp

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.nutridietapp.data.Goal
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.NutritionMath
import com.example.nutridietapp.data.ProgramPlanner
import java.util.Locale

/**
 * Menampilkan program hasil perhitungan: target kalori & makro, jadwal makan,
 * jadwal latihan 7 hari, dan catatan personal (analisis).
 *
 * Angka tidak disimpan di sini - selalu dihitung ulang dari profil lewat
 * [ProgramPlanner], jadi begitu profil berubah seluruh jadwal ikut menyesuaikan.
 */
class ProgramPlanActivity : BaseActivity() {

    companion object {
        /** true ketika baru selesai onboarding (sapaan lebih ramah). */
        const val EXTRA_FRESH = "extra_fresh"
    }

    private lateinit var repo: LogRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_program_plan)

        repo = LogRepository.get(this)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val profile = repo.loadProfile()
        val plan = ProgramPlanner.build(profile)
        val fresh = intent.getBooleanExtra(EXTRA_FRESH, false)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { goHome() }
        findViewById<Button>(R.id.btnStart).setOnClickListener { goHome() }
        findViewById<Button>(R.id.btnEditProgram).setOnClickListener {
            startActivity(
                Intent(this, OnboardingActivity::class.java)
                    .putExtra(OnboardingActivity.EXTRA_EDIT, true)
            )
        }

        findViewById<TextView>(R.id.tvGreeting).text = if (fresh) {
            "Selamat! Program ${profile.name} sudah dihitung dari data yang kamu isi."
        } else {
            "Program ini dihitung ulang dari data terbaru. Ubah datanya kalau ada yang berubah."
        }

        findViewById<TextView>(R.id.tvGoalBadge).text = when (plan.goal) {
            Goal.LOSE -> "PROGRAM TURUN BERAT"
            Goal.GAIN -> "PROGRAM NAIK BERAT"
            Goal.MAINTAIN -> "PROGRAM JAGA BERAT"
        }

        findViewById<TextView>(R.id.tvTargetKcal).text = "%,d kcal".format(plan.calories).replace(',', '.')
        findViewById<TextView>(R.id.tvMacros).text =
            "Protein ${plan.proteinG} g · Karbo ${plan.carbsG} g · Lemak ${plan.fatG} g"
        findViewById<TextView>(R.id.tvFormula).text = buildString {
            append("BMR ${thousands(plan.bmr)} · TDEE ${thousands(plan.tdee)} kcal · ")
            append("BMI ${oneDecimal(plan.bmi)} (${plan.bmiLabel})")
            append("\nAir ${oneDecimal(plan.waterMl / 1000.0)} L/hari · ${thousands(plan.stepTarget)} langkah/hari")
        }
        findViewById<TextView>(R.id.tvProjection).text = buildString {
            if (profile.goal == Goal.MAINTAIN) {
                append("Berat dijaga di ${oneDecimal(profile.weightKg)} kg dengan pola makan seimbang.")
            } else {
                val direction = if (plan.goal == Goal.LOSE) "Turun" else "Naik"
                append("$direction ${oneDecimal(plan.rateKgPerWeek)} kg/minggu")
                plan.weeksToGoal?.let { append(" · target ${oneDecimal(profile.goalWeightKg)} kg ± $it minggu") }
            }
            append("\nLatihan ${plan.trainingDays} hari/minggu · ${profile.mealsPerDay}x makan sehari")
        }

        renderMeals(plan)
        renderWorkouts(plan)
        renderInsights(plan)
    }

    private fun goHome() {
        startActivity(Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        })
        finish()
    }

    // ------------------------------------------------------------------ jadwal makan

    private fun renderMeals(plan: ProgramPlanner.ProgramPlan) {
        val container = findViewById<LinearLayout>(R.id.llMeals)
        container.removeAllViews()

        plan.meals.forEach { meal ->
            container.addView(
                rowCard(
                    title = "${meal.time} · ${meal.name}",
                    highlight = "${thousands(meal.kcal)} kcal",
                    subtitle = "± ${meal.proteinG} g protein - ${meal.note}"
                )
            )
        }
    }

    // ---------------------------------------------------------------- jadwal latihan

    private fun renderWorkouts(plan: ProgramPlanner.ProgramPlan) {
        val container = findViewById<LinearLayout>(R.id.llWorkouts)
        container.removeAllViews()

        plan.workouts.forEach { day ->
            val detail = if (day.rest) day.detail
            else "${day.minutes} menit · intensitas ${day.intensity} - ${day.detail}"

            container.addView(
                rowCard(
                    title = "${day.day} · ${day.type}",
                    highlight = if (day.rest) "Recovery" else "${day.minutes} min",
                    subtitle = detail,
                    dimmed = day.rest
                )
            )
        }
    }

    // ---------------------------------------------------------------------- analisis

    private fun renderInsights(plan: ProgramPlanner.ProgramPlan) {
        val container = findViewById<LinearLayout>(R.id.llInsights)
        container.removeAllViews()

        plan.insights.forEach { text ->
            val bullet = TextView(this).apply {
                this.text = "•  $text"
                setTextColor(ContextCompat.getColor(context, R.color.on_surface_variant))
                textSize = 13f
                setLineSpacing(4f, 1f)
                val params = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                params.bottomMargin = dp(8)
                layoutParams = params
            }
            container.addView(bullet)
        }
    }

    // ----------------------------------------------------------------------- helpers

    /** Satu kartu baris: judul + nilai di kanan + catatan kecil di bawah. */
    private fun rowCard(title: String, highlight: String, subtitle: String, dimmed: Boolean = false): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
            alpha = if (dimmed) 0.65f else 1f
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        header.addView(TextView(this).apply {
            text = title
            setTextColor(ContextCompat.getColor(context, R.color.on_surface))
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })

        header.addView(TextView(this).apply {
            text = highlight
            setTextColor(
                ContextCompat.getColor(
                    context,
                    if (dimmed) R.color.on_surface_variant else R.color.primary
                )
            )
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })

        val note = TextView(this).apply {
            text = subtitle
            setTextColor(ContextCompat.getColor(context, R.color.on_surface_variant))
            textSize = 12f
            setLineSpacing(3f, 1f)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.topMargin = dp(3)
            layoutParams = params
        }

        card.addView(header)
        card.addView(note)
        return card
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun oneDecimal(value: Double): String =
        String.format(Locale.US, "%.1f", value).replace('.', ',')

    private fun thousands(value: Int): String =
        String.format(Locale.US, "%,d", value).replace(',', '.')
}
