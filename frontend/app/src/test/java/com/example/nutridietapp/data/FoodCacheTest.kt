package com.example.nutridietapp.data

import com.example.nutridietapp.FoodRow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Tab Makanan mengunduh seluruh katalog (±1,2 MB). Cache ini memastikan tab yang
 * dibuka-tutup tidak memicu unduhan berulang, tetapi tetap kedaluwarsa supaya data baru
 * dari panel admin terlihat.
 */
class FoodCacheTest {

    private var now = 1_700_000_000_000L

    @After
    fun tearDown() {
        FoodCache.invalidate()
        FoodCache.clock = { System.currentTimeMillis() }
    }

    private fun row(name: String) = FoodRow(
        id = "api-1",
        name = name,
        category = "buah",
        kcal = 100,
        proteinG = 1.0,
        carbsG = 2.0,
        fatG = 3.0,
        serving = "100 g"
    )

    private fun withClock() {
        FoodCache.clock = { now }
    }

    @Test
    fun kosong_sebelum_diisi() {
        withClock()
        FoodCache.invalidate()
        assertNull(FoodCache.get())
    }

    @Test
    fun hasil_yang_sama_dikembalikan_dalam_masa_berlaku() {
        withClock()
        val rows = listOf(row("Apel"), row("Pisang"))
        FoodCache.put(rows)

        now += 5 * 60 * 1000L // 5 menit
        assertSame(rows, FoodCache.get())
    }

    @Test
    fun kedaluwarsa_setelah_sepuluh_menit() {
        withClock()
        FoodCache.put(listOf(row("Apel")))

        now += 11 * 60 * 1000L
        assertNull(FoodCache.get())
    }

    @Test
    fun invalidate_mengosongkan_cache() {
        withClock()
        FoodCache.put(listOf(row("Apel")))
        FoodCache.invalidate()

        assertNull(FoodCache.get())
    }

    @Test
    fun isi_baru_menggantikan_yang_lama() {
        withClock()
        FoodCache.put(listOf(row("Apel")))
        FoodCache.put(listOf(row("Jeruk"), row("Mangga")))

        assertEquals(2, FoodCache.get()?.size)
        assertEquals("Jeruk", FoodCache.get()?.first()?.name)
    }
}
