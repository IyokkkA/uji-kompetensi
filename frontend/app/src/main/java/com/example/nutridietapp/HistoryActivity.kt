package com.example.nutridietapp

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.nutridietapp.data.DayTotals
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.NutritionMath
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Programme history and progress.
 *
 * Daily numbers are accumulated per date by [LogRepository], so each new day starts at
 * zero automatically while every finished day stays in the history. This screen turns
 * that history into progress: how many days were logged, how consistent the user was,
 * average intake against the personal target, weight change from the first weigh-in and
 * an estimate of when the goal weight will be reached.
 */
class HistoryActivity : BaseActivity() {

    private lateinit var repo: LogRepository
    private lateinit var historyContainer: LinearLayout

    private val dateLabel = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.forLanguageTag("id-ID"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_history)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        repo = LogRepository.get(this)
        historyContainer = findViewById(R.id.historyContainer)
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }

        renderProgram()
        renderAverages()
        renderWeight()
        renderHistory()
    }

    // ------------------------------------------------------------------ program

    private fun renderProgram() {
        val summary = repo.programSummary(NutritionMath.calorieTarget(repo.loadProfile()))
        val start = repo.programStartKey()

        findViewById<TextView>(R.id.tvProgramTitle).text = when {
            start == null -> "Program belum dimulai"
            else -> "Program berjalan"
        }
        findViewById<TextView>(R.id.tvProgramSince).text = if (start == null) {
            "Mulai dengan mencatat makanan pertamamu"
        } else {
            val startDate = runCatching { LocalDate.parse(start) }.getOrNull()
            val label = startDate?.format(dateLabel) ?: start
            "Sejak $label · ${summary.programDays} hari berjalan"
        }

        setText(R.id.tvStatDays, summary.loggedDays.toString())
        setText(R.id.tvStatStreak, repo.streakDays().toString())
        setText(R.id.tvStatBest, repo.bestStreak().toString())
    }

    private fun renderAverages() {
        val profile = repo.loadProfile()
        val target = NutritionMath.calorieTarget(profile)
        val summary = repo.programSummary(target)

        setText(R.id.tvAvgKcal, if (summary.loggedDays == 0) "—" else "${thousands(summary.avgKcal)} kcal")
        setText(R.id.tvAvgTarget, "${thousands(target)} kcal")
        setText(
            R.id.tvAdherence,
            if (summary.loggedDays == 0) "—"
            else "${summary.adherence}% (${summary.onTargetDays} dari ${summary.loggedDays} hari)"
        )
        findViewById<ProgressBar>(R.id.pbAdherence).progress = summary.adherence

        setText(R.id.tvAvgProtein, "Protein ${summary.avgProteinG.roundToInt()} g")
        setText(R.id.tvAvgCarbs, "Karbo ${summary.avgCarbsG.roundToInt()} g")
        setText(R.id.tvAvgFat, "Lemak ${summary.avgFatG.roundToInt()} g")
    }

    // ------------------------------------------------------------------- weight

    private fun renderWeight() {
        val profile = repo.loadProfile()
        val weights = repo.weights().sortedBy { it.dayKey }
        val first = weights.firstOrNull()?.kg
        val now = weights.lastOrNull()?.kg ?: profile.weightKg

        setText(R.id.tvWeightFrom, if (first == null) "—" else grams(first))
        setText(R.id.tvWeightNow, grams(now))

        if (first == null) {
            findViewById<TextView>(R.id.tvWeightDelta).text =
                "Catat berat badan di Profil untuk melihat progres"
            setText(R.id.tvWeightEta, "")
            return
        }

        val delta = now - first
        val direction = when {
            delta < -0.05 -> "Turun"
            delta > 0.05 -> "Naik"
            else -> "Stabil"
        }
        val remaining = kotlin.math.abs(now - profile.goalWeightKg)
        findViewById<TextView>(R.id.tvWeightDelta).text = String.format(
            Locale.US,
            "%s %.1f kg · target %.1f kg (sisa %.1f kg)",
            direction, kotlin.math.abs(delta), profile.goalWeightKg, remaining
        ).replace('.', ',')

        val trend = repo.weightTrendKgPerWeek()
        val plannedWeeks = NutritionMath.weeksToGoal(now, profile.goalWeightKg, profile.rateKgPerWeek)
        // Prefer the measured trend over the planned rate: it reflects what is really
        // happening, so the estimate matches the "tren" figure next to it.
        val trendWeeks = trend
            ?.takeIf { kotlin.math.abs(it) > 0.05 && (profile.goalWeightKg - now) * it > 0 }
            ?.let { NutritionMath.weeksToGoal(now, profile.goalWeightKg, kotlin.math.abs(it)) }

        val eta = findViewById<TextView>(R.id.tvWeightEta)
        val trendText = trend?.let {
            String.format(Locale.US, "%.1f", kotlin.math.abs(it)).replace('.', ',')
        }
        eta.text = when {
            kotlin.math.abs(now - profile.goalWeightKg) < 0.1 -> "Target berat sudah tercapai"
            trendWeeks != null -> "±$trendWeeks pekan lagi bila tren $trendText kg/pekan bertahan"
            plannedWeeks != null -> "Perkiraan $plannedWeeks pekan (target " +
                String.format(Locale.US, "%.1f", profile.rateKgPerWeek).replace('.', ',') + " kg/pekan)"
            else -> "Catat berat badan rutin agar perkiraan bisa dihitung"
        }
    }

    // ------------------------------------------------------------------ history

    private fun renderHistory() {
        val days = repo.recentDays(14)
        historyContainer.removeAllViews()
        findViewById<View>(R.id.tvHistoryEmpty).visibility =
            if (days.isEmpty()) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.tvHistoryCount).text =
            if (days.isEmpty()) "" else "${days.size} hari terakhir"

        days.forEach { day -> historyContainer.addView(dayRow(day)) }
    }

    /** One compact row per day: date, calories in/out and the macros. */
    private fun dayRow(day: DayTotals): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val date = TextView(this).apply {
            text = runCatching { LocalDate.parse(day.dayKey).format(dateLabel) }
                .getOrDefault(day.dayKey)
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@HistoryActivity, R.color.on_surface))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        top.addView(date)

        val kcal = TextView(this).apply {
            text = "${thousands(day.kcalIn)} kcal"
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(
                ContextCompat.getColor(
                    this@HistoryActivity,
                    if (day.kcalIn > 0) R.color.primary else R.color.on_surface_variant
                )
            )
        }
        top.addView(kcal)
        card.addView(top)

        val detail = TextView(this).apply {
            text = buildString {
                append("Pro ${day.proteinG.roundToInt()}g · Karbo ${day.carbsG.roundToInt()}g · ")
                append("Lemak ${day.fatG.roundToInt()}g")
                if (day.kcalOut > 0) append(" · bakar ${day.kcalOut} kcal")
                if (day.waterMl > 0) append(" · air ${day.waterMl} ml")
            }
            textSize = 11f
            setTextColor(ContextCompat.getColor(this@HistoryActivity, R.color.on_surface_variant))
            setPadding(0, dp(4), 0, 0)
        }
        card.addView(detail)

        return card
    }

    // ------------------------------------------------------------------ helpers

    private fun setText(id: Int, value: String) {
        findViewById<TextView>(id)?.text = value
    }

    private fun thousands(value: Int): String =
        String.format(Locale.US, "%,d", value).replace(',', '.')

    private fun grams(value: Double): String =
        String.format(Locale.US, "%.1f kg", value).replace('.', ',')

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).roundToInt()
}
