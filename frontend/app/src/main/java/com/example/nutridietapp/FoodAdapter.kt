package com.example.nutridietapp

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import kotlin.math.roundToInt
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView

/** A food shown in the catalogue, whatever its source (backend or local fallback). */
data class FoodRow(
    val id: String,
    val name: String,
    val category: String,
    val kcal: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val serving: String,
    val source: String? = null,
    /** Angka gizi berlaku untuk berapa gram. */
    val basisGrams: Int = 100,
    val isPackaged: Boolean = false,
    val packageLabel: String? = null,
    val packageCode: String? = null,
    val packageCodeType: String? = null,
    /** false = produk BPOM yang nilai gizinya belum dilengkapi. */
    val nutritionReady: Boolean = true
)

/** Either a section header or a food row. */
sealed interface FoodListItem {
    data class Header(val title: String) : FoodListItem
    data class Row(val food: FoodRow) : FoodListItem
}

/**
 * Catalogue list. Section headers keep 500 rows readable, and ListAdapter + DiffUtil make
 * filtering by text or category cheap (only changed rows are redrawn).
 */
/**
 * Hanya ada satu aksi pada baris: membuka detail. Pencatatan makanan dilakukan dari
 * dalam kartu detail, jadi salah pencet tidak langsung menambah kalori.
 */
class FoodAdapter(
    private val onOpen: (FoodRow) -> Unit
) : ListAdapter<FoodListItem, RecyclerView.ViewHolder>(DIFF) {

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_ROW = 1

        private val DIFF = object : DiffUtil.ItemCallback<FoodListItem>() {
            override fun areItemsTheSame(a: FoodListItem, b: FoodListItem): Boolean = when {
                a is FoodListItem.Header && b is FoodListItem.Header -> a.title == b.title
                a is FoodListItem.Row && b is FoodListItem.Row -> a.food.id == b.food.id
                else -> false
            }

            override fun areContentsTheSame(a: FoodListItem, b: FoodListItem): Boolean = a == b
        }
    }

    override fun getItemViewType(position: Int): Int =
        if (getItem(position) is FoodListItem.Header) TYPE_HEADER else TYPE_ROW

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderHolder(inflater.inflate(R.layout.item_food_header, parent, false))
        } else {
            RowHolder(inflater.inflate(R.layout.item_food_row, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is FoodListItem.Header -> (holder as HeaderHolder).bind(item.title)
            is FoodListItem.Row -> (holder as RowHolder).bind(item.food)
        }
    }

    private class HeaderHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val title: TextView = view.findViewById(R.id.tvGroupTitle)
        fun bind(text: String) {
            title.text = text
        }
    }

    private inner class RowHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val name: TextView = view.findViewById(R.id.tvFoodName)
        private val macros: TextView = view.findViewById(R.id.tvFoodMacros)

        fun bind(food: FoodRow) {
            name.text = food.name
            // Rincian gizi ditulis di baris supaya pengguna tidak perlu membuka
            // tiap makanan hanya untuk membandingkan kalori dan protein.
            val context = itemView.context
            macros.text = if (!food.nutritionReady) {
                context.getString(R.string.food_row_nutrition_missing)
            } else {
                context.getString(
                    R.string.food_row_macros,
                    food.kcal,
                    oneDecimal(food.proteinG),
                    oneDecimal(food.carbsG),
                    oneDecimal(food.fatG),
                    food.serving
                )
            }
            itemView.setOnClickListener { onOpen(food) }
        }

        private fun oneDecimal(value: Double): String =
            if (value % 1.0 == 0.0) value.toInt().toString()
            else String.format(java.util.Locale.US, "%.1f", value)
    }
}
