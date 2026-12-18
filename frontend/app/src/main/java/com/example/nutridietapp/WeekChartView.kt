package com.example.nutridietapp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

/**
 * Grafik batang 7 hari: kalori tercatat per hari dengan garis target.
 *
 * Sengaja digambar sendiri, bukan memakai pustaka grafik, supaya ringan dan bisa
 * memakai warna tema aplikasi. Batang yang melewati target diberi warna berbeda —
 * itu informasi yang paling ingin dilihat orang saat mengevaluasi minggu lalu.
 */
class WeekChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private var values: List<Int> = emptyList()
    private var target: Int = 0

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val overPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = ContextCompat.getColor(context, R.color.outline)
    }
    private val rect = RectF()

    init {
        barPaint.color = ContextCompat.getColor(context, R.color.primary)
        overPaint.color = ContextCompat.getColor(context, R.color.warning)
        emptyPaint.color = ContextCompat.getColor(context, R.color.surface_variant)
        barPaint.style = Paint.Style.FILL
        overPaint.style = Paint.Style.FILL
        emptyPaint.style = Paint.Style.FILL
    }

    /** [kcalPerDay] urut dari 7 hari lalu sampai hari ini. */
    fun setData(kcalPerDay: List<Int>, targetKcal: Int) {
        // Grafik tidak bisa dibaca TalkBack; ringkasannya ditaruh di contentDescription.
        val terisi = kcalPerDay.filter { it > 0 }
        contentDescription = if (terisi.isEmpty()) {
            context.getString(R.string.chart_week_empty)
        } else {
            context.getString(
                R.string.chart_week_desc,
                terisi.size,
                Fmt.thousands(terisi.average().toInt()),
                Fmt.thousands(targetKcal)
            )
        }
        values = kcalPerDay
        target = targetKcal
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (values.isEmpty()) return

        val padding = 6f * resources.displayMetrics.density
        val gap = 8f * resources.displayMetrics.density
        val barWidth = ((width - padding * 2 - gap * (values.size - 1)) / values.size)
            .coerceAtLeast(1f)

        // Skala: nilai terbesar atau target, mana yang lebih tinggi.
        val ceiling = (values.maxOrNull() ?: 0).coerceAtLeast(target).coerceAtLeast(1)
        val usableHeight = height - padding * 2

        values.forEachIndexed { index, value ->
            val left = padding + index * (barWidth + gap)
            val ratio = (value.toFloat() / ceiling).coerceIn(0f, 1f)
            val barHeight = (usableHeight * ratio).coerceAtLeast(if (value > 0) 4f else 2f)
            rect.set(left, height - padding - barHeight, left + barWidth, height - padding)
            val paint = when {
                value <= 0 -> emptyPaint
                target > 0 && value > (target * 1.05) -> overPaint
                else -> barPaint
            }
            canvas.drawRoundRect(rect, barWidth / 3f, barWidth / 3f, paint)
        }

        // Garis target, supaya tinggi batang punya arti.
        if (target > 0) {
            val y = height - padding - usableHeight * (target.toFloat() / ceiling)
            canvas.drawLine(padding, y, width - padding, y, linePaint)
        }
    }
}
