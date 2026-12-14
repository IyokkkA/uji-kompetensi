package com.example.nutridietapp

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import com.example.nutridietapp.data.api.ApiConfig
import com.example.nutridietapp.data.api.NutridietApi
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.chip.Chip
import kotlin.math.roundToInt

/**
 * Hasil pilihan pengguna di kartu ini: berapa banyak, satuan apa, dan hasil hitungnya.
 * Semuanya dikirim ke server supaya angka yang tersimpan bisa diperiksa ulang.
 */
data class FoodPick(
    val row: FoodRow,
    val quantity: Double,
    val unitLabel: String?,
    val grams: Double,
    val kcal: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double
) {
    /** "1,5 piring (300 g)" - dipakai di konfirmasi dan riwayat. */
    fun amountText(): String {
        val amount = if (quantity % 1.0 == 0.0) quantity.toInt().toString()
        else String.format(java.util.Locale.US, "%.1f", quantity).replace('.', ',')
        val gramsText = if (grams % 1.0 == 0.0) grams.toInt().toString()
        else String.format(java.util.Locale.US, "%.1f", grams).replace('.', ',')
        val unit = unitLabel ?: "porsi"
        return "$amount $unit ($gramsText g)"
    }
}

/**
 * Kartu detail makanan.
 *
 * Sebelum menambah, pengguna memilih **jumlah** dan **satuan** (gram, ons, kg, sdm, sdt,
 * centong, piring, buah, ...). Berat tiap satuan datang dari server (`food_units`), jadi
 * kalori dihitung dari gram yang benar-benar dimakan.
 *
 * Produk pabrik (kemasan dengan info gizi) tidak memakai pemilih satuan: porsinya sudah
 * pasti satu bungkus/sachet/botol, pengguna hanya memilih berapa kemasan.
 */
class FoodDetailSheet : BottomSheetDialogFragment() {

    companion object {
        private const val ARG_ID = "id"
        private const val ARG_NAME = "name"
        private const val ARG_CATEGORY = "category"
        private const val ARG_KCAL = "kcal"
        private const val ARG_PROTEIN = "protein"
        private const val ARG_CARBS = "carbs"
        private const val ARG_FAT = "fat"
        private const val ARG_SERVING = "serving"
        private const val ARG_TARGET = "target"
        private const val ARG_SOURCE = "source"
        private const val ARG_BASIS = "basis"
        private const val ARG_PACKAGED = "packaged"
        private const val ARG_PACKAGE_LABEL = "packageLabel"
        private const val ARG_PACKAGE_CODE = "packageCode"
        private const val ARG_PACKAGE_CODE_TYPE = "packageCodeType"
        private const val ARG_READY = "nutritionReady"

        fun newInstance(food: FoodRow, dailyTargetKcal: Int): FoodDetailSheet =
            FoodDetailSheet().apply {
                arguments = Bundle().apply {
                    putString(ARG_ID, food.id)
                    putString(ARG_NAME, food.name)
                    putString(ARG_CATEGORY, food.category)
                    putInt(ARG_KCAL, food.kcal)
                    putDouble(ARG_PROTEIN, food.proteinG)
                    putDouble(ARG_CARBS, food.carbsG)
                    putDouble(ARG_FAT, food.fatG)
                    putString(ARG_SERVING, food.serving)
                    putInt(ARG_TARGET, dailyTargetKcal)
                    putString(ARG_SOURCE, food.source)
                    putInt(ARG_BASIS, food.basisGrams)
                    putBoolean(ARG_PACKAGED, food.isPackaged)
                    putString(ARG_PACKAGE_LABEL, food.packageLabel)
                    putString(ARG_PACKAGE_CODE, food.packageCode)
                    putString(ARG_PACKAGE_CODE_TYPE, food.packageCodeType)
                    putBoolean(ARG_READY, food.nutritionReady)
                }
            }
    }

    /** Dipanggil saat pengguna menekan "Tambahkan ke Catatan". */
    var onAdd: ((FoodPick) -> Unit)? = null

    private lateinit var tvKcal: TextView
    private lateinit var tvProtein: TextView
    private lateinit var tvCarbs: TextView
    private lateinit var tvFat: TextView
    private lateinit var tvShare: TextView
    private lateinit var pbShare: ProgressBar
    private lateinit var tvPreview: TextView
    private lateinit var etQuantity: EditText

    private var basisGrams = 100
    private var kcalPerBasis = 0
    private var proteinPerBasis = 0.0
    private var carbsPerBasis = 0.0
    private var fatPerBasis = 0.0
    private var dailyTarget = 0

    private var units: List<NutridietApi.FoodUnit> = emptyList()
    private var selectedUnit: NutridietApi.FoodUnit? = null
    private var isPackaged = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.sheet_food_detail, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val args = requireArguments()

        val name = args.getString(ARG_NAME).orEmpty()
        val category = args.getString(ARG_CATEGORY).orEmpty()
        val serving = args.getString(ARG_SERVING).orEmpty()
        val source = args.getString(ARG_SOURCE)
        basisGrams = args.getInt(ARG_BASIS, 100).coerceAtLeast(1)
        kcalPerBasis = args.getInt(ARG_KCAL)
        proteinPerBasis = args.getDouble(ARG_PROTEIN)
        carbsPerBasis = args.getDouble(ARG_CARBS)
        fatPerBasis = args.getDouble(ARG_FAT)
        dailyTarget = args.getInt(ARG_TARGET)
        isPackaged = args.getBoolean(ARG_PACKAGED, false)

        tvKcal = view.findViewById(R.id.tvDetailKcal)
        tvProtein = view.findViewById(R.id.tvDetailProtein)
        tvCarbs = view.findViewById(R.id.tvDetailCarbs)
        tvFat = view.findViewById(R.id.tvDetailFat)
        tvShare = view.findViewById(R.id.tvDetailShare)
        pbShare = view.findViewById(R.id.pbDetailShare)
        tvPreview = view.findViewById(R.id.tvAmountPreview)
        etQuantity = view.findViewById(R.id.etQuantity)

        view.findViewById<TextView>(R.id.tvDetailName).text = name
        view.findViewById<TextView>(R.id.tvDetailCategory).text = categoryLabel(category)
        view.findViewById<TextView>(R.id.tvDetailServing).text = buildString {
            append("Angka gizi per ").append(basisGrams).append(" g")
            append(" · ")
            append(
                when (source) {
                    "tkpi" -> "nilai resmi TKPI 2017 (Kemenkes)"
                    "kemasan" -> "label kemasan (informasi nilai gizi)"
                    "estimasi" -> "nilai perkiraan"
                    else -> "data aplikasi"
                }
            )
        }

        // Satuan: default gram/porsi sampai daftar dari server tiba.
        units = fallbackUnits()
        selectedUnit = preferredUnit(units)
        bindUnitChips(view)
        resetQuantityFor(selectedUnit)

        etQuantity.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: Editable?) = updatePreview()
        })
        view.findViewById<TextView>(R.id.btnQtyPlus).setOnClickListener {
            step(1.0)
        }
        view.findViewById<TextView>(R.id.btnQtyMinus).setOnClickListener {
            step(-1.0)
        }

        updatePreview()
        loadUnits(view)

        val addButton = view.findViewById<Button>(R.id.btnAddFromDetail)
        // Produk BPOM yang gizinya belum diisi tidak boleh dicatat: kalori 0 akan
        // merusak perhitungan harian pengguna. Ditandai jelas, bukan dibiarkan menipu.
        if (!requireArguments().getBoolean(ARG_READY, true)) {
            addButton.isEnabled = false
            addButton.text = getString(R.string.foods_nutrition_missing)
            addButton.alpha = 0.5f
            tvPreview.text = getString(R.string.foods_nutrition_missing_hint)
        } else {
            addButton.setOnClickListener {
                onAdd?.invoke(currentPick())
                dismiss()
            }
        }
        view.findViewById<TextView>(R.id.btnCloseDetail).setOnClickListener { dismiss() }
    }

    /**
     * Satuan yang paling masuk akal untuk dibuka: porsi/kemasan dulu, lalu takaran rumah
     * tangga (centong, piring, buah, gelas), baru gram sebagai pilihan terakhir.
     */
    private fun preferredUnit(list: List<NutridietApi.FoodUnit>): NutridietApi.FoodUnit? =
        list.firstOrNull { it.kind == "sajian" }
            ?: list.firstOrNull { it.kind == "rumah" }
            ?: list.firstOrNull { it.isDefault }
            ?: list.firstOrNull()

    /**
     * Menyesuaikan jumlah saat satuan berganti: gram/ml memakai berat acuan makanan
     * (mis. 100 g), satuan lain memakai 1.
     */
    private fun resetQuantityFor(unit: NutridietApi.FoodUnit?) {
        val qty = when (unit?.label) {
            "gram", "ml" -> basisGrams.toDouble()
            else -> 1.0
        }
        val shown = if (qty % 1.0 == 0.0) qty.toInt().toString() else String.format("%.1f", qty)
        etQuantity.setText(shown)
        etQuantity.setSelection(shown.length)
    }

    /** Saat offline: hanya satuan massa yang pasti, plus satu porsi saji. */
    private fun fallbackUnits(): List<NutridietApi.FoodUnit> = listOf(
        NutridietApi.FoodUnit(0, "gram", 1.0, false, true, "massa"),
        NutridietApi.FoodUnit(0, "ons", 100.0, false, false, "massa"),
        NutridietApi.FoodUnit(0, "porsi", basisGrams.toDouble(), true, false, "sajian")
    )

    /** Ambil daftar satuan lengkap dari server; kalau gagal, tetap pakai daftar cadangan. */
    private fun loadUnits(view: View) {
        val numericId = requireArguments().getString(ARG_ID).orEmpty()
            .removePrefix("api-").toIntOrNull() ?: return
        if (!ApiConfig.isSignedIn(requireContext())) return

        Thread {
            val result = NutridietApi.foodDetail(requireContext(), numericId)
            activity?.runOnUiThread {
                result.onSuccess { detail ->
                    if (!isAdded) return@onSuccess
                    if (detail.units.isNotEmpty()) {
                        units = detail.units
                        basisGrams = detail.food.basisGrams.coerceAtLeast(1)
                        kcalPerBasis = detail.food.calories
                        proteinPerBasis = detail.food.proteinG
                        carbsPerBasis = detail.food.carbsG
                        fatPerBasis = detail.food.fatG
                        isPackaged = detail.food.isPackaged
                        selectedUnit = preferredUnit(units)
                        bindUnitChips(view)
                        resetQuantityFor(selectedUnit)
                        updatePreview()
                    }
                }
            }
        }.apply { isDaemon = true }.start()
    }

    /**
     * Satu chip per satuan. Produk kemasan hanya punya satu pilihan (bungkus/sachet/botol),
     * jadi chip disembunyikan dan diganti keterangan porsinya.
     */
    private fun bindUnitChips(view: View) {
        val group = view.findViewById<com.google.android.material.chip.ChipGroup>(R.id.chipUnitGroup)
        val unitTitle = view.findViewById<TextView>(R.id.tvUnitTitle)
        val packagedInfo = view.findViewById<TextView>(R.id.tvPackagedInfo)
        group.removeAllViews()

        val packaged = isPackaged || units.count { it.kind == "sajian" } == 1 &&
            units.none { it.kind == "rumah" }

        if (isPackaged) {
            unitTitle.visibility = View.GONE
            group.visibility = View.GONE
            packagedInfo.visibility = View.VISIBLE
            val label = requireArguments().getString(ARG_PACKAGE_LABEL)
                ?: "1 ${units.firstOrNull()?.label ?: "kemasan"} (${basisGrams} g)"
            val code = requireArguments().getString(ARG_PACKAGE_CODE)
            val kind = PackageBadge.kindLabel(requireArguments().getString(ARG_PACKAGE_CODE_TYPE))
            packagedInfo.text = PackageBadge.text(label, code, kind)
            return
        }

        unitTitle.visibility = View.VISIBLE
        group.visibility = View.VISIBLE
        packagedInfo.visibility = View.GONE

        units.forEach { unit ->
            val chip = Chip(requireContext()).apply {
                text = if (unit.isEstimate) "≈ ${unit.label}" else unit.label
                isCheckable = true
                isChecked = unit == selectedUnit
                textSize = 12f
                setOnCheckedChangeListener { _, checked ->
                    if (checked && unit != selectedUnit) {
                        selectedUnit = unit
                        resetQuantityFor(unit)
                        updatePreview()
                    }
                }
            }
            group.addView(chip)
        }
    }

    private fun quantity(): Double =
        etQuantity.text.toString().replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.1) ?: 1.0

    private fun step(delta: Double) {
        val next = (quantity() + delta).coerceAtLeast(0.5)
        val shown = if (next % 1.0 == 0.0) next.toInt().toString() else String.format("%.1f", next)
        etQuantity.setText(shown)
        etQuantity.setSelection(shown.length)
    }

    /** Gram yang akan dicatat: jumlah x berat satuan. */
    private fun grams(): Double = quantity() * (selectedUnit?.grams ?: 1.0)

    private fun currentPick(): FoodPick {
        val grams = grams()
        val factor = grams / basisGrams
        return FoodPick(
            row = FoodRow(
                id = requireArguments().getString(ARG_ID).orEmpty(),
                name = requireArguments().getString(ARG_NAME).orEmpty(),
                category = requireArguments().getString(ARG_CATEGORY).orEmpty(),
                kcal = kcalPerBasis,
                proteinG = proteinPerBasis,
                carbsG = carbsPerBasis,
                fatG = fatPerBasis,
                serving = requireArguments().getString(ARG_SERVING).orEmpty(),
                source = requireArguments().getString(ARG_SOURCE),
                basisGrams = basisGrams,
                isPackaged = isPackaged,
                packageLabel = requireArguments().getString(ARG_PACKAGE_LABEL)
            ),
            quantity = quantity(),
            unitLabel = selectedUnit?.label,
            grams = grams,
            kcal = (kcalPerBasis * factor).roundToInt(),
            proteinG = proteinPerBasis * factor,
            carbsG = carbsPerBasis * factor,
            fatG = fatPerBasis * factor
        )
    }

    private fun updatePreview() {
        val pick = currentPick()
        tvKcal.text = pick.kcal.toString()
        tvProtein.text = "${pick.proteinG.roundToInt()} g"
        tvCarbs.text = "${pick.carbsG.roundToInt()} g"
        tvFat.text = "${pick.fatG.roundToInt()} g"

        val share = if (dailyTarget > 0) ((pick.kcal.toDouble() / dailyTarget) * 100).roundToInt() else 0
        tvShare.text = "$share% dari ${thousands(dailyTarget)} kcal"
        pbShare.progress = share.coerceIn(0, 100)

        val unitText = pick.unitLabel ?: "porsi"
        val amount = if (pick.quantity % 1.0 == 0.0) pick.quantity.toInt().toString()
        else String.format("%.1f", pick.quantity)
        tvPreview.text = String.format(
            java.util.Locale.US,
            "%s %s = %s g · %d kcal",
            amount,
            unitText,
            if (pick.grams % 1.0 == 0.0) pick.grams.toInt().toString()
            else String.format("%.1f", pick.grams),
            pick.kcal
        )
    }

    private fun categoryLabel(category: String): String = when (category) {
        "makanan_pokok" -> "Makanan Pokok"
        "lauk_pauk" -> "Lauk Pauk"
        "sayur" -> "Sayuran"
        "buah" -> "Buah-buahan"
        "minuman" -> "Minuman"
        "camilan" -> "Camilan"
        "japanese" -> "Masakan Jepang"
        "korean" -> "Masakan Korea"
        "chinese" -> "Masakan Cina"
        "western" -> "Masakan Barat"
        "bumbu" -> "Bumbu & Saus"
        "junkfood" -> "Cepat Saji"
        else -> if (category.startsWith("fastfood")) "Cepat Saji" else "Makanan"
    }

    private fun thousands(value: Int): String =
        String.format(java.util.Locale.US, "%,d", value).replace(',', '.')
}
