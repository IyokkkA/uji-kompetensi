package com.example.nutridietapp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.example.nutridietapp.data.FoodEntry
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.MealTimes
import com.example.nutridietapp.data.api.NutridietApi
import com.example.nutridietapp.data.api.SyncQueue
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Pindai barcode kemasan untuk mencatat makanan tanpa mengetik.
 *
 * Alurnya: kamera membaca barcode (EAN/UPC) → server mencarikan produknya di basis data
 * label → nilai gizi per 100 g ditampilkan apa adanya → pengguna mengisi berapa gram →
 * catatan tersimpan. Kalau produk tidak ditemukan, aplikasi mengatakannya terus terang,
 * bukan mengisi angka sendiri.
 */
class ScanActivity : BaseActivity() {

    private lateinit var cameraExecutor: ExecutorService
    private var handled = false

    private val cameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCamera()
        else {
            Notify.toast(this, R.string.scan_permission_needed, true)
            finish()
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageStore.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_scan)
        cameraExecutor = Executors.newSingleThreadExecutor()

        findViewById<android.view.View>(R.id.btnCloseScan).setOnClickListener { finish() }

        // Barcode yang rusak/terlalu kecil masih bisa dicatat dengan mengetik angkanya.
        findViewById<android.view.View>(R.id.btnTypeCode).setOnClickListener { askCode() }

        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) startCamera() else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { cameraExecutor.shutdown() }
    }

    /** Jalur cadangan: pengguna mengetik angka barcode sendiri. */
    private fun askCode() {
        val input = android.widget.EditText(this).apply {
            hint = getString(R.string.scan_type_hint)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setPadding(48, 32, 48, 0)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.scan_type_code)
            .setView(input)
            .setPositiveButton(R.string.scan_add) { _, _ ->
                val code = input.text.toString().trim()
                if (code.length >= 8) {
                    handled = true
                    lookup(code)
                } else {
                    Notify.toast(this, R.string.scan_invalid_code)
                }
            }
            .setNegativeButton(R.string.crop_cancel, null)
            .show()
    }

    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = runCatching { future.get() }.getOrNull()
            if (provider == null) {
                Notify.toast(this, R.string.scan_camera_failed, true)
                finish()
                return@addListener
            }

            val previewView = findViewById<PreviewView>(R.id.previewView)
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            val scanner = BarcodeScanning.getClient()
            analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                val mediaImage = imageProxy.image
                if (mediaImage == null || handled) {
                    imageProxy.close()
                    return@setAnalyzer
                }
                val image = InputImage.fromMediaImage(
                    mediaImage, imageProxy.imageInfo.rotationDegrees
                )
                scanner.process(image)
                    .addOnSuccessListener { barcodes ->
                        val code = barcodes
                            .firstOrNull {
                                it.format == Barcode.FORMAT_EAN_13 || it.format == Barcode.FORMAT_EAN_8 ||
                                    it.format == Barcode.FORMAT_UPC_A || it.format == Barcode.FORMAT_UPC_E
                            }
                            ?.rawValue
                        if (code != null && !handled) {
                            handled = true
                            lookup(code)
                        }
                    }
                    .addOnCompleteListener { imageProxy.close() }
            }

            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(
                    this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis
                )
            }.onFailure {
                Notify.toast(this, R.string.scan_camera_failed, true)
                finish()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    /** Tanya server soal produknya, lalu minta jumlah gram. */
    private fun lookup(code: String) {
        Thread {
            val result = NutridietApi.barcode(this, code)
            runOnUiThread {
                result.onSuccess { product -> askPortion(code, product) }
                    .onFailure { error ->
                        MaterialAlertDialogBuilder(this)
                            .setTitle(R.string.scan_not_found_title)
                            .setMessage(error.message ?: getString(R.string.scan_not_found_body))
                            .setPositiveButton(R.string.scan_scan_again) { _, _ -> handled = false }
                            .setNegativeButton(R.string.crop_cancel) { _, _ -> finish() }
                            .setCancelable(false)
                            .show()
                    }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun askPortion(code: String, product: NutridietApi.BarcodeProduct) {
        val input = android.widget.EditText(this).apply {
            setText("100")
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            setPadding(48, 32, 48, 0)
            setSelection(text.length)
        }

        val detail = buildString {
            append(getString(R.string.scan_kcal_per_100, product.kcalPer100g ?: 0.0))
            if (product.brand.isNullOrBlank().not()) append("\n").append(product.brand)
            append("\n").append(getString(R.string.scan_source, product.source))
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(product.name)
            .setMessage(detail)
            .setView(input)
            .setPositiveButton(R.string.scan_add) { _, _ ->
                val grams = input.text.toString().replace(',', '.').toDoubleOrNull() ?: 100.0
                save(code, product, grams)
            }
            .setNegativeButton(R.string.scan_scan_again) { _, _ -> handled = false }
            .setCancelable(false)
            .show()
    }

    private fun save(code: String, product: NutridietApi.BarcodeProduct, grams: Double) {
        val repo = LogRepository.get(this)
        val factor = grams / 100.0
        val entry = FoodEntry(
            id = LogRepository.newId(),
            dayKey = repo.todayKey(),
            foodId = "",
            name = product.name,
            quantity = grams,
            unitLabel = "gram",
            grams = grams,
            kcal = ((product.kcalPer100g ?: 0.0) * factor).toInt(),
            proteinG = (product.proteinPer100g ?: 0.0) * factor,
            carbsG = (product.carbsPer100g ?: 0.0) * factor,
            fatG = (product.fatPer100g ?: 0.0) * factor,
            meal = MealTimes.label(repo.loadProfile().mealsPerDay, 0)
        )
        repo.addFood(entry)
        Thread { SyncQueue.pushFood(this, entry) }.apply { isDaemon = true }.start()

        Notify.toast(this, getString(R.string.scan_added, product.name, entry.kcal), true)
        finish()
    }
}
