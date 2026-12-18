package com.example.nutridietapp.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Data dari server harus dipetakan apa adanya, termasuk jumlah, satuan, dan gram. */
class AccountDataTest {

    @Test
    fun kunci_tanggal_mengikuti_tanggal_server() {
        assertEquals("2026-11-28", AccountData.dayKeyFrom("2026-11-28T00:00:00.000000Z"))
        assertEquals("2026-11-28", AccountData.dayKeyFrom("2026-11-28"))
        // Tanggal kosong tidak boleh membuat entri jatuh ke hari yang salah.
        assertEquals(AccountData.dayKeyFrom(null), AccountData.dayKeyFrom(""))
    }

    @Test
    fun entri_makanan_membawa_jumlah_satuan_dan_gram() {
        val row = JSONObject(
            """{"id":12,"food_id":1,"food_name":"Nasi Putih","quantity":1.5,
               "unit_label":"piring","grams":300,"calories":540,"protein_g":9,
               "carbs_g":119,"fat_g":1,"meal_type":"lunch","log_date":"2026-11-28"}"""
        )
        val entry = AccountData.toFoodEntry(row)!!
        assertEquals("Nasi Putih", entry.name)
        assertEquals(1.5, entry.quantity, 0.001)
        assertEquals("piring", entry.unitLabel)
        assertEquals(300.0, entry.grams!!, 0.001)
        assertEquals(540, entry.kcal)
        assertEquals("Makan Siang", entry.meal)
        assertEquals("2026-11-28", entry.dayKey)
        assertEquals("api-1", entry.foodId)
    }

    @Test
    fun baris_tanpa_nama_dilewati() {
        assertNull(AccountData.toFoodEntry(JSONObject("""{"id":5,"food_name":"  "}""")))
    }

    @Test
    fun entri_aktivitas_membawa_langkah() {
        val row = JSONObject(
            """{"id":3,"activity_type":"Jalan Kaki","duration_min":30,
               "calories_burned":120,"steps":4200,"log_date":"2026-11-28T10:00:00Z"}"""
        )
        val entry = AccountData.toActivityEntry(row)!!
        assertEquals("Jalan Kaki", entry.type)
        assertEquals(30, entry.minutes)
        assertEquals(120, entry.kcal)
        assertTrue(entry.note.contains("4200"))
    }

    @Test
    fun jam_utc_dikonversi_ke_tanggal_lokal_perangkat() {
        // Catatan 23.30 UTC tanggal 28 = 06.30 WIB tanggal 29. Dulu kunci tanggal diambil
        // dari 10 karakter pertama ISO, sehingga catatan pagi jatuh ke hari kemarin.
        val asli = java.util.TimeZone.getDefault()
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Jakarta"))
        try {
            assertEquals("2026-11-29", AccountData.dayKeyFrom("2026-11-28T23:30:00.000000Z"))
            assertEquals("2026-11-29", AccountData.dayKeyFrom("2026-11-28T17:00:00.000000Z"))
        } finally {
            java.util.TimeZone.setDefault(asli)
        }
    }
}
