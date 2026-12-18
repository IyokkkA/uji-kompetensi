package com.example.nutridietapp

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.NutritionMath
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The feedback half of the loop: what was logged, how close it came to the target,
 * what the body actually burned, and which way the weight is moving.
 *
 * All numbers come from LogRepository; nothing here is decorative.
 */
class InsightsActivity : BaseActivity() {

    private lateinit var repo: LogRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_insights)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.insightsRoot)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        repo = LogRepository.get(this)
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.btnLogWeight).setOnClickListener { promptWeight() }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val profile = repo.loadProfile()
        val targets = NutritionMath.macroTargets(profile)
        val days = repo.lastNDays(7)

        // --- average intake -------------------------------------------------
        val logged = days.filter { it.kcalIn > 0 }
        val avg = if (logged.isEmpty()) 0 else logged.sumOf { it.kcalIn } / logged.size
        setText(
            R.id.tvAvgIntake,
            if (logged.isEmpty()) "Belum ada catatan minggu ini · target ${thousands(targets.kcal)} kcal"
            else "Rata-rata ${thousands(avg)} kcal · target ${thousands(targets.kcal)} kcal · ${logged.size}/7 hari tercatat"
        )

        // --- bar chart ------------------------------------------------------
        buildChart(days, targets.kcal)

        // --- adherence ------------------------------------------------------
        val inTarget = logged.count { abs(it.kcalIn - targets.kcal) <= targets.kcal * 0.10 }
        val adherence = if (logged.isEmpty()) 0 else (inTarget * 100) / logged.size
        setText(R.id.tvAdherence, "$adherence%")

        // --- streak ---------------------------------------------------------
        setText(R.id.tvStreak, repo.streakDays().toString())

        // --- adaptive expenditure (khusus premium) --------------------------
        val premiumUser = com.example.nutridietapp.data.PremiumStore.isPremium(this)
        val adaptive = repo.adaptiveTdee()
        val formula = NutritionMath.tdee(profile).roundToInt()
        if (!premiumUser) {
            setText(R.id.tvAdaptiveTdee, getString(R.string.adaptive_locked_short))
            setText(R.id.tvAdaptiveNote, getString(R.string.adaptive_locked_hint))
            setText(R.id.tvFormulaCompare, "")
        } else if (adaptive != null) {
            setText(R.id.tvAdaptiveTdee, "${thousands(adaptive)} kcal / hari")
            val diff = adaptive - formula
            setText(
                R.id.tvAdaptiveNote,
                "Dari ${days.count { it.kcalIn > 0 }} hari catatan + perubahan berat. " +
                    "Selisih ${if (diff >= 0) "+" else ""}${thousands(diff)} kcal vs rumus."
            )
        } else {
            setText(R.id.tvAdaptiveTdee, "Belum cukup data")
            setText(
                R.id.tvAdaptiveNote,
                "Catat makanan minimal 7 hari dan timbang badan 2x agar angka ini bisa dihitung."
            )
        }
        setText(R.id.tvFormulaCompare, "Rumus Mifflin-St Jeor: ${thousands(formula)} kcal")

        // --- weight trend ---------------------------------------------------
        val trend = repo.weightTrendKgPerWeek()
        val currentKg = repo.latestWeightKg(profile.weightKg)
        if (trend != null) {
            val sign = if (trend >= 0) "+" else ""
            setText(R.id.tvWeightTrend, "$sign${"%.2f".format(Locale.US, trend).replace('.', ',')} kg / minggu")
            setText(
                R.id.tvWeightHint,
                "Berat terakhir ${"%.1f".format(Locale.US, currentKg).replace('.', ',')} kg · " +
                    "tren dari ${repo.weights().size} penimbangan."
            )
        } else {
            setText(R.id.tvWeightTrend, "Belum ada tren")
            setText(R.id.tvWeightHint, "Catat berat badan minimal 2x untuk melihat arah tren.")
        }

        // --- projection to the goal weight ---------------------------------
        val weeks = NutritionMath.weeksToGoal(currentKg, profile.goalWeightKg, profile.rateKgPerWeek)
        setText(
            R.id.tvProjectionInsight,
            when {
                profile.goal == com.example.nutridietapp.data.Goal.MAINTAIN ->
                    "Mode jaga berat · target ${"%.1f".format(Locale.US, profile.goalWeightKg).replace('.', ',')} kg"
                weeks == null -> "Atur laju penurunan di Pengaturan untuk melihat perkiraan."
                weeks == 0 -> "Berat kamu sudah di target ${"%.1f".format(Locale.US, profile.goalWeightKg).replace('.', ',')} kg."
                else -> "Target ${"%.1f".format(Locale.US, profile.goalWeightKg).replace('.', ',')} kg · ± $weeks minggu lagi"
            }
        )

        // --- today's log ----------------------------------------------------
        buildLog()

        renderAdaptiveCard(profile, days)
    }

    /**
     * Kartu "Target adaptif" (premium).
     *
     * Akun premium melihat target yang dihitung dari hasil sesungguhnya (asupan +
     * perubahan berat) dan tanggal perkiraan berat tujuan tercapai, lalu bisa
     * memakainya sebagai target harian. Akun gratis melihat penjelasan apa yang
     * terbuka — bukan kartu kosong tanpa alasan.
     */
    private fun renderAdaptiveCard(
        profile: com.example.nutridietapp.data.UserProfile,
        days: List<com.example.nutridietapp.data.DayTotals>
    ) {
        val premium = com.example.nutridietapp.data.PremiumStore.isPremium(this)
        val boxPremium = findViewById<View>(R.id.boxAdaptivePremium)
        val boxLocked = findViewById<View>(R.id.boxAdaptiveLocked)
        boxPremium?.visibility = if (premium) View.VISIBLE else View.GONE
        boxLocked?.visibility = if (premium) View.GONE else View.VISIBLE

        findViewById<Button>(R.id.btnUnlockAdaptive)?.setOnClickListener {
            startActivity(android.content.Intent(this, PremiumActivity::class.java))
        }
        if (!premium) return

        val adaptive = repo.adaptiveTdee()
        val logged = days.count { it.kcalIn > 0 }
        val trend = repo.weightTrendKgPerWeek()
        val currentKg = repo.latestWeightKg(profile.weightKg)

        if (adaptive == null) {
            setText(R.id.tvAdaptiveTarget, getString(R.string.adaptive_need_data))
            setText(
                R.id.tvAdaptiveConfidence,
                getString(R.string.adaptive_need_data_hint, logged, repo.weights().size)
            )
            setText(R.id.tvAdaptiveProjection, "")
            setText(R.id.tvAdaptiveDelta, "")
            findViewById<Button>(R.id.btnUseAdaptive)?.visibility = View.GONE
            findViewById<View>(R.id.btnResetAdaptive)?.visibility = View.GONE
            return
        }

        val suggested = NutritionMath.suggestedTargetKcal(profile, adaptive)
        val formulaTarget = NutritionMath.calorieTarget(
            profile.copy(customKcal = 0)
        )
        setText(R.id.tvAdaptiveTarget, getString(R.string.adaptive_target, thousands(suggested)))
        setText(
            R.id.tvAdaptiveConfidence,
            getString(R.string.adaptive_basis, logged, thousands(adaptive), repo.weights().size)
        )
        setText(
            R.id.tvAdaptiveDelta,
            if (suggested == formulaTarget) getString(R.string.adaptive_same_as_formula)
            else getString(
                R.string.adaptive_delta,
                if (suggested > formulaTarget) "+" else "-",
                thousands(kotlin.math.abs(suggested - formulaTarget))
            )
        )

        // Proyeksi memakai tren berat nyata; kalau tren tidak sejalan dengan tujuan,
        // aplikasi mengatakan apa adanya daripada memberi tanggal yang menyesatkan.
        val date = trend?.let {
            NutritionMath.projectedGoalDate(currentKg, profile.goalWeightKg, it)
        }
        setText(
            R.id.tvAdaptiveProjection,
            when {
                profile.goal == com.example.nutridietapp.data.Goal.MAINTAIN ->
                    getString(R.string.adaptive_maintain)
                trend == null -> getString(R.string.adaptive_no_trend)
                date == null -> getString(R.string.adaptive_wrong_direction)
                else -> getString(
                    R.string.adaptive_projection,
                    date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault()))
                )
            }
        )

        val useButton = findViewById<Button>(R.id.btnUseAdaptive)
        useButton.visibility = View.VISIBLE
        useButton.text = if (profile.customKcal == suggested) {
            getString(R.string.adaptive_in_use)
        } else {
            getString(R.string.adaptive_use)
        }
        useButton.isEnabled = profile.customKcal != suggested
        useButton.setOnClickListener {
            repo.saveProfile(profile.copy(customKcal = suggested))
            Notify.toast(this, getString(R.string.adaptive_applied, thousands(suggested)))
            render()
        }

        val reset = findViewById<View>(R.id.btnResetAdaptive)
        reset.visibility = if (profile.customKcal > 0) View.VISIBLE else View.GONE
        reset.setOnClickListener {
            repo.saveProfile(profile.copy(customKcal = 0))
            Notify.toast(this, R.string.adaptive_reset_done)
            render()
        }
    }

    /** Seven bars, one per day, drawn over a faint track so an empty day still reads as a slot. */
    private fun buildChart(days: List<com.example.nutridietapp.data.DayTotals>, targetKcal: Int) {
        val container = findViewById<LinearLayout>(R.id.chartRows)
        container.removeAllViews()
        val maxKcal = maxOf(targetKcal, days.maxOfOrNull { it.kcalIn } ?: 0, 1)
        val green = ContextCompat.getColor(this, R.color.primary)
        val over = ContextCompat.getColor(this, R.color.tag_warning_text)
        val empty = ContextCompat.getColor(this, R.color.surface_container_high)
        val track = ContextCompat.getColor(this, R.color.surface_container_low)
        val label = ContextCompat.getColor(this, R.color.on_surface_variant)
        val availablePx = (132 * resources.displayMetrics.density).toInt()

        days.forEach { day ->
            val column = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                setPadding(5, 0, 5, 0)
            }

            // Bar area with a permanent track behind it
            val frame = android.widget.FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                )
            }
            val lastIndex = days.indexOf(day) == days.size - 1

            frame.addView(View(this).apply {
                layoutParams = android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(track)
            })

            val barHeight = if (day.kcalIn <= 0) (8 * resources.displayMetrics.density).toInt()
            else ((availablePx * (day.kcalIn.toFloat() / maxKcal)).toInt()).coerceAtLeast(8)

            val bar = View(this).apply {
                layoutParams = android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT, barHeight
                ).also { it.gravity = Gravity.BOTTOM }
                val withinTarget = day.kcalIn > 0 && abs(day.kcalIn - targetKcal) <= targetKcal * 0.10
                setBackgroundColor(
                    when {
                        day.kcalIn <= 0 -> empty
                        withinTarget -> green
                        day.kcalIn > targetKcal -> over
                        else -> android.graphics.Color.argb(
                            165,
                            android.graphics.Color.red(green),
                            android.graphics.Color.green(green),
                            android.graphics.Color.blue(green)
                        )
                    }
                )
            }
            frame.addView(bar)
            column.addView(frame)

            val dayName = runCatching {
                LocalDate.parse(day.dayKey)
                    .format(DateTimeFormatter.ofPattern("EEE", Locale.forLanguageTag("id-ID")))
                    .take(3)
                    .replaceFirstChar { it.uppercase() }
            }.getOrDefault("–")
            column.addView(TextView(this).apply {
                text = dayName
                textSize = 9f
                setTextColor(if (lastIndex) green else label)
                gravity = Gravity.CENTER
                setPadding(0, 6, 0, 0)
            })

            container.addView(column)
        }
    }

    /** Compact list of what was eaten and burned today, with a delete action. */
    private fun buildLog() {
        val container = findViewById<LinearLayout>(R.id.logContainer)
        container.removeAllViews()
        val dayKey = repo.todayKey()
        val foods = repo.foodsFor(dayKey)
        val acts = repo.activitiesFor(dayKey)

        if (foods.isEmpty() && acts.isEmpty()) {
            container.addView(TextView(this).apply {
                text = getString(R.string.s_belum_ada_catatan_hari_ini)
                textSize = 13f
                setTextColor(ContextCompat.getColor(this@InsightsActivity, R.color.on_surface_variant))
                setPadding(16, 20, 16, 20)
            })
            return
        }

        foods.forEach { f ->
            container.addView(row(
                "${f.name} · ${f.meal}",
                "${thousands(f.kcal)} kcal · P ${f.proteinG.roundToInt()}g"
            ) {
                repo.removeFood(f.id)
                render()
            })
        }
        acts.forEach { a ->
            container.addView(row(
                "${a.type} · ${a.minutes} menit",
                "−${thousands(a.kcal)} kcal"
            ) {
                repo.removeActivity(a.id)
                render()
            })
        }
    }

    /** One log line: title, subtitle, and a tap-to-delete hit area. */
    private fun row(title: String, subtitle: String, onDelete: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 12, 16, 12)
            isClickable = true
        }
        row.addView(TextView(this).apply {
            text = title
            textSize = 14f
            setTextColor(ContextCompat.getColor(this@InsightsActivity, R.color.on_surface))
        })
        row.addView(TextView(this).apply {
            text = getString(R.string.s_ketuk_untuk_hapus, subtitle)
            textSize = 11f
            setTextColor(ContextCompat.getColor(this@InsightsActivity, R.color.on_surface_variant))
        })
        row.setOnClickListener { onDelete() }
        return row
    }

    private fun promptWeight() {
        val input = EditText(this).apply {
            hint = getString(R.string.s_contoh_berat)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            setPadding(48, 32, 48, 0)
        }
        AlertDialog.Builder(this)
            .setTitle("Catat berat badan")
            .setView(input)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Simpan") { _, _ ->
                val kg = input.text.toString().replace(',', '.').toDoubleOrNull()
                if (kg != null && kg in 30.0..250.0) {
                    com.example.nutridietapp.data.Weights.record(this, repo, repo.todayKey(), kg)
                    val profile = repo.loadProfile()
                    repo.saveProfile(profile.copy(weightKg = kg))
                    Notify.toast(this, "Berat $kg kg tercatat")
                    render()
                } else {
                    Notify.toast(this, "Masukkan angka yang valid")
                }
            }
            .show()
    }

    private fun setText(id: Int, value: String) {
        findViewById<TextView>(id)?.text = value
    }

    private fun thousands(v: Int): String = String.format(Locale.US, "%,d", v).replace(',', '.')
}
