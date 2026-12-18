package com.example.nutridietapp

import com.example.nutridietapp.data.DietPreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Memastikan pilihan bahasa & pola makan yang tampil ke pengguna memang lengkap. */
class AppLanguageTest {

    @Test
    fun semua_bahasa_punya_nama_asli() {
        AppLanguage.entries.forEach {
            assertTrue("bahasa ${it.name} kosong", it.native.isNotBlank())
            assertTrue("label ${it.name} kosong", it.label.isNotBlank())
            assertTrue("tag ${it.name} kosong", it.tag.isNotBlank())
        }
    }

    @Test
    fun hanya_dua_bahasa_yang_didukung() {
        // Dua bahasa penuh lebih jujur daripada dua belas bahasa setengah jadi.
        val tags = AppLanguage.entries.map { it.tag }.toSet()
        assertEquals(setOf("in", "en"), tags)
        listOf("in", "en").forEach {
            assertTrue("bahasa $it belum ada", it in tags)
        }
    }

    @Test
    fun semua_bahasa_didukung_penuh() {
        AppLanguage.entries.forEach {
            assertEquals("cakupan ${it.name} belum 100%", 100, it.coverage)
        }
    }

    @Test
    fun tag_tidak_dikenal_kembali_ke_indonesia() {
        assertEquals(AppLanguage.ID, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.ID, AppLanguage.fromTag("xx"))
        assertEquals(AppLanguage.ID, AppLanguage.fromTag("ja"))
        assertEquals(AppLanguage.ID, AppLanguage.fromTag("in"))
    }

    @Test
    fun pola_makan_tidak_seimbang_tersedia_dan_semua_punya_penjelasan() {
        assertTrue(
            "pilihan 'tidak seimbang' belum ada",
            DietPreference.entries.any { it == DietPreference.TIDAK_SEIMBANG }
        )
        DietPreference.entries.forEach {
            assertTrue("pola makan ${it.name} tanpa penjelasan", it.hint.isNotBlank())
            assertTrue("pola makan ${it.name} tanpa judul", it.label.isNotBlank())
        }
        assertTrue("pilihan pola makan terlalu sedikit", DietPreference.entries.size >= 8)
    }
}
