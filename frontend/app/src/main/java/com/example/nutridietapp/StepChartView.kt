package com.example.nutridietapp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.ContextCompat

/**
 * Grafik "anak tangga" 7 hari: nilai tiap hari digambar sebagai pijakan datar yang
 * disambung garis tegak ke hari berikutnya.
 *
 * Dipakai di layar capaian setelah kartu "7 hari terakhir" diketuk, karena bentuk
 * tangga memperlihatkan naik/turun antar hari lebih jelas daripada batang terpisah.
 * Digambar sendiri (tanpa pustaka grafik) supaya ringan dan memakai warna tema.
 */
class StepChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private var values: List<Int> = emptyList()
    private var labels: List<String> = emptyList()
    private var target: Int = 0

    private val density = resources.displayMetrics.density

    private val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.primary_light)
    }
    private val stepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        strokeCap = Paint.Cap.ROUND
        color = ContextCompat.getColor(context, R.color.primary)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.primary)
    }
    private val todayDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.primary)
    }
    private val dotHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.primary_container)
    }
    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    private val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = ContextCompat.getColor(context, R.color.outline)
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f * density, 5f * density), 0f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(9f)
        textAlign = Paint.Align.CENTER
        color = ContextCompat.getColor(context, R.color.outline)
    }
    private val todayLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(9f)
        textAlign = Paint.Align.CENTER
        color = ContextCompat.getColor(context, R.color.primary)
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(10f)
        textAlign = Paint.Align.CENTER
        color = ContextCompat.getColor(context, R.color.on_surface)
    }

    private val line = Path()
    private val area = Path()

    /** [kcalPerDay] urut dari 7 hari lalu sampai hari ini, [dayLabels] panjangnya sama. */
    fun setData(kcalPerDay: List<Int>, dayLabels: List<String>, targetKcal: Int) {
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
        labels = dayLabels
        target = targetKcal
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (values.isEmpty()) return

        val labelSpace = 16f * density
        val top = 14f * density
        val left = 10f * density
        val right = width - 10f * density
        val bottom = height - labelSpace
        if (right <= left || bottom <= top) return

        val ceiling = (values.maxOrNull() ?: 0).coerceAtLeast(target).coerceAtLeast(1).toFloat()
        val step = if (values.size > 1) (right - left) / (values.size - 1) else 0f

        fun x(index: Int) = left + step * index
        fun y(value: Int) = bottom - (bottom - top) * (value / ceiling).coerceIn(0f, 1f)

        // Garis target putus-putus sebagai pembanding.
        if (target > 0) {
            val ty = y(target)
            canvas.drawLine(left, ty, right, ty, targetPaint)
        }

        // Bentuk tangga: datar dulu, lalu naik/turun tegak ke hari berikutnya.
        line.reset()
        area.reset()
        line.moveTo(x(0), bottom)
        line.lineTo(x(0), y(values[0]))
        area.moveTo(x(0), bottom)
        area.lineTo(x(0), y(values[0]))
        for (i in 1 until values.size) {
            line.lineTo(x(i), y(values[i - 1]))
            line.lineTo(x(i), y(values[i]))
            area.lineTo(x(i), y(values[i - 1]))
            area.lineTo(x(i), y(values[i]))
        }
        line.lineTo(right, bottom)

        area.lineTo(right, bottom)
        area.close()
        canvas.drawPath(area, areaPaint)
        canvas.drawPath(line, stepPaint)

        // Titik + nilai di atas tiap pijakan.
        values.forEachIndexed { index, value ->
            val cx = x(index)
            val cy = y(value)
            val isToday = index == values.lastIndex
            if (isToday) {
                canvas.drawCircle(cx, cy, 7f * density, dotHaloPaint)
            }
            canvas.drawCircle(cx, cy, 4f * density, if (isToday) todayDotPaint else dotPaint)
            if (value > 0) {
                canvas.drawText(value.toString(), cx, cy - 9f * density, valuePaint)
            }
        }

        // Label hari di bawah grafik.
        labels.forEachIndexed { index, label ->
            canvas.drawText(
                label,
                x(index),
                height - 4f * density,
                if (index == labels.lastIndex) todayLabelPaint else labelPaint
            )
        }
    }
}
