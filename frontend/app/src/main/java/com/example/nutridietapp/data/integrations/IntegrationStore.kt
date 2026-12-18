package com.example.nutridietapp.data.integrations

import android.content.Context
import com.example.nutridietapp.data.SecurePrefs

/**
 * Status koneksi aplikasi pihak ketiga.
 *
 * Disimpan di [SecurePrefs] (tersandi) karena berisi hasil tarikan data kesehatan:
 * langkah, kalori aktif, dan daftar aplikasi sumber. Preferensi ini terpisah dari
 * catatan makanan supaya koneksi bisa dicabut tanpa menghapus log pengguna.
 */
object IntegrationStore {

    private const val PREFS = "nutridiet_integrations"

    private const val KEY_AUTO_SYNC = "auto_sync"
    private const val KEY_WINDOW_DAYS = "window_days"
    private const val KEY_SNAPSHOT = "health_snapshot"

    fun prefs(context: Context): SecurePrefs = SecurePrefs.of(context, PREFS)

    /**
     * Menghapus koneksi & salinan data kesehatan milik akun yang keluar.
     * Langkah, kalori, dan sesi olahraga adalah data kesehatan: akun berikutnya tidak
     * boleh melihatnya walau memakai perangkat yang sama.
     */
    fun clearUserState(context: Context) {
        prefs(context).edit().clear().apply()
    }

    // ------------------------------------------------------------- status umum

    fun isConnected(context: Context, provider: Provider): Boolean =
        prefs(context).getBoolean("connected_${provider.id}", false)

    fun setConnected(context: Context, provider: Provider, connected: Boolean) {
        prefs(context).edit().putBoolean("connected_${provider.id}", connected).apply()
    }

    fun lastSyncAt(context: Context, provider: Provider): Long? {
        val value = prefs(context).getLong("synced_${provider.id}", 0L)
        return value.takeIf { it > 0L }
    }

    fun markSynced(context: Context, provider: Provider, epochMs: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong("synced_${provider.id}", epochMs).apply()
    }

    fun message(context: Context, provider: Provider): String =
        prefs(context).getString("message_${provider.id}", "").orEmpty()

    fun setMessage(context: Context, provider: Provider, message: String) {
        prefs(context).edit().putString("message_${provider.id}", message).apply()
    }

    fun state(context: Context, provider: Provider): ProviderState = ProviderState(
        provider = provider,
        connected = isConnected(context, provider),
        lastSyncAt = lastSyncAt(context, provider),
        message = message(context, provider)
    )

    fun allStates(context: Context): List<ProviderState> =
        Provider.entries.map { state(context, it) }

    // ------------------------------------------------------------ opsi sinkron

    /**
     * Sinkron otomatis saat Beranda / layar Aktivitas dibuka. Default menyala supaya
     * langkah dan aktivitas terbaru langsung terisi tanpa pengguna menekan apa pun.
     */
    fun autoSync(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_SYNC, true)

    fun setAutoSync(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_SYNC, enabled).apply()
    }

    /** Berapa hari ke belakang yang ditarik. 7 hari cukup untuk riwayat mingguan. */
    fun windowDays(context: Context): Int =
        prefs(context).getInt(KEY_WINDOW_DAYS, 7).coerceIn(1, 30)

    fun setWindowDays(context: Context, days: Int) {
        prefs(context).edit().putInt(KEY_WINDOW_DAYS, days.coerceIn(1, 30)).apply()
    }

    /** Ada minimal satu provider yang terhubung? Dipakai untuk melewati kerja kosong. */
    fun hasAnyConnection(context: Context): Boolean =
        Provider.entries.any { isConnected(context, it) }

    /** Cabut koneksi. Izin Health Connect dicabut lewat aplikasi/sistem, bukan lewat app. */
    fun disconnect(context: Context, provider: Provider) {
        setConnected(context, provider, false)
        setMessage(context, provider, "")
        prefs(context).edit().remove("synced_${provider.id}").apply()
    }

    // ------------------------------------------------------- snapshot kesehatan

    /** Langkah + kalori aktif per hari, plus daftar aplikasi sumbernya. */
    fun saveHealthSnapshot(context: Context, snapshot: HealthSnapshot) {
        val json = org.json.JSONObject().apply {
            put("savedAt", System.currentTimeMillis())
            put("days", org.json.JSONArray().apply {
                snapshot.days.forEach { d ->
                    put(org.json.JSONObject().apply {
                        put("dayKey", d.dayKey)
                        put("steps", d.steps)
                        put("activeKcal", d.activeKcal)
                        put("estimated", d.estimated)
                    })
                }
            })
            put("origins", org.json.JSONArray().apply { snapshot.origins.forEach { put(it) } })
        }
        prefs(context).edit().putString(KEY_SNAPSHOT, json.toString()).apply()
    }

    fun healthSnapshot(context: Context): HealthSnapshot? {
        val raw = prefs(context).getString(KEY_SNAPSHOT, null) ?: return null
        return runCatching {
            val json = org.json.JSONObject(raw)
            val daysArray = json.optJSONArray("days") ?: org.json.JSONArray()
            val days = (0 until daysArray.length()).map { i ->
                val o = daysArray.getJSONObject(i)
                DayHealth(
                    dayKey = o.optString("dayKey"),
                    steps = o.optInt("steps"),
                    activeKcal = o.optInt("activeKcal"),
                    estimated = o.optBoolean("estimated")
                )
            }
            val originsArray = json.optJSONArray("origins") ?: org.json.JSONArray()
            val origins = (0 until originsArray.length()).map { originsArray.optString(it) }
            HealthSnapshot(days = days, origins = origins)
        }.getOrNull()
    }

    /** Langkah hari ini menurut Health Connect, atau null kalau belum pernah sinkron. */
    fun stepsFor(context: Context, dayKey: String): Int? =
        healthSnapshot(context)?.day(dayKey)?.steps?.takeIf { it > 0 }

    /** Kalori aktif hari ini menurut Health Connect (0 kalau belum ada). */
    fun activeKcalFor(context: Context, dayKey: String): Int =
        healthSnapshot(context)?.day(dayKey)?.activeKcal ?: 0

    /** true kalau angka kalori hari itu hasil perkiraan dari langkah, bukan catatan HC. */
    fun isActiveKcalEstimated(context: Context, dayKey: String): Boolean =
        healthSnapshot(context)?.day(dayKey)?.estimated == true
}
