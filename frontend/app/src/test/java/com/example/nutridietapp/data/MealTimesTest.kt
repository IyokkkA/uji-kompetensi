package com.example.nutridietapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Jam makan harus mengikuti jumlah makan per hari yang dipilih pengguna.
 * Tes ini menjaga agar pengingat tidak pernah jatuh di jam yang aneh atau dobel.
 */
class MealTimesTest {

    @Test
    fun `tiga kali makan memakai jam sarapan siang malam`() {
        val times = MealTimes.forCount(3)
        assertEquals(3, times.size)
        assertEquals(7 to 0, times[0])
        assertEquals(12 to 0, times[1])
        assertEquals(18 to 0, times[2])
    }

    @Test
    fun `jumlah sesi sama dengan pilihan pengguna`() {
        assertEquals(2, MealTimes.forCount(2).size)
        assertEquals(4, MealTimes.forCount(4).size)
        assertEquals(5, MealTimes.forCount(5).size)
    }

    @Test
    fun `jam selalu naik dan berakhir sebelum tengah malam`() {
        (2..MealTimes.MAX_SLOTS).forEach { count ->
            val minutes = MealTimes.forCount(count).map { it.first * 60 + it.second }
            assertEquals("jumlah sesi untuk $count", count, minutes.size)
            assertTrue("jam harus naik untuk $count: $minutes", minutes.zipWithNext().all { it.first < it.second })
            assertTrue("jam terakhir wajar untuk $count", minutes.last() < 23 * 60)
        }
    }

    @Test
    fun `jumlah di luar rentang tetap masuk akal`() {
        assertEquals(3, MealTimes.forCount(0).size)
        assertEquals(5, MealTimes.forCount(99).size)
    }

    @Test
    fun `label sesi tidak kosong`() {
        (0 until MealTimes.MAX_SLOTS).forEach { slot ->
            assertTrue(MealTimes.label(3, slot).isNotBlank())
        }
    }
}
