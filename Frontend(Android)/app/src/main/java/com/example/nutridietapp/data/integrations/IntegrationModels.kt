package com.example.nutridietapp.data.integrations

import com.example.nutridietapp.data.ActivityEntry

/**
 * Aplikasi pihak ketiga yang bisa disambungkan ke NutriDiet.
 *
 * Hanya ada satu jalur: **Health Connect**. Itu jalur resmi Android sekarang, dan
 * aplikasi yang menulis ke sana otomatis terbaca — Google Fit, Samsung Health,
 * Garmin Connect, Fitbit, Zepp/Amazfit, Polar Flow, Huawei Health, Mi Fitness,
 * MyFitnessPal dan lainnya. Satu izin, semuanya ikut; tidak perlu login per aplikasi.
 *
 * Integrasi langsung ke Strava sudah dilepas: API-nya memerlukan langganan developer
 * berbayar, sementara datanya tetap bisa masuk lewat Health Connect kalau aplikasi
 * Strava di HP mengirim ke sana. Google Fit API dan Google Health (Fit REST) juga sudah
 * dihentikan Google, jadi tidak ada tombol "Google Fit" yang menipu di layar ini.
 */
enum class Provider(
    val id: String,
    val label: String,
    val subtitle: String
) {
    HEALTH_CONNECT(
        id = "health_connect",
        label = "Health Connect",
        subtitle = "Langkah, kalori, tidur, berat, sesi olahraga"
    );

    companion object {
        fun fromId(id: String): Provider? = entries.firstOrNull { it.id == id }
    }
}

/** Kondisi satu provider seperti yang ditampilkan di layar Koneksi Aplikasi. */
data class ProviderState(
    val provider: Provider,
    val connected: Boolean,
    val lastSyncAt: Long? = null,
    val message: String = ""
) {
    /** "Terhubung · sinkron 2 jam lalu" atau pesan terakhir kalau ada masalah. */
    fun detailText(now: Long = System.currentTimeMillis()): String {
        if (!connected) return message.ifBlank { "Belum terhubung" }
        val stamp = lastSyncAt ?: return "Terhubung · belum pernah sinkron"
        return "Terhubung · sinkron ${relativeTime(now - stamp)}"
    }

    private fun relativeTime(agoMs: Long): String {
        val minutes = agoMs / 60_000L
        return when {
            minutes < 1 -> "baru saja"
            minutes < 60 -> "$minutes menit lalu"
            minutes < 24 * 60 -> "${minutes / 60} jam lalu"
            else -> "${minutes / (24 * 60)} hari lalu"
        }
    }
}

/**
 * Satu aktivitas hasil tarikan dari provider, sebelum digabung ke log harian.
 *
 * `externalId` adalah kunci anti-duplikat: satu record Health Connect hanya boleh
 * masuk sekali walaupun sinkron dijalankan berkali-kali.
 */
data class PulledActivity(
    val externalId: String,
    val dayKey: String,
    val type: String,
    val minutes: Int,
    val kcal: Int,
    val note: String,
    val createdAt: Long
) {
    /**
     * Id baris di log lokal. Disimpan di `ActivityEntry.id` supaya
     * `LogRepository.activitiesFor()` bisa dipakai untuk mengecek duplikat tanpa
     * kolom baru di database.
     */
    fun localId(): String = "ext:$externalId"

    fun toEntry(): ActivityEntry = ActivityEntry(
        id = localId(),
        dayKey = dayKey,
        type = type,
        minutes = minutes,
        kcal = kcal,
        note = note,
        createdAt = createdAt
    )
}

/** Angka harian hasil baca Health Connect: hanya langkah dan kalori aktif. */
data class DayHealth(
    val dayKey: String,
    val steps: Int = 0,
    val activeKcal: Int = 0,
    /**
     * true kalau angkanya bukan catatan langsung Health Connect, melainkan perkiraan
     * dari langkah + berat badan (dipakai kalau sumber data hanya mengirim langkah).
     */
    val estimated: Boolean = false
)

/**
 * Hasil satu kali tarikan Health Connect: langkah + kalori aktif per hari, daftar sesi
 * olahraga, dan paket aplikasi asal datanya.
 */
data class HealthSnapshot(
    val days: List<DayHealth> = emptyList(),
    val activities: List<PulledActivity> = emptyList(),
    /**
     * Paket aplikasi yang benar-benar menulis data ke Health Connect (mis.
     * `com.huami.watch.hmwatchmanager` = Zepp). Dipakai layar Koneksi Aplikasi untuk
     * menunjukkan dari mana angka hari ini berasal, sehingga kalau sebuah aplikasi
     * belum mengirim data, penyebabnya kelihatan tanpa menebak.
     */
    val origins: List<String> = emptyList()
) {
    fun day(dayKey: String): DayHealth? = days.firstOrNull { it.dayKey == dayKey }

    /** Nama ramah untuk daftar asal data. */
    fun originLabels(): List<String> = origins.map { OriginNames.label(it) }.distinct()
}

/** Menerjemahkan nama paket Android menjadi nama aplikasi yang dikenal pengguna. */
object OriginNames {

    private val known = mapOf(
        "com.huami.watch.hmwatchmanager" to "Zepp / Amazfit",
        "com.xiaomi.hm.health" to "Zepp Life / Mi Fit",
        "com.mi.health" to "Mi Fitness",
        "com.xiaomi.wearable" to "Mi Fitness",
        "com.google.android.apps.fitness" to "Google Fit",
        "com.fitbit.FitbitMobile" to "Fitbit",
        "com.strava" to "Strava",
        "com.sec.android.app.shealth" to "Samsung Health",
        "com.garmin.android.apps.connectmobile" to "Garmin Connect",
        "com.polar.android.polarflow" to "Polar Flow",
        "com.huawei.health" to "Huawei Health",
        "com.myfitnesspal.android" to "MyFitnessPal",
        "com.yazio.android" to "Yazio",
        "com.google.android.apps.healthdata" to "Health Connect"
    )

    fun label(packageName: String): String = known[packageName] ?: packageName
}

/** Ringkasan setelah sinkron. Aplikasi hanya membaca data, tidak pernah menulis. */
data class SyncResult(
    val activitiesAdded: Int = 0,
    val stepsToday: Int = 0,
    val activeKcalToday: Int = 0,
    val pullError: String? = null
) {
    fun summaryText(): String = when {
        pullError != null -> pullError
        activitiesAdded == 0 -> "Sudah sinkron · tidak ada aktivitas baru"
        else -> "$activitiesAdded aktivitas baru masuk dari tracker"
    }
}
