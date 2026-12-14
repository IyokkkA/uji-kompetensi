package com.example.nutridietapp

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.nutridietapp.data.ActivityLevel
import com.example.nutridietapp.data.Goal
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.NutritionPdfReport
import com.example.nutridietapp.data.PremiumStore
import com.example.nutridietapp.data.NutritionMath
import com.example.nutridietapp.data.Sex
import com.example.nutridietapp.data.UserProfile
import com.example.nutridietapp.data.api.ApiConfig
import com.example.nutridietapp.data.api.NutridietApi
import com.example.nutridietapp.data.integrations.IntegrationStore
import com.example.nutridietapp.data.integrations.Provider
import com.example.nutridietapp.reminders.Reminders
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Profile is now the single place for account data, body metrics and every setting.
 * The separate Settings screen was removed: its sections live at the bottom of this page.
 */
class ProfileActivity : BaseActivity() {

    private var exporting = false

    private lateinit var repo: LogRepository
    private lateinit var profile: UserProfile

    // --- editable settings widgets
    private lateinit var tvThemeValue: TextView

    /** ImageView foto di kartu Edit Profil yang sedang terbuka (null kalau tertutup). */
    private var sheetAvatarTarget: android.widget.ImageView? = null

    /** Reminder switch that is waiting for the POST_NOTIFICATIONS answer. */
    private var pendingReminderKey: String? = null

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val key = pendingReminderKey
            pendingReminderKey = null
            if (key == null) return@registerForActivityResult
            if (granted) {
                Reminders.setEnabled(this, key, true)
                switchFor(key)?.isChecked = true
                toast("Pengingat aktif")
            } else {
                switchFor(key)?.isChecked = false
                Reminders.setEnabled(this, key, false)
                toast("Izin notifikasi ditolak — pengingat tidak bisa berbunyi")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Data kesehatan dan pesan pribadi tidak boleh ikut terekam screenshot atau
        // screen recorder aplikasi lain.
        window.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE
        )
        enableEdgeToEdge()
        setContentView(R.layout.activity_profile)

        repo = LogRepository.get(this)
        profile = repo.loadProfile()

        TabNavigation.setup(this, R.id.nav_profile)
        // Tarik ke bawah di puncak = bangun ulang layar (data akun & salinan lokal).
        TabNavigation.installPullToRefresh(this) { recreate() }

        tvThemeValue = findViewById(R.id.tvThemeValue)

        wireReminders()
        wireAppearance()
        // Baris "Bahasa" tidak pernah terpasang karena pemanggilan ini tertinggal:
        // diketuk pun tidak ada reaksi. Sekarang dipasang bersama pengaturan lain.
        wireServer()
        wireData()
        wireIntegrations()




        // Identity actions
        findViewById<ImageButton>(R.id.btnEditProfile).setOnClickListener { showEditProfileSheet() }
        findViewById<android.view.View>(R.id.avatarContainer)?.setOnClickListener { pickAvatar() }
        findViewById<android.view.View>(R.id.rowEditBody)?.setOnClickListener { openBodyEditor() }
        findViewById<android.view.View>(R.id.rowProgram)?.setOnClickListener {
            startActivity(Intent(this, ProgramPlanActivity::class.java))
        }
        findViewById<TextView>(R.id.tvProgramHint)?.text = if (profile.onboarded) {
            val plan = com.example.nutridietapp.data.ProgramPlanner.build(profile)
            "Target ${plan.calories} kcal · ${plan.trainingDays} hari latihan/minggu"
        } else {
            "Belum diisi - lengkapi data untuk jadwal otomatis"
        }
        findViewById<Button>(R.id.btnChangeGoal).setOnClickListener { openBodyEditor() }
        findViewById<android.view.View>(R.id.rowCommunity)?.setOnClickListener {
            startActivity(android.content.Intent(this, CommunityActivity::class.java))
        }
        findViewById<android.view.View>(R.id.rowPremium)?.setOnClickListener {
            startActivity(android.content.Intent(this, PremiumActivity::class.java))
        }
        findViewById<android.view.View>(R.id.rowCoach)?.setOnClickListener {
            startActivity(android.content.Intent(this, CoachActivity::class.java))
        }

        findViewById<android.view.View>(R.id.rowAppLock)?.setOnClickListener {
            startActivity(android.content.Intent(this, LockSetupActivity::class.java))
        }
        findViewById<android.view.View>(R.id.rowMacroTargets)?.setOnClickListener {
            openBodyEditor()
        }

    }

    override fun onResume() {
        super.onResume()
        if (!ApiConfig.hasAccess(this)) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }
        profile = repo.loadProfile()
        TabNavigation.selectCurrentTab(this, R.id.nav_profile)
        renderIdentity()
        renderAvatar()
        refreshAccountFromServer()
        renderWeightLog()
        renderDerivedNumbers()
        renderIntegrations()
        renderAppLock()
        applyPremiumLook()
    }

    /**
     * Tanda langganan pada kartu identitas: cincin emas pada avatar dan chip PREMIUM
     * di samping nama. Salinan lokal dipakai lebih dulu supaya tidak ada kedipan saat
     * layar dibuka, lalu disegarkan dari server supaya perubahan paket ikut terlihat.
     */
    private fun applyPremiumLook() {
        val premium = com.example.nutridietapp.data.PremiumStore.isPremium(this)
        findViewById<android.view.View>(R.id.avatarContainer)?.setBackgroundResource(
            if (premium) R.drawable.bg_avatar_premium else R.drawable.bg_avatar
        )
        findViewById<android.view.View>(R.id.tvPremiumChip)?.visibility =
            if (premium) android.view.View.VISIBLE else android.view.View.GONE

        if (ApiConfig.isSignedIn(this)) {
            com.example.nutridietapp.data.PremiumStore.refresh(this) {
                val nowPremium = com.example.nutridietapp.data.PremiumStore.isPremium(this)
                if (nowPremium != premium) {
                    findViewById<android.view.View>(R.id.avatarContainer)?.setBackgroundResource(
                        if (nowPremium) R.drawable.bg_avatar_premium else R.drawable.bg_avatar
                    )
                    findViewById<android.view.View>(R.id.tvPremiumChip)?.visibility =
                        if (nowPremium) android.view.View.VISIBLE else android.view.View.GONE
                }
            }
        }
    }

    /** Saklar kunci aplikasi: nyata, mengikuti PIN yang tersimpan di perangkat. */
    private fun renderAppLock() {
        val enabled = com.example.nutridietapp.data.AppLock.isEnabled(this)
        val biometric = com.example.nutridietapp.data.AppLock.isBiometricEnabled(this)
        findViewById<androidx.appcompat.widget.SwitchCompat>(R.id.swAppLock)?.isChecked = enabled
        findViewById<android.widget.TextView>(R.id.tvAppLockStatus)?.text = when {
            !enabled -> getString(R.string.lock_row_off)
            biometric -> getString(R.string.lock_row_on_fingerprint)
            else -> getString(R.string.lock_row_on_pin)
        }
    }

    // ------------------------------------------------------------------ identity

    /** Name, e-mail and phone come from the signed-in account, never from sample data. */
    private fun renderIdentity() {
        val current = repo.loadProfile()
        val accountName = ApiConfig.name(this)?.takeIf { it.isNotBlank() } ?: current.name
        findViewById<TextView>(R.id.tvProfileName)?.text = accountName
        findViewById<TextView>(R.id.tvProfileEmail)?.text =
            ApiConfig.email(this) ?: "Belum masuk akun"
        // "null" bisa tersimpan dari balasan server lama; anggap kosong.
        val phone = (ApiConfig.phone(this) ?: current.phone)
            ?.takeIf { it.isNotBlank() && it != "null" }
        findViewById<TextView>(R.id.tvProfilePhone)?.let { view ->
            if (phone == null) view.visibility = android.view.View.GONE else {
                view.visibility = android.view.View.VISIBLE
                view.text = phone
            }
        }
    }

    // ------------------------------------------------- identitas & foto profil

    /** Menampilkan foto profil dari server (kalau ada) atau ikon bawaan. */
    private fun renderAvatar() {
        val view = findViewById<android.widget.ImageView>(R.id.ivProfileAvatar) ?: return
        showAvatarIn(view)
    }

    /**
     * Menarik nama/telepon/foto terbaru dari akun. Berguna setelah pasang ulang aplikasi
     * atau login di HP lain: identitas diambil dari server, bukan dari ketikan terakhir.
     */
    private fun refreshAccountFromServer() {
        if (!ApiConfig.isSignedIn(this)) return
        Thread {
            NutridietApi.me(this).onSuccess { account ->
                ApiConfig.setIdentity(
                    context = this,
                    name = account.name.takeIf { it.isNotBlank() },
                    phone = account.phone,
                    // null = akun belum punya foto -> kosongkan supaya foto bawaan dipakai.
                    avatarPath = account.avatar ?: ""
                )
                val profile = repo.loadProfile()
                if (account.name.isNotBlank() && profile.name != account.name) {
                    repo.saveProfile(profile.copy(name = account.name))
                }
                runOnUiThread {
                    renderIdentity()
                    renderAvatar()
                }
            }
        }.apply { isDaemon = true }.start()
    }

    /**
     * Kartu mengapung untuk Edit Profil: foto dan nama pengguna saja.
     * Nomor telepon, email, dan kata sandi pindah ke Privasi & Keamanan (wajib kode email).
     *
     * Dipakai BottomSheetDialog supaya terasa seperti kartu yang naik dari bawah, bukan
     * dialog kotak penuh. Semua isian dikirim ke akun lewat PATCH /api/profile.
     */
    private fun showEditProfileSheet() {
        val sheet = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_edit_profile, null)
        sheet.setContentView(view)

        val nameField = view.findViewById<EditText>(R.id.inputSheetName)
        val status = view.findViewById<TextView>(R.id.tvSheetStatus)

        nameField.setText(ApiConfig.name(this) ?: repo.loadProfile().name)

        val sheetAvatar = view.findViewById<android.widget.ImageView>(R.id.ivSheetAvatar)
        showAvatarIn(sheetAvatar)

        val openPicker = { pickAvatar() }
        view.findViewById<android.view.View>(R.id.avatarPickerBox)
            .setOnClickListener { openPicker() }
        view.findViewById<TextView>(R.id.tvSheetAvatarAction)
            .setOnClickListener { openPicker() }

        view.findViewById<Button>(R.id.btnSheetCancel).setOnClickListener { sheet.dismiss() }
        view.findViewById<Button>(R.id.btnSheetSave).setOnClickListener {
            val name = nameField.text.toString().trim()
            val email = ApiConfig.email(this)
            val phone = ApiConfig.phone(this).orEmpty()
            when {
                name.isBlank() -> status.text = getString(R.string.s_nama_tidak_boleh_kosong)
                else -> {
                    sheet.dismiss()
                    saveIdentity(name, phone, email)
                }
            }
        }

        // Foto yang diunggah saat kartu terbuka harus langsung terlihat di kartu itu.
        sheetAvatarTarget = sheetAvatar
        sheet.setOnDismissListener { sheetAvatarTarget = null }
        sheet.show()
    }

    /** Menampilkan foto profil (atau ikon bawaan) pada ImageView tertentu. */
    private fun showAvatarIn(view: android.widget.ImageView) {
        val path = ApiConfig.avatar(this)
        if (path.isNullOrBlank()) {
            view.setImageResource(R.drawable.ic_profile_avatar)
        } else {
            RemoteImage.load(this, ApiConfig.storageUrl(this, path), view)
        }
    }

    /** Simpan lokal dulu (langsung terlihat), lalu kirim ke akun di latar belakang. */
    private fun saveIdentity(name: String, phone: String, email: String?) {
        ApiConfig.setIdentity(this, name = name, phone = phone)
        val profile = repo.loadProfile()
        repo.saveProfile(profile.copy(name = name, phone = phone))
        renderIdentity()

        if (!ApiConfig.isSignedIn(this)) {
            toast("Tersimpan di HP ini (belum masuk akun)")
            return
        }

        Thread {
            val result = NutridietApi.updateAccount(
                context = this,
                name = name,
                phone = phone,
                email = email?.takeIf { it.isNotBlank() && it != ApiConfig.email(this) }
            )
            runOnUiThread {
                result.onSuccess {
                    email?.takeIf { it.isNotBlank() }?.let { ApiConfig.setEmail(this, it) }
                    renderIdentity()
                    toast("Profil diperbarui di akunmu")
                }.onFailure { toast(it.message ?: "Gagal menyimpan ke akun") }
            }
        }.apply { isDaemon = true }.start()
    }

    /** Memilih foto dari galeri lalu mengunggahnya ke akun. */
    private fun pickAvatar() {
        val intent = android.content.Intent(android.content.Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
            addCategory(android.content.Intent.CATEGORY_OPENABLE)
        }
        runCatching { avatarPicker.launch(intent) }
            .onFailure { toast("Galeri tidak bisa dibuka") }
    }

    private val avatarPicker = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data ?: return@registerForActivityResult
        if (!ApiConfig.isSignedIn(this)) {
            toast("Masuk ke akun dulu sebelum mengganti foto")
            return@registerForActivityResult
        }
        // Foto dipotong dulu supaya hasilnya persegi dan wajah tidak terpenggal.
        runCatching { cropper.launch(CropActivity.intent(this, uri)) }
            .onFailure { toast("Foto tidak bisa dibuka") }
    }

    /** Hasil potong dari [CropActivity]; berkasnya ada di cache aplikasi. */
    private val cropper = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val path = result.data?.getStringExtra(CropActivity.EXTRA_RESULT)
            ?: return@registerForActivityResult
        toast("Mengunggah foto...")
        Thread {
            val bytes = runCatching { java.io.File(path).readBytes() }.getOrNull()
            if (bytes == null || bytes.isEmpty()) {
                runOnUiThread { toast("Foto tidak bisa dibaca") }
                return@Thread
            }
            val compressed = shrinkImage(bytes)
            val result = NutridietApi.uploadAvatar(this, compressed)
            runOnUiThread {
                result.onSuccess { path ->
                    ApiConfig.setIdentity(this, avatarPath = path)
                    renderAvatar()
                    sheetAvatarTarget?.let { showAvatarIn(it) }
                    toast("Foto profil diperbarui")
                }.onFailure { toast(it.message ?: "Gagal mengunggah foto") }
            }
        }.apply { isDaemon = true }.start()
    }

    /**
     * Foto dari kamera HP bisa 5-10 MB. Dikecilkan ke maksimal 1024 px sisi terpanjang dan
     * JPEG 85% supaya unggahan cepat dan hemat kuota; server membatasi 4 MB.
     */
    private fun shrinkImage(bytes: ByteArray): ByteArray = runCatching {
        val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        var scale = 1
        while (options.outWidth / (scale * 2) >= 1024 || options.outHeight / (scale * 2) >= 1024) {
            scale *= 2
        }
        val decodeOptions = android.graphics.BitmapFactory.Options().apply { inSampleSize = scale }
        val bitmap = android.graphics.BitmapFactory
            .decodeByteArray(bytes, 0, bytes.size, decodeOptions) ?: return bytes
        val out = java.io.ByteArrayOutputStream()
        bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
        out.toByteArray()
    }.getOrDefault(bytes)

    /** Shows when the newest weigh-in was logged instead of a made-up date. */
    private fun renderWeightLog() {
        val newest = repo.weights().maxByOrNull { it.dayKey }
        val updated = findViewById<TextView>(R.id.tvWeightUpdated)
        val status = findViewById<TextView>(R.id.tvWeightStatus)
        if (newest == null) {
            updated?.text = getString(R.string.weight_no_records)
            status?.visibility = android.view.View.GONE
        } else {
            val date = runCatching {
                java.time.LocalDate.parse(newest.dayKey).format(
                    java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
                )
            }.getOrNull() ?: newest.dayKey
            updated?.text = getString(R.string.weight_updated, date)
            status?.visibility = android.view.View.VISIBLE
            status?.text = getString(R.string.weight_recorded)
        }
    }

    /** Body metrics and the calorie target come from the profile + the newest weighing. */
    private fun renderDerivedNumbers() {
        val current = repo.loadProfile()
        val kg = repo.latestWeightKg(current.weightKg)
        val bmi = NutritionMath.bmi(kg, current.heightCm)

        fun set(id: Int, text: String) {
            findViewById<TextView>(id)?.text = text
        }
        set(R.id.tvProfileWeight, String.format(Locale.US, "%.1f", kg).replace('.', ','))
        set(R.id.tvProfileHeight, current.heightCm.roundToInt().toString())
        set(R.id.tvProfileBmi, String.format(Locale.US, "%.1f", bmi).replace('.', ','))
        set(R.id.tvProfileBmiLabel, getString(NutritionMath.bmiCategoryRes(bmi)))

        // Baris target di kartu identitas dihitung dari profil, bukan teks tetap
        // "-500 kcal/hari" yang tidak cocok dengan laju program yang dipilih.
        findViewById<TextView>(R.id.tvGoalLine)?.let { goalLine ->
            val delta = NutritionMath.goalDeltaKcal(current).roundToInt()
            val goalLabel = getString(
                when (current.goal) {
                    com.example.nutridietapp.data.Goal.LOSE -> R.string.s_turunkan_berat_badan
                    com.example.nutridietapp.data.Goal.GAIN -> R.string.s_naikkan_berat_badan
                    else -> R.string.s_jaga_berat_badan
                }
            )
            val sign = if (delta > 0) "+" else ""
            goalLine.text = getString(
                R.string.prof_goal_line,
                goalLabel,
                "$sign${thousands(delta)}"
            )
        }

        val trend = repo.weightTrendKgPerWeek()
        findViewById<TextView>(R.id.tvWeightDelta)?.let { view ->
            if (trend == null) view.visibility = android.view.View.GONE else {
                view.visibility = android.view.View.VISIBLE
                view.text = String.format(Locale.US, "%+.1f kg/pekan", trend).replace('.', ',')
            }
        }
    }


    // ------------------------------------------------------- settings: binding

    /** Pilihan bahasa tampilan (satu-satunya isi bagian "Tampilan"). */
    private fun wireServer() {
        findViewById<TextView>(R.id.tvAppLanguage)?.text = LanguageStore.current(this).native
        val row = findViewById<android.view.View>(R.id.rowAppLanguage)
        row?.setOnClickListener { chooseLanguage() }
        // Baris dibuat dapat diketuk di mana pun, termasuk pada teks di dalamnya.
        row?.isClickable = true
        row?.isFocusable = true
    }

    /** Koneksi ke aplikasi kesehatan pihak ketiga (Health Connect + Strava). */
    private fun wireIntegrations() {
        findViewById<android.view.View>(R.id.rowPrivacy)?.setOnClickListener {
            startActivity(Intent(this, PrivacyActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.slide_in_right, R.anim.fade_out)
        }

        findViewById<android.view.View>(R.id.rowIntegrations)?.setOnClickListener {
            startActivity(Intent(this, IntegrationsActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.slide_in_right, R.anim.fade_out)
        }

        // Bantuan: FAQ, kebijakan privasi, dan kontak layanan pelanggan.
        findViewById<android.view.View>(R.id.rowHelp)?.setOnClickListener {
            startActivity(Intent(this, HelpActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.slide_in_right, R.anim.fade_out)
        }

        // Laporan mingguan (premium): ringkasan 7 hari + catatan coach + bagikan gambar.
        findViewById<android.view.View>(R.id.rowWeeklyReport)?.setOnClickListener {
            startActivity(Intent(this, WeeklyReportActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.slide_in_right, R.anim.fade_out)
        }
    }

    /** Baris ringkas: aplikasi mana saja yang sedang tersambung. */
    private fun renderIntegrations() {
        val active = Provider.entries
            .filter { IntegrationStore.isConnected(this, it) }
            .map { it.label }
        findViewById<TextView>(R.id.tvIntegrationsValue)?.text = when {
            active.isEmpty() -> "Belum ada aplikasi terhubung"
            else -> active.joinToString(" · ") + " aktif"
        }
    }

    private fun chooseLanguage() {
        // Dua pilihan saja, tanpa persentase: pengguna hanya perlu tahu mau Bahasa
        // Indonesia atau English.
        val options = AppLanguage.entries
        val labels = options.map { it.display }.toTypedArray()
        val picked = options.indexOf(LanguageStore.current(this))

        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.settings_language)
            .setSingleChoiceItems(labels, picked) { dialog, which ->
                val chosen = options[which]
                dialog.dismiss()
                if (chosen == LanguageStore.current(this)) return@setSingleChoiceItems
                LanguageStore.set(this, chosen)
                restartApp()
            }
            .setNegativeButton(R.string.common_cancel, null)
            .show()
    }

    /**
     * Menutup seluruh tumpukan layar lalu membuka aplikasi dari awal.
     *
     * Sebelumnya hanya layar Profil yang dibuat ulang, sehingga tab Beranda/Makanan yang
     * sudah ada di back stack tetap berbahasa lama — dari sisi pengguna, pilihan bahasa
     * terlihat "tidak diterapkan".
     */
    private fun restartApp() {
        val intent = Intent(this, SplashActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(intent)
        @Suppress("DEPRECATION")
        finishAffinity()
    }

    private fun openBodyEditor() {
        startActivity(Intent(this, EditBodyActivity::class.java))
    }

    // ---------------------------------------------------- settings: reminders

    private fun wireReminders() {
        switchFor(Reminders.KEY_WATER)?.apply {
            isChecked = Reminders.isEnabled(this@ProfileActivity, Reminders.KEY_WATER)
            setOnCheckedChangeListener { _, on -> toggleReminder(Reminders.KEY_WATER, on) }
        }
        switchFor(Reminders.KEY_MEALS)?.apply {
            isChecked = Reminders.isEnabled(this@ProfileActivity, Reminders.KEY_MEALS)
            setOnCheckedChangeListener { _, on -> toggleReminder(Reminders.KEY_MEALS, on) }
        }
        switchFor(Reminders.KEY_WEEKLY)?.apply {
            isChecked = Reminders.isEnabled(this@ProfileActivity, Reminders.KEY_WEEKLY)
            setOnCheckedChangeListener { _, on -> toggleReminder(Reminders.KEY_WEEKLY, on) }
        }
        switchFor(Reminders.KEY_SPORT)?.apply {
            isChecked = Reminders.isEnabled(this@ProfileActivity, Reminders.KEY_SPORT)
            setOnCheckedChangeListener { _, on -> toggleReminder(Reminders.KEY_SPORT, on) }
        }
    }

    private fun switchFor(key: String): SwitchCompat? = when (key) {
        Reminders.KEY_WATER -> findViewById(R.id.swWater)
        Reminders.KEY_MEALS -> findViewById(R.id.swMeals)
        Reminders.KEY_SPORT -> findViewById(R.id.swSport)
        else -> findViewById(R.id.swWeekly)
    }

    private fun toggleReminder(key: String, enabled: Boolean) {
        if (!enabled) {
            Reminders.setEnabled(this, key, false)
            toast("Pengingat dimatikan")
            return
        }
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            Reminders.setEnabled(this, key, true)
            toast("Pengingat aktif")
        } else {
            pendingReminderKey = key
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // --------------------------------------------------- settings: appearance

    private fun wireAppearance() {
        tvThemeValue.text = ThemePreferences.label(this)
        findViewById<android.view.View>(R.id.rowTheme).setOnClickListener {
            val modes = intArrayOf(
                ThemePreferences.MODE_SYSTEM,
                ThemePreferences.MODE_LIGHT,
                ThemePreferences.MODE_DARK
            )
            val labels = arrayOf("Ikuti Perangkat", "Terang", "Gelap")
            val currentIndex = modes.indexOf(ThemePreferences.getMode(this)).coerceAtLeast(0)
            AlertDialog.Builder(this)
                .setTitle("Tema Tampilan")
                .setSingleChoiceItems(labels, currentIndex) { dialog, which ->
                    dialog.dismiss()
                    ThemePreferences.setMode(this, modes[which])
                    tvThemeValue.text = ThemePreferences.label(this)
                }
                .setNegativeButton("Batal", null)
                .show()
        }
    }

    // --------------------------------------------------------- settings: data

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun wireData() {
        findViewById<android.view.View>(R.id.rowExport).setOnClickListener { startExport() }
        findViewById<android.view.View>(R.id.rowReset).setOnClickListener { confirmReset() }
        findViewById<android.view.View>(R.id.rowLogout).setOnClickListener { confirmLogout() }
    }

    /** Ekspor sekarang menghasilkan PDF rinci, bukan CSV mentah. */
    private fun startExport() {
        if (exporting) return
        exporting = true
        toast("Menyiapkan laporan PDF…")
        Thread {
            val result = runCatching {
                NutritionPdfReport.generate(
                    context = this,
                    profile = repo.loadProfile(),
                    repo = repo,
                    premium = PremiumStore.isPremium(this)
                )
            }
            runOnUiThread {
                exporting = false
                result.onSuccess { showReport(it) }
                    .onFailure {
                        Notify.toast(
                            this,
                            "Ekspor gagal: ${it.message ?: "tidak diketahui"}",
                            true
                        )
                    }
            }
        }.apply { isDaemon = true }.start()
    }

    /** Setelah PDF jadi: buka langsung, atau bagikan ke aplikasi lain. */
    private fun showReport(file: java.io.File) {
        val uri = runCatching {
            androidx.core.content.FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        }.getOrNull()
        if (uri == null) {
            Notify.toast(this, "Laporan gagal dibuka", true)
            return
        }

        val buka = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val bagikan = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Laporan siap")
            .setMessage(
                "Laporan PDF berisi program, ringkasan, dan catatan harian dari awal " +
                    "program sampai hari ini.\n\n${file.name} (${file.length() / 1024} KB)"
            )
            .setPositiveButton("Buka") { _, _ ->
                runCatching { startActivity(buka) }
                    .onFailure {
                        Notify.toast(
                            this,
                            "Belum ada aplikasi pembaca PDF di perangkat ini",
                            true
                        )
                    }
            }
            .setNeutralButton("Bagikan") { _, _ ->
                startActivity(Intent.createChooser(bagikan, "Bagikan laporan"))
            }
            .setNegativeButton(R.string.common_close, null)
            .show()
    }

    private fun confirmReset() {
        AlertDialog.Builder(this)
            .setTitle(R.string.reset_title)
            .setMessage(R.string.reset_body)
            .setNegativeButton(R.string.s_batal, null)
            .setPositiveButton(R.string.reset_title_hapus) { _, _ ->
                repo.resetAll()
                repo.saveProfile(profile)
                toast(getString(R.string.reset_done))
                renderIdentity()
                renderWeightLog()
                renderDerivedNumbers()
            }
            .show()
    }

    private fun confirmLogout() {
        AlertDialog.Builder(this)
            .setTitle(R.string.logout_title)
            .setMessage(R.string.logout_body)
            .setNegativeButton(R.string.s_batal, null)
            .setPositiveButton(R.string.logout_btn) { _, _ -> performLogout() }
            .show()
    }

    /** Ends the session on the server too, so the stored token cannot be reused. */
    private fun performLogout() {
        // PIN kunci milik akun sebelumnya tidak boleh menghalangi akun berikutnya.
        com.example.nutridietapp.data.AppLock.disable(this)
        Thread {
            NutridietApi.logout(this)
            runOnUiThread {
                ApiConfig.clearSession(this)
                ApiConfig.setGuest(this, false)
                // Catatan di HP milik akun ini; jangan sampai terbaca akun berikutnya.
                com.example.nutridietapp.data.AccountData.clearLocal(this)
                toast(getString(R.string.logout_done))
                startActivity(Intent(this, LoginActivity::class.java))
                finish()
            }
        }.start()
    }

    // ---------------------------------------------------------------- saving


    // --------------------------------------------------------------- helpers

    private fun toast(message: String) {
        Notify.toast(this, message)
    }

    private fun thousands(v: Int): String = String.format(Locale.US, "%,d", v).replace(',', '.')

    private fun formatNumber(v: Double): String =
        if (v == v.roundToInt().toDouble()) v.roundToInt().toString()
        else String.format(Locale.US, "%.1f", v).replace('.', ',')
}
