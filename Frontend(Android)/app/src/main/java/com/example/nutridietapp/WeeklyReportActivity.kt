package com.example.nutridietapp

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.PremiumStore
import com.example.nutridietapp.data.WeeklyCoach
import java.io.OutputStream

/**
 * Laporan mingguan untuk akun premium.
 *
 * Isinya disusun [WeeklyCoach] dari catatan 7 hari terakhir, lalu bisa dibagikan
 * sebagai gambar (disimpan ke galeri lebih dulu, jadi tetap bisa dilihat sendiri
 * walau tidak jadi dibagikan) atau sebagai teks biasa.
 *
 * Untuk akun gratis, halaman ini tetap boleh dibuka: yang tampil adalah ringkasan
 * hari ini saja plus penjelasan apa yang terbuka pada Premium — bukan layar kosong.
 */
class WeeklyReportActivity : BaseActivity() {

    private lateinit var repo: LogRepository
    private var review: WeeklyCoach.Review? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_weekly_report)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        repo = LogRepository.get(this)
        findViewById<ImageButton>(R.id.btnBackWeekly).setOnClickListener { finish() }

        val premium = PremiumStore.isPremium(this)
        findViewById<View>(R.id.reportCard)?.visibility = if (premium) View.VISIBLE else View.GONE
        findViewById<View>(R.id.btnShareWeeklyImage)?.visibility = if (premium) View.VISIBLE else View.GONE
        findViewById<View>(R.id.btnShareWeeklyText)?.visibility = if (premium) View.VISIBLE else View.GONE
        findViewById<View>(R.id.boxWeeklyLocked)?.visibility = if (premium) View.GONE else View.VISIBLE
        findViewById<Button>(R.id.btnUnlockWeekly)?.setOnClickListener { openPremium() }
        findViewById<ImageButton>(R.id.btnShareWeekly)?.setOnClickListener { shareImage() }
        findViewById<Button>(R.id.btnShareWeeklyImage)?.setOnClickListener { shareImage() }
        findViewById<Button>(R.id.btnShareWeeklyText)?.setOnClickListener { shareText() }

        if (premium) render() else renderLockedPreview()
    }

    private fun openPremium() {
        startActivity(Intent(this, PremiumActivity::class.java))
    }

    /** Akun gratis: satu kalimat nyata + ajakan, bukan kartu kosong. */
    private fun renderLockedPreview() {
        val today = repo.totals(repo.todayKey())
        val profile = repo.loadProfile()
        val target = com.example.nutridietapp.data.NutritionMath.calorieTarget(profile)
        findViewById<TextView>(R.id.tvWeeklyPeriod)?.text = getString(R.string.weekly_period_locked)
        findViewById<TextView>(R.id.tvWeeklyHeadline)?.text = getString(
            R.string.weekly_locked_preview, thousands(today.kcalIn), thousands(target)
        )
    }

    private fun render() {
        val profile = repo.loadProfile()
        val review = WeeklyCoach.build(this, repo, profile)
        this.review = review

        findViewById<TextView>(R.id.tvWeeklyPeriod)?.text = WeeklyCoach.periodText(review)
        findViewById<TextView>(R.id.tvWeeklyHeadline)?.text = review.headline
        findViewById<TextView>(R.id.tvWeeklyFocus)?.text = review.nextFocus

        val stats = findViewById<LinearLayout>(R.id.rowWeeklyStats)
        stats.removeAllViews()
        listOf(
            thousands(review.avgKcal) to R.string.weekly_stat_avg,
            "${review.loggedDays}/7" to R.string.weekly_stat_days,
            "${review.onTargetDays}" to R.string.weekly_stat_ontarget,
            review.streak.toString() to R.string.weekly_stat_streak
        ).forEach { (value, label) -> stats.addView(statCell(value, label)) }

        val list = findViewById<LinearLayout>(R.id.listWeeklyBullets)
        list.removeAllViews()
        review.bullets.forEach { line ->
            list.addView(TextView(this).apply {
                text = "•  $line"
                textSize = 12.5f
                setTextColor(ContextCompat.getColor(context, R.color.on_surface_variant))
                setPadding(0, dp(3), 0, dp(3))
            })
        }
    }

    private fun statCell(value: String, labelRes: Int): LinearLayout {
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        cell.addView(TextView(this).apply {
            text = value
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.on_surface))
        })
        cell.addView(TextView(this).apply {
            text = getString(labelRes)
            textSize = 10f
            setTextColor(ContextCompat.getColor(context, R.color.on_surface_variant))
        })
        return cell
    }

    // ------------------------------------------------------------------ berbagi

    /**
     * Menggambar kartu laporan menjadi PNG, menyimpannya ke galeri, lalu membuka
     * lembar berbagi. Disimpan lebih dulu supaya pengguna tetap punya gambarnya
     * kalau berubah pikiran.
     */
    private fun shareImage() {
        val card = findViewById<View>(R.id.reportCard) ?: return
        val uri = runCatching { saveCardAsImage(card) }.getOrNull()
        if (uri == null) {
            Notify.toast(this, R.string.weekly_share_failed, true)
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            startActivity(Intent.createChooser(send, getString(R.string.weekly_share)))
        }.onFailure {
            Notify.toast(this, R.string.weekly_saved, true)
        }
    }

    private fun saveCardAsImage(view: View): Uri? {
        val bitmap: Bitmap = Bitmap.createBitmap(
            view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        // Latar solid: tanpa ini bagian transparan jadi hitam di galeri.
        canvas.drawColor(ContextCompat.getColor(this, R.color.background))
        view.draw(canvas)

        val name = "nutridiet-laporan-${System.currentTimeMillis()}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Nutridiet")
        }
        val resolver = contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return null
        resolver.openOutputStream(uri)?.use { out: OutputStream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: return null
        bitmap.recycle()
        return uri
    }

    private fun shareText() {
        val review = review ?: return
        val text = buildString {
            append(getString(R.string.weekly_title)).append(" · ")
            append(WeeklyCoach.periodText(review)).append('\n')
            append(review.headline).append('\n')
            review.bullets.forEach { append("• ").append(it).append('\n') }
            append('\n').append(getString(R.string.weekly_focus_title)).append('\n')
            append(review.nextFocus)
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(send, getString(R.string.weekly_share)))
    }

    private fun thousands(v: Int): String =
        String.format(java.util.Locale.US, "%,d", v).replace(',', '.')

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
