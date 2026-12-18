package com.example.nutridietapp

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.exifinterface.media.ExifInterface
import java.io.File

/**
 * Memotong foto menjadi persegi sebelum diunggah.
 *
 * Tanpa langkah ini, foto dari kamera (mis. 4:3 atau 3:4) akan terpotong sendiri oleh
 * bingkai bulat dan wajah bisa terpenggal. Di sini pengguna menentukan bagian yang
 * dipakai, dan hasilnya sudah persegi 512x512 siap unggah.
 */
class CropActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageStore.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_crop)

        val source = intent.getStringExtra(EXTRA_URI)
        val cropView = findViewById<CropView>(R.id.cropView)

        if (source == null) {
            finish()
            return
        }

        val uri = Uri.parse(source)
        val bitmap = runCatching { decode(uri) }.getOrNull()
        if (bitmap == null) {
            Notify.toast(this, R.string.crop_failed)
            finish()
            return
        }
        cropView.setBitmap(bitmap)

        findViewById<View>(R.id.btnCropCancel).setOnClickListener { finish() }
        findViewById<View>(R.id.btnCropUse).setOnClickListener {
            val cropped = cropView.cropToBitmap(512)
            if (cropped == null) {
                Notify.toast(this, R.string.crop_failed)
                return@setOnClickListener
            }
            val file = File(cacheDir, "avatar_crop.jpg")
            runCatching {
                file.outputStream().use { out ->
                    cropped.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
            }.onFailure {
                Notify.toast(this, R.string.crop_failed)
                return@setOnClickListener
            }
            setResult(RESULT_OK, Intent().putExtra(EXTRA_RESULT, file.absolutePath))
            finish()
        }

        findViewById<TextView>(R.id.btnCropUse).contentDescription = getString(R.string.crop_use)
    }

    /**
     * Membaca gambar + memutar sesuai EXIF, karena kamera menyimpan rotasi di metadata.
     *
     * Berkas dibaca **sekali** ke memori: beberapa sumber (photo picker) hanya
     * mengizinkan satu kali buka aliran, sehingga membaca dua kali bisa gagal.
     */
    private fun decode(uri: Uri): Bitmap? {
        val bytes = runCatching {
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()
        if (bytes == null || bytes.isEmpty()) {
            android.util.Log.e("CropActivity", "gambar tidak bisa dibaca: $uri")
            return null
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

        var scale = 1
        while (bounds.outWidth / (scale * 2) >= 2048 || bounds.outHeight / (scale * 2) >= 2048) {
            scale *= 2
        }

        val options = BitmapFactory.Options().apply { inSampleSize = scale }
        val raw = runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        }.getOrNull()
        if (raw == null) {
            android.util.Log.e("CropActivity", "gambar tidak bisa didekode (${bytes.size} byte)")
            return null
        }

        val degrees = runCatching {
            ExifInterface(bytes.inputStream()).let { exif ->
                when (exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                )) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
        }.getOrDefault(0f)

        return if (degrees == 0f) raw else Bitmap.createBitmap(
            raw, 0, 0, raw.width, raw.height,
            Matrix().apply { postRotate(degrees) }, true
        )
    }

    companion object {
        const val EXTRA_URI = "uri"
        const val EXTRA_RESULT = "cropped_path"
        const val REQUEST = 4201

        /** Intent siap pakai untuk memotong foto dari galeri. */
        fun intent(context: Context, uri: Uri): Intent =
            Intent(context, CropActivity::class.java).putExtra(EXTRA_URI, uri.toString())
    }
}
