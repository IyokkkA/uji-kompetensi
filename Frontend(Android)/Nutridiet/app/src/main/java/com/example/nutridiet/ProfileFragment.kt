package com.example.nutridiet

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import kotlin.math.pow

class ProfileFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_profile, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        renderProfile(view)

        view.findViewById<Button>(R.id.btnEditProfile).setOnClickListener {
            AppDialogs.showEditProfile(requireContext()) { renderProfile(view) }
        }
        view.findViewById<Button>(R.id.btnReport).setOnClickListener {
            Toast.makeText(requireContext(), "Menyusun laporan PDF…", Toast.LENGTH_SHORT).show()
            Thread {
                val result = AppDialogs.generateWeeklyReport(requireContext())
                requireActivity().runOnUiThread {
                    androidx.appcompat.app.AlertDialog.Builder(requireContext())
                        .setTitle("Laporan Diet Mingguan")
                        .setMessage(result ?: "Gagal membuat laporan.")
                        .setPositiveButton("OK", null)
                        .show()
                }
            }.start()
        }
        view.findViewById<ImageButton>(R.id.btnNotif).setOnClickListener {
            AppDialogs.showNotifications(requireContext())
        }
    }

    override fun onResume() {
        super.onResume()
        // Sinkronisasi profil dari backend saat kembali ke halaman ini
        val token = UserPrefs.getToken(requireContext())
        if (token != null) {
            Thread {
                val me = ApiService.get(requireContext()).getMe()
                if (me.success && me.data != null) {
                    val j = me.data!!
                    val name = j.optString("name", "")
                    val email = j.optString("email", "")
                    val goal = j.optString("goal", "weight_loss")
                    UserPrefs.save(requireContext(), name, email, goal, token)
                    requireActivity().runOnUiThread { renderProfile(requireView()) }
                }
            }.start()
        }
        view?.let { renderProfile(it) }
    }

    private fun renderProfile(view: View) {
        val prefs = requireContext().getSharedPreferences("nutridiet_auth", AppCompatActivity.MODE_PRIVATE)
        val name = prefs.getString("name", "Sarah Melati") ?: "Sarah Melati"
        view.findViewById<TextView>(R.id.tvName)?.text = name

        val w = prefs.getFloat("weight_kg", 58.5f)
        val hCm = prefs.getInt("height_cm", 165)
        val hM = hCm / 100.0
        val bmi = if (hM > 0) w / (hM.pow(2.0)) else 0.0
        val status = when {
            bmi < 18.5 -> "Kurang"
            bmi < 25 -> "Normal & Ideal"
            bmi < 30 -> "Berlebih"
            else -> "Obesitas"
        }
        view.findViewById<TextView>(R.id.tvWeightNow)?.text = "$w kg"
        view.findViewById<TextView>(R.id.tvHeight)?.text = "$hCm cm"
        view.findViewById<TextView>(R.id.tvBmi)?.text = "${String.format("%.1f", bmi)} IMT"
        view.findViewById<TextView>(R.id.tvName)?.contentDescription =
            "BB $w kg, TB $hCm cm, IMT ${String.format("%.1f", bmi)} ($status)"
    }
}
