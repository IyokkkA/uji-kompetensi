package com.example.nutridietapp.data

import android.os.Handler
import android.os.Looper

/**
 * Watches for the date rollover so the "today" numbers reset by themselves.
 *
 * Everything is stored per date, so a new day already starts from zero. What was missing
 * was the UI: an app left open past midnight kept showing yesterday. This polls the day
 * key while the screen is resumed and asks the screen to re-render when it changes.
 */
class DayRollover(
    private val repo: LogRepository,
    private val onNewDay: () -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private var currentKey = repo.todayKey()

    private val tick = object : Runnable {
        override fun run() {
            val key = repo.todayKey()
            if (key != currentKey) {
                currentKey = key
                onNewDay()
            }
            handler.postDelayed(this, INTERVAL_MS)
        }
    }

    fun start() {
        currentKey = repo.todayKey()
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, INTERVAL_MS)
    }

    fun stop() {
        handler.removeCallbacks(tick)
    }

    private companion object {
        const val INTERVAL_MS = 20_000L
    }
}
