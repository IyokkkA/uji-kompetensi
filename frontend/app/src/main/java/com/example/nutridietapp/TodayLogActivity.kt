package com.example.nutridietapp

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.example.nutridietapp.data.FoodEntry
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.api.NutridietApi
import java.util.Locale

/**
 * Catatan makanan hari ini, lengkap dengan tombol hapus.
 *
 * Ini jawaban untuk salah pencet: pengguna bisa menghapus satu catatan tanpa mengganggu
 * catatan lain. Penghapusan dilakukan di HP dan di server sekaligus supaya catatan tidak
 * muncul lagi setelah data akun dimuat ulang.
 */
class TodayLogActivity : BaseActivity() {

    private lateinit var repo: LogRepository
    private lateinit var list: LinearLayout
    private lateinit var summary: TextView

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageStore.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Data kesehatan dan pesan pribadi tidak boleh ikut terekam screenshot atau
        // screen recorder aplikasi lain.
        window.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE
        )
        setContentView(R.layout.activity_today_log)

        repo = LogRepository.get(this)
        list = findViewById(R.id.todayLogList)
        summary = findViewById(R.id.tvTodayLogSummary)
        findViewById<ImageButton>(R.id.btnBackTodayLog).setOnClickListener { finish() }

        render()
    }

    private fun render() {
        val dayKey = repo.todayKey()
        val entries = repo.foodsFor(dayKey).sortedByDescending { it.createdAt }
        val totals = repo.totals(dayKey)

        summary.text = getString(
            R.string.today_log_summary,
            entries.size,
            totals.kcalIn
        )

        list.removeAllViews()
        if (entries.isEmpty()) {
            list.addView(TextView(this).apply {
                text = getString(R.string.today_log_empty)
                textSize = 13f
                setTextColor(ContextCompat.getColor(this@TodayLogActivity, R.color.on_surface_variant))
                setPadding(0, dp(16), 0, 0)
            })
            return
        }

        entries.forEach { entry -> list.addView(row(entry)) }
    }

    private fun row(entry: FoodEntry): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }

        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        texts.addView(TextView(this).apply {
            text = entry.name
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@TodayLogActivity, R.color.on_surface))
        })
        texts.addView(TextView(this).apply {
            text = getString(
                R.string.today_log_detail,
                amountText(entry),
                entry.kcal,
                entry.proteinG.toInt(),
                entry.carbsG.toInt(),
                entry.fatG.toInt(),
                entry.meal
            )
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@TodayLogActivity, R.color.on_surface_variant))
        })
        header.addView(texts)

        val delete = TextView(this).apply {
            text = getString(R.string.today_log_delete)
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@TodayLogActivity, R.color.error))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(dp(12), dp(6), dp(4), dp(6))
            isClickable = true
            setOnClickListener { confirmDelete(entry) }
        }
        header.addView(delete)

        card.addView(header)
        return card
    }

    /** Konfirmasi singkat: hapus itu permanen, jadi jangan sekali ketuk. */
    private fun confirmDelete(entry: FoodEntry) {
        AlertDialog.Builder(this)
            .setTitle(R.string.today_log_delete_title)
            .setMessage(getString(R.string.today_log_delete_body, entry.name))
            .setPositiveButton(R.string.today_log_delete) { _, _ -> delete(entry) }
            .setNegativeButton(R.string.crop_cancel, null)
            .show()
    }

    private fun delete(entry: FoodEntry) {
        repo.removeFood(entry.id)

        val serverId = repo.serverIdFor(entry.id)
            ?: entry.id.removePrefix("srv-").toIntOrNull().takeIf { entry.id.startsWith("srv-") }

        if (serverId != null) {
            Thread {
                val result = NutridietApi.deleteNutrition(this, serverId)
                runOnUiThread {
                    if (result.isFailure) {
                        Notify.toast(this, R.string.today_log_delete_failed, true)
                    }
                }
            }.apply { isDaemon = true }.start()
        }

        Notify.toast(this, getString(R.string.today_log_deleted, entry.name))
        render()
    }

    private fun amountText(entry: FoodEntry): String {
        val unit = entry.unitLabel?.takeIf { it.isNotBlank() } ?: "porsi"
        val qty = if (entry.quantity % 1.0 == 0.0) entry.quantity.toInt().toString()
        else String.format(Locale.US, "%.1f", entry.quantity)
        return "$qty $unit"
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
