package com.example.nutridiet

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.example.nutridiet.MainActivity
import com.google.android.material.progressindicator.CircularProgressIndicator
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class ActivityFragment : Fragment() {

    private val dayIds = listOf(
        R.id.act21, R.id.act22, R.id.act23, R.id.act24,
        R.id.act25, R.id.act26, R.id.act27
    )
    private val dayOffsets = listOf(-3, -2, -1, 0, 1, 2, 3)
    private var selectedDate: String = DailyStore.today()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_activity, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<ImageButton>(R.id.btnNotifAct)?.setOnClickListener {
            AppDialogs.showNotifications(requireContext())
        }
        view.findViewById<View>(R.id.btnProfileAvatar)?.setOnClickListener {
            (requireActivity() as MainActivity).switchTab(MainActivity.TAB_PROFILE)
        }

        setupCalendar(view)

        view.findViewById<Button>(R.id.btnActHistory)?.setOnClickListener { showActivityHistory() }
        view.findViewById<Button>(R.id.btnExplore)?.setOnClickListener { showExplore() }
        view.findViewById<Button>(R.id.btnStartNow)?.setOnClickListener {
            // Mulai jalan santai 30 mnt: tambah langkah + bakar kalori hari ini
            if (selectedDate != DailyStore.today()) {
                Toast.makeText(requireContext(), "Mulai aktivitas hanya untuk hari ini", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            DailyStore.logActivity(requireContext(), "Jalan Santai Sore (30 mnt)", 120)
            DailyStore.addSteps(requireContext(), 3000)
            renderSteps(view)
            Toast.makeText(requireContext(), getString(R.string.toast_act_started), Toast.LENGTH_SHORT).show()
        }
        val sessions = listOf(
            Triple("HIIT Pembakar Lemak", 160, 1800),
            Triple("Yoga & Mobilitas", 90, 500),
            Triple("Tabata Core Cepat", 110, 1200)
        )
        listOf(R.id.btnSesi1, R.id.btnSesi2, R.id.btnSesi3).forEachIndexed { i, id ->
            view.findViewById<Button>(id)?.setOnClickListener {
                if (selectedDate != DailyStore.today()) {
                    Toast.makeText(requireContext(), "Sesi hanya untuk hari ini", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val (name, kcal, steps) = sessions[i]
                DailyStore.logActivity(requireContext(), name, kcal)
                DailyStore.addSteps(requireContext(), steps)
                renderSteps(view)
                Toast.makeText(requireContext(), "$name selesai (+$kcal kkal terbakar)", Toast.LENGTH_SHORT).show()
            }
        }
        view.findViewById<Button>(R.id.btnLogManual)?.setOnClickListener {
            AppDialogs.showManualActivity(requireContext()) { renderSteps(view) }
        }
        view.findViewById<Button>(R.id.btnTimer)?.setOnClickListener {
            AppDialogs.showTimerWorkout(requireContext()) { _, _ -> renderSteps(view) }
        }
        renderSteps(view)
    }

    override fun onResume() {
        super.onResume()
        view?.let { renderSteps(it) }
    }

    private fun setupCalendar(view: View) {
        val dayName = SimpleDateFormat("EEE", Locale("in", "ID"))
        val dayNum = SimpleDateFormat("d", Locale.getDefault())
        dayIds.forEachIndexed { idx, id ->
            val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, dayOffsets[idx]) }
            view.findViewById<Button>(id)?.text =
                "${dayName.format(c.time).take(3).replaceFirstChar { it.uppercase() }}\n${dayNum.format(c.time)}"
            view.findViewById<Button>(id)?.setOnClickListener {
                selectedDate = DailyStore.dateForOffset(dayOffsets[idx])
                selectDay(view, id)
                renderSteps(view)
            }
        }
        selectDay(view, dayIds[3])
    }

    private fun selectDay(view: View, id: Int) {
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

    private fun renderSteps(view: View) {
        val ctx = requireContext()
        val steps = DailyStore.getSteps(ctx, selectedDate)
        val target = 10000
        val left = (target - steps).coerceAtLeast(0)
        val pct = ((steps.toFloat() / target) * 100).toInt().coerceIn(0, 100)
        view.findViewById<CircularProgressIndicator>(R.id.ringSteps)?.progress = pct
        view.findViewById<TextView>(R.id.tvSteps)?.text = String.format("%,d", steps).replace(',', '.')
        // tvStepsLeft tidak punya id di XML; info tambahan via contentDescription ring
        view.findViewById<CircularProgressIndicator>(R.id.ringSteps)?.contentDescription =
            "$steps dari $target langkah, sisa $left"
    }

    private fun showActivityHistory() {
        val acts = DailyStore.getActivities(requireContext(), selectedDate)
        val burned = DailyStore.getBurned(requireContext(), selectedDate)
        val steps = DailyStore.getSteps(requireContext(), selectedDate)
        val msg = if (acts.isEmpty()) "Belum ada aktivitas pada ${DailyStore.prettyDate(selectedDate)}."
        else acts.joinToString("\n\n")
        AlertDialog.Builder(requireContext())
            .setTitle("Riwayat Aktivitas (${DailyStore.prettyDate(selectedDate)})")
            .setMessage("Langkah: $steps • Terbakar: $burned kkal\n\n$msg")
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showExplore() {
        val items = arrayOf("HIIT 15 mnt (+160 kkal)", "Yoga 20 mnt (+90 kkal)", "Tabata 12 mnt (+110 kkal)", "Lari 30 mnt (+250 kkal)")
        AlertDialog.Builder(requireContext())
            .setTitle("Jelajahi Latihan")
            .setItems(items) { _, w ->
                val kcal = listOf(160, 90, 110, 250)[w]
                val steps = listOf(1800, 500, 1200, 3500)[w]
                DailyStore.logActivity(requireContext(), items[w].substringBefore(" ("), kcal)
                DailyStore.addSteps(requireContext(), steps)
                view?.let { renderSteps(it) }
                Toast.makeText(requireContext(), getString(R.string.toast_act_started), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Tutup", null)
            .show()
    }
}
