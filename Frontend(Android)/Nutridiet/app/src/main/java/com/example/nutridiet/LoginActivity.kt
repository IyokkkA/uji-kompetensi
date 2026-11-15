package com.example.nutridiet

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.util.Patterns
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class LoginActivity : AppCompatActivity() {

    private lateinit var etIdentifier: EditText
    private lateinit var etPassword: EditText
    private lateinit var cbRemember: CheckBox
    private lateinit var btnLogin: FrameLayout
    private lateinit var tvLoginLabel: TextView
    private lateinit var ivLoginIcon: ImageView

    private var isPasswordVisible = false
    private var isLoading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.applySaved(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        etIdentifier = findViewById(R.id.etIdentifier)
        etPassword = findViewById(R.id.etPassword)
        cbRemember = findViewById(R.id.cbRemember)
        btnLogin = findViewById(R.id.btnLogin)
        tvLoginLabel = findViewById(R.id.tvLoginLabel)
        ivLoginIcon = findViewById(R.id.ivLoginIcon)

        findViewById<ImageButton>(R.id.btnTogglePassword).setOnClickListener {
            isPasswordVisible = !isPasswordVisible
            val sel = etPassword.selectionEnd
            etPassword.transformationMethod = if (isPasswordVisible)
                HideReturnsTransformationMethod.getInstance()
            else PasswordTransformationMethod.getInstance()
            (it as ImageButton).setImageResource(
                if (isPasswordVisible) R.drawable.ic_eye_off else R.drawable.ic_eye
            )
            etPassword.setSelection(sel.coerceAtLeast(0))
        }

        btnLogin.setOnClickListener { onLoginClicked() }
        findViewById<TextView>(R.id.tvForgotPassword).setOnClickListener {
            AppDialogs.showForgot(this)
        }
        findViewById<FrameLayout>(R.id.btnGoogleLogin).setOnClickListener {
            AppDialogs.showSocialDemo(this, "Google") { continueAsGuest("Google") }
        }
        findViewById<FrameLayout>(R.id.btnAppleLogin).setOnClickListener {
            AppDialogs.showSocialDemo(this, "Apple") { continueAsGuest("Apple") }
        }
        findViewById<TextView>(R.id.tvRegister).setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
    }

    private fun onLoginClicked() {
        if (isLoading) return
        val id = etIdentifier.text.toString().trim()
        val pass = etPassword.text.toString()

        if (id.isEmpty()) { etIdentifier.error = getString(R.string.err_identifier_empty); etIdentifier.requestFocus(); return }
        val isPhone = id.all { it.isDigit() || it == '+' || it == ' ' || it == '-' }
        if (!isPhone && !Patterns.EMAIL_ADDRESS.matcher(id).matches()) {
            etIdentifier.error = getString(R.string.err_identifier_invalid); etIdentifier.requestFocus(); return
        }
        if (pass.length < 8) { etPassword.error = getString(R.string.err_pass_short); etPassword.requestFocus(); return }

        setLoading(true, getString(R.string.btn_login_loading))
        Thread {
            val result = ApiService.get(this).login(id, pass)
            Handler(Looper.getMainLooper()).post {
                if (result.success) {
                    // Simpan sesi ke SharedPreferences
                    UserPrefs.saveLogin(
                        this,
                        result.name ?: id,
                        id,
                        result.token,
                        cbRemember.isChecked
                    )
                    // Sinkronisasi profil dari backend (/api/me)
                    if (result.token != null) {
                        val me = ApiService.get(this).getMe()
                        if (me.success && me.data != null) {
                            val j = me.data!!
                            val name = j.optString("name", result.name ?: id)
                            val email = j.optString("email", id)
                            val goal = j.optString("goal", "weight_loss")
                            UserPrefs.save(this, name, email, goal, result.token)
                        }
                    }
                    setLoading(false, getString(R.string.btn_login))
                    Toast.makeText(this, getString(R.string.btn_login_success), Toast.LENGTH_SHORT).show()
                    Handler(Looper.getMainLooper()).postDelayed({
                        startActivity(Intent(this, MainActivity::class.java))
                        overridePendingTransition(R.anim.activity_enter, R.anim.activity_exit)
                        finish()
                    }, 800)
                } else {
                    setLoading(false, getString(R.string.btn_login))
                    Toast.makeText(this, result.message.ifEmpty { "Gagal masuk" }, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun setLoading(loading: Boolean, text: String) {
        isLoading = loading
        btnLogin.isClickable = !loading
        btnLogin.isFocusable = !loading
        tvLoginLabel.text = text
    }

    private fun continueAsGuest(provider: String) {
        UserPrefs.saveLogin(this, "Pengguna $provider", "guest_${provider.lowercase()}@nutridiet.id", null, true)
        Toast.makeText(this, getString(R.string.btn_login_success), Toast.LENGTH_SHORT).show()
        startActivity(Intent(this, MainActivity::class.java))
        overridePendingTransition(R.anim.activity_enter, R.anim.activity_exit)
        finish()
    }
}
