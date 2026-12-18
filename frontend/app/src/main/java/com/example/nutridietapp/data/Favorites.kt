package com.example.nutridietapp.data

import android.content.Context

/**
 * "Catat cepat": makanan yang paling sering dicatat pengguna, siap ditambahkan satu ketuk.
 *
 * Dihitung dari riwayat 30 hari di HP (bukan dari katalog), jadi isinya benar-benar
 * kebiasaan orang itu: nasi, telur, kopi — bukan rekomendasi generik. Yang disimpan
 * adalah nilai terakhir yang dipakai (jumlah, satuan, gram, kalori), supaya menekan
 * chip menghasilkan catatan yang sama persis seperti terakhir kali.
 */
object Favorites {

    data class QuickAdd(val entry: FoodEntry, val times: Int)

    /** Maksimum chip yang ditampilkan agar Beranda tidak penuh. */
    private const val LIMIT = 6

    fun top(context: Context, repo: LogRepository, days: Int = 30): List<QuickAdd> {
        val start = java.time.LocalDate.now().minusDays(days.toLong() - 1)
        val seen = mutableMapOf<String, Pair<FoodEntry, Int>>()

        for (offset in 0 until days) {
            val day = start.plusDays(offset.toLong()).toString()
            repo.foodsFor(day).forEach { entry ->
                // Kunci memakai foodId bila ada, supaya "Nasi Putih" dari katalog dan
                // "Nasi Putih" hasil ketik manual tidak dihitung terpisah.
                val key = entry.foodId.ifBlank { entry.name.lowercase() }
                val previous = seen[key]
                seen[key] = if (previous == null) {
                    entry to 1
                } else {
                    // Simpan yang paling baru (urutan hari naik) agar jumlahnya mutakhir.
                    entry to previous.second + 1
                }
            }
        }

        return seen.values
            .sortedByDescending { it.second }
            .take(LIMIT)
            .map { QuickAdd(it.first, it.second) }
    }

    /** Menyalin catatan terakhir sebagai entri baru untuk hari ini. */
    fun copyForToday(source: FoodEntry, repo: LogRepository): FoodEntry {
        val copy = source.copy(
            id = "fav-" + System.currentTimeMillis(),
            dayKey = repo.todayKey(),
            createdAt = System.currentTimeMillis()
        )
        repo.addFood(copy)
        return copy
    }
}
