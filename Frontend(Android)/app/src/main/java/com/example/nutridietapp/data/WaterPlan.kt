package com.example.nutridietapp.data

import kotlin.math.roundToInt

/**
 * Membagi target air harian menjadi **3 sesi minum** yang terjadwal.
 *
 * Alasannya: mencatat air per gelas ("+250 ml") membuat orang baru minum saat ingat,
 * sehingga sering berakhir kurang dari target. Dengan tiga sesi tetap, jumlah yang
 * diminum selalu sama dengan target harian dan pengingatnya bisa dijadwalkan pas.
 *
 * Total porsi selalu persis sama dengan target: dua sesi pertama dibulatkan ke 50 ml
 * terdekat, sesi terakhir mengambil sisanya.
 */
object WaterPlan {

    data class Session(
        /** 0, 1, 2 - dipakai sebagai kunci penyimpanan. */
        val index: Int,
        val label: String,
        val time: String,
        val ml: Int
    ) {
        val glasses: Double get() = ml / 250.0
    }

    private val TEMPLATE = listOf(
        "Pagi" to "07.00",
        "Siang" to "13.00",
        "Malam" to "19.00"
    )

    /** Target 0 atau tidak wajar tetap dibagi rata supaya UI tidak pecah. */
    fun sessions(goalMl: Int): List<Session> {
        val goal = goalMl.coerceAtLeast(600)

        // Bulatkan porsi ke 50 ml terdekat agar angkanya enak dibaca (mis. 1.050 ml).
        val base = ((goal / 3.0) / 50).roundToInt() * 50
        val amounts = listOf(base, base, goal - base * 2)

        return TEMPLATE.mapIndexed { index, (label, time) ->
            Session(index = index, label = label, time = time, ml = amounts[index].coerceAtLeast(0))
        }
    }

    fun amounts(goalMl: Int): List<Int> = sessions(goalMl).map { it.ml }

    /**
     * Sesi yang paling masuk akal untuk diingatkan sekarang (jam berjalan):
     * sesi pertama yang belum dicentang.
     */
    fun nextSession(goalMl: Int, done: Set<Int>): Session? =
        sessions(goalMl).firstOrNull { it.index !in done }
}
