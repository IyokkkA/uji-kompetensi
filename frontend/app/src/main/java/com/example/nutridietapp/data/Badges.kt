package com.example.nutridietapp.data

/**
 * Lencana capaian.
 *
 * Semua syarat dihitung dari catatan pengguna sendiri — tidak ada lencana yang diberikan
 * karena membuka layar atau karena waktu berjalan. Ini penting: lencana yang mudah didapat
 * tanpa usaha akan kehilangan makna.
 */
object Badges {

    data class Badge(
        val id: String,
        val title: String,
        val detail: String,
        /** 0..1; 1 berarti sudah terbuka. */
        val progress: Float,
        val unlocked: Boolean
    )

    fun compute(repo: LogRepository, profile: UserProfile): List<Badge> {
        val days = repo.lastNDays(30)
        val logged = days.count { it.kcalIn > 0 }
        val streak = repo.streakDays()
        val target = NutritionMath.calorieTarget(profile)
        val onTarget = days.count {
            it.kcalIn > 0 && kotlin.math.abs(it.kcalIn - target) <= (target * 0.1).toInt()
        }
        val waterGoalDays = days.count { it.waterMl >= profile.waterGoalMl }
        val workoutDays = days.count { it.kcalOut > 0 }

        fun ratio(value: Int, goal: Int) = (value.toFloat() / goal).coerceIn(0f, 1f)

        return listOf(
            Badge("first_step", "Langkah Pertama", "Catat makanan pertamamu",
                if (logged >= 1) 1f else 0f, logged >= 1),
            Badge("three_days", "Tiga Hari Beruntun", "3 hari berturut-turut mencatat",
                ratio(streak, 3), streak >= 3),
            Badge("week", "Seminggu Penuh", "7 hari berturut-turut mencatat",
                ratio(streak, 7), streak >= 7),
            Badge("month", "Konsisten Sebulan", "30 hari berturut-turut mencatat",
                ratio(streak, 30), streak >= 30),
            Badge("on_target", "Tepat Sasaran", "5 hari dalam 10% target kalori",
                ratio(onTarget, 5), onTarget >= 5),
            Badge("hydration", "Rajin Minum", "3 hari mencapai target air",
                ratio(waterGoalDays, 3), waterGoalDays >= 3),
            Badge("active", "Aktif Bergerak", "5 hari dengan aktivitas tercatat",
                ratio(workoutDays, 5), workoutDays >= 5),
            Badge("logged_20", "Pencatat Tekun", "20 hari tercatat dalam sebulan",
                ratio(logged, 20), logged >= 20)
        )
    }

    /** Ringkasan angka untuk layar capaian. */
    data class Summary(
        val streak: Int,
        val bestStreak: Int,
        val loggedDays: Int,
        val onTargetDays: Int,
        val totalBadges: Int,
        val unlockedBadges: Int
    )

    fun summary(repo: LogRepository, profile: UserProfile): Summary {
        val days = repo.lastNDays(30)
        val badges = compute(repo, profile)

        // Streak terbaik dihitung dari 90 hari terakhir supaya tidak terlalu berat.
        val history = repo.lastNDays(90)
        var best = 0
        var current = 0
        history.forEach {
            if (it.hasAnyEntry()) {
                current++
                if (current > best) best = current
            } else current = 0
        }

        return Summary(
            streak = repo.streakDays(),
            bestStreak = maxOf(best, repo.streakDays()),
            loggedDays = days.count { it.kcalIn > 0 },
            onTargetDays = days.count {
                val target = NutritionMath.calorieTarget(profile)
                it.kcalIn > 0 && kotlin.math.abs(it.kcalIn - target) <= (target * 0.1).toInt()
            },
            totalBadges = badges.size,
            unlockedBadges = badges.count { it.unlocked }
        )
    }
}
