package com.example.nutridietapp.data

import android.content.Context
import com.example.nutridietapp.R
import java.time.LocalDate
import java.util.Locale

/**
 * Kalimat penyemangat harian yang dihitung dari data pengguna sendiri.
 *
 * Aturannya: **selalu menyebut angka nyata** (sisa kalori, langkah, berapa kg lagi).
 * Motivasi generik seperti "semangat!" tidak berguna; yang membantu adalah tahu persis
 * seberapa dekat dengan target. Pesan dipilih bergilir menurut tanggal, jadi tidak
 * terasa sama setiap hari, dan tetap sama sepanjang hari itu.
 */
object Motivation {

    data class Message(val title: String, val body: String)

    fun forToday(context: Context, repo: LogRepository, profile: UserProfile): Message {
        val today = repo.todayKey()
        val totals = repo.totals(today)
        val target = NutritionMath.calorieTarget(profile)
        val streak = repo.streakDays()
        val remaining = (target - totals.kcalIn + totals.kcalOut).coerceAtLeast(0)
        val pct = if (target > 0) (totals.kcalIn * 100 / target) else 0

        // Berat terbaru dibanding berat target: memberi jarak yang realistis.
        val latestWeight = repo.latestWeightKg(profile.weightKg)
        val toGoal = latestWeight - profile.goalWeightKg

        val strings = context.resources
        val name = profile.name.trim().substringBefore(' ').ifBlank {
            strings.getString(R.string.greet_friend)
        }

        val messages: List<Message> = when (profile.goal) {
            Goal.LOSE -> listOf(
                Message(
                    strings.getString(R.string.mot_lose_title, name),
                    strings.getString(
                        R.string.mot_lose_body,
                        fmt(remaining),
                        if (toGoal > 0.05) fmtKg(toGoal) else "0"
                    )
                ),
                Message(
                    strings.getString(R.string.mot_streak_title, streak),
                    strings.getString(R.string.mot_streak_body, fmt(totals.kcalIn), fmt(target))
                ),
                Message(
                    strings.getString(R.string.mot_lose_tip_title),
                    strings.getString(R.string.mot_lose_tip_body)
                )
            )

            Goal.GAIN -> listOf(
                Message(
                    strings.getString(R.string.mot_gain_title, name),
                    strings.getString(
                        R.string.mot_gain_body,
                        fmt(remaining),
                        if (toGoal < -0.05) fmtKg(-toGoal) else "0"
                    )
                ),
                Message(
                    strings.getString(R.string.mot_protein_title),
                    strings.getString(
                        R.string.mot_protein_body,
                        totals.proteinG.toInt(),
                        NutritionMath.macroTargets(profile).proteinG.toInt()
                    )
                ),
                Message(
                    strings.getString(R.string.mot_gain_tip_title),
                    strings.getString(R.string.mot_gain_tip_body)
                )
            )

            else -> listOf(
                Message(
                    strings.getString(R.string.mot_keep_title, name),
                    strings.getString(R.string.mot_keep_body, pct)
                ),
                Message(
                    strings.getString(R.string.mot_streak_title, streak),
                    strings.getString(R.string.mot_streak_body, fmt(totals.kcalIn), fmt(target))
                ),
                Message(
                    strings.getString(R.string.mot_keep_tip_title),
                    strings.getString(R.string.mot_keep_tip_body)
                )
            )
        }

        // Bergilir per hari, bukan acak, supaya pesan hari ini tidak berubah-ubah.
        val index = LocalDate.now().dayOfYear % messages.size
        return messages[index]
    }

    /** Teks pendek untuk banner di Beranda (judul saja + angka). */
    fun banner(context: Context, repo: LogRepository, profile: UserProfile): Message =
        forToday(context, repo, profile)

    private fun fmt(value: Int): String = String.format(Locale.GERMANY, "%,d", value).replace('.', '.')

    private fun fmtKg(value: Double): String =
        String.format(Locale.US, "%.1f", value).replace('.', ',')
}
