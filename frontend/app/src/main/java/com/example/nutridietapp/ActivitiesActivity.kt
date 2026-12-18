package com.example.nutridietapp

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import com.example.nutridietapp.data.ActivityEntry
import com.example.nutridietapp.data.DayRollover
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.integrations.ActivityMerge
import com.example.nutridietapp.data.integrations.HealthConnectBridge
import com.example.nutridietapp.data.integrations.IntegrationStore
import com.example.nutridietapp.data.integrations.IntegrationSync
import com.example.nutridietapp.data.integrations.Provider
import com.example.nutridietapp.data.integrations.SyncResult
import com.google.android.material.progressindicator.CircularProgressIndicator
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Layar Aktivitas — **hanya membaca**, tidak ada isian manual.
 *
 * Alur yang disengaja:
 *  - Kalau Health Connect terhubung: langkah, kalori aktif, dan sesi olahraga dari
 *    aplikasi tracker (Zepp, Fitbit, Google Fit, Garmin, ...) masuk ke daftar ini.
 *  - Kalau belum terhubung: daftar kosong dan layar menampilkan pengingat olahraga
 *    harian (target 5.000 langkah) beserta tombol untuk menghubungkan tracker.
 *
 * Isian manual dihapus karena angka aktivitas harus berasal dari sumber yang tidak bisa
 * dikarang sendiri oleh pengguna.
 */
class ActivitiesActivity : BaseActivity() {

    private lateinit var repo: LogRepository

    private lateinit var tvTrackerDetail: TextView
    private lateinit var tvTrackerStatus: TextView
    private lateinit var btnTrackerSync: Button
    private lateinit var emptyTrackerCard: View
    private lateinit var stepsCard: View
    private lateinit var olderHistorySection: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_activities)
        TabNavigation.setup(this, R.id.nav_activities)
        TabNavigation.installPullToRefresh(this) { recreate() }
        repo = LogRepository.get(this)

        findViewById<View>(R.id.tvAnalysisLink)?.setOnClickListener {
            startActivity(android.content.Intent(this, InsightsActivity::class.java))
        }

        tvTrackerDetail = findViewById(R.id.tvTrackerDetail)
        tvTrackerStatus = findViewById(R.id.tvTrackerStatus)
        btnTrackerSync = findViewById(R.id.btnTrackerSync)
        emptyTrackerCard = findViewById(R.id.emptyTrackerCard)
        stepsCard = findViewById(R.id.stepsCard)
        olderHistorySection = findViewById(R.id.olderHistorySection)

        updateDisplayedDates()
        setupTracker()

        findViewById<TextView>(R.id.tvReminderHint)?.text =
            if (com.example.nutridietapp.reminders.Reminders.isEnabled(
                    this, com.example.nutridietapp.reminders.Reminders.KEY_SPORT
                )
            ) getString(R.string.reminder_daily_on, "17.00")
            else getString(R.string.reminder_daily_off)
    }

    private val dayRollover by lazy { DayRollover(repo) { renderSummary() } }

    override fun onResume() {
        super.onResume()
        dayRollover.start()
        renderTrackerState()
        renderSummary()
        syncTrackerIfConnected()
    }

    // ---------------------------------------------------------- sumber aktivitas

    private fun setupTracker() {
        findViewById<Button>(R.id.btnConnectTracker).setOnClickListener {
            startActivity(android.content.Intent(this, IntegrationsActivity::class.java))
        }
        btnTrackerSync.setOnClickListener { syncTrackerIfConnected(force = true) }
    }

    /**
     * Menentukan apa yang terlihat: pengguna yang sudah menghubungkan tracker melihat
     * angka & riwayat, pengguna yang belum melihat pengingat olahraga + tombol hubungkan.
     */
    private fun renderTrackerState() {
        val connected = IntegrationStore.isConnected(this, Provider.HEALTH_CONNECT)

        tvTrackerStatus.text = if (connected) "Terhubung" else "Belum"
        tvTrackerStatus.setBackgroundResource(
            if (connected) R.drawable.bg_tag_positive else R.drawable.bg_tag_neutral
        )
        tvTrackerStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (connected) R.color.tag_positive_text else R.color.tag_neutral_text
            )
        )

        tvTrackerDetail.text = if (!connected) {
            "Belum ada aplikasi tracker terhubung"
        } else {
            val lastSync = IntegrationStore.lastSyncAt(this, Provider.HEALTH_CONNECT)
            val sources = IntegrationStore.healthSnapshot(this)?.originLabels().orEmpty()
            val from = if (sources.isEmpty()) "" else " · dari ${sources.joinToString(", ")}"
            "Health Connect" + if (lastSync == null) " · belum sinkron"
            else " · sinkron ${relativeTime(System.currentTimeMillis() - lastSync)}" + from
        }

        btnTrackerSync.visibility = if (connected) View.VISIBLE else View.GONE
        emptyTrackerCard.visibility = if (connected) View.GONE else View.VISIBLE
        stepsCard.visibility = if (connected) View.VISIBLE else View.GONE

        val listVisibility = if (connected) View.VISIBLE else View.GONE
        findViewById<View>(R.id.summaryCard)?.visibility = listVisibility
        findViewById<View>(R.id.historyHeader)?.visibility = listVisibility
        findViewById<View>(R.id.historyList)?.visibility = listVisibility
        findViewById<View>(R.id.insightBanner)?.visibility = listVisibility
    }

    private fun relativeTime(agoMs: Long): String {
        val minutes = agoMs / 60_000L
        return when {
            minutes < 1 -> "baru saja"
            minutes < 60 -> "$minutes menit lalu"
            minutes < 24 * 60 -> "${minutes / 60} jam lalu"
            else -> "${minutes / (24 * 60)} hari lalu"
        }
    }

    /**
     * Menarik aktivitas + langkah dari Health Connect. Aturan anti-duplikat di
     * IntegrationSync menjaga satu sesi hanya masuk sekali.
     */
    private fun syncTrackerIfConnected(force: Boolean = false) {
        if (!IntegrationStore.hasAnyConnection(this)) return
        if (force) {
            btnTrackerSync.isEnabled = false
            btnTrackerSync.text = getString(R.string.s_menyinkronkan)
        }
        IntegrationSync.syncInBackground(this) { _: SyncResult ->
            runOnUiThread {
                btnTrackerSync.isEnabled = true
                btnTrackerSync.text = getString(R.string.s_sinkron_aktivitas_tracker)
                renderTrackerState()
                renderSummary()
            }
        }
    }

    // ---------------------------------------------------------------- tampilan

    private fun updateDisplayedDates() {
        val today = LocalDate.now()
        val locale = Locale.forLanguageTag("id-ID")
        val summaryFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale)
        val historyFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", locale)

        findViewById<TextView>(R.id.todayDateText)?.text = today.format(summaryFormatter)
        findViewById<TextView>(R.id.todayHistoryDateText)?.text = today.format(historyFormatter)
        findViewById<TextView>(R.id.yesterdayHistoryDateText)?.text =
            today.minusDays(1).format(historyFormatter)
    }

    /** Riwayat dibangun dari aktivitas yang benar-benar tercatat di log. */
    private fun renderHistory() {
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        bindHistoryDay(
            R.id.todayHistoryContainer,
            repo.activitiesFor(today.toString()),
            "Belum ada aktivitas hari ini"
        )
        bindHistoryDay(
            R.id.yesterdayHistoryContainer,
            repo.activitiesFor(yesterday.toString()),
            "Tidak ada aktivitas kemarin"
        )
        renderOlderHistory(yesterday)
    }

    /** Aktivitas sebelum kemarin, dikelompokkan per tanggal. */
    private fun renderOlderHistory(yesterday: LocalDate) {
        olderHistorySection.removeAllViews()
        val older = ActivityMerge.groupByDay(
            repo.allActivities().filter { it.dayKey < yesterday.toString() }
        )

        if (older.isEmpty()) {
            olderHistorySection.visibility = View.GONE
            return
        }
        olderHistorySection.visibility = View.VISIBLE

        val formatter = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Locale.forLanguageTag("id-ID"))
        for ((dayKey, items) in older) {
            olderHistorySection.addView(TextView(this).apply {
                text = runCatching { LocalDate.parse(dayKey).format(formatter) }
                    .getOrDefault(dayKey)
                textSize = 13f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@ActivitiesActivity, R.color.on_surface))
                setPadding(8, 16, 8, 8)
            })
            items.forEach { entry -> olderHistorySection.addView(activityCard(entry)) }
        }
    }

    private fun bindHistoryDay(containerId: Int, items: List<ActivityEntry>, emptyText: String) {
        val container = findViewById<LinearLayout>(containerId) ?: return
        container.removeAllViews()
        if (items.isEmpty()) {
            container.addView(TextView(this).apply {
                text = emptyText
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@ActivitiesActivity, R.color.on_surface_variant))
                setPadding(8, 12, 8, 12)
            })
            return
        }
        items.sortedByDescending { it.createdAt }.forEach { entry ->
            container.addView(activityCard(entry))
        }
    }

    /** Satu kartu aktivitas; label sumber dibaca dari awalan id `ext:`. */
    private fun activityCard(entry: ActivityEntry): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(30, 30, 30, 30)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12 }
        }

        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        titleRow.addView(TextView(this).apply {
            text = entry.type
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@ActivitiesActivity, R.color.on_surface))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        ActivityMerge.sourceLabel(entry)?.let { source ->
            titleRow.addView(TextView(this).apply {
                text = source
                textSize = 10f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(
                    ContextCompat.getColor(this@ActivitiesActivity, R.color.tag_positive_text)
                )
                setBackgroundResource(R.drawable.bg_tag_positive)
                setPadding(18, 6, 18, 6)
            })
        }
        card.addView(titleRow)

        card.addView(TextView(this).apply {
            text = "${entry.minutes} menit · ${entry.kcal} kcal" +
                if (entry.note.isBlank()) "" else " · ${entry.note}"
            textSize = 12f
            setTextColor(
                ContextCompat.getColor(this@ActivitiesActivity, R.color.on_surface_variant)
            )
            setPadding(0, 6, 0, 0)
        })
        return card
    }

    /** Daily active-minutes gauge, dihitung dari sesi yang masuk dari tracker. */
    private fun renderActiveMinutes() {
        val minutes = repo.activitiesFor(repo.todayKey()).sumOf { it.minutes }
        val goal = 60
        findViewById<TextView>(R.id.tvActiveMinutes)?.text = minutes.toString()
        findViewById<android.widget.ProgressBar>(R.id.pbActiveMinutes)?.progress =
            ((minutes.toDouble() / goal) * 100).toInt().coerceIn(0, 100)
        findViewById<TextView>(R.id.tvActiveHint)?.text = when {
            minutes <= 0 -> "Belum ada sesi olahraga hari ini"
            minutes >= goal -> "Target harian tercapai, kerja bagus!"
            else -> "Sisa ${goal - minutes} menit lagi untuk target harian"
        }
    }

    /** Kartu langkah: angka dari Health Connect dibandingkan target 5.000. */
    private fun renderSteps() {
        val goal = HealthConnectBridge.DAILY_STEP_GOAL
        val steps = IntegrationStore.stepsFor(this, repo.todayKey()) ?: 0
        findViewById<TextView>(R.id.tvTodaySteps)?.text = thousands(steps)
        findViewById<TextView>(R.id.tvStepsGoal)?.text =
            getString(R.string.s_target_kcal, thousands(goal))
        findViewById<android.widget.ProgressBar>(R.id.pbSteps)?.progress =
            ((steps.toDouble() / goal) * 100).toInt().coerceIn(0, 100)
        findViewById<TextView>(R.id.tvStepsHint)?.text = when {
            steps <= 0 -> "Belum ada data langkah hari ini"
            steps >= goal -> "Target hari ini tercapai"
            else -> "Kurang ${thousands(goal - steps)} langkah lagi (${(steps * 100 / goal)}%)"
        }
    }

    /** Ringkasan angka hari ini, semuanya dari aktivitas tracker. */
    private fun renderSummary() {
        renderActiveMinutes()
        renderSteps()
        renderHistory()

        val today = repo.totals(repo.todayKey())
        // Satu sumber angka dengan Beranda: Health Connect dulu, catatan lokal sebagai cadangan.
        val burned = com.example.nutridietapp.data.integrations.Burn.today(this, repo, today)
        val burnGoal = ((com.example.nutridietapp.data.NutritionMath
            .tdee(repo.loadProfile()) * 0.15) / 50).roundToInt() * 50
        val pct = if (burnGoal <= 0) 0
        else ((burned.kcal.toFloat() / burnGoal) * 100).roundToInt().coerceIn(0, 100)

        findViewById<CircularProgressIndicator>(R.id.actRing)?.apply {
            max = 100
            progress = pct
        }
        findViewById<TextView>(R.id.tvActRingPct)?.text = "$pct%"
        findViewById<TextView>(R.id.tvActRingCaption)?.text =
            (if (burned.estimated) "≈ " else "") +
                "${thousands(burned.kcal)} / ${thousands(burnGoal)} kcal"
        findViewById<TextView>(R.id.tvActMinutes)?.text =
            repo.activitiesFor(repo.todayKey()).sumOf { it.minutes }.toString()
        findViewById<TextView>(R.id.tvActKcal)?.text =
            (if (burned.estimated) "≈ " else "") + thousands(burned.kcal)
        findViewById<TextView>(R.id.tvActiveHint)?.let { hint ->
            hint.text = when {
                burned.estimated -> getString(R.string.home_burn_estimated)
                burned.kcal == 0 -> getString(R.string.home_burn_hint)
                else -> hint.text
            }
        }

        // Banner "Wawasan": sebelumnya tulisannya statis ("membakar 28% …") sehingga
        // angkanya tidak pernah berubah. Sekarang dihitung dari data hari ini, dan
        // bannernya disembunyikan kalau belum ada yang bisa dikatakan.
        val burnedKcal = burned.kcal
        val eatenKcal = today.kcalIn
        val banner = findViewById<View>(R.id.insightBanner)
        val insightLine = findViewById<TextView>(R.id.tvInsightLine)
        when {
            burnedKcal > 0 && eatenKcal > 0 -> {
                val pctBurn = ((burnedKcal.toDouble() / eatenKcal) * 100).roundToInt()
                insightLine?.text = getString(R.string.s_aktivitas_membakar_persen, pctBurn)
                banner?.visibility = View.VISIBLE
            }
            else -> {
                insightLine?.text = getString(R.string.s_aktivitas_tracker_kosong)
                banner?.visibility = if (burnedKcal > 0) View.VISIBLE else View.GONE
            }
        }
    }

    private fun thousands(v: Int): String = String.format(Locale.US, "%,d", v).replace(',', '.')
}
