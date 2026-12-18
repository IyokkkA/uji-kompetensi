package com.example.nutridietapp.data.integrations

import android.content.Context
import android.util.Log
import com.example.nutridietapp.data.ActivityEntry
import com.example.nutridietapp.data.LogRepository
import kotlinx.coroutines.runBlocking

/**
 * Menarik aktivitas + angka harian dari Health Connect ke log lokal.
 *
 * Aturan mainnya:
 *  - **Hanya membaca.** Aplikasi ini tidak pernah menulis apa pun ke Health Connect,
 *    jadi angka yang tampil selalu berasal dari tracker (jam / aplikasi kesehatan),
 *    bukan dari isian pengguna.
 *  - Setiap baris hasil tarikan punya id berawalan `ext:` yang menyimpan id record asli,
 *    sehingga sinkron berulang tidak menggandakan aktivitas.
 *  - Semua fungsi `...Blocking` memblokir: panggil dari thread latar.
 */
object IntegrationSync {

    private const val TAG = "IntegrationSync"

    // -------------------------------------------------------------------- tarik

    /** Menarik data dari Health Connect lalu menggabungkannya ke log. */
    fun pullBlocking(context: Context): SyncResult {
        val repo = LogRepository.get(context)

        if (!IntegrationStore.isConnected(context, Provider.HEALTH_CONNECT)) {
            return SyncResult()
        }
        if (!HealthConnectBridge.isAvailable(context)) {
            val message = HealthConnectBridge.statusLabel(context)
            IntegrationStore.setMessage(context, Provider.HEALTH_CONNECT, message)
            return SyncResult(pullError = message)
        }

        val client = HealthConnectBridge.client(context)
            ?: return SyncResult(pullError = "Health Connect belum bisa dibuka")

        val granted = runBlocking { HealthConnectBridge.grantedPermissions(client) }

        // Yang wajib hanya izin langkah. Izin lain dipakai kalau ada: setelah menambah
        // izin baru (mis. total kalori), aplikasi lama tidak langsung buntu menunggu
        // pengguna membuka layar izin.
        val stepsPermission =
            androidx.health.connect.client.permission.HealthPermission
                .getReadPermission(androidx.health.connect.client.records.StepsRecord::class)
        if (stepsPermission !in granted) {
            val message = "Izin baca langkah Health Connect belum diberikan. " +
                "Buka izin lalu centang Langkah."
            IntegrationStore.setMessage(context, Provider.HEALTH_CONNECT, message)
            return SyncResult(pullError = message)
        }
        val missing = HealthConnectBridge.readPermissions - granted

        return try {
            val snapshot = runBlocking {
                HealthConnectBridge.readSnapshot(
                    client = client,
                    days = IntegrationStore.windowDays(context),
                    ownPackage = context.packageName,
                    restingKcalPerDay = com.example.nutridietapp.data.NutritionMath
                        .bmr(repo.loadProfile()).toInt(),
                    weightKg = repo.loadProfile().weightKg
                )
            }
            IntegrationStore.saveHealthSnapshot(context, snapshot)

            val added = mergeActivities(repo, snapshot.activities)
            val today = snapshot.day(repo.todayKey())

            IntegrationStore.markSynced(context, Provider.HEALTH_CONNECT)
            IntegrationStore.setMessage(
                context,
                Provider.HEALTH_CONNECT,
                if (missing.isEmpty()) "" else
                    "Ada ${missing.size} izin yang belum diberikan, sebagian angka bisa 0. " +
                        "Buka izin Health Connect untuk melengkapinya."
            )

            SyncResult(
                activitiesAdded = added,
                stepsToday = today?.steps ?: 0,
                activeKcalToday = today?.activeKcal ?: 0
            )
        } catch (e: Exception) {
            Log.w(TAG, "health connect read failed", e)
            val message = "Health Connect menolak permintaan. Coba lagi."
            IntegrationStore.setMessage(context, Provider.HEALTH_CONNECT, message)
            SyncResult(pullError = message)
        }
    }

    /**
     * Menambah aktivitas yang belum pernah masuk log. Id `ext:...` dipakai sebagai
     * penanda, jadi satu sesi hanya masuk sekali walau sinkron dijalankan berkali-kali.
     */
    private fun mergeActivities(repo: LogRepository, pulled: List<PulledActivity>): Int {
        if (pulled.isEmpty()) return 0
        val existing = pulled.map { it.dayKey }.distinct()
            .flatMap { repo.activitiesFor(it) }
            .map { it.id }
            .toSet()

        val fresh = ActivityMerge.newActivities(pulled, existing)
        fresh.forEach { repo.addActivity(it) }
        return fresh.size
    }

    // -------------------------------------------------------------- gabungan

    /** Dipakai Beranda dan layar Aktivitas: jalan di thread latar. */
    fun syncInBackground(context: Context, onDone: ((SyncResult) -> Unit)? = null) {
        val appContext = context.applicationContext
        if (!IntegrationStore.hasAnyConnection(appContext)) {
            onDone?.invoke(SyncResult())
            return
        }
        Thread {
            val result = runCatching { pullBlocking(appContext) }
                .getOrElse { SyncResult(pullError = "Sinkronisasi gagal") }
            onDone?.invoke(result)
        }.apply { isDaemon = true; name = "integration-sync" }.start()
    }

    // ------------------------------------------------------------- ringkasan

    /** Langkah hari ini menurut Health Connect, atau null kalau belum pernah sinkron. */
    fun stepsToday(context: Context): Int? =
        IntegrationStore.stepsFor(context, LogRepository.get(context).todayKey())

    /** Target langkah minimum harian untuk pengguna yang belum punya tracker. */
    fun dailyStepGoal(): Int = HealthConnectBridge.DAILY_STEP_GOAL

    /** Progam langkah hari ini terhadap target 5.000, untuk kartu pengingat. */
    fun stepsProgress(context: Context): Pair<Int, Int> {
        val done = stepsToday(context) ?: 0
        return done to HealthConnectBridge.DAILY_STEP_GOAL
    }

    /** Jumlah aktivitas yang saat ini tersimpan dari tracker. */
    fun importedCount(context: Context): Int =
        LogRepository.get(context).allActivities().count { it.id.startsWith("ext:") }

    /** Aktivitas hari ini (dari tracker maupun lama), untuk ringkasan cepat. */
    fun todayActivities(context: Context): List<ActivityEntry> =
        LogRepository.get(context).activitiesFor(LogRepository.get(context).todayKey())
}
