package com.example.nutridietapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View

/**
 * Bingkai pemotong foto profil.
 *
 * Gambar bisa digeser dan dicubit; area potong selalu persegi di tengah dan bagian
 * di luarnya digelapkan. Hasil potong berukuran sama persis dengan persegi itu, jadi
 * foto profil tidak pernah gepeng walau fotonya panjang atau lebar.
 */
class CropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private var bitmap: Bitmap? = null
    private val matrix = Matrix()
    private val baseMatrix = Matrix()
    private var baseScale = 1f
    private var currentScale = 1f

    private val rectPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99000000.toInt() }

    private val cropRect = RectF()
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false

    private val scaleDetector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val bmp = bitmap ?: return false
                val factor = detector.scaleFactor
                // Batasi: tidak boleh lebih kecil dari bingkai, maksimal 4x.
                val minScale = baseScale
                val maxScale = baseScale * 4f
                val target = (currentScale * factor).coerceIn(minScale, maxScale)
                val applied = target / currentScale
                currentScale = target
                matrix.postScale(applied, applied, detector.focusX, detector.focusY)
                clamp()
                invalidate()
                return true
            }
        })

    fun setBitmap(bmp: Bitmap) {
        bitmap = bmp
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        resetFrame()
    }

    /** Menaruh gambar menutupi bingkai (bukan menyisakan ruang kosong). */
    private fun resetFrame() {
        val bmp = bitmap ?: return
        if (width == 0 || height == 0) return

        val side = minOf(width, height) * 0.86f
        val left = (width - side) / 2f
        val top = (height - side) / 2f
        cropRect.set(left, top, left + side, top + side)

        baseScale = maxOf(side / bmp.width, side / bmp.height)
        currentScale = baseScale

        baseMatrix.reset()
        baseMatrix.postScale(baseScale, baseScale)
        baseMatrix.postTranslate(
            cropRect.centerX() - bmp.width * baseScale / 2f,
            cropRect.centerY() - bmp.height * baseScale / 2f
        )
        matrix.set(baseMatrix)
        invalidate()
    }

    /** Menahan gambar agar bingkai selalu terisi penuh. */
    private fun clamp() {
        val bmp = bitmap ?: return
        val values = FloatArray(9)
        matrix.getValues(values)
        val dx = values[Matrix.MTRANS_X]
        val dy = values[Matrix.MTRANS_Y]
        val right = dx + bmp.width * values[Matrix.MSCALE_X]
        val bottom = dy + bmp.height * values[Matrix.MSCALE_Y]

        var fixX = 0f
        var fixY = 0f
        if (dx > cropRect.left) fixX = cropRect.left - dx
        if (dy > cropRect.top) fixY = cropRect.top - dy
        if (right < cropRect.right) fixX = cropRect.right - right
        if (bottom < cropRect.bottom) fixY = cropRect.bottom - bottom
        if (fixX != 0f || fixY != 0f) matrix.postTranslate(fixX, fixY)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                dragging = true
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging && !scaleDetector.isInProgress) {
                    matrix.postTranslate(event.x - lastX, event.y - lastY)
                    lastX = event.x
                    lastY = event.y
                    clamp()
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging = false
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = bitmap ?: return

        canvas.drawBitmap(bmp, matrix, null)

        // Gelapkan bagian luar bingkai supaya area potong jelas.
        canvas.drawRect(0f, 0f, width.toFloat(), cropRect.top, dimPaint)
        canvas.drawRect(0f, cropRect.bottom, width.toFloat(), height.toFloat(), dimPaint)
        canvas.drawRect(0f, cropRect.top, cropRect.left, cropRect.bottom, dimPaint)
        canvas.drawRect(cropRect.right, cropRect.top, width.toFloat(), cropRect.bottom, dimPaint)
        canvas.drawRect(cropRect, rectPaint)
    }

    /** Hasil potong persegi, ukurannya `size` piksel. */
    fun cropToBitmap(size: Int = 512): Bitmap? {
        val bmp = bitmap ?: return null
        val inverse = Matrix()
        if (!matrix.invert(inverse)) return null

        // Sudut bingkai dipetakan balik ke koordinat gambar asli.
        val corners = floatArrayOf(
            cropRect.left, cropRect.top,
            cropRect.right, cropRect.bottom
        )
        inverse.mapPoints(corners)

        val left = corners[0].coerceIn(0f, bmp.width.toFloat() - 1f)
        val top = corners[1].coerceIn(0f, bmp.height.toFloat() - 1f)
        val right = corners[2].coerceIn(left + 1f, bmp.width.toFloat())
        val bottom = corners[3].coerceIn(top + 1f, bmp.height.toFloat())

        val w = (right - left).toInt().coerceAtLeast(1)
        val h = (bottom - top).toInt().coerceAtLeast(1)
        val square = minOf(w, h) // potongan selalu persegi

        return runCatching {
            Bitmap.createBitmap(bmp, left.toInt(), top.toInt(), square, square)
                .let { Bitmap.createScaledBitmap(it, size, size, true) }
        }.getOrNull()
    }
}
