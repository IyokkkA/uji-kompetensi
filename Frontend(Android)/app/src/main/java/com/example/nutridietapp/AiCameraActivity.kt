package com.example.nutridietapp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.example.nutridietapp.data.FoodConfidence
import com.example.nutridietapp.data.FoodEntry
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.NutritionMath
import com.example.nutridietapp.data.api.NutridietApi
import com.example.nutridietapp.data.api.SyncQueue
import com.google.android.material.button.MaterialButton
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * AI Camera: foto makanan, lalu aplikasi menebak isinya dan mencocokkannya ke katalog.
 *
 * Batas kemampuannya dinyatakan terus terang di layar: model hanya menebak jenis
 * makanan dari gambar. Angka kalori yang dipakai tetap angka katalog Nutridiet,
 * bukan hasil perkiraan dari foto. Karena itu pengguna selalu memilih sendiri
 * makanan yang benar sebelum mencatat.
 *
 * Tiga tingkat keyakinan (lihat [FoodConfidence]):
 *  - di bawah 5%  -> "Tidak mendeteksi makanan";
 *  - 5% sampai 40% -> pengguna diminta foto ulang;
 *  - di atas 40%  -> katalog dicari dan kalori ditaksir dari porsi katalog.
 */
class AiCameraActivity : BaseActivity() {

    private var imageCapture: ImageCapture? = null
    private lateinit var previewView: PreviewView
    private lateinit var progress: ProgressBar
    private lateinit var status: TextView
    private lateinit var results: LinearLayout
    private lateinit var resultsScroll: android.widget.ScrollView
    private lateinit var captureButton: MaterialButton
    private val executor = Executors.newSingleThreadExecutor()

    private val galleryLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.openInputStream(uri)?.use { stream ->
                android.graphics.BitmapFactory.decodeStream(stream)
            }
        }.getOrNull()?.let { bitmap ->
            captureButton.isEnabled = false
            progress.visibility = View.VISIBLE
            showStatus(getString(R.string.ai_analyzing))
            analyze(bitmap, 0)
        } ?: Notify.toast(this, R.string.ai_gallery_failed)
    }

    private fun pickFromGallery() {
        galleryLauncher.launch(
            androidx.activity.result.PickVisualMediaRequest(
                ActivityResultContracts.PickVisualMedia.ImageOnly
            )
        )
    }

    private val permission = registerForActivityResult(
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
        setContentView(R.layout.activity_ai_camera)

        previewView = findViewById(R.id.aiPreview)
        progress = findViewById(R.id.aiProgress)
        status = findViewById(R.id.aiStatus)
        results = findViewById(R.id.aiResults)
        resultsScroll = findViewById(R.id.aiResultsScroll)
        captureButton = findViewById(R.id.btnAiCapture)

        findViewById<ImageButton>(R.id.btnBackAiCamera).setOnClickListener { finish() }
        captureButton.setOnClickListener { capture() }

        // AI Camera khusus Premium. Server yang menentukan statusnya (GET /api/plan),
        // jadi aplikasi tidak bisa "mengaku" premium sendiri.
        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnAiGatePremium)
            .setOnClickListener {
                startActivity(android.content.Intent(this, PremiumActivity::class.java))
            }
        checkPremiumThenStart()

        // Foto dari galeri: berguna saat makanan sudah difoto lebih dulu.
        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnAiGallery)
            .setOnClickListener { pickFromGallery() }
        galleryLauncher

    }

    /** Buka kamera hanya kalau akun premium; kalau tidak, tampilkan penjelasannya. */
    private fun checkPremiumThenStart() {
        progress.visibility = View.VISIBLE
        Thread {
            val plan = NutridietApi.plan(this)
            runOnUiThread {
                progress.visibility = View.GONE
                val premium = plan.getOrNull()?.isPremium == true
                if (!premium) {
                    showPremiumGate()
                    return@runOnUiThread
                }

                val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted) startCamera() else permission.launch(Manifest.permission.CAMERA)
            }
        }.apply { isDaemon = true }.start()
    }

    private fun showPremiumGate() {
        findViewById<View>(R.id.aiGate)?.visibility = View.VISIBLE
        findViewById<View>(R.id.aiPreviewBox)?.visibility = View.GONE
        captureButton.visibility = View.GONE
        findViewById<View>(R.id.btnAiGallery)?.visibility = View.GONE
        // Disclaimer teks AI tidak relevan saat fitur belum terbuka.
        findViewById<View>(R.id.tvAiDisclaimer)?.visibility = View.GONE
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { executor.shutdown() }
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = runCatching { future.get() }.getOrNull()
            if (provider == null) {
                Notify.toast(this, R.string.scan_camera_failed, true)
                finish()
                return@addListener
            }

            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(
                    this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture
                )
            }.onFailure {
                Notify.toast(this, R.string.scan_camera_failed, true)
                finish()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun capture() {
        val capture = imageCapture ?: return
        captureButton.isEnabled = false
        progress.visibility = View.VISIBLE
        showStatus(getString(R.string.ai_analyzing))

        capture.takePicture(
            executor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: androidx.camera.core.ImageProxy) {
                    val rotation = image.imageInfo.rotationDegrees
                    val bitmap = image.toBitmap()
                    image.close()
                    analyze(bitmap, rotation)
                }

                override fun onError(exception: ImageCaptureException) {
                    runOnUiThread {
                        progress.visibility = View.GONE
                        captureButton.isEnabled = true
                        hideStatus()
                        Notify.toast(this@AiCameraActivity, R.string.ai_failed, true)
                    }
                }
            }
        )
    }

    /**
     * ML Kit menebak label gambar, lalu [FoodConfidence] memutuskan apakah tebakan itu
     * layak dipakai, perlu foto ulang, atau memang bukan makanan.
     */
    private fun analyze(bitmap: Bitmap, rotation: Int) {
        // Ambang model diturunkan ke 0 supaya keyakinan rendah pun terbaca; ambang 5%
        // dan 40% diputuskan sendiri di FoodConfidence, bukan dibuang diam-diam oleh model.
        val labeler = ImageLabeling.getClient(
            ImageLabelerOptions.Builder().setConfidenceThreshold(0f).build()
        )
        val image = InputImage.fromBitmap(bitmap, rotation)

        labeler.process(image)
            .addOnSuccessListener { labels ->
                val scored = labels.map {
                    FoodConfidence.Label(it.text.lowercase(java.util.Locale.ROOT), it.confidence)
                }
                labeler.close()
                val verdict = FoodConfidence.evaluate(scored)
                runOnUiThread {
                    progress.visibility = View.GONE
                    captureButton.isEnabled = true
                    hideStatus()
                    when (verdict.tier) {
                        FoodConfidence.Tier.NONE -> renderNotFood()
                        FoodConfidence.Tier.RETAKE -> renderRetake(verdict.percent)
                        FoodConfidence.Tier.READY -> searchCandidates(verdict)
                    }
                }
            }
            .addOnFailureListener {
                labeler.close()
                runOnUiThread {
                    progress.visibility = View.GONE
                    captureButton.isEnabled = true
                    hideStatus()
                    Notify.toast(this, R.string.ai_failed, true)
                }
            }
    }

    /** Keyakinan di bawah 5%: foto ini bukan makanan, jangan menebak katalog sama sekali. */
    private fun renderNotFood() {
        showResults()
        results.addView(title(getString(R.string.ai_not_food_title)))
        results.addView(note(getString(R.string.ai_not_food_body)))
        results.addView(retakeButton())
    }

    /** Keyakinan 5-40%: makanan mungkin ada, tapi model belum layak menaksir kalori. */
    private fun renderRetake(percent: Int) {
        showResults()
        results.addView(title(getString(R.string.ai_retake_title)))
        results.addView(note(getString(R.string.ai_retake_body, percent)))
        results.addView(retakeButton())
    }

    /** Di atas 40%: cari katalog dari label paling yakin, urut dari yang paling cocok. */
    private fun searchCandidates(verdict: FoodConfidence.Verdict) {
        Thread {
            // Nilai = keyakinan label asal dikurangi sedikit penalti urutan kata kunci,
            // supaya "nasi goreng" (label paling yakin) tampil di atas "nasi" yang umum.
            val found = linkedMapOf<String, Pair<FoodRow, Float>>()
            verdict.keywords.forEachIndexed { index, keyword ->
                val resultsForWord = NutridietApi.foods(this, search = keyword.text, limit = 5)
                    .getOrNull()
                    ?: return@forEachIndexed
                for (food in resultsForWord) {
                    if (!food.nutritionReady) continue
                    val key = food.name.lowercase(java.util.Locale.ROOT)
                    val match = keyword.confidence - index * 0.02f
                    val existing = found[key]
                    when {
                        existing == null && found.size < 8 -> found[key] = toRow(food) to match
                        existing != null && match > existing.second -> found[key] = toRow(food) to match
                    }
                }
            }

            val ranked = found.values.sortedByDescending { it.second }
            runOnUiThread { renderCandidates(ranked, verdict) }
        }.apply { isDaemon = true }.start()
    }

    private fun renderCandidates(rows: List<Pair<FoodRow, Float>>, verdict: FoodConfidence.Verdict) {
        showResults()

        results.addView(note(
            getString(
                R.string.ai_guesses_conf,
                verdict.percent,
                verdict.labelNames.take(3).joinToString(", ").ifBlank { "—" }
            )
        ))

        if (rows.isEmpty()) {
            results.addView(TextView(this).apply {
                text = getString(R.string.ai_no_match)
                textSize = 13f
                setTextColor(ContextCompat.getColor(this@AiCameraActivity, R.color.on_surface_variant))
            })
            return
        }

        rows.forEachIndexed { index, (row, match) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                isClickable = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener { openDetail(row) }
            }
            if (index == 0) {
                card.addView(TextView(this).apply {
                    text = getString(R.string.ai_badge_best)
                    textSize = 10f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setTextColor(ContextCompat.getColor(this@AiCameraActivity, R.color.primary))
                    setPadding(0, 0, 0, dp(4))
                })
            }
            card.addView(TextView(this).apply {
                text = row.name
                textSize = 14f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@AiCameraActivity, R.color.on_surface))
            })
            card.addView(TextView(this).apply {
                text = getString(
                    R.string.ai_row_detail_conf,
                    row.kcal,
                    row.serving,
                    (match.coerceIn(0f, 1f) * 100f).roundToInt()
                )
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@AiCameraActivity, R.color.on_surface_variant))
            })
            results.addView(card)
        }
    }

    private fun showResults() {
        results.removeAllViews()
        resultsScroll.visibility = View.VISIBLE
    }

    private fun title(text: String) = TextView(this).apply {
        this.text = text
        textSize = 15f
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setTextColor(ContextCompat.getColor(this@AiCameraActivity, R.color.on_surface))
        setPadding(0, 0, 0, dp(6))
    }

    private fun note(text: String) = TextView(this).apply {
        this.text = text
        textSize = 12f
        setTextColor(ContextCompat.getColor(this@AiCameraActivity, R.color.on_surface_variant))
        setPadding(0, 0, 0, dp(10))
    }

    private fun retakeButton() = com.google.android.material.button.MaterialButton(this).apply {
        text = getString(R.string.ai_retake_action)
        textSize = 13f
        cornerRadius = dp(14)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            dp(44)
        )
        setOnClickListener {
            resultsScroll.visibility = View.GONE
            capture()
        }
    }

    private fun openDetail(row: FoodRow) {
        val target = NutritionMath.calorieTarget(LogRepository.get(this).loadProfile())
        val sheet = FoodDetailSheet.newInstance(row, target)
        sheet.onAdd = { picked -> log(picked) }
        sheet.show(supportFragmentManager, "ai-food-detail")
    }

    private fun log(pick: FoodPick) {
        val repo = LogRepository.get(this)
        val entry = FoodEntry(
            id = LogRepository.newId(),
            dayKey = repo.todayKey(),
            foodId = pick.row.id,
            name = pick.row.name,
            quantity = pick.quantity,
            unitLabel = pick.unitLabel,
            grams = pick.grams,
            kcal = pick.kcal,
            proteinG = pick.proteinG,
            carbsG = pick.carbsG,
            fatG = pick.fatG,
            meal = com.example.nutridietapp.data.MealTimes.label(repo.loadProfile().mealsPerDay, 0)
        )
        repo.addFood(entry)
        Thread { SyncQueue.pushFood(this, entry) }.apply { isDaemon = true }.start()
        Notify.toast(this, getString(R.string.quick_add_done, entry.name))
        finish()
    }

    private fun toRow(food: NutridietApi.ApiFood) = FoodRow(
        id = "api-${food.id}",
        name = food.name,
        category = food.category,
        kcal = food.calories,
        proteinG = food.proteinG,
        carbsG = food.carbsG,
        fatG = food.fatG,
        serving = food.serving,
        source = food.source,
        basisGrams = food.basisGrams,
        isPackaged = food.isPackaged,
        packageLabel = food.packageLabel,
        packageCode = food.packageCode,
        packageCodeType = food.packageCodeType,
        nutritionReady = food.nutritionReady
    )

    private fun showStatus(text: String) {
        status.text = text
        status.visibility = View.VISIBLE
    }

    private fun hideStatus() {
        status.visibility = View.GONE
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        // Peta label ada di data/AiLabelMap.kt supaya bisa diuji tanpa kamera.
    }
}
