package com.example.nutridietapp.data

/**
 * Jam pengingat makan mengikuti berapa kali pengguna makan sehari.
 *
 * Pengingat yang datang di jam yang salah hanya jadi gangguan, jadi jumlah dan jamnya
 * disesuaikan dengan pilihan pengguna di onboarding (`mealsPerDay`), bukan dipukul rata
 * tiga kali sehari untuk semua orang.
 */
object MealTimes {

    /** Daftar (jam, menit) untuk [mealsPerDay] kali makan (dibatasi 2–[MAX_SLOTS]). */
    fun forCount(mealsPerDay: Int): List<Pair<Int, Int>> =
        when (mealsPerDay.coerceIn(if (mealsPerDay < 2) 3 else 2, MAX_SLOTS)) {
        2 -> listOf(8 to 0, 18 to 0)
        4 -> listOf(7 to 0, 11 to 30, 15 to 30, 19 to 0)
        5 -> listOf(7 to 0, 10 to 0, 13 to 0, 16 to 30, 19 to 30)
        else -> listOf(7 to 0, 12 to 0, 18 to 0)
    }

    /** Nama waktu makan untuk [slot] pada pola [mealsPerDay]. */
    fun label(mealsPerDay: Int, slot: Int): String = when (mealsPerDay) {
        2 -> listOf("Sarapan", "Makan malam").getOrElse(slot) { "Makan" }
        4 -> listOf("Sarapan", "Makan siang", "Camilan", "Makan malam").getOrElse(slot) { "Makan" }
        5 -> listOf("Sarapan", "Camilan pagi", "Makan siang", "Camilan sore", "Makan malam")
            .getOrElse(slot) { "Makan" }
        else -> listOf("Sarapan", "Makan siang", "Makan malam").getOrElse(slot) { "Makan" }
    }

    /** Jumlah slot maksimum yang perlu dijadwalkan/dibatalkan. */
    const val MAX_SLOTS = 5
}
