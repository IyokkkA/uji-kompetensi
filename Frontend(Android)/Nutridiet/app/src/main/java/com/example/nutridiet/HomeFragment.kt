package com.example.nutridiet

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.example.nutridiet.MainActivity
import com.google.android.material.progressindicator.CircularProgressIndicator

class HomeFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_home, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val prefs = requireContext().getSharedPreferences("nutridiet_auth", AppCompatActivity.MODE_PRIVATE)
        val savedName = prefs.getString("name", null)
        if (!savedName.isNullOrBlank()) {
            val first = savedName.trim().split("\\s+".toRegex()).firstOrNull() ?: savedName
            view.findViewById<TextView>(R.id.tvGreeting).text = "Halo, $first!"
        }
        // Tanggal tampil statis dari layout; data kalori selalu mengikuti hari berjalan
        view.findViewById<ImageButton>(R.id.btnNotifHome)?.setOnClickListener {
            AppDialogs.showNotifications(requireContext())
        }
        view.findViewById<View>(R.id.btnProfileAvatar)?.setOnClickListener {
            (requireActivity() as MainActivity).switchTab(MainActivity.TAB_PROFILE)
        }

        setupWater(view)
        setupCalories(view)
        view.findViewById<View>(R.id.cardTips)?.setOnClickListener {
            AppDialogs.showTipsDetail(requireContext())
        }
    }

    override fun onResume() {
        super.onResume()
        view?.let { renderCalories(it); renderWater(it) }
    }

    // ---------- Kalori: baca dari DailyStore (per user per hari, reset otomatis) ----------
    private fun setupCalories(view: View) {
        renderCalories(view)
        // Tombol makan malam kini membuka INPUT makanan -> kalori bertambah sesuai input
        view.findViewById<Button>(R.id.btnAddDinner)?.setOnClickListener {
            AppDialogs.showAddFood(requireContext()) { renderCalories(view) }
        }
        // Ketuk kartu target untuk lihat riwayat
        view.findViewById<TextView>(R.id.tvConsumed)?.setOnClickListener {
            AppDialogs.showHistory(requireContext()) { renderCalories(view) }
        }
    }

    private fun renderCalories(view: View) {
        val ctx = requireContext()
        val target = DailyStore.getTarget(ctx)
        val consumed = DailyStore.getConsumed(ctx)
        val burned = DailyStore.getBurned(ctx)
        val remaining = (target - consumed).coerceAtLeast(0)

        view.findViewById<TextView>(R.id.tvRemaining)?.text = formatNum(remaining)
        view.findViewById<TextView>(R.id.tvConsumed)?.text = formatNum(consumed)
        val pct = if (target > 0) ((consumed.toFloat() / target) * 100).toInt().coerceIn(0, 100) else 0
        view.findViewById<CircularProgressIndicator>(R.id.ringCalories)?.progress = pct

        // Makro dari store (target acuan: karbo 220g / protein 110g / lemak 55g, skala ikut target)
        val scale = target / 1850f
        val carboT = (220 * scale).toInt().coerceAtLeast(1)
        val protT = (110 * scale).toInt().coerceAtLeast(1)
        val fatT = (55 * scale).toInt().coerceAtLeast(1)
        val cb = DailyStore.getCarbs(ctx)
        val pr = DailyStore.getProtein(ctx)
        val ft = DailyStore.getFat(ctx)
        view.findViewById<TextView>(R.id.tvCarboValue)?.text = "$cb/${carboT}g"
        view.findViewById<TextView>(R.id.tvProteinValue)?.text = "$pr/${protT}g"
        view.findViewById<TextView>(R.id.tvFatValue)?.text = "$ft/${fatT}g"
        view.findViewById<ProgressBar>(R.id.barCarbo)?.apply { max = 100; progress = (cb * 100 / carboT).coerceIn(0, 100) }
        view.findViewById<ProgressBar>(R.id.barProtein)?.apply { max = 100; progress = (pr * 100 / protT).coerceIn(0, 100) }
        view.findViewById<ProgressBar>(R.id.barFat)?.apply { max = 100; progress = (ft * 100 / fatT).coerceIn(0, 100) }

        // Nilai bakar gerak ikut aktivitas yang dicatat hari ini
        // (TextView burned tidak punya id -> cari via parent? biarkan statis bila id tak ada)
        // Badge target diupdate via contentDescription tidak tersedia -> Toast info cukup.
        if (burned > 0) {
            // tampilkan info bakar lewat Toast sekali? tidak, cukup simpan.
        }
    }

    // ---------- Air: tersimpan per user per hari ----------
    private fun setupWater(view: View) {
        renderWater(view)
        view.findViewById<Button>(R.id.btnAddWater)?.setOnClickListener {
            val target = DailyStore.getWaterTarget(requireContext())
            val cur = DailyStore.getWater(requireContext())
            if (cur < target) {
                DailyStore.addWater(requireContext(), 250)
                renderWater(view)
                if (DailyStore.getWater(requireContext()) >= target) {
                    Toast.makeText(requireContext(), getString(R.string.toast_water_full), Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(requireContext(), getString(R.string.toast_water_full), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun renderWater(view: View) {
        val cur = DailyStore.getWater(requireContext())
        val target = DailyStore.getWaterTarget(requireContext())
        view.findViewById<TextView>(R.id.tvWaterCurrent)?.text = formatNum(cur)
        view.findViewById<ProgressBar>(R.id.waterBar)?.apply { max = target; progress = cur }
        val filled = (cur / 500).coerceIn(0, 5)
        view.findViewById<TextView>(R.id.tvCups)?.text = "●".repeat(filled) + "○".repeat(5 - filled)
    }

    private fun formatNum(v: Int): String = String.format("%,d", v).replace(',', '.')
}
