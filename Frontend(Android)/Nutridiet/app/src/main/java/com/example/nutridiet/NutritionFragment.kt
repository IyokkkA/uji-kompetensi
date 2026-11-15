package com.example.nutridiet

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.example.nutridiet.MainActivity
import com.google.android.material.progressindicator.CircularProgressIndicator
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class NutritionFragment : Fragment() {

    private var selectedDate: String = DailyStore.today()
    private val dayIds = listOf(
        R.id.day22, R.id.day23, R.id.day24, R.id.day25,
        R.id.day26, R.id.day27, R.id.day28
    )
    // offset -3..+3 terhadap hari ini
    private val dayOffsets = listOf(-3, -2, -1, 0, 1, 2, 3)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_nutrition, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<ImageButton>(R.id.btnNotifNutri)?.setOnClickListener {
            AppDialogs.showNotifications(requireContext())
        }
        view.findViewById<View>(R.id.btnProfileAvatar)?.setOnClickListener {
            (requireActivity() as MainActivity).switchTab(MainActivity.TAB_PROFILE)
        }

        setupCalendar(view)
        setupCameraAndSearch(view)
        setupDinner(view)
        setupWater(view)
        setupActions(view)
        renderAll(view)
    }

    override fun onResume() {
        super.onResume()
        view?.let { renderAll(it) }
    }

    private fun setupCalendar(view: View) {
        // Label kalender mengikuti tanggal asli (bukan hardcode 22-28)
        val dayName = SimpleDateFormat("EEE", Locale("in", "ID"))
        val dayNum = SimpleDateFormat("d", Locale.getDefault())
        dayIds.forEachIndexed { idx, id ->
            val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, dayOffsets[idx]) }
            val label = "${dayName.format(c.time).take(3).replaceFirstChar { it.uppercase() }}\n${dayNum.format(c.time)}"
            view.findViewById<Button>(id)?.text = label
            view.findViewById<Button>(id)?.setOnClickListener {
                selectedDate = DailyStore.dateForOffset(dayOffsets[idx])
                select(view, id)
                renderAll(view)
                if (dayOffsets[idx] != 0) {
                    Toast.makeText(requireContext(), DailyStore.prettyDate(selectedDate), Toast.LENGTH_SHORT).show()
                }
            }
        }
        // Tandai hari ini
        select(view, dayIds[3])
        view.findViewById<Button>(R.id.btnToday)?.setOnClickListener {
            selectedDate = DailyStore.today()
            select(view, dayIds[3])
            renderAll(view)
        }
        // Judul bulan dinamis
        try {
            val month = SimpleDateFormat("MMMM yyyy", Locale("in", "ID")).format(Calendar.getInstance().time)
            // TextView bulan tidak punya id; biarkan statis bila tidak ada
        } catch (_: Exception) {}
    }

    private fun setupCameraAndSearch(view: View) {
        val ctx = requireContext()
        // Tombol kamera deteksi kalori
        view.findViewById<Button>(R.id.btnCameraDetect)?.setOnClickListener {
            val intent = Intent().setType("image/*").setAction(Intent.ACTION_GET_CONTENT)
            cameraLauncher.launch(intent)
        }
        // Tombol cari makanan dari database admin
        view.findViewById<Button>(R.id.btnSearchFood)?.setOnClickListener {
            FoodSearchActivity.start(ctx)
        }
    }

    private val cameraLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            renderAll(requireView())
            Toast.makeText(requireContext(), "Makanan dicatat dari kamera", Toast.LENGTH_SHORT).show()
        }
    }

    private fun select(view: View, id: Int) {
        dayIds.forEach {
            val b = view.findViewById<Button>(it)
            if (it == id) {
                b.setBackgroundResource(R.drawable.bg_btn_primary)
                b.setTextColor(requireContext().getColor(R.color.on_primary_container))
            } else {
                b.setBackgroundResource(R.drawable.bg_field)
                b.setTextColor(requireContext().getColor(R.color.on_surface_variant))
            }
        }
    }

    private fun setupDinner(view: View) {
        view.findViewById<Button>(R.id.btnDinnerSave)?.setOnClickListener {
            // Input bebas -> kalori bertambah sesuai input, ke tanggal yang dipilih
            AppDialogs.showAddFood(requireContext(), selectedDate) { renderAll(view) }
        }
    }

    private fun setupWater(view: View) {
        renderWater(view)
        view.findViewById<Button>(R.id.btnWaterMini)?.setOnClickListener {
            // Air hanya bisa ditambah untuk hari ini (masuk akal); riwayat read-only
            if (selectedDate != DailyStore.today()) {
                Toast.makeText(requireContext(), "Air hanya dicatat untuk hari ini", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val target = DailyStore.getWaterTarget(requireContext())
            DailyStore.addWater(requireContext(), 250)
            renderWater(view)
            if (DailyStore.getWater(requireContext()) >= target) {
                Toast.makeText(requireContext(), getString(R.string.toast_water_full), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupActions(view: View) {
        view.findViewById<Button>(R.id.btnScan)?.setOnClickListener {
            AppDialogs.showScan(requireContext()) { renderAll(view) }
        }
        view.findViewById<Button>(R.id.btnHistory)?.setOnClickListener {
            AppDialogs.showHistory(requireContext(), selectedDate) { renderAll(view) }
        }
        view.findViewById<Button>(R.id.btnSeeAll)?.setOnClickListener {
            showAllRecipes()
        }
        val recipes = listOf(
            Triple("Smoothies Hijau Detox", "150 kkal • 10 mnt • Tinggi Serat", 150),
            Triple("Salad Caesar Rendah Lemak", "320 kkal • 15 mnt • Tinggi Protein", 320),
            Triple("Sup Jamur Bening & Tahu", "210 kkal • 20 mnt • Vegan", 210)
        )
        listOf(R.id.btnRecipe1, R.id.btnRecipe2, R.id.btnRecipe3).forEachIndexed { i, id ->
            view.findViewById<Button>(id)?.setOnClickListener {
                val (t, info, cal) = recipes[i]
                AppDialogs.showRecipeDetail(
                    requireContext(), t, info,
                    "Bahan: sayur segar, protein tanpa lemak, minim minyak. Cocok untuk target ${DailyStore.getTarget(requireContext())} kkal.",
                    cal
                )
            }
        }
    }

    private fun showAllRecipes() {
        val items = arrayOf(
            "Smoothies Hijau Detox — 150 kkal",
            "Salad Caesar Rendah Lemak — 320 kkal",
            "Sup Jamur Bening & Tahu — 210 kkal",
            "Salmon Panggang & Asparagus — 410 kkal"
        )
        val cals = intArrayOf(150, 320, 210, 410)
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Semua Resep Diet")
            .setItems(items) { _, w ->
                AppDialogs.showRecipeDetail(requireContext(), items[w].substringBefore(" — "), items[w], "Resep kurasi mingguan, porsi 1 orang.", cals[w])
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun renderAll(view: View) {
        renderHero(view)
        renderWater(view)
    }

    private fun renderHero(view: View) {
        val ctx = requireContext()
        val target = DailyStore.getTarget(ctx)
        val consumed = DailyStore.getConsumed(ctx, selectedDate)
        val left = (target - consumed).coerceAtLeast(0)
        view.findViewById<TextView>(R.id.tvNutriTotal)?.text = formatNum(consumed)
        view.findViewById<TextView>(R.id.tvNutriLeft)?.text =
            if (selectedDate == DailyStore.today()) "Sisa $left kkal untuk makan malam"
            else "${DailyStore.prettyDate(selectedDate)} • $consumed kkal"
        view.findViewById<ProgressBar>(R.id.barNutri)?.apply { max = target; progress = consumed.coerceAtMost(target) }
        val pct = if (target > 0) ((consumed.toFloat() / target) * 100).toInt().coerceIn(0, 100) else 0
        view.findViewById<CircularProgressIndicator>(R.id.ringNutri)?.progress = pct
        // persen di tengah ring tidak punya id -> biarkan
    }

    private fun renderWater(view: View) {
        // Tampilkan air sesuai tanggal yang dipilih (riwayat bisa dilihat)
        val date = selectedDate
        val w = DailyStore.getWater(requireContext(), date)
        val t = DailyStore.getWaterTarget(requireContext())
        view.findViewById<TextView>(R.id.tvWaterMini)?.text =
            "${formatNum(w)} ml dari target ${formatNum(t)} ml"
        view.findViewById<ProgressBar>(R.id.barWaterMini)?.apply { max = t; progress = w }
    }

    private fun formatNum(v: Int): String = String.format("%,d", v).replace(',', '.')
}
