package com.example.nutridietapp

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout

/**
 * Tarik-untuk-muat-ulang sederhana tanpa pustaka tambahan.
 *
 * Dipakai membungkus isi tab yang bisa digulir. Kalau isi sudah berada di paling atas
 * (tidak bisa digulir lagi ke atas) lalu jari ditarik ke bawah lebih dari [thresholdDp],
 * [onRefresh] dipanggil sekali saat jari dilepas.
 *
 * Sengaja tidak memakai `SwipeRefreshLayout`: pustaka itu tidak ada di cache Gradle
 * proyek ini, sedangkan build berjalan offline.
 */
class PullRefreshLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    /** Dipanggil di thread UI ketika pengguna menarik isi ke bawah saat sudah di puncak. */
    var onRefresh: (() -> Unit)? = null

    /** Indikator kecil di atas isi, ditampilkan selama pemuatan berlangsung. */
    private var indicator: View? = null

    private val density = resources.displayMetrics.density
    private val thresholdPx = 64 * density

    private var startY = 0f
    private var startX = 0f
    private var armed = false
    private var consumed = false

    /** Isi yang digulir (NestedScrollView/RecyclerView) — anak pertama. */
    private fun content(): View? = if (childCount > 0) getChildAt(0) else null

    private fun contentAtTop(): Boolean {
        val child = content() ?: return true
        return !child.canScrollVertically(-1)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startY = ev.y
                startX = ev.x
                armed = contentAtTop()
                consumed = false
            }

            MotionEvent.ACTION_MOVE -> {
                if (!armed || consumed) return super.dispatchTouchEvent(ev)
                val dy = ev.y - startY
                val dx = kotlin.math.abs(ev.x - startX)
                // Tarikan harus vertikal dan cukup jauh; tarikan ke samping (banner,
                // chip) tidak boleh ikut memicu muat ulang.
                if (dy > thresholdPx && dy > dx * 1.5f) {
                    consumed = true
                    showIndicator()
                    onRefresh?.invoke()
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                armed = false
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    /** Menampilkan penanda memuat selama minimal [minimumMs] supaya tidak berkedip. */
    fun showIndicator(minimumMs: Long = 700L) {
        val view = indicator ?: createIndicator().also { indicator = it }
        view.visibility = View.VISIBLE
        view.alpha = 0f
        view.animate().alpha(1f).setDuration(120).start()
        postDelayed({ hideIndicator() }, minimumMs)
    }

    fun hideIndicator() {
        indicator?.animate()?.alpha(0f)?.setDuration(150)?.withEndAction {
            indicator?.visibility = View.GONE
        }?.start()
    }

    private fun createIndicator(): View {
        val bar = android.widget.ProgressBar(context).apply {
            isIndeterminate = true
            layoutParams = FrameLayout.LayoutParams(
                (36 * density).toInt(),
                (36 * density).toInt()
            ).apply { gravity = android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL }
            visibility = View.GONE
            contentDescription = context.getString(R.string.s_a11y_memuat)
        }
        addView(bar)
        return bar
    }
}
