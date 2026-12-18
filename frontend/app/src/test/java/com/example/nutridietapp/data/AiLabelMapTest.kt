package com.example.nutridietapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AI Camera hanya berguna kalau label model benar-benar sampai ke katalog.
 * Tes ini menjaga terjemahan label Bahasa Inggris -> kata kunci Indonesia.
 */
class AiLabelMapTest {

    @Test
    fun `label makanan diterjemahkan ke kata kunci katalog`() {
        val terms = AiLabelMap.expand(listOf("rice"))
        assertTrue("rice harus jadi nasi: $terms", terms.contains("nasi"))
    }

    @Test
    fun `label umum ditaruh di belakang`() {
        val terms = AiLabelMap.expand(listOf("food", "rice", "chicken"))
        val indexRice = terms.indexOf("rice")
        val indexFood = terms.indexOf("food")
        assertTrue(terms.contains("nasi"))
        assertTrue(terms.contains("ayam"))
        assertTrue("label umum harus di belakang: $terms", indexFood > indexRice)
    }

    @Test
    fun `beberapa kata kunci per label tetap berurutan`() {
        val terms = AiLabelMap.expand(listOf("seafood"))
        assertEquals(listOf("seafood", "udang", "ikan"), terms)
    }

    @Test
    fun `label tak dikenal tetap diteruskan apa adanya`() {
        val terms = AiLabelMap.expand(listOf("screenshot"))
        assertEquals(listOf("screenshot"), terms)
    }

    @Test
    fun `kata terlalu pendek dan label kosong dibuang`() {
        val terms = AiLabelMap.expand(listOf("", "ab", "tea"))
        assertEquals(listOf("tea", "teh"), terms)
    }

    @Test
    fun `hasil dibatasi supaya pencarian tidak berlebihan`() {
        val many = listOf("rice", "chicken", "beef", "fish", "egg", "noodle", "bread", "cake", "milk")
        assertTrue(AiLabelMap.expand(many, limit = 5).size <= 5)
    }
}
