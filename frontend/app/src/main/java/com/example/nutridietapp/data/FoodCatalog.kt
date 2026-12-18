package com.example.nutridietapp.data

/**
 * Fallback catalogue used when the backend cannot be reached, so the Foods screen
 * still works offline. The live catalogue comes from the database.
 */
data class Food(
    val id: String,
    val name: String,
    val serving: String,
    val kcal: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val tags: List<String>,
    val category: String,
)

object FoodCatalog {

    val foods: List<Food> = listOf(
        Food(
            id = "chicken",
            name = "Dada Ayam Panggang",
            serving = "1 porsi (100g)",
            kcal = 165, proteinG = 31.0, carbsG = 0.0, fatG = 3.6,
            tags = listOf("TINGGI PROTEIN", "RENDAH LEMAK"),
            category = "Daging",
        ),
        Food(
            id = "rice",
            name = "Nasi Merah",
            serving = "1 mangkuk sedang (150g)",
            kcal = 166, proteinG = 3.5, carbsG = 35.0, fatG = 1.3,
            tags = listOf("TINGGI SERAT", "KARBO KOMPLEKS"),
            category = "Karbohidrat",
        ),
        Food(
            id = "egg",
            name = "Telur Rebus",
            serving = "1 butir utuh (50g)",
            kcal = 78, proteinG = 6.3, carbsG = 0.6, fatG = 5.3,
            tags = listOf("PADAT NUTRISI", "RENDAH KARBO"),
            category = "Protein",
        ),
        Food(
            id = "avocado",
            name = "Alpukat Segar",
            serving = "1 porsi iris (100g)",
            kcal = 160, proteinG = 2.0, carbsG = 8.5, fatG = 14.7,
            tags = listOf("LEMAK BAIK", "TINGGI SERAT"),
            category = "Buah",
        ),
        Food(
            id = "banana",
            name = "Pisang Cavendish",
            serving = "1 buah sedang (118g)",
            kcal = 105, proteinG = 1.3, carbsG = 27.0, fatG = 0.3,
            tags = listOf("ENERGI CEPAT", "KALIUM"),
            category = "Buah",
        ),
        Food(
            id = "yogurt",
            name = "Greek Yogurt Plain",
            serving = "1 cup (150g)",
            kcal = 130, proteinG = 15.0, carbsG = 6.0, fatG = 4.0,
            tags = listOf("PROBIOTIK", "TINGGI PROTEIN"),
            category = "Susu",
        ),
        Food(
            id = "salmon",
            name = "Salmon Panggang",
            serving = "1 potong fillet (100g)",
            kcal = 208, proteinG = 20.0, carbsG = 0.0, fatG = 13.0,
            tags = listOf("OMEGA-3", "TINGGI PROTEIN"),
            category = "Ikan",
        )
    )

    fun byId(id: String): Food? = foods.firstOrNull { it.id == id }

    /** Foods that fit inside [remainingKcal] with room to spare - used by the "sisa" tip. */
    fun fitsIn(remainingKcal: Int, limit: Int = 3): List<Food> =
        foods.filter { it.kcal <= remainingKcal }.sortedByDescending { it.kcal }.take(limit)

    /** Simple search over name, category and tags. */
    fun search(query: String): List<Food> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return foods
        return foods.filter {
            it.name.lowercase().contains(q) ||
                it.category.lowercase().contains(q) ||
                it.tags.any { t -> t.lowercase().contains(q) }
        }
    }
}
