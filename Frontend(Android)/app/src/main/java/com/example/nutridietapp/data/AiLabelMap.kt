package com.example.nutridietapp.data

/**
 * Menerjemahkan label gambar (Bahasa Inggris, keluaran model ML Kit) menjadi kata
 * kunci yang ada di katalog Nutridiet (Bahasa Indonesia).
 *
 * Ini bagian paling menentukan pada AI Camera: model hanya tahu "rice" atau "fried",
 * sedangkan katalog kita berisi "Nasi Goreng". Tanpa terjemahan ini, tebakan model
 * yang benar pun tidak akan menemukan menu apa pun.
 */
object AiLabelMap {

    /** Label yang terlalu umum untuk dijadikan kata kunci pertama. */
    val GENERIC = setOf("food", "dish", "cuisine", "meal", "produce", "ingredient", "snack")

    /**
     * Kata tambahan yang menandakan makanan walaupun tidak ada di [MAP].
     * Dipakai untuk memisahkan "Chicken meat" dari label non-makanan seperti
     * "Table", "Kitchen", atau "Screenshot" yang bisa saja punya keyakinan tinggi.
     */
    private val EXTRA_FOOD_WORDS = setOf(
        "food", "meal", "dish", "cuisine", "produce", "ingredient", "recipe", "snack",
        "meat", "staple", "dessert", "vegetable", "fruit", "bakery", "beverage", "drink",
        "sauce", "salad", "burger", "pizza", "sushi", "pasta", "sandwich", "fries",
        "potato", "chips", "noodle", "curry", "soup", "steak", "sausage", "bacon",
        "cheese", "yogurt", "cereal", "porridge", "cookie", "pastry", "pie", "tart",
        "pudding", "ice", "cream", "chocolate", "candy", "sugar", "appetizer", "entree",
        "breakfast", "lunch", "dinner", "brunch", "junk", "grilled", "fried", "baked"
    )

    /** Satu kata dari nama label yang dianggap menunjuk makanan. */
    private val FOOD_WORDS: Set<String> by lazy {
        MAP.keys.filter { ' ' !in it }.toSet() + EXTRA_FOOD_WORDS
    }

    private val MAP = mapOf(
        "rice" to listOf("nasi"),
        "fried rice" to listOf("nasi goreng"),
        "chicken" to listOf("ayam"),
        "beef" to listOf("sapi", "daging"),
        "pork" to listOf("babi", "daging"),
        "fish" to listOf("ikan"),
        "seafood" to listOf("udang", "ikan"),
        "egg" to listOf("telur"),
        "noodle" to listOf("mie", "bakmi"),
        "pasta" to listOf("mie", "pasta"),
        "bread" to listOf("roti"),
        "bakery" to listOf("roti", "kue"),
        "cake" to listOf("kue"),
        "dessert" to listOf("kue", "puding"),
        "soup" to listOf("sup", "soto"),
        "vegetable" to listOf("sayur"),
        "salad" to listOf("sayur", "lalapan"),
        "fruit" to listOf("buah"),
        "banana" to listOf("pisang"),
        "apple" to listOf("apel"),
        "orange" to listOf("jeruk"),
        "mango" to listOf("mangga"),
        "milk" to listOf("susu"),
        "coffee" to listOf("kopi"),
        "tea" to listOf("teh"),
        "juice" to listOf("jus"),
        "tofu" to listOf("tahu"),
        "tempeh" to listOf("tempe"),
        "curry" to listOf("kari", "gulai"),
        "grilled" to listOf("bakar", "panggang"),
        "fried" to listOf("goreng"),
        "fast food" to listOf("ayam goreng", "burger"),
        "satay" to listOf("sate"),
        "porridge" to listOf("bubur")
    )

    /**
     * Kata kunci pencarian dari label model, urut dari yang paling spesifik.
     *
     * Label umum ditaruh paling akhir supaya hasil pertama tetap relevan; label yang
     * sudah berbahasa Indonesia dibiarkan apa adanya.
     */
    /** Kata kunci katalog untuk satu label model. */
    fun keywordsFor(label: String): List<String> = expand(listOf(label))

    /**
     * Apakah label model menunjuk makanan (bukan perabot, tempat, atau tangkapan layar).
     *
     * Label tanpa satu pun kata makanan dianggap bukan makanan, sekalipun keyakinannya
     * 99% — misalnya "Table", "Kitchen", "Screenshot".
     */
    fun isFoodLabel(label: String): Boolean {
        val text = label.trim().lowercase()
        if (text.length <= 2) return false
        if (text in GENERIC) return true
        if (MAP.containsKey(text)) return true

        val words = text.split(' ', '-', '_', '/').filter { it.length > 2 }
        if (words.any { it in FOOD_WORDS }) return true

        // Label gabungan seperti "fried chicken" atau "comfort food".
        return MAP.keys.any { key -> ' ' in key && text.contains(key) }
    }

    fun expand(labels: List<String>, limit: Int = 8): List<String> {
        val cleaned = labels
            .map { it.trim().lowercase() }
            .filter { it.length > 2 }

        val specific = cleaned.filter { it !in GENERIC }
        val generic = cleaned.filter { it in GENERIC }

        return (specific + generic)
            .flatMap { label -> listOf(label) + MAP[label].orEmpty() }
            .distinct()
            .take(limit)
    }
}
