package com.example.nutridietapp

import android.content.Context
import android.os.Bundle
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.nutridietapp.data.Badges
import com.example.nutridietapp.data.LogRepository

/**
 * Layar capaian: angka nyata + lencana yang syaratnya bisa diperiksa sendiri.
 *
 * Tidak ada lencana yang diberikan karena membuka layar atau karena waktu berjalan;
 * setiap syarat dihitung dari catatan pengguna (streak, hari di target, air, aktivitas).
 */
class AchievementsActivity : BaseActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageStore.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_achievements)

        findViewById<ImageButton>(R.id.btnBackAchievements).setOnClickListener { finish() }

        val repo = LogRepository.get(this)
        val profile = repo.loadProfile()
        val summary = Badges.summary(repo, profile)
        val badges = Badges.compute(repo, profile)

        renderStepChart(repo, profile)

        findViewById<TextView>(R.id.tvBadgeCount).text =
            getString(R.string.achievement_unlocked, summary.unlockedBadges, summary.totalBadges)

        val stats = findViewById<LinearLayout>(R.id.rowStats)
        stats.removeAllViews()
        listOf(
            summary.streak.toString() to R.string.achievement_streak,
            summary.bestStreak.toString() to R.string.achievement_best,
            summary.loggedDays.toString() to R.string.achievement_logged,
            summary.onTargetDays.toString() to R.string.achievement_ontarget
        ).forEach { (value, labelRes) -> stats.addView(statCell(value, labelRes)) }

        val list = findViewById<LinearLayout>(R.id.listBadges)
        list.removeAllViews()
        badges.forEach { list.addView(badgeRow(it)) }
    }

    /**
     * Grafik anak tangga kalori 7 hari terakhir, selalu di atas daftar lencana.
     *
     * Angkanya sama dengan kartu "7 hari terakhir" di Beranda (repo.lastNDays), jadi
     * apa yang dilihat pengguna di Beranda dan di sini tidak pernah berbeda.
     */
    private fun renderStepChart(repo: LogRepository, profile: com.example.nutridietapp.data.UserProfile) {
        val chart = findViewById<StepChartView>(R.id.stepChart) ?: return
        val days = repo.lastNDays(7)
        val target = com.example.nutridietapp.data.NutritionMath.calorieTarget(profile)
        val formatter = java.time.format.DateTimeFormatter.ofPattern(
            "EEE", java.util.Locale.getDefault()
        )
        val labels = days.map { day ->
            runCatching {
                java.time.LocalDate.parse(day.dayKey).format(formatter)
            }.getOrElse { day.dayKey }
        }
        chart.setData(days.map { it.kcalIn }, labels, target)

        val logged = days.filter { it.kcalIn > 0 }
        val average = if (logged.isEmpty()) 0 else logged.sumOf { it.kcalIn } / logged.size
        findViewById<TextView>(R.id.tvStepHint).text =
            if (logged.isEmpty()) getString(R.string.home_week_empty)
            else getString(R.string.week_hint, String.format(java.util.Locale.US, "%,d", average).replace(',', '.'))
    }

    private fun statCell(value: String, labelRes: Int): LinearLayout {
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        cell.addView(TextView(this).apply {
            text = value
            textSize = 20f
            setTextColor(ContextCompat.getColor(this@AchievementsActivity, R.color.on_surface))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        cell.addView(TextView(this).apply {
            text = getString(labelRes)
            textSize = 11f
            setTextColor(ContextCompat.getColor(this@AchievementsActivity, R.color.on_surface_variant))
        })
        return cell
    }

    private fun badgeRow(badge: Badges.Badge): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        // Ikon, bukan emoji: lencana terbuka memakai centang, yang terkunci memakai gembok.
        row.addView(android.widget.ImageView(this).apply {
            setImageResource(if (badge.unlocked) R.drawable.ic_check_circle else R.drawable.ic_lock)
            imageTintList = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(
                    this@AchievementsActivity,
                    if (badge.unlocked) R.color.primary else R.color.outline
                )
            )
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
        })

        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginStart = dp(12) }
        }
        texts.addView(TextView(this).apply {
            text = badge.title
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@AchievementsActivity, R.color.on_surface))
        })
        texts.addView(TextView(this).apply {
            text = badge.detail
            textSize = 11f
            setTextColor(ContextCompat.getColor(this@AchievementsActivity, R.color.on_surface_variant))
        })
        row.addView(texts)

        row.addView(TextView(this).apply {
            text = if (badge.unlocked) getString(R.string.achievement_unlocked_tag)
            else "${(badge.progress * 100).toInt()}%"
            textSize = 12f
            setTextColor(
                ContextCompat.getColor(
                    this@AchievementsActivity,
                    if (badge.unlocked) R.color.primary else R.color.outline
                )
            )
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })

        return row
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
