package com.example.nutridiet

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.example.nutridiet.MainActivity
import com.google.android.material.switchmaterial.SwitchMaterial

class SettingsFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_settings, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupSwitches(view)
        setupSearch(view)
        setupRows(view)
        view.findViewById<View>(R.id.btnProfileAvatar)?.setOnClickListener {
            (requireActivity() as MainActivity).switchTab(MainActivity.TAB_PROFILE)
        }
    }

    override fun onResume() {
        super.onResume()
        view?.let {
            it.findViewById<TextView>(R.id.tvThemeValue)?.text = themeLabel(ThemeHelper.getMode(requireContext()))
            refreshTargetCard(it)
        }
    }

    private fun prefs() = requireContext()
        .getSharedPreferences("nutridiet_settings", AppCompatActivity.MODE_PRIVATE)

    private fun setupSwitches(view: View) {
        bindSwitch(view, R.id.swWater, "reminder_water", true)
        bindSwitch(view, R.id.swFood, "reminder_food", true)
        bindSwitch(view, R.id.swReport, "report_weekly", true)
    }

    private fun bindSwitch(view: View, viewId: Int, prefKey: String, default: Boolean) {
        val sw = view.findViewById<SwitchMaterial>(viewId)
        sw.isChecked = prefs().getBoolean(prefKey, default)
        sw.setOnCheckedChangeListener { _, isChecked ->
            prefs().edit().putBoolean(prefKey, isChecked).apply()
            Toast.makeText(
                requireContext(),
                if (isChecked) getString(R.string.toast_notif_on)
                else getString(R.string.toast_notif_off),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun setupSearch(view: View) {
        val etSearch = view.findViewById<EditText>(R.id.etSearch)
        val sections = listOf(
            R.id.sectionDiet, R.id.sectionNotif, R.id.sectionDevice,
            R.id.sectionAccount, R.id.sectionHelp
        ).mapNotNull { view.findViewById<LinearLayout>(it) }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = (s?.toString() ?: "").trim().lowercase()
                if (q.isEmpty()) {
                    sections.forEach { it.visibility = View.VISIBLE }
                    return
                }
                sections.forEach { sec ->
                    val text = collectText(sec).lowercase()
                    sec.visibility = if (text.contains(q)) View.VISIBLE else View.GONE
                }
            }
        })
    }

    private fun collectText(v: View): String {
        val sb = StringBuilder()
        if (v is android.view.ViewGroup) {
            for (i in 0 until v.childCount) {
                sb.append(collectText(v.getChildAt(i))).append(' ')
            }
        } else if (v is TextView) {
            sb.append(v.text?.toString() ?: "")
        }
        return sb.toString()
    }

    private fun setupRows(view: View) {
        refreshTargetCard(view)
        view.findViewById<View>(R.id.btnNotifSettings)?.setOnClickListener {
            AppDialogs.showNotifications(requireContext())
        }
        view.findViewById<View>(R.id.rowDietType)?.setOnClickListener {
            AppDialogs.showDietType(requireContext()) { refreshTargetCard(view) }
        }
        view.findViewById<View>(R.id.rowAllergy)?.setOnClickListener {
            AppDialogs.showAllergy(requireContext())
        }
        view.findViewById<View>(R.id.rowSchedule)?.setOnClickListener {
            AppDialogs.showSchedule(requireContext())
        }
        view.findViewById<View>(R.id.rowFit)?.setOnClickListener {
            AppDialogs.showDeviceInfo(requireContext(), "Google Fit & Health Connect", "Langkah, kalori terbakar, & detak jantung tersinkron otomatis ke ring Aktivitas.")
        }
        view.findViewById<View>(R.id.rowScale)?.setOnClickListener {
            // Simulasi pencarian timbangan: langsung "tersambung" agar berfungsi
            val p = prefs()
            val connected = p.getBoolean("scale_connected", false)
            if (!connected) {
                Toast.makeText(requireContext(), "Mencari timbangan…", Toast.LENGTH_SHORT).show()
                view.postDelayed({
                    p.edit().putBoolean("scale_connected", true).apply()
                    Toast.makeText(requireContext(), "Timbangan pintar tersambung", Toast.LENGTH_SHORT).show()
                }, 1200)
            } else {
                AlertDialog.Builder(requireContext())
                    .setTitle("Timbangan Pintar")
                    .setMessage("Status: Tersambung. Berat terakhir tersinkron ke Profil.")
                    .setPositiveButton("Putuskan") { _, _ ->
                        p.edit().putBoolean("scale_connected", false).apply()
                        Toast.makeText(requireContext(), "Timbangan diputus", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Tutup", null)
                    .show()
            }
        }
        view.findViewById<View>(R.id.rowPassword)?.setOnClickListener { showChangePassword() }
        view.findViewById<View>(R.id.rowPrivacy)?.setOnClickListener { showPrivacy() }
        view.findViewById<View>(R.id.rowHelp)?.setOnClickListener {
            AppDialogs.showHelp(requireContext())
        }

        view.findViewById<TextView>(R.id.tvThemeValue)?.text =
            themeLabel(ThemeHelper.getMode(requireContext()))
        view.findViewById<View>(R.id.rowTheme)?.setOnClickListener { showThemeDialog(view) }

        view.findViewById<Button>(R.id.btnLogout).setOnClickListener { confirmLogout() }
    }

    private fun refreshTargetCard(view: View) {
        // Kartu target tidak punya id teks; beri info lewat Toast-free: update via traversal?
        // Minimal: tampilkan target aktif di judul pencarian? Cukup simpan; ring di Beranda/Nutrisi ikut berubah.
    }

    private fun showChangePassword() {
        val ctx = requireContext()
        val pad = (20 * resources.displayMetrics.density).toInt()
        val etOld = EditText(ctx).apply { hint = "Kata sandi lama"; inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val etNew = EditText(ctx).apply { hint = "Kata sandi baru (min 8)"; inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
        val layout = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, pad / 2)
            addView(etOld); addView(etNew)
        }
        AlertDialog.Builder(ctx)
            .setTitle("Ubah Kata Sandi")
            .setMessage("Biometrik: aktif. Kata sandi tersimpan lokal (demo).")
            .setView(layout)
            .setPositiveButton("Simpan") { _, _ ->
                val nw = etNew.text.toString()
                if (nw.length < 8) {
                    Toast.makeText(ctx, getString(R.string.err_pass_short), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                ctx.getSharedPreferences("nutridiet_auth", AppCompatActivity.MODE_PRIVATE)
                    .edit().putString("password_demo", nw).apply()
                Toast.makeText(ctx, "Kata sandi diperbarui", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showPrivacy() {
        val ctx = requireContext()
        val p = ctx.getSharedPreferences("nutridiet_settings", AppCompatActivity.MODE_PRIVATE)
        val items = arrayOf("Analitik penggunaan", "Rekomendasi personal", "Sinkron perangkat")
        val checked = booleanArrayOf(
            p.getBoolean("priv_analytics", true),
            p.getBoolean("priv_reco", true),
            p.getBoolean("priv_sync", true)
        )
        AlertDialog.Builder(ctx)
            .setTitle("Privasi & Data Diet")
            .setMultiChoiceItems(items, checked) { _, w, c -> checked[w] = c }
            .setPositiveButton("Simpan") { _, _ ->
                p.edit().putBoolean("priv_analytics", checked[0])
                    .putBoolean("priv_reco", checked[1])
                    .putBoolean("priv_sync", checked[2]).apply()
                Toast.makeText(ctx, "Preferensi privasi disimpan", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun themeLabel(mode: String): String = when (mode) {
        ThemeHelper.MODE_LIGHT -> getString(R.string.settings_theme_light)
        ThemeHelper.MODE_DARK -> getString(R.string.settings_theme_dark)
        else -> getString(R.string.settings_theme_system)
    }

    private fun showThemeDialog(view: View) {
        val options = arrayOf(
            getString(R.string.settings_theme_light),
            getString(R.string.settings_theme_dark),
            getString(R.string.settings_theme_system)
        )
        val modes = arrayOf(
            ThemeHelper.MODE_LIGHT, ThemeHelper.MODE_DARK, ThemeHelper.MODE_SYSTEM
        )
        val current = modes.indexOf(ThemeHelper.getMode(requireContext())).coerceAtLeast(2)
        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.settings_theme_title))
            .setSingleChoiceItems(options, current) { dialog, which ->
                ThemeHelper.setMode(requireContext(), modes[which])
                view.findViewById<TextView>(R.id.tvThemeValue)?.text = options[which]
                dialog.dismiss()
            }
            .setNegativeButton(getString(R.string.toast_logout_cancel), null)
            .show()
    }

    private fun confirmLogout() {
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setMessage(getString(R.string.toast_logout_confirm))
            .setPositiveButton(getString(R.string.toast_logout_yes)) { _, _ ->
                // Panggil API logout ke backend terlebih dahulu
                val token = UserPrefs.getToken(requireContext())
                if (token != null) {
                    Thread {
                        ApiService.get(requireContext()).logout()
                        requireActivity().runOnUiThread {
                            doLogoutLocal()
                        }
                    }.start()
                } else {
                    doLogoutLocal()
                }
            }
            .setNegativeButton(getString(R.string.toast_logout_cancel), null)
            .show()
    }

    private fun doLogoutLocal() {
        requireContext().getSharedPreferences("nutridiet_auth", android.content.Context.MODE_PRIVATE)
            .edit().clear().apply()
        requireContext().getSharedPreferences("nutridiet_daily", android.content.Context.MODE_PRIVATE)
            .edit().clear().apply()
        Toast.makeText(requireContext(), getString(R.string.toast_logged_out), Toast.LENGTH_SHORT).show()
        startActivity(Intent(requireContext(), LoginActivity::class.java))
        requireActivity().finishAffinity()
    }
}
