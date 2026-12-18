package com.example.nutridietapp

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.health.connect.client.HealthConnectClient
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.integrations.HealthConnectBridge
import com.example.nutridietapp.data.integrations.IntegrationStore
import com.example.nutridietapp.data.integrations.IntegrationSync
import com.example.nutridietapp.data.integrations.Provider
import com.example.nutridietapp.data.integrations.SyncResult
import java.util.Locale

/**
 * Layar "Koneksi Aplikasi".
 *
 * Satu tempat untuk menyalakan jalur data pihak ketiga: **Health Connect**, yang
 * mencakup Google Fit, Samsung Health, Garmin, Fitbit, Zepp, Polar, Huawei Health,
 * Mi Fitness dan aplikasi lain yang menulis ke sana.
 *
 * Semua pekerjaan jaringan dan Health Connect berjalan di thread latar; layar ini
 * hanya mengubah tampilan setelah hasilnya datang.
 */
class IntegrationsActivity : BaseActivity() {

    private lateinit var repo: LogRepository

    private lateinit var tvHcStatus: TextView
    private lateinit var tvHcDetail: TextView
    private lateinit var tvHcToday: TextView
    private lateinit var btnHcPermission: Button
    private lateinit var btnHcSync: Button
    private lateinit var btnHcDisconnect: Button


    private lateinit var tvSyncResult: TextView
    private lateinit var tvWindowValue: TextView
    private lateinit var swAutoSync: SwitchCompat

    /** Hasil layar izin milik sistem (bukan dialog milik aplikasi). */
    private val healthPermissions = registerForActivityResult(
        HealthConnectBridge.permissionContract()
    ) { granted ->
        val complete = granted.containsAll(HealthConnectBridge.readPermissions)
        android.util.Log.i(
            "IntegrationsActivity",
            "health permission result: got=${granted.size} of ${HealthConnectBridge.allPermissions.size}"
        )
        when {
            complete -> {
                IntegrationStore.setConnected(this, Provider.HEALTH_CONNECT, true)
                IntegrationStore.setMessage(this, Provider.HEALTH_CONNECT, "")
                toast("Izin diberikan — menarik data...")
                runSync()
            }

            granted.isEmpty() -> {
                // Terjadi kalau aplikasi Health Connect ada tapi pengaturannya belum
                // selesai: sistem mengembalikan hasil kosong tanpa menampilkan layar apa
                // pun, jadi pengguna perlu diarahkan, bukan cuma diberi tahu "gagal".
                IntegrationStore.setConnected(this, Provider.HEALTH_CONNECT, false)
                showHealthConnectSetupDialog()
            }

            else -> {
                IntegrationStore.setConnected(this, Provider.HEALTH_CONNECT, false)
                toast("Izin belum lengkap, sebagian data tidak bisa dibaca")
                refresh()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_integrations)

        repo = LogRepository.get(this)
        applyInsets()

        tvHcStatus = findViewById(R.id.tvHcStatus)
        tvHcDetail = findViewById(R.id.tvHcDetail)
        tvHcToday = findViewById(R.id.tvHcToday)
        btnHcPermission = findViewById(R.id.btnHcPermission)
        btnHcSync = findViewById(R.id.btnHcSync)
        btnHcDisconnect = findViewById(R.id.btnHcDisconnect)


        tvSyncResult = findViewById(R.id.tvSyncResult)
        tvWindowValue = findViewById(R.id.tvWindowValue)
        swAutoSync = findViewById(R.id.swAutoSync)

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        wireHealthConnect()
        wireSettings()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    /**
     * Layar ini memakai edge-to-edge, jadi judul akan menabrak status bar (dan kartu
     * terakhir tertutup gesture bar) tanpa padding dari WindowInsets. Di layar tab,
     * TabNavigation yang mengurus ini; layar mandiri harus mengurus sendiri.
     */
    private fun applyInsets() {
        val root = findViewById<View>(R.id.integrationsRoot) ?: return
        val scroll = findViewById<View>(R.id.scrollContent) ?: return
        val bottomPadding = scroll.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, 0)
            scroll.setPadding(
                scroll.paddingLeft,
                scroll.paddingTop,
                scroll.paddingRight,
                bottomPadding + bars.bottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    // ============================================================== health connect
    private fun wireHealthConnect() {
        btnHcPermission.setOnClickListener {
            if (!HealthConnectBridge.isAvailable(this)) {
                offerHealthConnectInstall()
                return@setOnClickListener
            }
            healthPermissions.launch(HealthConnectBridge.allPermissions)
        }

        btnHcSync.setOnClickListener { runSync() }

        btnHcDisconnect.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Putuskan Health Connect?")
                .setMessage(
                    "NutriDiet berhenti membaca langkah, kalori, tidur dan olahraga. " +
                        "Aktivitas hasil tarikan akan dihapus dari log harian (data aslinya " +
                        "tetap aman di Health Connect). Izin di sistem tetap ada — cabut " +
                        "juga di aplikasi Health Connect kalau ingin benar-benar dihapus."
                )
                .setNegativeButton("Batal", null)
                .setPositiveButton("Putuskan") { _, _ ->
                    IntegrationStore.disconnect(this, Provider.HEALTH_CONNECT)
                    val removed = repo.removeActivitiesByPrefix("ext:hc-")
                    refresh()
                    toast(
                        if (removed > 0) "Health Connect diputuskan · $removed aktivitas dihapus"
                        else "Health Connect diputuskan"
                    )
                }
                .show()
        }
    }

    /**
     * Android 8-13 memerlukan aplikasi Health Connect dari Play Store.
     * Tanpa ini, tombol izin akan selalu gagal dan pengguna tidak tahu kenapa.
     */
    private fun offerHealthConnectInstall() {
        val status = HealthConnectBridge.sdkStatus(this)
        val message = if (status == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) {
            "Aplikasi Health Connect di HP-mu perlu diperbarui dulu dari Play Store."
        } else {
            "HP ini belum punya Health Connect. Pasang dari Play Store (gratis), " +
                "lalu buka lagi layar ini."
        }
        AlertDialog.Builder(this)
            .setTitle("Health Connect belum siap")
            .setMessage(message)
            .setNegativeButton("Nanti", null)
            .setPositiveButton("Buka Play Store") { _, _ -> openHealthConnect() }
            .show()
    }

    /** Pengaturan Health Connect belum selesai (layar izin tidak muncul sama sekali). */
    private fun showHealthConnectSetupDialog() {
        AlertDialog.Builder(this)
            .setTitle("Selesaikan pengaturan Health Connect")
            .setMessage(
                "Aplikasi Health Connect ada di HP ini, tetapi pengaturannya belum " +
                    "selesai sehingga layar izin tidak bisa dibuka. Buka Health Connect, " +
                    "selesaikan pengaturan awalnya, lalu kembali ke layar ini."
            )
            .setNegativeButton("Tutup", null)
            .setPositiveButton("Buka Health Connect") { _, _ -> openHealthConnect() }
            .show()
    }

    private fun openHealthConnect() {
        val settings = Intent("android.health.connect.action.HEALTH_HOME_SETTINGS")
        if (runCatching { startActivity(settings) }.isSuccess) return
        val play = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=com.google.android.apps.healthdata")
        )
        runCatching { startActivity(play) }.onFailure {
            startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse(
                        "https://play.google.com/store/apps/details" +
                            "?id=com.google.android.apps.healthdata"
                    )
                )
            )
        }
    }

    // ================================================================= pengaturan

    private fun wireSettings() {
        swAutoSync.isChecked = IntegrationStore.autoSync(this)
        swAutoSync.setOnCheckedChangeListener { _, checked ->
            IntegrationStore.setAutoSync(this, checked)
        }

        findViewById<Button>(R.id.btnWindow).setOnClickListener {
            val options = intArrayOf(3, 7, 14, 30)
            val labels = options.map { "$it hari terakhir" }.toTypedArray()
            val current = options.indexOf(IntegrationStore.windowDays(this)).coerceAtLeast(0)
            AlertDialog.Builder(this)
                .setTitle("Rentang tarik data")
                .setSingleChoiceItems(labels, current) { dialog, which ->
                    IntegrationStore.setWindowDays(this, options[which])
                    renderWindow()
                    dialog.dismiss()
                }
                .show()
        }
        renderWindow()
    }

    private fun renderWindow() {
        tvWindowValue.text = getString(R.string.s_n_hari_terakhir, IntegrationStore.windowDays(this))
    }

    // ===================================================================== kerja

    /** Satu pintu untuk semua tombol sinkron, supaya pesan statusnya seragam. */
    private fun runSync() {
        if (!IntegrationStore.hasAnyConnection(this)) {
            toast("Hubungkan Health Connect dulu")
            return
        }
        btnHcSync.isEnabled = false
        tvSyncResult.visibility = View.VISIBLE
        tvSyncResult.text = getString(R.string.s_menyinkronkan)

        IntegrationSync.syncInBackground(this) { result ->
            runOnUiThread {
                btnHcSync.isEnabled = true
                renderSyncResult(result)
                refresh()
            }
        }
    }

    private fun renderSyncResult(result: SyncResult) {
        tvSyncResult.visibility = View.VISIBLE
        tvSyncResult.text = result.summaryText()
    }

    // =================================================================== tampilan

    private fun refresh() {
        renderHealthConnect()
    }

    private fun renderHealthConnect() {
        val available = HealthConnectBridge.isAvailable(this)
        val connected = IntegrationStore.isConnected(this, Provider.HEALTH_CONNECT)
        val state = IntegrationStore.state(this, Provider.HEALTH_CONNECT)

        tvHcStatus.text = when {
            !available -> "Tidak tersedia"
            connected -> "Aktif"
            else -> "Siap"
        }
        setBadge(tvHcStatus, when {
            !available -> Badge.NEUTRAL
            connected -> Badge.POSITIVE
            else -> Badge.NEUTRAL
        })

        tvHcDetail.text = when {
            !available -> HealthConnectBridge.statusLabel(this)
            connected -> state.detailText()
            else -> "Izinkan NutriDiet membaca langkah, kalori, dan aktivitas"
        }

        btnHcPermission.text = if (connected) "Perbarui izin" else "Berikan izin akses"
        btnHcSync.visibility = if (connected) View.VISIBLE else View.GONE
        btnHcDisconnect.visibility = if (connected) View.VISIBLE else View.GONE

        val snapshot = IntegrationStore.healthSnapshot(this)
        val today = snapshot?.day(repo.todayKey())
        if (connected && today != null && (today.steps > 0 || today.activeKcal > 0)) {
            tvHcToday.visibility = View.VISIBLE
            tvHcToday.text = buildString {
                append("Hari ini · ")
                append(String.format(Locale.US, "%,d", today.steps).replace(',', '.'))
                append(" langkah")
                if (today.activeKcal > 0) append(" · ${today.activeKcal} kcal aktif")
                val sources = snapshot.originLabels()
                if (sources.isNotEmpty()) append("\nSumber: " + sources.joinToString(", "))
            }
        } else {
            tvHcToday.visibility = View.GONE
        }
    }

    private enum class Badge { POSITIVE, NEUTRAL }

    private fun setBadge(view: TextView, badge: Badge) {
        view.setBackgroundResource(
            if (badge == Badge.POSITIVE) R.drawable.bg_tag_positive else R.drawable.bg_tag_neutral
        )
        view.setTextColor(
            ContextCompat.getColor(
                this,
                if (badge == Badge.POSITIVE) R.color.tag_positive_text else R.color.tag_neutral_text
            )
        )
    }

    private fun toast(message: String) {
        Notify.toast(this, message)
    }
}
