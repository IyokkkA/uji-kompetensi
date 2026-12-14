package com.example.nutridietapp.data

import com.example.nutridietapp.data.FoodConfidence.Label
import com.example.nutridietapp.data.FoodConfidence.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batas keyakinan AI Camera: di bawah 5% bukan makanan, 5-40% minta foto ulang,
 * di atas 40% baru boleh menaksir kalori. Angka ini yang dilihat pengguna, jadi
 * harus stabil dan tidak bisa dinaikkan oleh label non-makanan.
 */
class FoodConfidenceTest {

    private fun labels(vararg pairs: Pair<String, Float>) =
        pairs.map { Label(it.first, it.second) }

    @Test
    fun `label di bawah lima persen dianggap bukan makanan`() {
        val verdict = FoodConfidence.evaluate(labels("rice" to 0.04f, "table" to 0.90f))
        assertEquals(Tier.NONE, verdict.tier)
        assertEquals(4, verdict.percent)
        assertTrue(verdict.keywords.isEmpty())
    }

    @Test
    fun `label non makanan dengan keyakinan tinggi tidak lolos`() {
        val verdict = FoodConfidence.evaluate(
            labels("table" to 0.97f, "kitchen" to 0.88f, "screenshot" to 0.80f)
        )
        assertEquals(Tier.NONE, verdict.tier)
        assertEquals(0, verdict.percent)
    }

    @Test
    fun `keyakinan enam sampai empat puluh persen minta foto ulang`() {
        val low = FoodConfidence.evaluate(labels("chicken meat" to 0.06f))
        val mid = FoodConfidence.evaluate(labels("rice" to 0.40f, "plate" to 0.85f))
        assertEquals(Tier.RETAKE, low.tier)
        assertEquals(Tier.RETAKE, mid.tier)
        assertEquals(40, mid.percent)
        assertTrue(mid.keywords.isEmpty())
    }

    @Test
    fun `di atas empat puluh persen lanjut mencari katalog`() {
        val verdict = FoodConfidence.evaluate(
            labels("fried rice" to 0.72f, "food" to 0.66f, "table" to 0.91f)
        )
        assertEquals(Tier.READY, verdict.tier)
        assertEquals(72, verdict.percent)
        assertTrue(verdict.keywords.any { it.text == "nasi goreng" })
    }

    @Test
    fun `kata kunci membawa keyakinan label asal dan tanpa duplikat`() {
        val verdict = FoodConfidence.evaluate(
            labels("rice" to 0.60f, "fried rice" to 0.55f, "chicken" to 0.50f)
        )
        val words = verdict.keywords.map { it.text }
        assertEquals(words.distinct(), words)
        val nasi = verdict.keywords.first { it.text == "nasi" }
        assertEquals(0.60f, nasi.confidence, 0.001f)
        assertTrue(verdict.keywords.size <= FoodConfidence.MAX_KEYWORDS)
    }

    @Test
    fun `label pendek dibuang sebelum dinilai`() {
        val verdict = FoodConfidence.evaluate(labels("ok" to 0.99f, "ab" to 0.95f))
        assertEquals(Tier.NONE, verdict.tier)
    }

    @Test
    fun `label makanan dikenali dari kata di dalamnya`() {
        assertTrue(AiLabelMap.isFoodLabel("chicken meat"))
        assertTrue(AiLabelMap.isFoodLabel("fried food"))
        assertTrue(!AiLabelMap.isFoodLabel("table"))
        assertTrue(!AiLabelMap.isFoodLabel("kitchen"))
        assertTrue(!AiLabelMap.isFoodLabel("screenshot"))
    }
}
