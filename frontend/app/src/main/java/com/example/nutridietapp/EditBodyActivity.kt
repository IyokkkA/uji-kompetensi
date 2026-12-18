package com.example.nutridietapp

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.nutridietapp.data.ActivityLevel
import com.example.nutridietapp.data.Goal
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.NutritionMath
import com.example.nutridietapp.data.Sex
import com.example.nutridietapp.data.UserProfile
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The body-data form lives here instead of inside the profile page, so the profile stays
 * a summary. Nothing is written until the user confirms the change: altering body data
 * changes the calorie target, macros and the whole programme, so the last step asks for
 * an explicit yes and shows what will change.
 */
class EditBodyActivity : BaseActivity() {

    private lateinit var repo: LogRepository
    private lateinit var original: UserProfile
    private lateinit var profile: UserProfile

    private lateinit var etName: EditText
    private lateinit var etAge: EditText
    private lateinit var etHeight: EditText
    private lateinit var etWeight: EditText
    private lateinit var etGoalWeight: EditText
    private lateinit var tvRateLabel: TextView
    private lateinit var tvTarget: TextView
    private lateinit var tvMacro: TextView
    private lateinit var tvFormula: TextView
    private lateinit var tvProjection: TextView

    private val sexButtons by lazy {
        mapOf(
            Sex.MALE to findViewById<Button>(R.id.btnSexMale),
            Sex.FEMALE to findViewById<Button>(R.id.btnSexFemale)
        )
    }
    private val activityButtons by lazy {
        mapOf(
            ActivityLevel.SEDENTARY to findViewById<Button>(R.id.btnActSedentary),
            ActivityLevel.LIGHT to findViewById<Button>(R.id.btnActLight),
            ActivityLevel.MODERATE to findViewById<Button>(R.id.btnActModerate),
            ActivityLevel.ACTIVE to findViewById<Button>(R.id.btnActActive),
            ActivityLevel.VERY_ACTIVE to findViewById<Button>(R.id.btnActVeryActive)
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
        listOf(
            0.25 to findViewById<Button>(R.id.btnRateSlow),
            0.5 to findViewById<Button>(R.id.btnRateNormal),
            0.75 to findViewById<Button>(R.id.btnRateFast)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_edit_body)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        repo = LogRepository.get(this)
        original = repo.loadProfile()
        profile = original

        etName = findViewById(R.id.etName)
        etAge = findViewById(R.id.etAge)
        etHeight = findViewById(R.id.etHeight)
        etWeight = findViewById(R.id.etWeight)
        etGoalWeight = findViewById(R.id.etGoalWeight)
        tvRateLabel = findViewById(R.id.tvRateLabel)
        tvTarget = findViewById(R.id.tvEditTarget)
        tvMacro = findViewById(R.id.tvEditMacro)
        tvFormula = findViewById(R.id.tvEditFormula)
        tvProjection = findViewById(R.id.tvEditProjection)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.btnSaveBody).setOnClickListener { confirmChange() }

        bindValues()
        wireChoices()
        wireTextInputs()
        recalc()
    }

    // ------------------------------------------------------------------ binding

    private fun bindValues() {
        etName.setText(profile.name)
        etAge.setText(profile.age.toString())
        etHeight.setText(formatNumber(profile.heightCm))
        etWeight.setText(formatNumber(profile.weightKg))
        etGoalWeight.setText(formatNumber(profile.goalWeightKg))
    }

    private fun wireChoices() {
        sexButtons.forEach { (sex, button) ->
            button.setOnClickListener { profile = profile.copy(sex = sex); paintChoices(); recalc() }
        }
        activityButtons.forEach { (level, button) ->
            button.setOnClickListener { profile = profile.copy(activity = level); paintChoices(); recalc() }
        }
        goalButtons.forEach { (goal, button) ->
            button.setOnClickListener { profile = profile.copy(goal = goal); paintChoices(); recalc() }
        }
        rateButtons.forEach { (rate, button) ->
            button.setOnClickListener { profile = profile.copy(rateKgPerWeek = rate); paintChoices(); recalc() }
        }
        paintChoices()
    }

    private fun paintChoices() {
        sexButtons.forEach { (sex, b) -> UiUtils.styleChip(b, sex == profile.sex) }
        activityButtons.forEach { (level, b) -> UiUtils.styleChip(b, level == profile.activity) }
        goalButtons.forEach { (goal, b) -> UiUtils.styleChip(b, goal == profile.goal) }
        rateButtons.forEach { (rate, b) ->
            val enabled = profile.goal != Goal.MAINTAIN
            b.isEnabled = enabled
            b.alpha = if (enabled) 1f else 0.4f
            UiUtils.styleChip(b, enabled && abs(rate - profile.rateKgPerWeek) < 0.001)
        }
        tvRateLabel.text = if (profile.goal == Goal.MAINTAIN) {
            "Jaga berat · laju tidak dipakai"
        } else {
            "Kecepatan %.2f kg / minggu".format(Locale.US, profile.rateKgPerWeek).replace('.', ',')
        }
    }

    private fun wireTextInputs() {
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                readNumbers(); recalc()
            }
            override fun afterTextChanged(s: Editable?) {}
        }
        listOf(etAge, etHeight, etWeight, etGoalWeight).forEach { it.addTextChangedListener(watcher) }
        etName.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                profile = profile.copy(name = s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun readNumbers() {
        profile = profile.copy(
            age = etAge.text.toString().toIntOrNull()?.coerceIn(13, 100) ?: profile.age,
            heightCm = etHeight.text.toString().replace(',', '.').toDoubleOrNull()
                ?.coerceIn(120.0, 230.0) ?: profile.heightCm,
            weightKg = etWeight.text.toString().replace(',', '.').toDoubleOrNull()
                ?.coerceIn(30.0, 250.0) ?: profile.weightKg,
            goalWeightKg = etGoalWeight.text.toString().replace(',', '.').toDoubleOrNull()
                ?.coerceIn(30.0, 250.0) ?: profile.goalWeightKg
        )
    }

    // ------------------------------------------------------------------ preview

    private fun recalc() {
        val target = NutritionMath.calorieTarget(profile)
        val macros = NutritionMath.macroTargets(profile)
        val bmr = NutritionMath.bmr(profile)
        val tdee = NutritionMath.tdee(profile)
        val bmi = NutritionMath.bmi(profile.weightKg, profile.heightCm)

        tvTarget.text = "${thousands(target)} kcal"
        tvMacro.text = "P ${macros.proteinG}g · C ${macros.carbsG}g · F ${macros.fatG}g"
        tvFormula.text = "BMR ${thousands(bmr.toInt())} · TDEE ${thousands(tdee.toInt())} kcal · " +
            "BMI %.1f (%s)".format(Locale.US, bmi, NutritionMath.bmiCategory(bmi))

        val weeks = NutritionMath.weeksToGoal(
            profile.weightKg, profile.goalWeightKg, profile.rateKgPerWeek
        )
        tvProjection.text = when {
            profile.goal == Goal.MAINTAIN ->
                "Mode jaga berat: target harian ${thousands(target)} kcal."
            weeks == null || weeks == 0 ->
                "Berat kamu sudah di target ${formatNumber(profile.goalWeightKg)} kg."
            weeks > 104 ->
                "Dengan laju ini butuh lebih dari 2 tahun. Pertimbangkan laju yang lebih cepat."
            else -> "Dengan laju ${formatNumber(profile.rateKgPerWeek)} kg/minggu, " +
                "target ${formatNumber(profile.goalWeightKg)} kg tercapai dalam ± $weeks minggu."
        }
    }

    // -------------------------------------------------------------- confirmation

    /** Shows exactly what changes and only saves after an explicit confirmation. */
    private fun confirmChange() {
        readNumbers()
        if (profile.name.isBlank()) {
            etName.error = "Nama tidak boleh kosong"
            return
        }

        val oldTarget = NutritionMath.calorieTarget(original)
        val newTarget = NutritionMath.calorieTarget(profile)
        val delta = newTarget - oldTarget

        val changed = mutableListOf<String>()
        if (oldTarget != newTarget) {
            changed += "Target harian: ${thousands(oldTarget)} → ${thousands(newTarget)} kcal"
        }
        if (abs(profile.weightKg - original.weightKg) > 0.05) {
            changed += "Berat: ${formatNumber(original.weightKg)} → ${formatNumber(profile.weightKg)} kg"
        }
        if (abs(profile.goalWeightKg - original.goalWeightKg) > 0.05) {
            changed += "Target berat: ${formatNumber(original.goalWeightKg)} → " +
                "${formatNumber(profile.goalWeightKg)} kg"
        }
        if (profile.goal != original.goal) {
            changed += "Tujuan: ${goalLabel(original.goal)} → ${goalLabel(profile.goal)}"
        }
        if (profile.activity != original.activity) {
            changed += "Aktivitas: ${activityLabel(original.activity)} → " +
                "${activityLabel(profile.activity)}"
        }

        if (changed.isEmpty()) {
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Belum ada perubahan")
                .setMessage("Angka dan pilihanmu masih sama dengan program yang sedang berjalan.")
                .setPositiveButton("Oke", null)
                .show()
            return
        }

        val summary = changed.joinToString("\n") +
            "\n\nTarget kalori, makro, dan proyeksi program akan dihitung ulang. " +
            "Riwayat catatan lama tetap tersimpan."

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Yakin ubah program?")
            .setMessage(summary)
            .setNegativeButton("Periksa lagi", null)
            .setPositiveButton("Ya, ubah") { _, _ -> applyChange() }
            .show()
    }

    private fun applyChange() {
        repo.saveProfile(profile)
        // Simpan juga sebagai catatan berat supaya grafik progres ikut bergerak.
        if (abs(profile.weightKg - original.weightKg) > 0.05) {
            com.example.nutridietapp.data.Weights.record(this, repo, repo.todayKey(), profile.weightKg)
        }
        Notify.toast(this, "Program diperbarui")
        finish()
    }

    // ------------------------------------------------------------------ helpers

    private fun goalLabel(goal: Goal): String = when (goal) {
        Goal.LOSE -> "turunkan berat"
        Goal.MAINTAIN -> "jaga berat"
        Goal.GAIN -> "naikkan berat"
    }

    private fun activityLabel(level: ActivityLevel): String = when (level) {
        ActivityLevel.SEDENTARY -> "jarang bergerak"
        ActivityLevel.LIGHT -> "ringan"
        ActivityLevel.MODERATE -> "sedang"
        ActivityLevel.ACTIVE -> "aktif"
        ActivityLevel.VERY_ACTIVE -> "sangat aktif"
    }

    private fun thousands(v: Int): String = String.format(Locale.US, "%,d", v).replace(',', '.')

    private fun formatNumber(v: Double): String =
        if (v == v.roundToInt().toDouble()) v.roundToInt().toString()
        else String.format(Locale.US, "%.1f", v).replace('.', ',')
}
