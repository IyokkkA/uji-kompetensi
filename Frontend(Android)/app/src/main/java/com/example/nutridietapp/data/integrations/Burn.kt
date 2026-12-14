package com.example.nutridietapp.data.integrations

import android.content.Context
import com.example.nutridietapp.data.DayTotals
import com.example.nutridietapp.data.LogRepository

/**
 * Angka kalori terbakar hari ini — satu tempat supaya Beranda dan tab Aktivitas
 * tidak pernah menampilkan angka berbeda.
 *
 * Urutan sumbernya:
 *  1. Kalori dari Health Connect (aktif, atau perkiraan dari langkah yang sudah ditandai).
 *  2. Kalau kosong, jumlah kalori aktivitas yang tercatat di aplikasi.
 */
object Burn {

    data class Today(val kcal: Int, val estimated: Boolean, val fromHealth: Boolean)

    fun today(context: Context, repo: LogRepository, totals: DayTotals): Today {
        val dayKey = repo.todayKey()
        val health = IntegrationStore.activeKcalFor(context, dayKey)
        if (health > 0) {
            return Today(
                kcal = health,
                estimated = IntegrationStore.isActiveKcalEstimated(context, dayKey),
                fromHealth = true
            )
        }

        return Today(kcal = totals.kcalOut, estimated = false, fromHealth = false)
    }
}
