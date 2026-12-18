package com.example.nutridietapp.data

import kotlin.math.roundToInt

/**
 * Aturan keyakinan AI Camera.
 *
 * Model ML Kit selalu mengembalikan tebakan, sekalipun fotonya bukan makanan. Supaya
 * aplikasi tidak "sok tahu", tiga tingkat ini yang menentukan apa yang dilihat pengguna:
 *
 *  - < 5%  -> [Tier.NONE]   : tidak ada makanan yang dikenali, tampilkan pesan jelas.
 *  - 5–40% -> [Tier.RETAKE] : makanan mungkin ada, tapi model belum yakin; minta foto ulang.
 *  - > 40% -> [Tier.READY]  : cukup yakin, lanjut cari katalog untuk menaksir kalorinya.
 *
 * Keyakinan diukur dari label yang benar-benar menunjuk makanan, bukan dari label
 * teratas apa saja. Jadi foto meja yang didominasi label "Table" tidak lolos sebagai
 * makanan, dan label yang cuma perabot tidak bisa menaikkan angka keyakinan.
 */
object FoodConfidence {

    /** Di bawah nilai ini gambar dianggap bukan makanan. */
    const val NONE_BELOW = 0.05f

    /** Di bawah nilai ini pengguna diminta foto ulang. */
    const val RETAKE_BELOW = 0.40f

    /** Batas kata kunci katalog yang dicari dalam satu foto. */
    const val MAX_KEYWORDS = 10

    enum class Tier { NONE, RETAKE, READY }

    /** Satu label model beserta keyakinannya (0..1). */
    data class Label(val text: String, val confidence: Float)

    /** Kata kunci katalog, membawa keyakinan label asal untuk ditampilkan. */
    data class Keyword(val text: String, val confidence: Float, val label: String)

    data class Verdict(
        val tier: Tier,
        val confidence: Float,
        val foodLabels: List<Label>,
        val keywords: List<Keyword>
    ) {
        /** Keyakinan dalam persen, untuk ditulis di layar. */
        val percent: Int get() = (confidence.coerceIn(0f, 1f) * 100f).roundToInt()

        /** Tiga label makanan teratas, untuk baris "Tebakan AI: …". */
        val labelNames: List<String> get() = foodLabels.map { it.text }
    }

    /**
     * Menilai keluaran image labeler.
     *
     * @param labels semua label dari model, urutan apa pun.
     */
    fun evaluate(labels: List<Label>): Verdict {
        val cleaned = labels
            .map { Label(it.text.trim().lowercase(), it.confidence.coerceIn(0f, 1f)) }
            .filter { it.text.length > 2 }
            .sortedByDescending { it.confidence }

        val food = cleaned.filter { AiLabelMap.isFoodLabel(it.text) }
        val top = food.firstOrNull()

        if (top == null || top.confidence < NONE_BELOW) {
            return Verdict(Tier.NONE, top?.confidence ?: 0f, food, emptyList())
        }

        // Tepat 40% masih dianggap belum yakin; 40% ke atas (lebih dari 40%) baru ditaksir.
        if (top.confidence <= RETAKE_BELOW) {
            return Verdict(Tier.RETAKE, top.confidence, food, emptyList())
        }

        val keywords = food
            .flatMap { label ->
                AiLabelMap.keywordsFor(label.text).map { word ->
                    Keyword(word, label.confidence, label.text)
                }
            }
            .distinctBy { it.text }
            .take(MAX_KEYWORDS)

        return Verdict(Tier.READY, top.confidence, food, keywords)
    }
}
