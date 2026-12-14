package com.example.nutridietapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import android.widget.ImageView
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Pemuat gambar sederhana untuk foto profil.
 *
 * Aplikasi ini tidak memakai pustaka gambar (Glide/Coil) supaya ukuran APK tetap kecil:
 * cukup satu foto, satu gambar, jadi HttpURLConnection + BitmapFactory sudah cukup.
 *
 * Hasil unduhan disimpan di cache dengan nama berdasarkan URL. Setiap unggahan foto baru
 * menghasilkan URL baru (nama file memakai timestamp di server), jadi cache lama tidak
 * pernah menampilkan foto yang sudah diganti.
 *
 * Efisiensi:
 * - bitmap yang sudah didekode disimpan di memori (LruCache) supaya berpindah layar tidak
 *   men-dekode PNG yang sama berulang kali;
 * - ukuran bitmap dikecilkan ke ukuran view sebelum didekode (inSampleSize), jadi foto
 *   512×512 tidak dialokasikan penuh untuk avatar 40 dp;
 * - view diberi tag URL: kalau baris sudah dipakai ulang untuk foto lain, hasil lama
 *   tidak dipasang.
 */
object RemoteImage {

    private const val TAG = "RemoteImage"

    /** Sekitar 1/8 memori yang tersedia untuk aplikasi. */
    private val memory = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    /** Mengunduh [url] (kalau belum ada di cache) lalu menampilkannya di [view]. */
    fun load(context: Context, url: String, view: ImageView) {
        val appContext = context.applicationContext
        val tag = url
        view.tag = tag

        memory.get(url)?.let { cached ->
            view.setImageBitmap(cached)
            return
        }

        val targetWidth = if (view.width > 0) view.width else 512

        Thread {
            val bitmap = runCatching {
                val file = File(appContext.cacheDir, "img-" + url.hashCode())
                if (!file.exists() || file.length() == 0L) {
                    if (!download(url, file)) return@runCatching null
                }
                decodeScaled(file, targetWidth)
            }.onFailure { Log.w(TAG, "load failed", it) }.getOrNull() ?: return@Thread

            memory.put(url, bitmap)

            view.post {
                if (view.tag == tag) view.setImageBitmap(bitmap)
            }
        }.apply { isDaemon = true }.start()
    }

    /** Dekode dengan penskalaan supaya memori tidak dipakai untuk piksel yang tak terlihat. */
    private fun decodeScaled(file: File, targetWidth: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0) return null

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetWidth) sample *= 2

        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(file.absolutePath, options)
    }

    private fun download(url: String, target: File): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
            }
            if (connection.responseCode !in 200..299) return false
            connection.inputStream.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "download failed: $url", e)
            false
        } finally {
            connection?.disconnect()
        }
    }
}
