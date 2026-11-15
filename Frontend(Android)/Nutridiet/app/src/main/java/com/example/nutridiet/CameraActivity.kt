package com.example.nutridiet

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.nutridiet.ApiResult
import java.io.InputStream

class CameraActivity : AppCompatActivity() {

    private lateinit var imgPreview: ImageView
    private lateinit var btnCapture: Button
    private lateinit var btnGallery: Button
    private lateinit var btnSave: Button
    private lateinit var tvResult: TextView
    private lateinit var pbLoading: ProgressBar

    private var capturedBitmap: Bitmap? = null
    private var detectedFoodName: String = ""
    private var detectedCalories: Int = 0

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) openCamera() else Toast.makeText(this, "Izin kamera diperlukan", Toast.LENGTH_SHORT).show()
    }

    private val galleryLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        loadImageFromUri(uri)
    }

    private val cameraLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            capturedBitmap = bitmap
            imgPreview.setImageBitmap(bitmap)
            runAiDetection(bitmap)
        } else {
            Toast.makeText(this, "Gagal mengambil foto", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_camera)

        imgPreview = findViewById(R.id.imgPreview)
        btnCapture = findViewById(R.id.btnCapture)
        btnGallery = findViewById(R.id.btnGallery)
        btnSave = findViewById(R.id.btnSave)
        tvResult = findViewById(R.id.tvResult)
        pbLoading = findViewById(R.id.pbLoading)

        btnCapture.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(Manifest.permission.CAMERA)
            } else {
                openCamera()
            }
        }

        btnGallery.setOnClickListener {
            galleryLauncher.launch("image/*")
        }

        btnSave.setOnClickListener {
            if (capturedBitmap == null) {
                Toast.makeText(this, "Belum ada foto yang diambil", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (detectedCalories <= 0) {
                Toast.makeText(this, "Belum ada hasil deteksi", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            // Simpan ke DailyStore + backend
            DailyStore.addFood(
                this,
                detectedFoodName,
                detectedCalories,
                null, null, null,
                DailyStore.today()
            )
            Toast.makeText(this, "$detectedFoodName dicatat (+$detectedCalories kkal)", Toast.LENGTH_SHORT).show()
            setResult(Activity.RESULT_OK)
            finish()
        }
    }

    private fun openCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            cameraLauncher.launch(null)
        }
    }

    private fun loadImageFromUri(uri: Uri) {
        val inputStream: InputStream? = try {
            contentResolver.openInputStream(uri)
        } catch (e: Exception) {
            null
        }
        if (inputStream != null) {
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream.close()
            capturedBitmap = bitmap
            imgPreview.setImageBitmap(bitmap)
            runAiDetection(bitmap)
        } else {
            Toast.makeText(this, "Gagal memuat gambar", Toast.LENGTH_SHORT).show()
        }
    }

    private fun runAiDetection(bitmap: Bitmap) {
        pbLoading.visibility = android.view.View.VISIBLE
        tvResult.text = "Menganalisis makanan dengan AI..."

        // Placeholder: Simulasi deteksi AI. Di sini nantinya diintegrasikan dengan model AI
        // (contoh: TensorFlow Lite, Google ML Kit, atau API pengenalan makanan eksternal).
        Thread {
            try {
                Thread.sleep(2000) // Simulasi waktu pemrosesan AI
            } catch (_: InterruptedException) {}

            // Hasil deteksi dummy berdasarkan analisis sederhana (placeholder)
            // Nantinya ganti dengan panggilan ke model AI atau API eksternal
            val dummyResults = listOf(
                Pair("Nasi Putih + Ayam Goreng", 520),
                Pair("Mie Ayam", 220),
                Pair("Gado-gado", 180),
                Pair("Nasi Goreng", 450),
                Pair("Soto Ayam", 120)
            )
            val item = dummyResults[(System.currentTimeMillis() % dummyResults.size).toInt()]
            val food = item.first
            val cal = item.second

            Handler(Looper.getMainLooper()).post {
                pbLoading.visibility = android.view.View.GONE
                detectedFoodName = food
                detectedCalories = cal
                tvResult.text = "Deteksi AI: $food\nEstimasi: $cal kkal\n\nCatat hasil deteksi ke harian?"
                btnSave.isEnabled = true
            }
        }.start()
    }
}
