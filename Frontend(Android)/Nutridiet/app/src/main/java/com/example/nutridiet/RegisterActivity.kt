package com.example.nutridiet

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.util.Patterns
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class RegisterActivity : AppCompatActivity() {

    private lateinit var etFullName: EditText
    private lateinit var etEmail: EditText
    private lateinit var etPassword: EditText
    private lateinit var etConfirm: EditText
    private lateinit var btnTogglePassword: ImageButton
    private lateinit var cbTerms: CheckBox
    private lateinit var btnRegister: Button
    private lateinit var btnGoogle: Button
    private lateinit var tvLogin: TextView

    private lateinit var goalCardLoss: LinearLayout
    private lateinit var goalCardMaintain: LinearLayout
    private lateinit var goalCardBulk: LinearLayout
    private lateinit var checkLoss: FrameLayout
    private lateinit var checkMaintain: FrameLayout
    private lateinit var checkBulk: FrameLayout

    private var selectedGoal = "weight_loss"
    private var isPasswordVisible = false
    private var isLoading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.applySaved(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_register)

        etFullName = findViewById(R.id.etFullName)
        etEmail = findViewById(R.id.etEmail)
        etPassword = findViewById(R.id.etPassword)
        etConfirm = findViewById(R.id.etConfirm)
        btnTogglePassword = findViewById(R.id.btnTogglePassword)
        cbTerms = findViewById(R.id.cbTerms)
        btnRegister = findViewById(R.id.btnRegister)
        btnGoogle = findViewById(R.id.btnGoogle)
        tvLogin = findViewById(R.id.tvLogin)
        goalCardLoss = findViewById(R.id.goalCardLoss)
        goalCardMaintain = findViewById(R.id.goalCardMaintain)
        goalCardBulk = findViewById(R.id.goalCardBulk)
        checkLoss = findViewById(R.id.checkLoss)
        checkMaintain = findViewById(R.id.checkMaintain)
        checkBulk = findViewById(R.id.checkBulk)

        btnTogglePassword.setOnClickListener {
            isPasswordVisible = !isPasswordVisible
            val sel = etPassword.selectionEnd
            if (isPasswordVisible) {
                etPassword.transformationMethod = HideReturnsTransformationMethod.getInstance()
                btnTogglePassword.setImageResource(android.R.drawable.ic_menu_view)
            } else {
                etPassword.transformationMethod = PasswordTransformationMethod.getInstance()
                btnTogglePassword.setImageResource(R.drawable.ic_eye)
            }
            etPassword.setSelection(sel.coerceAtLeast(0))
        }

        goalCardLoss.setOnClickListener { selectGoal("weight_loss") }
        goalCardMaintain.setOnClickListener { selectGoal("maintenance") }
        goalCardBulk.setOnClickListener { selectGoal("healthy_bulk") }
        selectGoal("weight_loss")

        btnRegister.setOnClickListener { onRegisterClicked() }
        btnGoogle.setOnClickListener {
            AppDialogs.showSocialDemo(this, "Google") {
                UserPrefs.save(this, "Pengguna Google", "guest_google@nutridiet.id", selectedGoal, null)
                startActivity(Intent(this, MainActivity::class.java))
                overridePendingTransition(R.anim.activity_enter, R.anim.activity_exit)
                finish()
            }
        }
        tvLogin.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
            overridePendingTransition(R.anim.activity_enter, R.anim.activity_exit)
            finish()
        }
    }

    private fun selectGoal(goalKey: String) {
        selectedGoal = goalKey
        val cards = listOf(goalCardLoss, goalCardMaintain, goalCardBulk)
        val checks = listOf(checkLoss, checkMaintain, checkBulk)
        cards.forEach { it.setBackgroundResource(R.drawable.bg_goal) }
        checks.forEach { it.setBackgroundResource(R.drawable.bg_field) }
        when (goalKey) {
            "weight_loss" -> {
                goalCardLoss.setBackgroundResource(R.drawable.bg_goal_selected)
                checkLoss.setBackgroundResource(R.drawable.bg_btn_primary)
            }
            "maintenance" -> {
                goalCardMaintain.setBackgroundResource(R.drawable.bg_goal_selected)
                checkMaintain.setBackgroundResource(R.drawable.bg_btn_primary)
            }
            "healthy_bulk" -> {
                goalCardBulk.setBackgroundResource(R.drawable.bg_goal_selected)
                checkBulk.setBackgroundResource(R.drawable.bg_btn_primary)
            }
        }
    }

    private fun onRegisterClicked() {
        if (isLoading) return
        val name = etFullName.text.toString().trim()
        val email = etEmail.text.toString().trim()
        val pass = etPassword.text.toString()
        val confirm = etConfirm.text.toString()

        if (name.isEmpty()) { etFullName.error = getString(R.string.err_name_empty); etFullName.requestFocus(); return }
        if (email.isEmpty()) { etEmail.error = getString(R.string.err_email_empty); etEmail.requestFocus(); return }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { etEmail.error = getString(R.string.err_email_invalid); etEmail.requestFocus(); return }
        if (pass.length < 8) { etPassword.error = getString(R.string.err_pass_short); etPassword.requestFocus(); return }
        if (confirm != pass) { etConfirm.error = getString(R.string.err_confirm_mismatch); etConfirm.requestFocus(); return }
        if (!cbTerms.isChecked) { Toast.makeText(this, getString(R.string.err_terms), Toast.LENGTH_SHORT).show(); return }

        setLoading(true)
        Thread {
            val result = ApiService.get(this).register(name, email, pass, confirm, selectedGoal)
            Handler(Looper.getMainLooper()).post {
                if (result.success) {
                    UserPrefs.save(this, name, email, selectedGoal, result.token)
                    setLoading(false)
                    btnRegister.text = getString(R.string.btn_success)
                    Toast.makeText(this, getString(R.string.btn_success), Toast.LENGTH_SHORT).show()
                    Handler(Looper.getMainLooper()).postDelayed({
                        startActivity(Intent(this, MainActivity::class.java))
                        overridePendingTransition(R.anim.activity_enter, R.anim.activity_exit)
                        finish()
                    }, 800)
                } else {
                    setLoading(false)
                    Toast.makeText(this, result.message.ifEmpty { "Gagal daftar" }, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun setLoading(loading: Boolean) {
        isLoading = loading
        btnRegister.isEnabled = !loading
        btnRegister.text = if (loading) getString(R.string.btn_loading) else getString(R.string.btn_register)
    }
}
