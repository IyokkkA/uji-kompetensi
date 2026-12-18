package com.example.nutridietapp.data

import android.content.Context
import com.example.nutridietapp.data.api.NutridietApi

/**
 * Status langganan yang disimpan di perangkat.
 *
 * Status sebenarnya milik server (GET /api/plan). Salinan lokal ini dipakai supaya
 * layar tidak perlu menunggu jaringan hanya untuk memutuskan apakah sebuah bingkai
 * avatar atau tanda premium ditampilkan. Setiap kali status server berhasil dibaca,
 * salinannya diperbarui lewat [save].
 *
 * Tidak ada layar yang membuka fitur hanya berdasarkan nilai ini untuk hal yang
 * berbayar (ekspor, coach, laporan): fitur itu tetap meminta server. Yang memakai
 * salinan ini hanya tampilan (bingkai avatar, label premium).
 */
object PremiumStore {

    private const val PREFS = "nutridiet_premium"
    private const val KEY_PREMIUM = "is_premium"
    private const val KEY_UNTIL = "premium_until"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isPremium(context: Context): Boolean = prefs(context).getBoolean(KEY_PREMIUM, false)

    /** Tanggal berakhir langganan, mis. "2026-12-31", atau null untuk selamanya. */
    fun premiumUntil(context: Context): String? =
        prefs(context).getString(KEY_UNTIL, null)?.takeIf { it.isNotBlank() }

    fun save(context: Context, plan: NutridietApi.PlanInfo) {
        prefs(context).edit()
            .putBoolean(KEY_PREMIUM, plan.isPremium)
            .putString(KEY_UNTIL, plan.premiumUntil)
            .apply()
    }

    /**
     * Menyegarkan salinan lokal dari server tanpa mengganggu layar.
     * Dipanggil dari Beranda/Profil sekali saat dibuka.
     */
    /** Menghapus salinan lokal saat akun berganti. */
    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }

    fun refresh(context: Context, onDone: (() -> Unit)? = null) {
        val app = context.applicationContext
        Thread {
            runCatching {
                NutridietApi.plan(app).onSuccess { save(app, it) }
            }
            onDone?.let { android.os.Handler(android.os.Looper.getMainLooper()).post(it) }
        }.apply { isDaemon = true }.start()
    }
}
