package com.example.nutridietapp.data.integrations

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/**
 * Jembatan baca-saja ke Health Connect.
 *
 * Sengaja hanya tiga jenis data yang diambil:
 *  1. Langkah harian (`READ_STEPS`)
 *  2. Kalori aktif harian (`READ_ACTIVE_CALORIES_BURNED`)
 *  3. Sesi olahraga / aktivitas (`READ_EXERCISE`)
 *
 * Tidur, berat, jarak, makanan, dan detak jantung tidak dibaca, dan aplikasi ini juga
 * tidak menulis apa pun ke Health Connect. Alasannya dua: makin sedikit izin makin
 * mudah dipercaya pengguna, dan angka yang dipakai hanya angka yang tidak bisa dikarang
 * sendiri oleh pengguna (berasal dari jam/aplikasi tracker).
 *
 * Google Fit, Zepp/Amazfit, Samsung Health, Garmin, Fitbit dan sejenisnya menulis ke
 * Health Connect, jadi satu izin ini menyerap semuanya.
 */
object HealthConnectBridge {

    private val fmt: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    /** Paket aplikasi Health Connect di perangkat lama (Android 8-13). */
    private const val PROVIDER_PACKAGE = "com.google.android.apps.healthdata"

    /** Target langkah harian minimum untuk pengguna tanpa tracker. */
    const val DAILY_STEP_GOAL = 5000

    // ------------------------------------------------------------------ status

    fun sdkStatus(context: Context): Int =
        runCatching { HealthConnectClient.getSdkStatus(context, PROVIDER_PACKAGE) }
            .getOrDefault(HealthConnectClient.SDK_UNAVAILABLE)

    fun isAvailable(context: Context): Boolean =
        sdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    /** Teks siap tampil untuk layar Koneksi Aplikasi. */
    fun statusLabel(context: Context): String = when (sdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> "Siap dipakai"
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
            "Aplikasi Health Connect perlu di-update dari Play Store"
        else -> "Health Connect belum ada di perangkat ini"
    }

    fun client(context: Context): HealthConnectClient? =
        runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull()

    // ------------------------------------------------------------------- izin

    /**
     * Izin baca. Setiap entri WAJIB juga ditulis di AndroidManifest.xml
     * (`android.permission.health.*`); kalau tidak, permintaannya ditolak sistem.
     */
    val readPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class)
    )

    /** Aplikasi ini tidak menulis ke Health Connect. */
    val writePermissions: Set<String> = emptySet()

    val allPermissions: Set<String> = readPermissions

    /** Kontrak Activity Result yang memunculkan layar izin milik sistem. */
    fun permissionContract() =
        androidx.health.connect.client.PermissionController
            .createRequestPermissionResultContract()

    suspend fun grantedPermissions(client: HealthConnectClient): Set<String> =
        runCatching { client.permissionController.getGrantedPermissions() }
            .getOrDefault(emptySet())

    // ------------------------------------------------------------------ tarik

    /**
     * Membaca [days] hari terakhir: langkah + kalori aktif per hari, ditambah daftar
     * sesi olahraga. Satu hari memakai zona waktu perangkat, bukan UTC.
     */
    suspend fun readSnapshot(
        client: HealthConnectClient,
        days: Int,
        ownPackage: String,
        /** Kalori istirahat (BMR) per hari; dipakai hanya kalau data aktif tidak ada. */
        restingKcalPerDay: Int = 0,
        /** Berat badan untuk perkiraan kalori dari langkah (0 = tanpa perkiraan). */
        weightKg: Double = 0.0
    ): HealthSnapshot {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val firstDay = today.minusDays((days - 1).toLong())
        val rangeStart = firstDay.atStartOfDay(zone).toInstant()
        val rangeEnd = Instant.now()

        val perDay = mutableListOf<DayHealth>()
        var cursor = firstDay
        while (!cursor.isAfter(today)) {
            val start = cursor.atStartOfDay(zone).toInstant()
            val end = cursor.plusDays(1).atStartOfDay(zone).toInstant()
                .let { if (it.isAfter(rangeEnd)) rangeEnd else it }
            val steps = stepsBetween(client, start, end)
            val measured = activeKcalBetween(client, start, end)
            val fromTotal = if (measured > 0) 0
            else activeFromTotal(client, start, end, restingKcalPerDay)
            // Kalau sumber data hanya mengirim langkah (Fitbit/Zepp sering begitu),
            // kalori terbakar diperkirakan dari langkah dan berat badan. Angkanya
            // ditandai `estimated` supaya aplikasi bisa menulis "≈", bukan seolah
            // hasil ukur.
            val estimate = if (measured > 0 || fromTotal > 0) 0
            else kcalFromSteps(steps, weightKg)

            perDay += DayHealth(
                dayKey = cursor.format(fmt),
                steps = steps,
                activeKcal = when {
                    measured > 0 -> measured
                    fromTotal > 0 -> fromTotal
                    else -> estimate
                },
                estimated = measured == 0 && fromTotal == 0 && estimate > 0
            )
            cursor = cursor.plusDays(1)
        }

        return HealthSnapshot(
            days = perDay,
            activities = readExercises(client, rangeStart, rangeEnd, zone, ownPackage),
            origins = originsIn(client, rangeStart, rangeEnd, ownPackage)
        )
    }

    private suspend fun stepsBetween(client: HealthConnectClient, start: Instant, end: Instant): Int {
        val result = runCatching {
            client.aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(start, end)
                )
            )
        }.getOrNull() ?: return 0
        return (result[StepsRecord.COUNT_TOTAL] ?: 0L).toInt()
    }

    private suspend fun activeKcalBetween(
        client: HealthConnectClient,
        start: Instant,
        end: Instant
    ): Int {
        val result = runCatching {
            client.aggregate(
                AggregateRequest(
                    metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(start, end)
                )
            )
        }.getOrNull() ?: return 0
        val energy = result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL] ?: return 0
        return energy.inKilocalories.roundToInt()
    }

    /**
     * Sebagian aplikasi (mis. Google Fit/Zepp versi tertentu) hanya menulis
     * TOTAL kalori, bukan kalori aktif. Supaya kartu "Energi Keluar" tidak selalu 0,
     * kalori istirahat selama rentang waktu dikurangkan dari totalnya.
     *
     * Angkanya tetap berasal dari Health Connect; yang kita hitung hanya bagian
     * istirahatnya memakai BMR pengguna sendiri.
     */
    private suspend fun activeFromTotal(
        client: HealthConnectClient,
        start: Instant,
        end: Instant,
        restingKcalPerDay: Int
    ): Int {
        if (restingKcalPerDay <= 0) return 0

        val total = runCatching {
            client.aggregate(
                AggregateRequest(
                    metrics = setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(start, end)
                )
            )[TotalCaloriesBurnedRecord.ENERGY_TOTAL]
        }.getOrNull() ?: return 0

        val totalKcal = total.inKilocalories
        if (totalKcal <= 0) return 0

        val hours = java.time.Duration.between(start, end).toMinutes() / 60.0
        val resting = restingKcalPerDay * (hours / 24.0)

        return (totalKcal - resting).roundToInt().coerceAtLeast(0)
    }

    /**
     * Perkiraan kalori dari jumlah langkah.
     *
     * Dipakai hanya kalau Health Connect tidak punya catatan kalori sama sekali.
     * Rumusnya kasar dan konservatif: sekitar 0,04 kkal per langkah untuk berat 70 kg,
     * diskalakan dengan berat badan pengguna. Karena itu hasilnya selalu ditandai
     * sebagai perkiraan di layar, bukan angka ukur.
     */
    private fun kcalFromSteps(steps: Int, weightKg: Double): Int {
        if (steps <= 0 || weightKg <= 0) return 0
        val perStep = 0.04 * (weightKg / 70.0)
        return (steps * perStep).roundToInt()
    }

    private suspend fun readExercises(
        client: HealthConnectClient,
        start: Instant,
        end: Instant,
        zone: ZoneId,
        ownPackage: String
    ): List<PulledActivity> {
        val response = runCatching {
            client.readRecords(
                ReadRecordsRequest(
                    recordType = ExerciseSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, end)
                )
            )
        }.getOrNull() ?: return emptyList()

        return response.records.mapNotNull { record ->
            if (record.metadata.dataOrigin.packageName == ownPackage) return@mapNotNull null

            val minutes = ChronoUnit.MINUTES.between(record.startTime, record.endTime).toInt()
            if (minutes <= 0) return@mapNotNull null
            val label = exerciseLabel(record.exerciseType, record.title)
            PulledActivity(
                externalId = "hc-" + record.metadata.id,
                dayKey = record.startTime.atZone(zone).toLocalDate().format(fmt),
                type = label,
                minutes = minutes,
                kcal = (minutes * exerciseRate(label)).roundToInt(),
                note = "Health Connect" + (record.title?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                createdAt = record.startTime.toEpochMilli()
            )
        }
    }

    /**
     * Paket aplikasi yang benar-benar menulis ke Health Connect di rentang ini —
     * dipakai layar Koneksi Aplikasi supaya jelas data berasal dari aplikasi mana.
     */
    private suspend fun originsIn(
        client: HealthConnectClient,
        start: Instant,
        end: Instant,
        ownPackage: String
    ): List<String> {
        val origins = linkedSetOf<String>()

        runCatching {
            client.aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(start, end)
                )
            )
        }.getOrNull()?.dataOrigins?.mapNotNullTo(origins) { it.packageName }

        runCatching {
            client.readRecords(
                ReadRecordsRequest(
                    recordType = ExerciseSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, end)
                )
            )
        }.getOrNull()?.records?.mapNotNullTo(origins) { it.metadata.dataOrigin.packageName }

        runCatching {
            client.aggregate(
                AggregateRequest(
                    metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(start, end)
                )
            )
        }.getOrNull()?.dataOrigins?.mapNotNullTo(origins) { it.packageName }

        // Record lama buatan aplikasi ini sendiri tidak dihitung sebagai "sumber".
        origins.remove(ownPackage)
        return origins.toList().sorted()
    }

    // ------------------------------------------------------------------ helper

    private fun exerciseLabel(type: Int, title: String?): String = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Lari"

        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Jalan"

        ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Sepeda"

        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING -> "Gym"

        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Renang"

        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"

        else -> title?.takeIf { it.isNotBlank() } ?: "Olahraga"
    }

    /** Tarif kcal per menit, sama dengan yang dipakai layar lain. */
    private fun exerciseRate(label: String): Double = when (label) {
        "Lari" -> 8.1
        "Jalan" -> 4.5
        "Sepeda" -> 6.5
        "Gym" -> 7.0
        "Renang" -> 8.0
        "Yoga" -> 3.5
        else -> 6.0
    }
}
