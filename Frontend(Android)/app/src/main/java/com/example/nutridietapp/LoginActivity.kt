package com.example.nutridietapp

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.nutridietapp.data.AccountData
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.api.ApiConfig
import com.example.nutridietapp.data.api.NutridietApi
import com.example.nutridietapp.data.api.SyncQueue

class LoginActivity : BaseActivity() {

    /** Layar lain (mis. Daftar) bisa mengirim alamat email supaya kolomnya terisi. */
    companion object {
        const val EXTRA_EMAIL = "extra_email"

        /** Batas membuka verifikasi ulang sebelum menampilkan pesan bantuan. */
        const val MAX_CAPTCHA_ATTEMPTS = 2
    }


    private lateinit var emailInput: EditText
    private lateinit var passwordInput: EditText
    private lateinit var btnTogglePassword: ImageButton
    private lateinit var btnSubmit: Button
    private lateinit var btnRegisterLink: TextView
    private lateinit var btnBack: ImageButton
    private lateinit var tvLoginError: TextView
    private lateinit var tvServerStatus: TextView
    private lateinit var loadingView: View

    private var passwordVisible = false


    /**
     * Pendaftaran lewat Google dari layar Masuk.
     *
     * Server memakai endpoint yang sama: kalau akunnya sudah ada -> langsung masuk;
     * kalau belum -> dianggap pendaftaran, jadi harus lolos verifikasi keamanan dulu
     * lalu kode OTP. Di sini disimpan mode CAPTCHA, halaman verifikasinya, dan ID token
     * yang menunggu supaya setelah verifikasi selesai bisa dilanjutkan otomatis.
     */
    private var captchaMode = "puzzle"
    private var captchaPageUrl = ""
    private lateinit var btnGoogle: android.view.View
    private var pendingGoogleIdToken: String? = null
    private var retryGoogleAfterCaptcha = false
    /** Berapa kali verifikasi Cloudflare dibuka untuk satu percobaan daftar. */
    private var captchaAttempts = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A stored Sanctum token means the account is already connected: skip the form.
        if (ApiConfig.isSignedIn(this)) {
            goHome()
            return
        }
        enableEdgeToEdge()
        setContentView(R.layout.activity_login)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        emailInput = findViewById(R.id.emailInput)
        passwordInput = findViewById(R.id.passwordInput)
        btnTogglePassword = findViewById(R.id.togglePasswordBtn)
        btnSubmit = findViewById(R.id.submitLoginBtn)
        btnRegisterLink = findViewById(R.id.btnRegisterLink)
        btnBack = findViewById(R.id.btnBack)
        tvLoginError = findViewById(R.id.tvLoginError)
        tvServerStatus = findViewById(R.id.tvServerStatus)
        loadingView = findViewById(R.id.btnLoading)

        // Diisi dari layar Daftar saat email ternyata sudah punya akun.
        intent.getStringExtra(EXTRA_EMAIL)?.takeIf { it.isNotBlank() }?.let { email ->
            emailInput.setText(email)
            emailInput.setSelection(email.length)
            passwordInput.requestFocus()
        }

        setupPasswordToggle()
        setupClearEmail()
        setupSubmit()
        setupGoogleLogin()
        setupRegisterLink()
        setupBack()
        setupForgotPassword()
        checkServer()
    }

    /**
     * Warns before the user types anything when the app cannot reach the service.
     * Nothing technical is shown on success - the form simply works.
     */
    private fun checkServer() {
        Thread {
            val reachable = NutridietApi.pingServer(this).isSuccess
            runOnUiThread {
                tvServerStatus.visibility = if (reachable) View.GONE else View.VISIBLE
                if (!reachable) tvServerStatus.text = getString(R.string.login_server_down)
            }
        }.apply { isDaemon = true }.start()
    }

    private fun setupPasswordToggle() {
        btnTogglePassword.setOnClickListener {
            passwordVisible = !passwordVisible
            passwordInput.transformationMethod = if (passwordVisible) {
                android.text.method.HideReturnsTransformationMethod.getInstance()
            } else {
                android.text.method.PasswordTransformationMethod.getInstance()
            }
            passwordInput.setSelection(passwordInput.text.length)
            btnTogglePassword.setImageResource(
                if (passwordVisible) R.drawable.ic_visibility_off else R.drawable.ic_visibility
            )
        }
    }

    private fun setupClearEmail() {
        findViewById<ImageButton>(R.id.clearEmailBtn).setOnClickListener {
            emailInput.text.clear()
            emailInput.requestFocus()
        }
    }

    /**
     * Signs in against the Laravel API and stores the Sanctum token. Any entry that was
     * queued while offline is flushed right after a successful login.
     */
    private fun setupSubmit() {
        btnSubmit.setOnClickListener {
            val email = emailInput.text.toString().trim()
            val password = passwordInput.text.toString()
            // Galat lama dibersihkan dulu; dua pesan merah sekaligus membingungkan.
            tvLoginError.visibility = View.GONE
            if (email.isBlank() || password.isBlank()) {
                showError(getString(R.string.login_err_empty))
                return@setOnClickListener
            }
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                showError(getString(R.string.login_err_email))
                emailInput.requestFocus()
                return@setOnClickListener
            }

            setLoading(true)
            Thread {
                val result = NutridietApi.login(this, email, password)
                runOnUiThread {
                    setLoading(false)
                    result
                        .onSuccess { session ->
                            ApiConfig.saveSession(this, session.token, session.name, session.email)
                            ApiConfig.setGuest(this, false)
                            tvLoginError.visibility = View.GONE
                            Notify.toast(this, getString(R.string.login_welcome, session.name))
                            // Akun berganti: buang catatan akun lama, muat milik akun ini,
                            // baru pindah layar supaya nama & angka sudah benar saat tampil.
                            setLoading(true)
                            Thread {
                                AccountData.clearLocal(this)
                                AccountData.hydrate(this)
                                // Server adalah acuan: kalau profil di server sudah lengkap,
                                // jangan pernah menahan pengguna di layar isi data hanya
                                // karena salinan lokal belum sempat termuat.
                                val onboarded = session.onboarded ||
                                    LogRepository.get(this).loadProfile().onboarded
                                runOnUiThread {
                                    setLoading(false)
                                    if (!onboarded) {
                                        startActivity(Intent(this, OnboardingActivity::class.java))
                                        finish()
                                    } else {
                                        Thread { SyncQueue.flush(this) }.start()
                                        goHome()
                                    }
                                }
                            }.apply { isDaemon = true }.start()
                        }
                        .onFailure { error ->
                            showError(error.message ?: getString(R.string.login_err_generic))
                        }
                }
            }.apply { isDaemon = true }.start()
        }
    }

    /**
     * Login satu ketuk: pilih akun Google → ID token → server verifikasi → akun di database.
     * Kalau akun baru, pengguna langsung dibawa ke pengisian data (onboarding).
     */
    private fun setupGoogleLogin() {
        val box = findViewById<android.view.View>(R.id.boxGoogleLogin)
        val button = findViewById<android.view.View>(R.id.btnGoogleLogin)
        btnGoogle = button
        detectCaptchaMode()

        // Tombol Google selalu terlihat. Client ID diambil dari BuildConfig atau dari
        // /api/config, jadi mengisi satu baris di .env server sudah cukup (tanpa build ulang).
        box.visibility = View.VISIBLE
        button.visibility = View.VISIBLE
        GoogleAuth.prepare(this) { /* disiapkan di latar; tombol tetap bisa ditekan */ }

        button.setOnClickListener {
            if (!button.isEnabled) return@setOnClickListener
            if (!GoogleAuth.isConfigured) {
                // Client ID belum terbaca: coba ambil sekali lagi, baru beri tahu.
                setLoading(true)
                GoogleAuth.prepare(this) { ready ->
                    if (isFinishing) return@prepare
                    setLoading(false)
                    if (ready) {
                        startGoogleSignIn(button)
                    } else {
                        Notify.toast(this, getString(R.string.google_not_ready), true)
                    }
                }
                return@setOnClickListener
            }
            startGoogleSignIn(button)
        }
    }


    /**
     * Tombol Google sekarang berupa baris (ikon + teks), bukan MaterialButton, supaya
     * logo berwarnanya tidak ikut di-tint. Nonaktif ditandai dengan alpha karena
     * View.isEnabled saja tidak memblokir sentuhan pada LinearLayout.
     */
    private fun setGoogleEnabled(button: android.view.View, enabled: Boolean) {
        button.isEnabled = enabled
        button.isClickable = enabled
        button.alpha = if (enabled) 1f else 0.6f
    }

    /** Membuka pemilih akun Google lalu menukar ID token dengan sesi aplikasi. */
    private fun startGoogleSignIn(button: android.view.View) {
        run {
            setGoogleEnabled(button, false)
            setLoading(true)
            GoogleAuth.signIn(
                activity = this,
                onToken = { idToken -> exchangeGoogleToken(idToken, button) },
                onError = { message ->
                    setLoading(false)
                    setGoogleEnabled(button, true)
                    showError(message)
                }
            )
        }
    }

    /** Mode CAPTCHA dari server: `puzzle` atau `turnstile` (Cloudflare). */
    private fun detectCaptchaMode() {
        Thread {
            val result = NutridietApi.publicConfig(this)
            runOnUiThread {
                result.onSuccess { json ->
                    captchaMode = json.optString("captcha_mode", "puzzle")
                    captchaPageUrl = json.optString("captcha_page_url", "")
                }
            }
        }.apply { isDaemon = true }.start()
    }

    /** Membuka halaman verifikasi Cloudflare di browser. */
    private fun openTurnstile() {
        // Setelah verifikasi selesai, kembalikan ke layar Masuk (bukan layar Daftar).
        CaptchaStore.setReturnTarget(CaptchaStore.TARGET_LOGIN)
        if (captchaPageUrl.isBlank()) {
            showError(getString(R.string.captcha_loading))
            detectCaptchaMode()
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(captchaPageUrl)))
        } catch (e: Exception) {
            showError("Tidak ada browser untuk membuka verifikasi.")
        }
    }

    private fun butuhCaptcha(message: String): Boolean =
        message.contains("captcha", ignoreCase = true) ||
            message.contains("verifikasi keamanan", ignoreCase = true)

    override fun onResume() {
        super.onResume()
        // Kembali dari browser verifikasi: lanjutkan pendaftaran Google otomatis
        // memakai tiket yang baru diterima, tanpa memilih akun lagi.
        val idToken = pendingGoogleIdToken
        if (retryGoogleAfterCaptcha && idToken != null && CaptchaStore.current() != null) {
            retryGoogleAfterCaptcha = false
            pendingGoogleIdToken = null
            tvLoginError.visibility = View.GONE
            exchangeGoogleToken(idToken, btnGoogle)
        }
    }

    private fun exchangeGoogleToken(idToken: String, button: android.view.View) {
        Thread {
            // Tiket Cloudflare WAJIB ikut dikirim. Sebelumnya tidak, sehingga server
            // terus menjawab "perlu verifikasi" dan browser Cloudflare terbuka berulang.
            val result = NutridietApi.loginWithGoogle(
                this, idToken,
                // Kirim tiket kalau ada, tanpa bergantung pada mode yang mungkin belum
                // terbaca saat layar baru dibuka (itu juga bisa memicu loop).
                captchaTicket = CaptchaStore.current()
            )
            runOnUiThread {
                setLoading(false)
                setGoogleEnabled(button, true)
                result.onSuccess { session ->
                    captchaAttempts = 0
                    // Akun Google baru: server belum membuat akun sebelum OTP terbukti,
                    // jadi belum ada sesi. Lanjut ke layar kode verifikasi.
                    if (session.token.isBlank() && session.pendingToken.isNotEmpty()) {
                        ApiConfig.setPendingVerification(this, true)
                        Notify.toast(this, getString(R.string.google_verify_needed))
                        startActivity(
                            Intent(this, OtpActivity::class.java).apply {
                                putExtra(OtpActivity.EXTRA_EMAIL, session.email)
                                putExtra(OtpActivity.EXTRA_PURPOSE, OtpActivity.PURPOSE_VERIFY)
                                putExtra(OtpActivity.EXTRA_PENDING, session.pendingToken)
                                // Server sudah mengirim kode saat verifikasi selesai.
                                putExtra(OtpActivity.EXTRA_CODE_SENT, true)
                            }
                        )
                        finish()
                        return@onSuccess
                    }
                    if (session.token.isBlank()) {
                        showError(getString(R.string.login_err_no_session))
                        return@onSuccess
                    }
                    ApiConfig.saveSession(this, session.token, session.name, session.email)
                    ApiConfig.setGuest(this, false)
                    AccountData.clearLocal(this)

                    // Pendaftaran pertama lewat Google: kode OTP dikirim ke email,
                    // diverifikasi sekali. Sesudah itu akun langsung masuk Beranda.
                    if (NutridietApi.googleNeedsOtp) {
                        // Belum terverifikasi: kunci akses ke Beranda sampai OTP selesai.
                        ApiConfig.setPendingVerification(this, true)
                        Notify.toast(this, getString(R.string.google_verify_needed))
                        startActivity(
                            Intent(this, OtpActivity::class.java).apply {
                                putExtra(OtpActivity.EXTRA_EMAIL, session.email)
                                putExtra(OtpActivity.EXTRA_PURPOSE, OtpActivity.PURPOSE_VERIFY)
                            }
                        )
                        finish()
                        return@onSuccess
                    }

                    Notify.toast(this, getString(R.string.login_welcome, session.name))
                    val needsOnboarding = !NutridietApi.googleOnboarded
                    goNext(needsOnboarding)
                }.onFailure { error ->
                    val message = error.message ?: getString(R.string.login_err_google)
                    if (butuhCaptcha(message)) {
                        // Akun Google ini belum terdaftar: diperlakukan sebagai pendaftaran.
                        // Selesaikan verifikasi keamanan dulu, lalu lanjut otomatis ke OTP.
                        if (captchaMode == "turnstile") {
                            // Jangan buka verifikasi berulang tanpa henti: kalau sudah
                            // dua kali tetap ditolak, beri tahu pengguna.
                            if (captchaAttempts >= MAX_CAPTCHA_ATTEMPTS) {
                                captchaAttempts = 0
                                CaptchaStore.clear()
                                showError(getString(R.string.captcha_loop_help))
                                return@onFailure
                            }
                            captchaAttempts++
                            pendingGoogleIdToken = idToken
                            retryGoogleAfterCaptcha = true
                            CaptchaStore.clear()
                            Notify.toast(this, getString(R.string.google_captcha_verify_now))
                            openTurnstile()
                        } else {
                            Notify.toast(this, getString(R.string.register_google_first))
                            startActivity(Intent(this, RegisterActivity::class.java))
                        }
                        return@onFailure
                    }
                    showError(message)
                }
            }
        }.apply { isDaemon = true }.start()
    }

    /** Akun baru → isi data dulu; akun lama → langsung beranda. */
    private fun goNext(needsOnboarding: Boolean) {
        if (needsOnboarding) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }
        Thread {
            AccountData.hydrate(this)
            SyncQueue.flush(this)
        }.apply { isDaemon = true }.start()
        goHome()
    }

    private fun setLoading(loading: Boolean) {
        loadingView.visibility = if (loading) View.VISIBLE else View.GONE
        btnSubmit.isEnabled = !loading
        btnSubmit.text = getString(if (loading) R.string.login_loading else R.string.login_submit)
    }

    private fun showError(message: String) {
        tvLoginError.text = message
        tvLoginError.visibility = View.VISIBLE
    }

    private fun goHome() {
        val intent = Intent(this, MainActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
        finish()
    }

    /**
     * "Lupa kata sandi?" now really resets the password: the backend mails a code, the
     * user verifies it, and then picks a new password.
     */
    private fun setupForgotPassword() {
        findViewById<TextView>(R.id.btnForgotPassword).setOnClickListener {
            val input = EditText(this).apply {
                hint = getString(R.string.s_hint_email)
                inputType = android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                setText(emailInput.text.toString().trim())
                setSelection(text.length)
            }
            val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.login_reset_title)
                .setMessage(R.string.login_reset_msg)
                .setView(input)
                .setNegativeButton(R.string.s_batal, null)
                .setPositiveButton(R.string.login_reset_send, null)
                .create()

            dialog.setOnShowListener {
                dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                    .setOnClickListener {
                        val email = input.text.toString().trim()
                        if (email.isBlank()) {
                            input.error = getString(R.string.login_err_email_required)
                            return@setOnClickListener
                        }
                        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                            .isEnabled = false
                        Thread {
                            val result = NutridietApi.requestOtp(this, email, OtpActivity.PURPOSE_RESET)
                            runOnUiThread {
                                result.onSuccess {
                                    dialog.dismiss()
                                    Notify.toast(this, getString(R.string.login_reset_sent, email))
                                    startActivity(
                                        Intent(this, OtpActivity::class.java).apply {
                                            putExtra(OtpActivity.EXTRA_EMAIL, email)
                                            putExtra(
                                                OtpActivity.EXTRA_PURPOSE, OtpActivity.PURPOSE_RESET
                                            )
                                        }
                                    )
                                }.onFailure { error ->
                                    dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                                        .isEnabled = true
                                    Notify.toast(
                                        this,
                                        error.message ?: getString(R.string.login_reset_failed),
                                        true
                                    )
                                }
                            }
                        }.start()
                    }
            }
            dialog.show()
        }
    }

    private fun setupRegisterLink() {
        btnRegisterLink.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
    }

    private fun setupBack() {
        btnBack.setOnClickListener { finish() }
    }
}
