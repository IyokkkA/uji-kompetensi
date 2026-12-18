package com.example.nutridietapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Memastikan keterangan kemasan tidak menampilkan nomor dua kali atau baris kosong. */
class PackageBadgeTest {

    @Test
    fun bpom_tidak_berulang() {
        val text = PackageBadge.text(
            label = "1 bungkus (139 g)",
            code = "BPOM RI MD 231531033048",
            codeType = "bpom"
        )
        assertEquals(
            "Produk kemasan · 1 bungkus (139 g) · BPOM RI MD 231531033048",
            text
        )
        assertFalse(text.contains("BPOM BPOM"))
    }

    @Test
    fun sni_diberi_label_jenis() {
        val text = PackageBadge.text("1 bungkus (85 g)", "1234567890", "sni")
        assertEquals("Produk kemasan · 1 bungkus (85 g) · SNI 1234567890", text)
    }

    @Test
    fun tanpa_nomor_hanya_porsi() {
        val text = PackageBadge.text("1 botol (350 ml)", null, null)
        assertEquals("Produk kemasan · 1 botol (350 ml)", text)
    }

    @Test
    fun label_kosong_tetap_terbaca() {
        assertEquals("Produk kemasan · produk kemasan", PackageBadge.text(null, "", "bpom"))
    }
}
