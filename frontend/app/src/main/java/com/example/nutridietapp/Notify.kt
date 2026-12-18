package com.example.nutridietapp

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.widget.TextView
import android.widget.Toast

/**
 * Notifikasi mengambang dengan gaya aplikasi.
 *
 * Sebelumnya semua pesan singkat memakai `Notify.toast(..., )` bawaan Android: kotak
 * hitam membulat dengan huruf kecil di bagian bawah layar, tidak cocok dengan tema
 * hijau aplikasi. Sekarang setiap panggilan memakai [Notify.toast] yang menampilkan
 * kartu berlatar gelap-hijau, sudut membulat, dan ikon centang.
 *
 * Penggantinya tetap memakai objek Toast sistem supaya tetap muncul di atas activity
 * lain dan tetap menghormati pengaturan aksesibilitas pengguna.
 */
object Notify {

    /** Tampilkan pesan singkat. [long] untuk pesan yang perlu dibaca lebih lama. */
    @Suppress("DEPRECATION")
    fun toast(context: Context, message: CharSequence?, long: Boolean = false) {
        if (message.isNullOrBlank()) return

        val show = {
            runCatching {
                val view = LayoutInflater.from(context)
                    .inflate(R.layout.view_toast, null)
                view.findViewById<TextView>(R.id.tvToastText).text = message
                Toast(context.applicationContext).apply {
                    duration = if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
                    setView(view)
                }.show()
            }
            Unit
        }

        if (Looper.myLooper() == Looper.getMainLooper()) show()
        else Handler(Looper.getMainLooper()).post(show)
    }

    /** Versi ringkas untuk pesan dari resource. */
    fun toast(context: Context, resId: Int, long: Boolean = false) =
        toast(context, context.getString(resId), long)
}
