package com.example.nutridietapp

import android.os.Bundle
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import com.example.nutridietapp.data.DayRollover
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.WaterPlan
import com.example.nutridietapp.data.api.ApiConfig
import com.example.nutridietapp.data.api.SyncQueue
import com.example.nutridietapp.data.integrations.IntegrationStore
import com.example.nutridietapp.data.integrations.IntegrationSync
import com.example.nutridietapp.data.NutritionMath
import com.example.nutridietapp.data.UserProfile
import com.google.android.material.progressindicator.CircularProgressIndicator
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : BaseActivity() {

    /** Sudah pernah diminta izin Health Connect pada sesi ini (jangan menagih terus). */
    private var hcPermissionPrompt = false
    private var hcPermissionPending = false

    private val hcPermissions = registerForActivityResult(
        com.example.nutridietapp.data.integrations.HealthConnectBridge.permissionContract()
    ) { granted ->
        hcPermissionPending = false
        if (granted.isNotEmpty()) {
            IntegrationSync.syncInBackground(this) { runOnUiThread { render() } }
        }
    }

    private lateinit var repo: LogRepository
    private lateinit var profile: UserProfile

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Jaring pengaman terakhir: akun yang emailnya belum diverifikasi tidak boleh
        // melihat Beranda, walaupun layar ini dibuka lewat jalur lain.
        if (com.example.nutridietapp.data.api.ApiConfig.isPendingVerification(this)) {
            com.example.nutridietapp.data.api.ApiConfig.clearSession(this)
            com.example.nutridietapp.data.api.ApiConfig.setPendingVerification(this, false)
            startActivity(
                android.content.Intent(this, LoginActivity::class.java).apply {
                    addFlags(
                        android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                            android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK
                    )
                }
            )
            finish()
            return
        }

        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        TabNavigation.setup(this, R.id.nav_home)
        setupPullToRefresh()

        repo = LogRepository.get(this)
        findViewById<android.view.View>(R.id.tvDetailLink)?.setOnClickListener {
            startActivity(android.content.Intent(this, HistoryActivity::class.java))
        }
        // Tiga sesi minum: menandai sesi langsung menambah porsi sesi itu (total = target).
        val waterButtons = listOf(
            findViewById<Button>(R.id.btnWaterSession0),
            findViewById<Button>(R.id.btnWaterSession1),
            findViewById<Button>(R.id.btnWaterSession2)
        )
        waterButtons.forEachIndexed { index, button ->
            button.setOnClickListener {
                val profile = repo.loadProfile()
                val sessions = WaterPlan.sessions(profile.waterGoalMl)
                val done = index in repo.waterSessions(repo.todayKey())
                val total = repo.setWaterSession(
                    repo.todayKey(), index, !done, WaterPlan.amounts(profile.waterGoalMl)
                )
                render()
                val session = sessions[index]
                val message = if (done) {
                    "Sesi ${session.label} dibatalkan (-${thousands(session.ml)} ml)"
                } else {
                    "Sesi ${session.label} selesai: ${thousands(session.ml)} ml"
                }
                Notify.toast(this, message)
            }
        }

        // Pengingat air 3x sehari dinyalakan sekali secara otomatis (kalau izin
        // notifikasi ada), agar pengguna tidak bergantung pada ingatan sendiri.
        val reminders = com.example.nutridietapp.reminders.Reminders
        val canNotify = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU ||
            androidx.core.content.ContextCompat.checkSelfPermission(
                this, android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (canNotify && !reminders.hasBeenConfigured(this, reminders.KEY_WATER)) {
            reminders.setEnabled(this, reminders.KEY_WATER, true)
        }

        // Akun yang belum mengisi data diri TIDAK boleh memakai Beranda: target kalori
        // hanya bisa dihitung dari data itu. Dulu tombol kembali di layar survei bisa
        // melewati langkah ini, jadi sekarang Beranda menolak menampilkannya.
        if (!repo.loadProfile().onboarded) {
            startActivity(
                android.content.Intent(this, OnboardingActivity::class.java).apply {
                    addFlags(
                        android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                            android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK
                    )
                }
            )
            finish()
            return
        }
    }

    private val dayRollover by lazy { DayRollover(repo) { render() } }

    /**
     * Tarik ke bawah saat sudah di puncak = muat ulang.
     *
     * Dipasang dari kode supaya layout tab tidak perlu diubah dan tetap kompatibel
     * dengan pembungkus yang sama di layar lain.
     */
    private fun setupPullToRefresh() {
        TabNavigation.installPullToRefresh(this) { reloadData() }
    }

    /** Menyegarkan angka dari penyimpanan lokal, lalu menyinkronkan ke server. */
    private fun reloadData() {
        render()
        syncInBackground()
        // Sinkronisasi berjalan di thread lain; render sekali lagi setelah selesai
        // supaya angka dari server ikut tampil tanpa perlu membuka ulang layar.
        main.postDelayed({
            if (!isFinishing) {
                render()
                Notify.toast(this, getString(R.string.reload_done))
            }
        }, 1300)
    }

    override fun onResume() {
        super.onResume()
        // Token bisa dicabut dari perangkat lain atau kedaluwarsa. Kalau itu terjadi,
        // layar ini tidak boleh terus menampilkan data basi.
        if (!ApiConfig.hasAccess(this)) {
            startActivity(android.content.Intent(this, LoginActivity::class.java))
            finish()
            return
        }
        // Ketuk kartu kalori untuk melihat catatan hari ini (dan menghapus yang salah masuk).
        findViewById<android.view.View>(R.id.cardNutrition)?.setOnClickListener {
            startActivity(android.content.Intent(this, TodayLogActivity::class.java))
        }

        findViewById<android.view.View>(R.id.cardCommunity)?.setOnClickListener {
            startActivity(android.content.Intent(this, CommunityActivity::class.java))
        }

        // "Lihat Semua" di Makanan Terakhir: membuka catatan hari ini (tempat semua
        // makanan yang tercatat bisa dilihat dan dihapus kalau salah masuk).
        findViewById<android.view.View>(R.id.tvSeeAll)?.setOnClickListener {
            startActivity(android.content.Intent(this, TodayLogActivity::class.java))
        }
        // Kartu 7 hari terakhir membuka grafik anak tangga + capaian.
        findViewById<android.view.View>(R.id.cardWeekly)?.setOnClickListener {
            startActivity(android.content.Intent(this, AchievementsActivity::class.java))
        }

        setupHighlights()
        TabNavigation.selectCurrentTab(this, R.id.nav_home)
        render()
        syncInBackground()
        dayRollover.start()
    }

    override fun onPause() {
        super.onPause()
        dayRollover.stop()
        highlightAutoScroll?.let { main.removeCallbacks(it) }
        highlightAutoScroll = null
    }

    // ------------------------------------------------------------- banner geser

    private var highlightAdapter: HighlightAdapter? = null
    private var highlightSnap: androidx.recyclerview.widget.PagerSnapHelper? = null
    private var highlightAutoScroll: Runnable? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * Banner di atas kartu kalori: beberapa kartu pendek yang bisa digeser.
     *
     * Isinya diambil dari data pengguna sendiri (lihat [Highlights]), dan bergeser
     * otomatis pelan-pelan supaya terlihat hidup tanpa mengganggu.
     */
    private fun setupHighlights() {
        val list = findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.rvHighlights)
            ?: return
        val adapter = HighlightAdapter { openHighlightTarget(it.title) }
        list.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(
            this, androidx.recyclerview.widget.LinearLayoutManager.HORIZONTAL, false
        )
        list.adapter = adapter
        // Satu helper untuk satu RecyclerView: memanggil attach dua kali membuat
        // RecyclerView melempar IllegalStateException "OnFlingListener already set"
        // (pernah terjadi saat layar dipulihkan setelah aplikasi ditutup paksa).
        if (list.onFlingListener == null) {
            if (highlightSnap == null) highlightSnap = androidx.recyclerview.widget.PagerSnapHelper()
            highlightSnap?.attachToRecyclerView(list)
        }
        highlightAdapter = adapter
    }

    /** Mengetuk kartu membawa ke layar yang relevan. */
    private fun openHighlightTarget(title: String) {
        val destination = when (title) {
            getString(R.string.banner_water), getString(R.string.banner_steps),
            getString(R.string.banner_steps_off) -> ActivitiesActivity::class.java
            getString(R.string.banner_program) -> InsightsActivity::class.java
            else -> null
        } ?: return
        startActivity(android.content.Intent(this, destination))
    }

    private fun renderHighlights() {
        val list = findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.rvHighlights)
            ?: return
        val items = Highlights.build(this, repo, profile)
        highlightAdapter?.submit(items)
        renderDots(items.size)

        // Geser otomatis tiap 6 detik, hanya saat layar terlihat.
        highlightAutoScroll?.let { main.removeCallbacks(it) }
        highlightAutoScroll = object : Runnable {
            override fun run() {
                val count = list.adapter?.itemCount ?: 0
                if (count > 1) {
                    val current = (list.layoutManager as? androidx.recyclerview.widget.LinearLayoutManager)
                        ?.findFirstVisibleItemPosition() ?: 0
                    val next = (current + 1) % count
                    list.smoothScrollToPosition(next)
                }
                main.postDelayed(this, 6000)
            }
        }.also { main.postDelayed(it, 6000) }
    }

    // ------------------------------------------------------- catat cepat & capaian

    /**
     * Chip "Catat lagi": makanan yang paling sering dicatat, satu ketuk langsung masuk.
     * Nilainya sama dengan catatan terakhir, jadi tidak perlu memilih satuan lagi.
     */
    private fun renderFavorites() {
        val box = findViewById<android.view.View>(R.id.boxFavorites) ?: return
        val row = findViewById<android.widget.LinearLayout>(R.id.rowFavorites) ?: return
        val items = com.example.nutridietapp.data.Favorites.top(this, repo)
        row.removeAllViews()
        box.visibility = if (items.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
        if (items.isEmpty()) return

        items.forEach { quick ->
            val card = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding(dp(14), dp(10), dp(14), dp(10))
                isClickable = true
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) }
                setOnClickListener {
                    val copy = com.example.nutridietapp.data.Favorites.copyForToday(quick.entry, repo)
                    Thread {
                        com.example.nutridietapp.data.api.SyncQueue.pushFood(this@MainActivity, copy)
                    }.apply { isDaemon = true }.start()
                    Notify.toast(this@MainActivity, getString(R.string.quick_add_done, copy.name))
                    render()
                }
            }

            // Nama besar + rincian gizi. Tanpa ikon/gambar/emoji: ruangnya dipakai
            // untuk angka yang benar-benar dibaca saat mencatat ulang.
            card.addView(android.widget.TextView(this).apply {
                text = quick.entry.name
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.on_surface))
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                maxWidth = dp(210)
            })
            card.addView(android.widget.TextView(this).apply {
                text = getString(
                    R.string.food_row_macros_simple,
                    quick.entry.kcal,
                    oneDecimal(quick.entry.proteinG),
                    oneDecimal(quick.entry.carbsG),
                    oneDecimal(quick.entry.fatG)
                )
                textSize = 12f
                setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.on_surface_variant))
            })

            row.addView(card)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun oneDecimal(value: Double): String = Fmt.one(value)

    /**
     * Tiga cincin target: kalori, air, langkah. Angkanya diambil dari render yang sama
     * dengan kartu lain, jadi selalu konsisten.
     */
    private fun renderRings(target: com.example.nutridietapp.data.MacroTargets, today: com.example.nutridietapp.data.DayTotals) {
        val kcalPct = if (target.kcal > 0) (today.kcalIn * 100 / target.kcal) else 0
        val waterPct = if (profile.waterGoalMl > 0) (today.waterMl * 100 / profile.waterGoalMl) else 0
        val steps = com.example.nutridietapp.data.integrations.IntegrationStore.stepsFor(this, repo.todayKey())
        val stepGoal = com.example.nutridietapp.data.integrations.HealthConnectBridge.DAILY_STEP_GOAL
        val stepPct = if (steps != null) (steps * 100 / stepGoal) else 0

        ring(R.id.ringKcal, kcalPct.coerceIn(0, 100))
        ring(R.id.ringWater, waterPct.coerceIn(0, 100))
        ring(R.id.ringSteps, stepPct.coerceIn(0, 100))

        setText(R.id.tvRingKcal, "$kcalPct%")
        setText(R.id.tvRingWater, "$waterPct%")
        setText(R.id.tvRingSteps, if (steps == null) "—" else "$stepPct%")
    }

    /**
     * Kalori terbakar hari ini.
     *
     * Health Connect adalah sumber utama: angka "kalori aktif" di sana sudah dihitung
     * perangkat/jam tangan. Catatan aktivitas lokal hanya dipakai kalau Health Connect
     * belum memberi angka, supaya tidak dihitung dua kali.
     */
    private fun burnedToday(today: com.example.nutridietapp.data.DayTotals): Int =
        com.example.nutridietapp.data.integrations.Burn.today(this, repo, today).kcal

    private fun ring(id: Int, percent: Int) {
        val view = findViewById<com.google.android.material.progressindicator.CircularProgressIndicator>(id)
        view?.setProgressCompat(percent, true)
    }

    /** Grafik 7 hari; mengetuk kartu membuka daftar capaian. */
    private fun renderWeekChart() {
        val chart = findViewById<WeekChartView>(R.id.weekChart) ?: return
        val days = repo.lastNDays(7)
        chart.setData(days.map { it.kcalIn }, com.example.nutridietapp.data.NutritionMath.calorieTarget(profile))

        val loggedDays = days.filter { it.kcalIn > 0 }
        val average = if (loggedDays.isEmpty()) 0 else loggedDays.sumOf { it.kcalIn } / loggedDays.size
        setText(R.id.tvWeekHint, getString(R.string.week_hint, thousands(average)))

        findViewById<android.view.View>(R.id.cardWeekly)?.setOnClickListener {
            startActivity(android.content.Intent(this, AchievementsActivity::class.java))
        }
    }

    /** Titik penanda posisi banner. */
    private fun renderDots(count: Int) {
        val dots = findViewById<android.widget.LinearLayout>(R.id.highlightDots) ?: return
        dots.removeAllViews()
        if (count <= 1) return
        repeat(count) { index ->
            val dot = android.view.View(this)
            val size = (6 * resources.displayMetrics.density).toInt()
            val params = android.widget.LinearLayout.LayoutParams(size, size)
            params.marginStart = (4 * resources.displayMetrics.density).toInt()
            params.marginEnd = (4 * resources.displayMetrics.density).toInt()
            dot.layoutParams = params
            dot.setBackgroundResource(
                if (index == 0) R.drawable.bg_dot_active else R.drawable.bg_dot_inactive
            )
            dots.addView(dot)
        }
    }

    /** One render pass: read the log, derive every number, write it to the layout. */
    /**
     * Kalau Health Connect sudah tersambung tetapi ada izin baca yang belum diberikan
     * (mis. izin total kalori yang baru ditambahkan), layar izin sistem dibuka sekali
     * supaya pengguna tidak perlu mencari sendiri dan angka kalori terbakar tidak
     * selamanya 0.
     */
    private fun askMissingHealthPermissions() {
        if (hcPermissionPrompt || hcPermissionPending) return
        if (!IntegrationStore.isConnected(this, com.example.nutridietapp.data.integrations.Provider.HEALTH_CONNECT)) return
        hcPermissionPrompt = true

        Thread {
            val client = com.example.nutridietapp.data.integrations.HealthConnectBridge.client(this)
                ?: return@Thread
            val granted = runCatching {
                kotlinx.coroutines.runBlocking {
                    com.example.nutridietapp.data.integrations.HealthConnectBridge
                        .grantedPermissions(client)
                }
            }.getOrNull() ?: return@Thread
            val missing = com.example.nutridietapp.data.integrations.HealthConnectBridge
                .readPermissions - granted
            if (missing.isEmpty()) return@Thread

            runOnUiThread {
                hcPermissionPending = true
                runCatching { hcPermissions.launch(missing) }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun render() {
        profile = repo.loadProfile()
        val target = NutritionMath.macroTargets(profile)
        val today = repo.totals(repo.todayKey())

        // Greeting + date
        val hour = LocalTime.now().hour
        val salutation = when {
            hour < 11 -> getString(R.string.greet_morning)
            hour < 15 -> getString(R.string.greet_noon)
            hour < 19 -> getString(R.string.greet_afternoon)
            else -> getString(R.string.greet_evening)
        }
        val firstName = profile.name.trim().substringBefore(' ')
        // Nama bawaan ("Pengguna Nutridiet") bukan nama orang: jangan disapa dengan itu.
        val placeholder = firstName.isBlank() ||
            firstName.equals("Pengguna", ignoreCase = true) ||
            firstName.equals("User", ignoreCase = true)
        setText(R.id.tvGreeting, if (placeholder) salutation else "$salutation, $firstName!")
        // Small icon next to the greeting reflects the time of day.
        findViewById<android.widget.ImageView>(R.id.ivDayPart)?.setImageResource(
            when {
                hour < 11 -> R.drawable.ic_day_sun
                hour < 15 -> R.drawable.ic_day_sun
                hour < 19 -> R.drawable.ic_day_sun
                else -> R.drawable.ic_night_moon
            }
        )
        setText(
            R.id.tvToday,
            LocalDate.now().format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()))
        )

        // Calories in vs target
        setText(R.id.tvHeroKcal, thousands(today.kcalIn))
        setText(R.id.tvRingTarget, getString(R.string.home_of_target, thousands(target.kcal)))
        findViewById<CircularProgressIndicator>(R.id.ringView).apply {
            max = 100
            progress = pct(today.kcalIn, target.kcal)
        }

        val burned = burnedToday(today)
        val remaining = target.kcal - today.kcalIn + burned
        setText(
            R.id.tvRemaining,
            if (remaining >= 0) getString(R.string.home_remaining, thousands(remaining))
            else getString(R.string.home_over, thousands(-remaining))
        )

        // Dibaca sekali per render: sebelumnya daftar makanan/aktivitas hari ini diambil
        // ulang di tiga tempat berbeda (cincin, chip langkah, kartu "Catat lagi").
        val todayKey = repo.todayKey()
        val foodsToday = repo.foodsFor(todayKey)
        val minutesToday = repo.activitiesFor(todayKey).sumOf { it.minutes }

        renderRecentFoods(foodsToday)
        renderMotivation(target, today, burned)

        // The steps chip used to show a hardcoded 6.420. It now shows the real step
        // count from Health Connect when a provider is connected, and falls back to the
        // active minutes actually logged today so the card never lies.
        findViewById<android.widget.TextView>(R.id.tvSteps)?.let { steps ->
            val fromHealth = IntegrationStore.stepsFor(this, todayKey)
            if (fromHealth != null) {
                steps.text = thousands(fromHealth)
                setText(R.id.tvStepsLabel, getString(R.string.home_steps_label))
            } else {
                steps.text = minutesToday.toString()
                setText(R.id.tvStepsLabel, getString(R.string.home_minutes_label))
            }
        }

        renderSyncState()
        renderHighlights()
        renderRings(target, today)
        renderWeekChart()
        renderFavorites()

        // Macro rows
        setText(R.id.tvProtein, "${today.proteinG.roundToInt()} / ${target.proteinG}g")
        setText(R.id.tvCarbs, "${today.carbsG.roundToInt()} / ${target.carbsG}g")
        setText(R.id.tvFat, "${today.fatG.roundToInt()} / ${target.fatG}g")
        findViewById<ProgressBar>(R.id.pbProtein).progress =
            pct(today.proteinG, target.proteinG.toDouble())
        findViewById<ProgressBar>(R.id.pbCarbs).progress =
            pct(today.carbsG, target.carbsG.toDouble())
        findViewById<ProgressBar>(R.id.pbFat).progress =
            pct(today.fatG, target.fatG.toDouble())

        // Hydration: 3 sesi tetap, bukan tambah per gelas
        setText(R.id.tvWater, thousands(today.waterMl))
        setText(R.id.tvWaterUnit, "/ ${thousands(profile.waterGoalMl)} ml")
        setText(R.id.tvWaterPct, "${pct(today.waterMl, profile.waterGoalMl)}%")

        val waterSessions = WaterPlan.sessions(profile.waterGoalMl)
        val doneSessions = repo.waterSessions(repo.todayKey())
        setText(
            R.id.tvWaterSessions,
            if (doneSessions.size == waterSessions.size) {
                getString(R.string.home_water_done)
            } else {
                getString(R.string.home_water_progress, doneSessions.size, waterSessions.size,
                    thousands(waterSessions.first().ml))
            }
        )
        listOf(R.id.btnWaterSession0, R.id.btnWaterSession1, R.id.btnWaterSession2)
            .forEachIndexed { index, id ->
                val button = findViewById<Button>(id)
                val session = waterSessions[index]
                UiUtils.styleChip(button, index in doneSessions)
                button.text = if (index in doneSessions) {
                    "✓ ${session.time}"
                } else {
                    session.time
                }
            }

        // Energy out
        val estimated = com.example.nutridietapp.data.integrations.IntegrationStore
            .isActiveKcalEstimated(this, repo.todayKey())
        setText(R.id.tvBurned, (if (estimated) "≈ " else "") + thousands(burned))

        // Kalau Health Connect tersambung tetapi tidak mengirim kalori aktif (misalnya
        // jam tangan hanya menulis langkah), lebih baik diberi tahu daripada menampilkan 0.
        val hint = findViewById<android.widget.TextView>(R.id.tvBurnedHint)
        hint?.let {
            val connected = com.example.nutridietapp.data.integrations.IntegrationStore
                .isConnected(this, com.example.nutridietapp.data.integrations.Provider.HEALTH_CONNECT)
            if (connected && burned == 0) {
                it.visibility = android.view.View.VISIBLE
                it.text = getString(R.string.home_burn_hint)
            } else if (connected && estimated) {
                it.visibility = android.view.View.VISIBLE
                it.text = getString(R.string.home_burn_estimated)
            } else {
                it.visibility = android.view.View.GONE
            }
        }
    }

    /**
     * Satu kalimat motivasi yang benar-benar dihitung dari catatan hari ini, bukan
     * kalimat umum yang bisa berlaku untuk siapa saja.
     *
     * Urutannya sengaja: kekurangan yang paling mendesak lebih dulu (belum mencatat,
     * protein, air, kalori lewat target), baru pencapaian (rentetan hari).
     */
    private fun renderMotivation(
        target: com.example.nutridietapp.data.MacroTargets,
        today: com.example.nutridietapp.data.DayTotals,
        burned: Int
    ) {
        val text = findViewById<TextView>(R.id.tvMotivation) ?: return
        val action = findViewById<Button>(R.id.btnMotivationAction) ?: return

        val remaining = target.kcal - today.kcalIn + burned
        val proteinLeft = (target.proteinG - today.proteinG).roundToInt()
        val waterPct = pct(today.waterMl, profile.waterGoalMl)
        val streak = repo.streakDays()

        when {
            !today.hasAnyEntry() -> {
                text.text = getString(R.string.home_motiv_none)
                action.setText(R.string.home_motiv_action_log)
                action.setOnClickListener {
                    startActivity(android.content.Intent(this, FoodsActivity::class.java))
                }
            }

            proteinLeft > 25 -> {
                text.text = getString(R.string.home_motiv_protein, thousands(proteinLeft))
                action.setText(R.string.home_motiv_action_log)
                action.setOnClickListener {
                    startActivity(android.content.Intent(this, FoodsActivity::class.java))
                }
            }

            waterPct < 60 -> {
                text.text = getString(R.string.home_motiv_water, waterPct)
                action.setText(R.string.home_motiv_action_water)
                action.setOnClickListener { scrollToWaterCard() }
            }

            remaining < 0 -> {
                text.text = getString(R.string.home_motiv_over, thousands(-remaining))
                action.setText(R.string.home_motiv_action_steps)
                action.setOnClickListener {
                    startActivity(android.content.Intent(this, ActivitiesActivity::class.java))
                }
            }

            streak >= 3 -> {
                text.text = getString(R.string.home_motiv_streak, streak)
                action.setText(R.string.home_motiv_action_detail)
                action.setOnClickListener {
                    startActivity(android.content.Intent(this, AchievementsActivity::class.java))
                }
            }

            else -> {
                text.text = getString(R.string.home_motiv_left, thousands(remaining))
                action.setText(R.string.home_motiv_action_detail)
                action.setOnClickListener {
                    startActivity(android.content.Intent(this, HistoryActivity::class.java))
                }
            }
        }
    }

    /** Menggulir Beranda ke kartu hidrasi (tombol sesi minum). */
    private fun scrollToWaterCard() {
        val scroll = findViewById<androidx.core.widget.NestedScrollView>(R.id.tabContent) ?: return
        val target = findViewById<Button>(R.id.btnWaterSession0) ?: return
        // Koordinat tombol diterjemahkan ke koordinat isi scroll, lalu digulir dengan
        // sisa ruang di atasnya supaya kartu tidak menempel ke tepi atas.
        val rect = android.graphics.Rect()
        runCatching { scroll.offsetDescendantRectToMyCoords(target, rect) }
            .onSuccess { scroll.smoothScrollTo(0, (rect.top - dp(80)).coerceAtLeast(0)) }
    }

    private fun setText(id: Int, value: String) {
        findViewById<TextView>(id)?.text = value
    }

    /** Percentage clamped to 0..100, safe when the goal is zero. */
    private fun pct(value: Number, goal: Number): Int {
        val g = goal.toDouble()
        if (g <= 0.0) return 0
        return ((value.toDouble() / g) * 100).roundToInt().coerceIn(0, 100)
    }

    /**
     * The two "Makanan Terakhir" cards used to show sample text from the XML
     * ("Oatmeal with berries"). They now mirror what is actually logged for today.
     */
    private fun renderRecentFoods(foodsToday: List<com.example.nutridietapp.data.FoodEntry>) {
        val recent = foodsToday.sortedByDescending { it.id }.take(2)
        val card1 = findViewById<android.view.View>(R.id.recentCard1)
        val card2 = findViewById<android.view.View>(R.id.recentCard2)

        if (recent.isEmpty()) {
            card1.visibility = android.view.View.GONE
            card2.visibility = android.view.View.GONE
            return
        }

        fun bind(card: android.view.View, entry: com.example.nutridietapp.data.FoodEntry?) {
            if (entry == null) {
                card.visibility = android.view.View.GONE
                return
            }
            card.visibility = android.view.View.VISIBLE
            val ids = if (card.id == R.id.recentCard1) {
                intArrayOf(R.id.recent1Meal, R.id.recent1Name, R.id.recent1Macro, R.id.recent1Kcal)
            } else {
                intArrayOf(R.id.recent2Meal, R.id.recent2Name, R.id.recent2Macro, R.id.recent2Kcal)
            }
            // Menampilkan jumlah + satuan asli (mis. "1,5 piring · 300 g") supaya
            // angka kalori bisa ditelusuri, bukan sekadar "1 porsi".
            val amount = entry.unitLabel?.let { unit ->
                val qty = if (entry.quantity % 1.0 == 0.0) entry.quantity.toInt().toString()
                else String.format(java.util.Locale.US, "%.1f", entry.quantity).replace('.', ',')
                val grams = entry.grams?.let { g ->
                    val gt = if (g % 1.0 == 0.0) g.toInt().toString()
                    else String.format(java.util.Locale.US, "%.1f", g).replace('.', ',')
                    " · $gt g"
                }.orEmpty()
                "$qty $unit$grams"
            } ?: "${entry.portions.toInt()} porsi"
            card.findViewById<android.widget.TextView>(ids[0]).text = "${entry.meal} • $amount"
            card.findViewById<android.widget.TextView>(ids[1]).text = entry.name
            card.findViewById<android.widget.TextView>(ids[2]).text = getString(
                R.string.home_recent_macros,
                entry.carbsG.roundToInt(),
                entry.proteinG.roundToInt(),
                entry.fatG.roundToInt()
            )
            card.findViewById<android.widget.TextView>(ids[3]).text = entry.kcal.toString()
        }

        bind(card1, recent.getOrNull(0))
        bind(card2, recent.getOrNull(1))
    }

    /**
     * Pushes anything the user logged while offline. Deliberately silent: the user never
     * sees sync wording, and a failure just means the entry waits for the next opening.
     */
    private fun syncInBackground() {
        // Backend queue (kalau pengguna sudah masuk akun) - tidak berhubungan dengan
        // integrasi kesehatan.
        if (ApiConfig.isSignedIn(this)) {
            Thread { SyncQueue.flush(this) }.start()
            // Status langganan disegarkan di sini juga: bingkai avatar dan tanda
            // premium di chat membaca salinan lokal, jadi harus ikut terbarui.
            com.example.nutridietapp.data.PremiumStore.refresh(this)
        }
        // Health Connect / Strava: tarik data baru kalau sinkron otomatis menyala.
        if (IntegrationStore.autoSync(this) && IntegrationStore.hasAnyConnection(this)) {
            IntegrationSync.syncInBackground(this) { runOnUiThread { render() } }
            askMissingHealthPermissions()
        }
    }

    private fun thousands(v: Int): String = Fmt.thousands(v)

    /**
     * Menampilkan berapa catatan yang masih menunggu dikirim. Sebelumnya pengiriman yang
     * gagal tidak terlihat sama sekali, jadi pengguna mengira catatannya sudah tersimpan
     * di server padahal masih di antrean perangkat.
     */
    private fun renderSyncState() {
        val view = findViewById<TextView>(R.id.tvSyncState) ?: return
        val pending = if (ApiConfig.isSignedIn(this)) SyncQueue.pendingCount(this) else 0
        if (pending > 0) {
            view.visibility = android.view.View.VISIBLE
            view.text = getString(R.string.sync_pending, pending)
        } else {
            view.visibility = android.view.View.GONE
        }
    }
}
