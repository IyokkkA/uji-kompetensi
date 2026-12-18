package com.example.nutridietapp.data

import android.content.Context
import com.example.nutridietapp.data.api.ApiConfig
import com.example.nutridietapp.data.api.NutridietApi

/**
 * Satu tempat untuk mencatat timbangan: simpan di HP **dan** kirim ke akun.
 *
 * Dulu hanya disimpan di HP, jadi riwayatnya hilang saat ganti akun atau pasang ulang,
 * dan berat akun lain bisa terbaca. Sekarang sumber kebenarannya ada di akun.
 */
object Weights {

    fun record(context: Context, repo: LogRepository, dayKey: String, kg: Double) {
        repo.logWeight(dayKey, kg)
        if (!ApiConfig.isSignedIn(context)) return
        Thread { NutridietApi.logWeight(context, dayKey, kg) }
            .apply { isDaemon = true }.start()
    }
}
