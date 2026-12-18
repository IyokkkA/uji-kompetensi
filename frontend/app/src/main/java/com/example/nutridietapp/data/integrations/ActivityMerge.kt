package com.example.nutridietapp.data.integrations

import com.example.nutridietapp.data.ActivityEntry

/**
 * Aturan penggabungan aktivitas dari tracker ke log harian.
 *
 * Dipisah dari [IntegrationSync] supaya bisa diuji tanpa Android: bagian yang paling
 * mudah rusak di fitur ini bukan jaringan, tapi "jangan sampai satu sesi lari masuk dua
 * kali" ketika sinkron berjalan berkali-kali.
 */
object ActivityMerge {

    /**
     * @param pulled aktivitas hasil tarikan Health Connect
     * @param existingIds id yang sudah ada di log pada tanggal-tanggal terkait
     * @return hanya aktivitas yang belum pernah masuk, dalam urutan aslinya
     */
    fun newActivities(
        pulled: List<PulledActivity>,
        existingIds: Set<String>
    ): List<ActivityEntry> {
        val seen = existingIds.toMutableSet()
        val result = mutableListOf<ActivityEntry>()
        for (activity in pulled) {
            val entry = activity.toEntry()
            if (!seen.add(entry.id)) continue
            result += entry
        }
        return result
    }

    /**
     * Mengelompokkan aktivitas per tanggal untuk daftar riwayat.
     * Tanggal terbaru lebih dulu, isi tiap tanggal juga terbaru lebih dulu.
     */
    fun groupByDay(
        activities: List<ActivityEntry>,
        limitDays: Int = 14
    ): List<Pair<String, List<ActivityEntry>>> =
        activities
            .groupBy { it.dayKey }
            .toList()
            .sortedByDescending { it.first }
            .take(limitDays)
            .map { (day, items) -> day to items.sortedByDescending { it.createdAt } }

    /**
     * Asal baris. `ext:` adalah awalan yang dipasang [IntegrationSync] saat menarik data;
     * baris tanpa awalan berarti diketik manual oleh pengguna.
     */
    fun sourceLabel(entry: ActivityEntry): String? = when {
        // Baris Strava hanya ada pada data lama, dari versi aplikasi sebelum integrasi
        // Strava dilepas. Tetap dikenali supaya labelnya tidak hilang.
        entry.id.startsWith("ext:strava") -> "STRAVA"
        entry.id.startsWith("ext:hc-") -> "HEALTH CONNECT"
        entry.id.startsWith("ext:") -> "TRACKER"
        else -> null
    }
}
