package com.example.nutridietapp.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Teks laporan PDF. Generatornya sendiri butuh Android (PdfDocument), jadi bagian yang
 * bisa diuji di sini adalah pemformatan angkanya: salah format berarti laporan yang
 * dibaca dosen penguji berisi "68.0 kg" alih-alih "68 kg".
 */
class ReportFormatTest {

    @Test
    fun angka_bulat_tanpa_desimal() {
        assertEquals("68", ReportFormat.angka(68.0))
        assertEquals("2500", ReportFormat.angka(2500.0))
    }

    @Test
    fun angka_pecahan_memakai_koma() {
        assertEquals("68,5", ReportFormat.angka(68.5))
        assertEquals("12,3", ReportFormat.angka(12.34))
    }

    @Test
    fun porsi_memakai_satuan_yang_dipilih() {
        val food = FoodEntry(
            id = "1", dayKey = "2026-11-29", foodId = "f1", name = "Nasi Putih",
            quantity = 1.5, unitLabel = "piring", grams = 200.0,
            kcal = 260, proteinG = 5.0, carbsG = 57.0, fatG = 0.5
        )
        assertEquals("1,5 piring", ReportFormat.porsi(food))
    }

    @Test
    fun porsi_tanpa_satuan_memakai_gram() {
        val food = FoodEntry(
            id = "2", dayKey = "2026-11-29", foodId = "f2", name = "Apel",
            quantity = 1.0, unitLabel = null, grams = 120.0,
            kcal = 60, proteinG = 0.3, carbsG = 15.0, fatG = 0.2
        )
        assertEquals("120 g", ReportFormat.porsi(food))
    }

    @Test
    fun porsi_tanpa_satuan_dan_gram_disebut_satu_porsi() {
        val food = FoodEntry(
            id = "3", dayKey = "2026-11-29", foodId = "f3", name = "Teh",
            quantity = 1.0, unitLabel = null, grams = null,
            kcal = 0, proteinG = 0.0, carbsG = 0.0, fatG = 0.0
        )
        assertEquals("1 porsi", ReportFormat.porsi(food))
    }

    @Test
    fun tujuan_ditulis_dalam_bahasa_indonesia() {
        assertEquals("Menurunkan berat badan", ReportFormat.tujuan(Goal.LOSE))
        assertEquals("Menjaga berat badan", ReportFormat.tujuan(Goal.MAINTAIN))
        assertEquals("Menaikkan berat badan", ReportFormat.tujuan(Goal.GAIN))
    }

    @Test
    fun laju_tidak_ditampilkan_untuk_tujuan_menjaga_berat() {
        val jaga = UserProfile(goal = Goal.MAINTAIN)
        assertEquals("—", ReportFormat.kecepatan(jaga))

        val turun = UserProfile(goal = Goal.LOSE, rateKgPerWeek = 0.5)
        assertEquals("0,5 kg/pekan", ReportFormat.kecepatan(turun))
    }

    @Test
    fun perubahan_berat_memakai_tanda() {
        assertEquals("-2,5 kg", ReportFormat.perubahanBerat(-2.5))
        assertEquals("+1,4 kg", ReportFormat.perubahanBerat(1.4))
        assertEquals("+0,0 kg", ReportFormat.perubahanBerat(0.0))
    }
}
