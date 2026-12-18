package com.example.nutridietapp

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.nutridietapp.data.ActivityLevel
import com.example.nutridietapp.data.DietPreference
import com.example.nutridietapp.data.Goal
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.Profession
import com.example.nutridietapp.data.ProgramPlanner
import com.example.nutridietapp.data.Sex
import com.example.nutridietapp.data.UserProfile
import com.example.nutridietapp.data.api.ApiConfig
import com.example.nutridietapp.data.api.NutridietApi
import java.util.Locale
import kotlin.math.abs

/**
 * Wizard 3 langkah untuk pengguna baru: mengumpulkan data pribadi yang dibutuhkan
 * mesin perhitungan (umur, jenis kelamin, tinggi, berat, target, intensitas
 * olahraga, profesi, pola makan, jam tidur).
 *
 * Hasilnya langsung dihitung [ProgramPlanner] lalu ditampilkan di [ProgramPlanActivity].
 * Data juga dikirim ke server (`POST /api/profile`) supaya panel admin melihat angka
 * yang sama; kalau jaringan gagal, profil tetap tersimpan di HP (offline-first).
 */
class OnboardingActivity : BaseActivity() {

    companion object {
        /** true kalau dibuka dari Profil untuk mengubah program, bukan setelah daftar. */
        const val EXTRA_EDIT = "extra_edit"
        private const val KEY_STEP = "onboarding_step"
        private const val KEY_PROFILE_JSON = "onboarding_profile"
    }

    private lateinit var repo: LogRepository
    private var profile = UserProfile()

    private var step = 1
    private val totalSteps = 3

    private lateinit var stepOne: View
    private lateinit var stepTwo: View
    private lateinit var stepThree: View
    private lateinit var tvStepLabel: TextView
    private lateinit var pbStep: ProgressBar
    private lateinit var btnPrev: Button
    private lateinit var btnNext: Button

    private lateinit var etName: EditText
    private lateinit var etAge: EditText
    private lateinit var etHeight: EditText
    private lateinit var etWeight: EditText
    private lateinit var etGoalWeight: EditText
    private lateinit var etMinutes: EditText
    private lateinit var etSleep: EditText
    private lateinit var tvRateLabel: TextView
    private lateinit var rowProfession: TextView
    private lateinit var rowDiet: TextView
    private lateinit var tvPreview: TextView

    private val sexButtons by lazy {
        mapOf(
            Sex.MALE to findViewById<Button>(R.id.btnMale),
            Sex.FEMALE to findViewById<Button>(R.id.btnFemale)
        )
    }
    private val goalButtons by lazy {
        mapOf(
            Goal.LOSE to findViewById<Button>(R.id.btnGoalLose),
            Goal.MAINTAIN to findViewById<Button>(R.id.btnGoalMaintain),
            Goal.GAIN to findViewById<Button>(R.id.btnGoalGain)
        )
    }
    private val rateButtons by lazy {
        mapOf(
            0.25 to findViewById<Button>(R.id.btnRateSlow),
            0.5 to findViewById<Button>(R.id.btnRateNormal),
            0.75 to findViewById<Button>(R.id.btnRateFast)
        )
    }
    private val dayButtons by lazy {
        (0..6).associateWith { day ->
            findViewById<Button>(
                resources.getIdentifier("btnDay$day", "id", packageName)
            )
        }
    }
    private val mealButtons by lazy {
        mapOf(
            3 to findViewById<Button>(R.id.btnMeals3),
            4 to findViewById<Button>(R.id.btnMeals4),
            5 to findViewById<Button>(R.id.btnMeals5)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_onboarding)

        repo = LogRepository.get(this)
        profile = repo.loadProfile()
        // Rotasi layar tidak boleh mengembalikan pengguna ke langkah 1 dengan pilihan
        // yang sudah hilang.
        savedInstanceState?.getString(KEY_PROFILE_JSON)?.let { json ->
            profile = UserProfile.fromJson(json)
        }

        // Nama dari akun dipakai sebagai awalan bila profil lokal masih default.
        if (profile.name.isBlank() || profile.name == "Pengguna Nutridiet") {
            ApiConfig.name(this)?.let { profile = profile.copy(name = it) }
        }

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        stepOne = findViewById(R.id.stepOne)
        stepTwo = findViewById(R.id.stepTwo)
        stepThree = findViewById(R.id.stepThree)
        tvStepLabel = findViewById(R.id.tvStepLabel)
        pbStep = findViewById(R.id.pbStep)
        btnPrev = findViewById(R.id.btnPrevStep)
        btnNext = findViewById(R.id.btnNextStep)

        etName = findViewById(R.id.etName)
        etAge = findViewById(R.id.etAge)
        etHeight = findViewById(R.id.etHeight)
        etWeight = findViewById(R.id.etWeight)
        etGoalWeight = findViewById(R.id.etGoalWeight)
        etMinutes = findViewById(R.id.etMinutes)
        etSleep = findViewById(R.id.etSleep)
        tvRateLabel = findViewById(R.id.tvRateLabel)
        rowProfession = findViewById(R.id.rowProfession)
        rowDiet = findViewById(R.id.rowDiet)
        tvPreview = findViewById(R.id.tvPreview)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { handleBack() }
        // Tombol kembali sistem mengikuti aturan yang sama: tidak bisa melewati survei.
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = handleBack()
        })
        btnPrev.setOnClickListener { if (step == 1) handleBack() else goToStep(step - 1) }
        btnNext.setOnClickListener { onNext() }

        bindValues()
        wireChoices()
        wireTextInputs()
        goToStep(savedInstanceState?.getInt(KEY_STEP) ?: 1)
        paint()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_STEP, step)
        outState.putString(KEY_PROFILE_JSON, profile.toJson())
    }

    // ------------------------------------------------------------------ langkah

    private fun goToStep(target: Int) {
        step = target.coerceIn(1, totalSteps)
        stepOne.visibility = if (step == 1) View.VISIBLE else View.GONE
        stepTwo.visibility = if (step == 2) View.VISIBLE else View.GONE
        stepThree.visibility = if (step == 3) View.VISIBLE else View.GONE

        pbStep.progress = step
        tvStepLabel.text = getString(R.string.s_langkah_dari, step, totalSteps) + " - " + when (step) {
            1 -> getString(R.string.s_tentang_kamu)
            2 -> getString(R.string.s_tubuh_dan_target)
            else -> getString(R.string.s_aktivitas_dan_kebiasaan)
        }
        btnNext.text = if (step == totalSteps) getString(R.string.s_hitung_program) else getString(R.string.s_lanjut)
        btnPrev.visibility = if (step == 1) View.GONE else View.VISIBLE

        if (step == totalSteps) updatePreview()
    }

    private fun onNext() {
        if (!validateStep()) return
        if (step < totalSteps) {
            goToStep(step + 1)
        } else {
            finishOnboarding()
        }
    }

    /**
     * Validasi memakai isi kolom, bukan nilai profil yang sudah dijepit.
     *
     * Sebelumnya angka di luar rentang dibuang diam-diam oleh [readNumbers], sehingga
     * pengguna yang mengetik umur 5 tetap lolos dengan umur lama dan tidak pernah tahu
     * kesalahannya. Sekarang pesan muncul tepat di kolom yang salah.
     */
    private fun validateStep(): Boolean {
        clearErrors()
        when (step) {
            1 -> {
                if (etName.text.toString().isBlank()) {
                    return failField(etName, R.string.onb_err_name)
                }
                val age = etAge.text.toString().trim().toIntOrNull()
                if (age == null || age !in 13..100) {
                    return failField(etAge, R.string.onb_err_age)
                }
            }
            2 -> {
                val height = parseDecimal(etHeight.text.toString())
                if (height == null || height !in 100.0..250.0) {
                    return failField(etHeight, R.string.onb_err_height)
                }
                val weight = parseDecimal(etWeight.text.toString())
                if (weight == null || weight !in 25.0..300.0) {
                    return failField(etWeight, R.string.onb_err_weight)
                }
                val goalWeight = parseDecimal(etGoalWeight.text.toString())
                if (goalWeight == null || goalWeight !in 25.0..300.0) {
                    return failField(etGoalWeight, R.string.onb_err_goal_weight)
                }
                if (profile.goal == Goal.LOSE && goalWeight >= weight) {
                    return failField(etGoalWeight, R.string.onb_err_lose)
                }
                if (profile.goal == Goal.GAIN && goalWeight <= weight) {
                    return failField(etGoalWeight, R.string.onb_err_gain)
                }
            }
            else -> {
                val minutes = etMinutes.text.toString().trim().toIntOrNull()
                if (minutes == null || minutes !in 0..180) {
                    return failField(etMinutes, R.string.onb_err_minutes)
                }
                val sleep = parseDecimal(etSleep.text.toString())
                if (sleep == null || sleep !in 3.0..12.0) {
                    return failField(etSleep, R.string.onb_err_sleep)
                }
            }
        }
        return true
    }

    private fun clearErrors() {
        listOf(etName, etAge, etHeight, etWeight, etGoalWeight, etMinutes, etSleep)
            .forEach { it.error = null }
    }

    private fun failField(field: EditText, message: Int): Boolean {
        field.error = getString(message)
        field.requestFocus()
        return false
    }

    private fun fail(message: String): Boolean {
        Notify.toast(this, message)
        return false
    }

    // ---------------------------------------------------------------- penyimpanan

    private fun finishOnboarding() {
        val plan = ProgramPlanner.build(profile)
        val saved = profile.copy(
            stepGoal = plan.stepTarget,
            waterGoalMl = plan.waterMl,
            onboarded = true
        )

        btnNext.isEnabled = false
        btnNext.text = getString(R.string.s_menyimpan)

        repo.saveProfile(saved)
        // Catat berat awal supaya grafik progres punya titik mulai.
        com.example.nutridietapp.data.Weights.record(this, repo, repo.todayKey(), saved.weightKg)

        // Pengingat air 3x sehari langsung aktif kalau izin notifikasi sudah ada,
        // supaya target air tidak bergantung pada ingatan pengguna.
        val canNotify = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU ||
            androidx.core.content.ContextCompat.checkSelfPermission(
                this, android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (canNotify) {
            com.example.nutridietapp.reminders.Reminders.setEnabled(
                this, com.example.nutridietapp.reminders.Reminders.KEY_WATER, true
            )
        }

        pushToServer(saved, plan) {
            btnNext.isEnabled = true
            startProgram(saved, plan)
        }
    }

    /** Kirim ke server bila sedang login; kalau gagal, data lokal sudah aman. */
    private fun pushToServer(saved: UserProfile, plan: ProgramPlanner.ProgramPlan, done: () -> Unit) {
        if (!ApiConfig.isSignedIn(this)) {
            done()
            return
        }
        Thread {
            NutridietApi.saveProfile(this, saved, plan)
            runOnUiThread { done() }
        }.start()
    }

    private fun startProgram(saved: UserProfile, plan: ProgramPlanner.ProgramPlan) {
        startActivity(
            Intent(this, ProgramPlanActivity::class.java)
                .putExtra(ProgramPlanActivity.EXTRA_FRESH, !intent.getBooleanExtra(EXTRA_EDIT, false))
        )
        // Wizard tidak perlu disimpan di back stack.
        finish()
    }

    /**
     * Tombol kembali.
     *
     * untuk pengguna baru, data diri adalah syarat masuk aplikasi (target kalori
     * dihitung dari data ini), jadi tidak ada lagi pilihan "nanti saja" yang dulu
     * membawa pengguna langsung ke Beranda dengan profil kosong. Satu-satunya jalan
     * keluar adalah keluar akun, kembali ke layar Masuk.
     */
    private fun handleBack() {
        if (intent.getBooleanExtra(EXTRA_EDIT, false)) {
            finish()   // dibuka dari Profil: batal berarti tidak menyimpan
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.onboarding_required_title)
            .setMessage(R.string.onboarding_required_body)
            .setPositiveButton(R.string.s_lanjut_isi, null)
            .setNegativeButton(R.string.onboarding_exit_action) { _, _ ->
                com.example.nutridietapp.data.api.ApiConfig.clearSession(this)
                com.example.nutridietapp.data.api.ApiConfig.setGuest(this, false)
                com.example.nutridietapp.data.AccountData.clearLocal(this)
                startActivity(
                    Intent(this, LoginActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                )
                finishAffinity()
            }
            .show()
    }

    // -------------------------------------------------------------------- widget

    private fun bindValues() {
        etName.setText(profile.name)
        etAge.setText(profile.age.toString())
        etHeight.setText(trimNumber(profile.heightCm))
        etWeight.setText(trimNumber(profile.weightKg))
        etGoalWeight.setText(trimNumber(profile.goalWeightKg))
        etMinutes.setText(profile.exerciseMinutes.toString())
        etSleep.setText(trimNumber(profile.sleepHours))
    }

    private fun wireChoices() {
        sexButtons.forEach { (sex, b) ->
            b.setOnClickListener { profile = profile.copy(sex = sex); paint() }
        }
        goalButtons.forEach { (goal, b) ->
            b.setOnClickListener { profile = profile.copy(goal = goal); paint(); updatePreview() }
        }
        rateButtons.forEach { (rate, b) ->
            b.setOnClickListener { profile = profile.copy(rateKgPerWeek = rate); paint(); updatePreview() }
        }
        dayButtons.forEach { (day, b) ->
            b.setOnClickListener { profile = profile.copy(exerciseDays = day); paint(); updatePreview() }
        }
        mealButtons.forEach { (count, b) ->
            b.setOnClickListener { profile = profile.copy(mealsPerDay = count); paint(); updatePreview() }
        }

        rowProfession.setOnClickListener { chooseProfession() }
        rowDiet.setOnClickListener { chooseDiet() }
    }

    private fun paint() {
        sexButtons.forEach { (sex, b) -> UiUtils.styleChip(b, sex == profile.sex) }
        goalButtons.forEach { (goal, b) -> UiUtils.styleChip(b, goal == profile.goal) }
        dayButtons.forEach { (day, b) -> UiUtils.styleChip(b, day == profile.exerciseDays) }
        mealButtons.forEach { (count, b) -> UiUtils.styleChip(b, count == profile.mealsPerDay) }

        rateButtons.forEach { (rate, b) ->
            val enabled = profile.goal != Goal.MAINTAIN
            b.isEnabled = enabled
            b.alpha = if (enabled) 1f else 0.4f
            UiUtils.styleChip(b, enabled && abs(rate - profile.rateKgPerWeek) < 0.001)
        }
        tvRateLabel.text = if (profile.goal == Goal.MAINTAIN) {
            "Menjaga berat - laju tidak dipakai"
        } else {
            "Kecepatan ${trimNumber(profile.rateKgPerWeek)} kg per minggu"
        }

        rowProfession.text = profile.profession.label
        rowDiet.text = profile.diet.label
    }

    private fun chooseProfession() {
        val options = Profession.entries
        pickOption(
            title = getString(R.string.s_profesi_kesibukan),
            rows = options.map { it.label to professionHint(it) },
            selected = options.indexOf(profile.profession)
        ) { index ->
            profile = profile.copy(profession = options[index])
            paint(); updatePreview()
        }
    }

    /**
     * Pilihan pola makan.
     *
     * Tiap baris punya judul **dan** penjelasan singkat, karena daftar pilihan lama hanya
     * berisi nama singkat ("Seimbang", "Tinggi protein") sehingga pengguna baru bingung.
     */
    private fun chooseDiet() {
        val options = DietPreference.entries
        pickOption(
            title = getString(R.string.s_pola_makan_sehari_hari),
            rows = options.map { it.label to it.hint },
            selected = options.indexOf(profile.diet)
        ) { index ->
            profile = profile.copy(diet = options[index])
            paint(); updatePreview()
        }
    }

    private fun professionHint(profession: Profession): String = when (profession) {
        Profession.STUDENT -> "Sekolah/kuliah, banyak duduk"
        Profession.OFFICE -> "Duduk 6-8 jam di kantor"
        Profession.WFH -> "Bekerja dari rumah, jarang keluar"
        Profession.TEACHER -> "Mengajar, banyak berdiri"
        Profession.SALES -> "Banyak berjalan & bertemu orang"
        Profession.PHYSICAL -> "Pekerjaan fisik / lapangan"
        Profession.DRIVER -> "Menyetir sepanjang hari"
        Profession.SHIFT -> "Shift malam / jadwal berubah"
        Profession.HOMEMAKER -> "Bekerja di rumah"
        Profession.OTHER -> "Lainnya"
    }

    /** Dialog pilihan dengan judul + penjelasan, tanda pilih jelas terlihat. */
    private fun pickOption(
        title: String,
        rows: List<Pair<String, String>>,
        selected: Int,
        onPick: (Int) -> Unit
    ) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(8))
        }

        rows.forEachIndexed { index, (label, hint) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(12), dp(12), dp(12))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            val icon = android.widget.ImageView(this).apply {
                setImageResource(
                    if (index == selected) R.drawable.ic_radio_checked
                    else R.drawable.ic_radio_unchecked
                )
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
            }
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            texts.addView(TextView(this).apply {
                text = label
                setTextColor(ContextCompat.getColor(context, R.color.on_surface))
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            if (hint.isNotBlank()) {
                texts.addView(TextView(this).apply {
                    text = hint
                    setTextColor(ContextCompat.getColor(context, R.color.on_surface_variant))
                    textSize = 12f
                })
            }
            row.addView(icon)
            row.addView(texts.apply { setPadding(dp(12), 0, 0, 0) })
            row.setOnClickListener {
                pickedIndex = index
                // Tutup dialog lalu terapkan pilihan.
                dialogRef?.dismiss()
                onPick(index)
            }
            container.addView(row)
        }

        dialogRef = AlertDialog.Builder(this)
            .setTitle(title)
            .setView(androidx.core.widget.NestedScrollView(this).apply { addView(container) })
            .setNegativeButton("Tutup", null)
            .show()
    }

    private var dialogRef: AlertDialog? = null
    private var pickedIndex = -1

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun wireTextInputs() {
        val numeric = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                readNumbers(); if (step == totalSteps) updatePreview()
            }
            override fun afterTextChanged(s: Editable?) {}
        }
        listOf(etAge, etHeight, etWeight, etGoalWeight, etMinutes, etSleep)
            .forEach { it.addTextChangedListener(numeric) }

        etName.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                profile = profile.copy(name = s?.toString()?.trim().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun readNumbers() {
        // Nilai di luar rentang wajar diabaikan supaya preview tidak menampilkan angka aneh.
        profile = profile.copy(
            age = etAge.text.toString().toIntOrNull()?.takeIf { it in 13..100 } ?: profile.age,
            heightCm = parseDecimal(etHeight.text.toString())?.takeIf { it in 100.0..250.0 }
                ?: profile.heightCm,
            weightKg = parseDecimal(etWeight.text.toString())?.takeIf { it in 25.0..300.0 }
                ?: profile.weightKg,
            goalWeightKg = parseDecimal(etGoalWeight.text.toString())?.takeIf { it in 25.0..300.0 }
                ?: profile.goalWeightKg,
            exerciseMinutes = etMinutes.text.toString().toIntOrNull()?.takeIf { it in 0..180 }
                ?: profile.exerciseMinutes,
            sleepHours = parseDecimal(etSleep.text.toString())?.takeIf { it in 3.0..12.0 }
                ?: profile.sleepHours
        )
    }

    /** Pratinjau angka sebelum disimpan - pengguna tahu hasilnya sebelum menekan tombol. */
    private fun updatePreview() {
        val plan = ProgramPlanner.build(profile)
        tvPreview.text = buildString {
            append("Perkiraan program: ${thousands(plan.calories)} kcal/hari")
            append("\nProtein ${plan.proteinG} g · Karbo ${plan.carbsG} g · Lemak ${plan.fatG} g")
            append("\nBMR ${thousands(plan.bmr)} · TDEE ${thousands(plan.tdee)} kcal · BMI ")
            append(trimNumber(plan.bmi))
            plan.weeksToGoal?.let { append("\nEstimasi target tercapai ± $it minggu") }
        }
    }

    // ------------------------------------------------------------------- helpers

    private fun parseDecimal(raw: String): Double? =
        raw.trim().replace(',', '.').toDoubleOrNull()

    private fun trimNumber(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString()
        else String.format(Locale.US, "%.1f", value).replace('.', ',')

    private fun thousands(value: Int): String =
        String.format(Locale.US, "%,d", value).replace(',', '.')
}
