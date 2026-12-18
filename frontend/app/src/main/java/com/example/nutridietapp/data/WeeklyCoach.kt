package com.example.nutridietapp.data

import android.content.Context
import com.example.nutridietapp.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Isi laporan mingguan + "catatan coach" yang disusun dari catatan pengguna sendiri.
 *
 * Semua kalimat di sini berasal dari angka nyata: rata-rata asupan, hari di rentang
 * target, protein, air, berat, dan aktivitas. Tidak ada kalimat motivasi umum, karena
 * laporan berbayar harus memberi tahu sesuatu yang tidak terlihat dari layar harian.
 *
 * Ditulis sebagai objek tanpa Android UI supaya bisa diuji dan dipakai ulang (mis.
 * nanti untuk email laporan).
 */
object WeeklyCoach {

    data class Review(
        /** Tanggal pertama dan terakhir yang dicakup. */
        val start: LocalDate,
        val end: LocalDate,
        val headline: String,
        val bullets: List<String>,
        /** Satu tindakan untuk pekan depan — bagian yang paling ditunggu pengguna. */
        val nextFocus: String,
        val avgKcal: Int,
        val loggedDays: Int,
        val onTargetDays: Int,
        val streak: Int
    )

    private val dayFmt = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    private val fullFmt = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault())

    fun build(context: Context, repo: LogRepository, profile: UserProfile): Review {
        val targets = NutritionMath.macroTargets(profile)
        val days = repo.lastNDays(7)
        val logged = days.filter { it.kcalIn > 0 }
        val avg = if (logged.isEmpty()) 0 else logged.sumOf { it.kcalIn } / logged.size
        val onTarget = logged.count { abs(it.kcalIn - targets.kcal) <= targets.kcal * 0.10 }
        val proteinAvg = if (logged.isEmpty()) 0.0 else logged.sumOf { it.proteinG } / logged.size
        val waterAvg = days.sumOf { it.waterMl } / 7
        val minutes = days.sumOf { it.kcalOut }
        val trend = repo.weightTrendKgPerWeek()
        val today = LocalDate.now()

        val headline = when {
            logged.isEmpty() -> context.getString(R.string.weekly_headline_empty)
            avg > targets.kcal * 1.10 -> context.getString(
                R.string.weekly_headline_over,
                number(avg), number(abs(avg - targets.kcal))
            )
            avg < targets.kcal * 0.85 -> context.getString(
                R.string.weekly_headline_under,
                number(avg), number(abs(targets.kcal - avg))
            )
            else -> context.getString(
                R.string.weekly_headline_ontrack, number(avg), number(targets.kcal)
            )
        }

        val bullets = mutableListOf<String>()
        bullets.add(
            context.getString(R.string.weekly_bullet_days, logged.size, onTarget)
        )
        if (logged.isNotEmpty()) {
            bullets.add(
                context.getString(
                    R.string.weekly_bullet_protein,
                    proteinAvg.roundToInt().toString(), number(targets.proteinG)
                )
            )
        }
        val waterPct = if (profile.waterGoalMl > 0) (waterAvg * 100 / profile.waterGoalMl) else 0
        bullets.add(
            context.getString(
                R.string.weekly_bullet_water, number(waterAvg), number(profile.waterGoalMl), waterPct
            )
        )
        bullets.add(
            if (trend == null) context.getString(R.string.weekly_bullet_weight_none)
            else context.getString(
                R.string.weekly_bullet_weight,
                decimal(trend), if (trend >= 0) "+" else ""
            )
        )
        bullets.add(context.getString(R.string.weekly_bullet_activity, minutes))

        // Fokus pekan depan: dipilih dari kekurangan yang paling besar.
        val nextFocus = when {
            logged.isEmpty() -> context.getString(R.string.weekly_focus_start)
            onTarget * 2 < logged.size -> context.getString(R.string.weekly_focus_target, number(targets.kcal))
            proteinAvg < targets.proteinG * 0.8 -> context.getString(
                R.string.weekly_focus_protein, number(targets.proteinG - proteinAvg.roundToInt())
            )
            waterPct < 70 -> context.getString(R.string.weekly_focus_water)
            trend == null -> context.getString(R.string.weekly_focus_weigh)
            else -> context.getString(R.string.weekly_focus_keep)
        }

        return Review(
            start = today.minusDays(6),
            end = today,
            headline = headline,
            bullets = bullets,
            nextFocus = nextFocus,
            avgKcal = avg,
            loggedDays = logged.size,
            onTargetDays = onTarget,
            streak = repo.streakDays()
        )
    }

    fun periodText(review: Review): String = "${review.start.format(dayFmt)} – ${review.end.format(fullFmt)}"

    fun thousands(v: Int): String = String.format(Locale.US, "%,d", v).replace(',', '.')

    private fun number(v: Int): String = thousands(v)

    private fun decimal(v: Double): String =
        String.format(Locale.US, "%.2f", v).replace('.', ',')
}
