package com.example.nutridietapp

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Base64
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.nutridietapp.data.AccountData
import com.example.nutridietapp.data.api.ApiConfig
import com.example.nutridietapp.data.api.NutridietApi

/**
 * Layar Daftar. Tampilannya sengaja mengikuti layar Masuk: judul besar, kolom
 * bergaris dengan ikon, pemisah "atau", dan tombol Google berlogo. Verifikasi
 * email (OTP) tetap dilakukan sekali di layar berikutnya sebelum akun dibuat.
 */
class RegisterActivity : BaseActivity() {

    private lateinit var inputName: EditText
    private lateinit var inputEmail: EditText
    private lateinit var inputPassword: EditText
    private lateinit var inputConfirmPassword: EditText
    private lateinit var btnTogglePassword: ImageButton
    private lateinit var btnTogglePassword2: ImageButton
    private lateinit var btnSubmit: Button
    private lateinit var btnLoginLink: TextView
    private lateinit var btnBack: ImageButton
    private lateinit var tvError: TextView
    private lateinit var imgCaptchaBg: ImageView
    private lateinit var imgCaptchaPiece: ImageView
    private lateinit var seekCaptcha: android.widget.SeekBar
    private lateinit var btnCaptchaRefresh: TextView

    /** Token CAPTCHA terakhir dari server; wajib dikirim saat akun dibuat. */
    private var captchaToken: String? = null
    /** `puzzle` (bawaan server) atau `turnstile` (Cloudflare, diselesaikan di browser). */
    private var captchaMode = "puzzle"
    private var captchaPageUrl = ""
    private lateinit var turnstileBox: View
    private lateinit var btnTurnstile: TextView
    private lateinit var tvTurnstileStatus: TextView
    private lateinit var tvCaptchaHint: TextView
    private lateinit var captchaFrame: View
    private lateinit var seekRow: View
    private lateinit var btnGoogle: View
    /** ID token Google yang menunggu verifikasi CAPTCHA (akun baru). */
    private var pendingGoogleIdToken: String? = null
    private var retryGoogleAfterCaptcha = false
    /** Berapa kali verifikasi Cloudflare dibuka untuk satu percobaan daftar. */
    private var captchaAttempts = 0

    private companion object {
        /** Batas membuka verifikasi ulang sebelum menampilkan pesan bantuan. */
        const val MAX_CAPTCHA_ATTEMPTS = 2
    }
    /** Perbandingan ukuran potongan terhadap latar (dari server). */
    private var captchaPieceRatio = 46f / 300f
    private var captchaGapTopRatio = 0.2f

    private var selectedGoal = "loss"
    private var termsChecked = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_register)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        inputName = findViewById(R.id.inputName)
        inputEmail = findViewById(R.id.inputEmail)
        inputPassword = findViewById(R.id.inputPassword)
        inputConfirmPassword = findViewById(R.id.inputConfirmPassword)
        btnTogglePassword = findViewById(R.id.btnTogglePassword)
        btnTogglePassword2 = findViewById(R.id.btnTogglePassword2)
        btnSubmit = findViewById(R.id.btnSubmitRegister)
        btnLoginLink = findViewById(R.id.btnLoginLink)
        btnBack = findViewById(R.id.btnBack)
        imgCaptchaBg = findViewById(R.id.imgCaptchaBg)
        imgCaptchaPiece = findViewById(R.id.imgCaptchaPiece)
        seekCaptcha = findViewById(R.id.seekCaptcha)
        btnCaptchaRefresh = findViewById(R.id.btnCaptchaRefresh)
        tvError = findViewById(R.id.tvRegisterError)

        setupPasswordToggle(btnTogglePassword, inputPassword)
        setupPasswordToggle(btnTogglePassword2, inputConfirmPassword)
        setupGoals()
        setupTerms()
        setupSubmit()
        setupGoogleRegister()
        btnLoginLink.setOnClickListener { finish() }
        btnBack.setOnClickListener { finish() }
        btnCaptchaRefresh.setOnClickListener { loadCaptcha() }

        // Mode CAPTCHA ditentukan server (puzzle atau Cloudflare Turnstile), jadi aplikasi
        // tidak perlu dibangun ulang kalau penyedianya diganti.
        turnstileBox = findViewById(R.id.turnstileBox)
        btnTurnstile = findViewById(R.id.btnTurnstile)
        tvTurnstileStatus = findViewById(R.id.tvTurnstileStatus)
        tvCaptchaHint = findViewById(R.id.tvCaptchaHint)
        captchaFrame = findViewById(R.id.captchaFrame)
        seekRow = findViewById<View>(R.id.seekCaptcha).parent as View
        btnTurnstile.setOnClickListener { openTurnstile() }

        detectCaptchaMode()
    }

    /**
     * Menanyakan ke server CAPTCHA mana yang dipakai.
     *
     * `puzzle` -> kartu geser seperti biasa. `turnstile` -> tombol yang membuka halaman
     * Cloudflare di browser, lalu tiket hasil verifikasi dipakai saat meminta OTP.
     */
    private fun detectCaptchaMode() {
        Thread {
            val result = NutridietApi.publicConfig(this)
            runOnUiThread {
                result.onSuccess { json ->
                    captchaMode = json.optString("captcha_mode", "puzzle")
                    captchaPageUrl = json.optString("captcha_page_url", "")
                }
                if (captchaMode == "turnstile") applyTurnstileMode() else loadCaptcha()
            }
        }.apply { isDaemon = true }.start()
    }

    /**
     * Memastikan bukti CAPTCHA sudah ada sebelum meminta kode OTP.
     *
     * Mode `turnstile`: tiket dari browser wajib ada (kalau belum, browser dibuka).
     * Mode `puzzle`: gambar captcha + posisi geser wajib terisi.
     */
    private fun captchaSiap(): Boolean {
        if (captchaMode == "turnstile") {
            if (CaptchaStore.current() != null) return true
            showError(getString(R.string.captcha_turnstile_needed))
            openTurnstile()
            return false
        }
        if (captchaToken == null) {
            showError(getString(R.string.captcha_err_empty))
            loadCaptcha()
            return false
        }
        if (seekCaptcha.progress <= 0) {
            showError(getString(R.string.captcha_err_empty))
            return false
        }
        return true
    }

    /** Menyembunyikan puzzle dan menampilkan bagian verifikasi Cloudflare. */
    private fun applyTurnstileMode() {
        captchaFrame.visibility = View.GONE
        seekRow.visibility = View.GONE
        turnstileBox.visibility = View.VISIBLE
        tvCaptchaHint.setText(R.string.captcha_turnstile_hint)
        refreshTurnstileStatus()
    }

    private fun refreshTurnstileStatus() {
        if (captchaMode != "turnstile") return
        val verified = CaptchaStore.current() != null
        tvTurnstileStatus.setText(
            if (verified) R.string.captcha_turnstile_done else R.string.captcha_turnstile_wait
        )
    }

    /**
     * Membuka halaman verifikasi Cloudflare di browser.
     *
     * Widget Turnstile adalah halaman web, jadi tidak bisa digambar di form ini. Setelah
     * selesai, browser kembali ke aplikasi lewat `nutridiet://captcha?ticket=...`.
     */
    private fun openTurnstile() {
        CaptchaStore.setReturnTarget(CaptchaStore.TARGET_REGISTER)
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

    override fun onResume() {
        super.onResume()
        // Kembali dari browser: tiket biasanya sudah tersimpan.
        refreshTurnstileStatus()

        // Pendaftaran Google yang tertunda: lanjutkan otomatis memakai tiket baru.
        val idToken = pendingGoogleIdToken
        if (retryGoogleAfterCaptcha && idToken != null && CaptchaStore.current() != null) {
            retryGoogleAfterCaptcha = false
            pendingGoogleIdToken = null
            tvError.visibility = View.GONE
            setGoogleEnabled(btnGoogle, false)
            exchangeGoogleToken(idToken, btnGoogle)
        }
    }

    /** Pesan dari server yang berarti "CAPTCHA belum/tidak lolos". */
    private fun butuhCaptcha(message: String): Boolean =
        message.contains("captcha", ignoreCase = true) ||
            message.contains("verifikasi keamanan", ignoreCase = true)

    /**
     * Meminta CAPTCHA baru ke server.
     *
     * Gambar datang sebagai PNG base64, jadi tidak perlu pustaka pemuat gambar dan
     * tetap tampil walau HP hanya terhubung ke PC lewat `adb reverse` (tanpa internet).
     */
    private fun loadCaptcha() {
        captchaToken = null
        seekCaptcha.progress = 0
        btnCaptchaRefresh.isEnabled = false
        imgCaptchaBg.setImageDrawable(null)
        imgCaptchaPiece.visibility = android.view.View.INVISIBLE
        Thread {
            val result = NutridietApi.captcha(this)
            runOnUiThread {
                btnCaptchaRefresh.isEnabled = true
                result.onSuccess { captcha ->
                    captchaToken = captcha.token
                    captchaPieceRatio = captcha.pieceSize.toFloat() / captcha.width.toFloat()
                    captchaGapTopRatio = captcha.gapTop.toFloat() / captcha.height.toFloat()
                    decodeCaptcha(captcha.bg)?.let { imgCaptchaBg.setImageBitmap(it) }
                    decodeCaptcha(captcha.piece)?.let {
                        imgCaptchaPiece.setImageBitmap(it)
                        imgCaptchaPiece.visibility = android.view.View.VISIBLE
                    }
                    // Potongan dirapikan setelah ukuran latar diketahui.
                    imgCaptchaBg.post {
                        placePiece(seekCaptcha.progress)
                        seekCaptcha.setOnSeekBarChangeListener(object :
                            android.widget.SeekBar.OnSeekBarChangeListener {
                            override fun onProgressChanged(
                                bar: android.widget.SeekBar?, progress: Int, fromUser: Boolean
                            ) {
                                placePiece(progress)
                            }

                            override fun onStartTrackingTouch(bar: android.widget.SeekBar?) {}
                            override fun onStopTrackingTouch(bar: android.widget.SeekBar?) {}
                        })
                    }
                }.onFailure { error ->
                    showError(error.message ?: getString(R.string.captcha_loading))
                }
            }
        }.apply { isDaemon = true }.start()
    }

    /** Menempatkan potongan sesuai posisi geser (0-100%), di ketinggian lubang. */
    private fun placePiece(progress: Int) {
        val frameW = imgCaptchaBg.width
        val frameH = imgCaptchaBg.height
        if (frameW <= 0 || frameH <= 0) return

        val pieceW = (frameW * captchaPieceRatio).toInt().coerceAtLeast(24)
        imgCaptchaPiece.layoutParams = imgCaptchaPiece.layoutParams.apply {
            width = pieceW
            height = pieceW
        }
        // Geser 0% = paling kiri; 100% = paling kanan (frame - potongan).
        imgCaptchaPiece.translationX = progress / 100f * (frameW - pieceW)
        imgCaptchaPiece.translationY = (frameH * captchaGapTopRatio)
            .coerceAtMost((frameH - pieceW).toFloat())
    }

    /** "data:image/png;base64,...." -> Bitmap. */
    private fun decodeCaptcha(dataUri: String): android.graphics.Bitmap? {
        return try {
            val raw = dataUri.substringAfter(',', dataUri)
            val bytes = Base64.decode(raw, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    private fun setupPasswordToggle(button: ImageButton, field: EditText) {
        var showing = false
        button.setOnClickListener {
            showing = !showing
            field.transformationMethod = if (showing) {
                HideReturnsTransformationMethod.getInstance()
            } else {
                PasswordTransformationMethod.getInstance()
            }
            field.setSelection(field.text.length)
            button.setImageResource(
                if (showing) R.drawable.ic_visibility_off else R.drawable.ic_visibility
            )
        }
    }

    /**
     * Tiga pilihan tujuan. Dipakai chip ringkas (bukan tiga kartu besar) supaya
     * layar Daftar tetap seringkas layar Masuk.
     */
    private fun setupGoals() {
        val options = mapOf(
            "loss" to findViewById<TextView>(R.id.goalLoss),
            "maintenance" to findViewById<TextView>(R.id.goalMaintenance),
            "bulk" to findViewById<TextView>(R.id.goalBulk)
        )

        fun paint() {
            options.forEach { (key, view) ->
                val active = key == selectedGoal
                view.setBackgroundColor(
                    ContextCompat.getColor(
                        this,
                        if (active) R.color.tag_positive_bg else R.color.card_bg
                    )
                )
                view.setTextColor(
                    ContextCompat.getColor(
                        this,
                        if (active) R.color.primary else R.color.on_surface
                    )
                )
            }
        }

        options.forEach { (key, view) ->
            view.setOnClickListener {
                selectedGoal = key
                paint()
            }
        }
        paint()
    }

    private fun setupTerms() {
        val checkContainer = findViewById<View>(R.id.checkboxTerms)
        val checkView = findViewById<ImageView>(R.id.termsCheck)
        fun paint() {
            checkView.setImageResource(
                if (termsChecked) R.drawable.ic_radio_checked else R.drawable.ic_radio_unchecked
            )
        }
        paint()
        checkContainer.setOnClickListener {
            termsChecked = !termsChecked
            paint()
        }
    }

    /**
     * Bagian kata sandi yang belum terpenuhi (kosong kalau sudah kuat).
     *
     * Daftar yang dikembalikan dipakai langsung di pesan galat, misalnya
     * "Kata sandi minimal 8 karakter dan harus memuat: simbol, angka".
     */
    private fun bagianKataSandiKurang(password: String): List<String> {
        val kurang = mutableListOf<String>()
        if (password.length < 8) kurang.add(getString(R.string.password_rule_length))
        if (password.none { it.isUpperCase() }) kurang.add(getString(R.string.password_rule_upper))
        if (password.none { it.isLowerCase() }) kurang.add(getString(R.string.password_rule_lower))
        if (password.none { it.isDigit() }) kurang.add(getString(R.string.password_rule_digit))
        if (password.none { !it.isLetterOrDigit() }) kurang.add(getString(R.string.password_rule_symbol))
        return kurang
    }

    private fun setupSubmit() {
        btnSubmit.setOnClickListener {
            val name = inputName.text.toString().trim()
            val email = inputEmail.text.toString().trim()
            val password = inputPassword.text.toString()
            val confirm = inputConfirmPassword.text.toString()

            // Galat ditulis di layar, bukan toast sekilas: pengguna bisa membacanya
            // sambil memperbaiki isian.
            tvError.visibility = View.GONE
            if (name.isBlank() || email.isBlank() || password.isBlank()) {
                showError(getString(R.string.register_err_empty))
                return@setOnClickListener
            }
            // Aturan kata sandi untuk akun BARU: minimal 8 karakter + huruf besar,
            // huruf kecil, angka, dan simbol. Akun lama tidak terpengaruh.
            val kurang = bagianKataSandiKurang(password)
            if (kurang.isNotEmpty()) {
                showError(getString(R.string.register_err_password, kurang.joinToString(", ")))
                return@setOnClickListener
            }
            if (password != confirm) {
                showError(getString(R.string.register_err_confirm))
                return@setOnClickListener
            }
            if (!termsChecked) {
                showError(getString(R.string.register_err_terms))
                return@setOnClickListener
            }
            // CAPTCHA: puzzle geser, atau tiket Cloudflare hasil verifikasi di browser.
            if (!captchaSiap()) return@setOnClickListener
            val captchaAnswer = seekCaptcha.progress.toString()

            btnSubmit.text = getString(R.string.s_mengirim_kode)
            btnSubmit.isEnabled = false
            Thread {
                // CAPTCHA ikut dikirim di sini: server memeriksanya SEBELUM mengirim kode
                // OTP, jadi tidak ada email verifikasi tanpa puzzle yang benar.
                val result = NutridietApi.requestOtp(
                    this, email, OtpActivity.PURPOSE_REGISTER,
                    captchaToken = if (captchaMode == "turnstile") null else captchaToken,
                    captchaAnswer = if (captchaMode == "turnstile") null else captchaAnswer,
                    captchaTicket = CaptchaStore.current()
                )
                runOnUiThread {
                    btnSubmit.text = getString(R.string.s_daftar_sekarang_2)
                    btnSubmit.isEnabled = true
                    result.onSuccess {
                        startActivity(
                            Intent(this, OtpActivity::class.java).apply {
                                putExtra(OtpActivity.EXTRA_EMAIL, email)
                                putExtra(OtpActivity.EXTRA_NAME, name)
                                putExtra(OtpActivity.EXTRA_PASSWORD, password)
                                putExtra(OtpActivity.EXTRA_GOAL, goalKey())
                                putExtra(OtpActivity.EXTRA_PURPOSE, OtpActivity.PURPOSE_REGISTER)
                                putExtra(OtpActivity.EXTRA_CAPTCHA_TOKEN, captchaToken)
                                putExtra(OtpActivity.EXTRA_CAPTCHA_ANSWER, captchaAnswer)
                            }
                        )
                    }.onFailure { error ->
                        val message = error.message ?: getString(R.string.register_err_send)
                        if (message.contains("sudah terdaftar", ignoreCase = true)) {
                            offerLoginInstead(email)
                        } else {
                            showError(message)
                            // CAPTCHA ditolak / kedaluwarsa: siapkan bukti baru supaya
                            // pengguna bisa mencoba lagi tanpa menutup layar.
                            if (message.contains("captcha", ignoreCase = true)
                                || message.contains("verifikasi keamanan", ignoreCase = true)
                            ) {
                                if (captchaMode == "turnstile") {
                                    CaptchaStore.clear()
                                    refreshTurnstileStatus()
                                    openTurnstile()
                                } else {
                                    loadCaptcha()
                                }
                            }
                        }
                    }
                }
            }.apply { isDaemon = true }.start()
        }
    }

    private fun goalKey(): String = when (selectedGoal) {
        "bulk" -> "healthy_bulk"
        "maintenance" -> "maintenance"
        else -> "weight_loss"
    }

    /** Email sudah punya akun: antar ke layar Masuk dengan email terisi. */
    private fun offerLoginInstead(email: String) {
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.register_email_taken_title)
            .setMessage(getString(R.string.register_email_taken_body, email))
            .setPositiveButton(R.string.s_masuk) { _, _ ->
                startActivity(
                    Intent(this, LoginActivity::class.java).putExtra(LoginActivity.EXTRA_EMAIL, email)
                )
                finish()
            }
            .setNegativeButton(R.string.s_batal, null)
            .show()
    }

    /**
     * Daftar dengan Google: pemilih akun Google → server membuat akun → OTP sekali
     * untuk pendaftaran pertama. Akun yang sudah pernah terdaftar langsung masuk.
     */
    private fun setupGoogleRegister() {
        val button = findViewById<View>(R.id.btnGoogleRegister)
        btnGoogle = button
        GoogleAuth.prepare(this) { /* disiapkan di latar */ }

        button.setOnClickListener {
            if (!button.isEnabled) return@setOnClickListener
            if (!termsChecked) {
                showError(getString(R.string.register_err_terms))
                return@setOnClickListener
            }
            // CAPTCHA untuk pendaftaran Google diminta SETELAH akun dipilih, karena
            // hanya akun yang belum terdaftar yang perlu diverifikasi. Urutannya:
            // pilih akun Google -> verifikasi Cloudflare -> kode OTP.
            if (!GoogleAuth.isConfigured) {
                setGoogleEnabled(button, false)
                GoogleAuth.prepare(this) { ready ->
                    if (isFinishing) return@prepare
                    setGoogleEnabled(button, true)
                    if (ready) startGoogleSignUp(button) else showError(getString(R.string.google_not_ready))
                }
                return@setOnClickListener
            }
            startGoogleSignUp(button)
        }
    }

    private fun startGoogleSignUp(button: View) {
        tvError.visibility = View.GONE
        setGoogleEnabled(button, false)
        GoogleAuth.signIn(
            activity = this,
            onToken = { idToken -> exchangeGoogleToken(idToken, button) },
            onError = { message ->
                setGoogleEnabled(button, true)
                showError(message)
            }
        )
    }

    private fun exchangeGoogleToken(idToken: String, button: View) {
        // CAPTCHA ikut dikirim: server mewajibkannya saat akun Google dibuat pertama kali.
        val token = captchaToken
        val answer = seekCaptcha.progress.toString()
        Thread {
            val result = NutridietApi.loginWithGoogle(
                this, idToken,
                captchaToken = if (captchaMode == "turnstile") null else token,
                captchaAnswer = if (captchaMode == "turnstile") null else answer,
                captchaTicket = if (captchaMode == "turnstile") CaptchaStore.current() else null
            )
            runOnUiThread {
                setGoogleEnabled(button, true)
                result.onSuccess { session ->
                    // Pendaftaran Google yang belum selesai: server belum membuat akun,
                    // jadi belum ada sesi. Lanjutkan ke verifikasi kode OTP dulu.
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
                        return@onSuccess showError(getString(R.string.login_err_no_session))
                    }
                    ApiConfig.saveSession(this, session.token, session.name, session.email)
                    ApiConfig.setGuest(this, false)
                    AccountData.clearLocal(this)

                    if (NutridietApi.googleNeedsOtp) {
                        ApiConfig.setPendingVerification(this, true)
                        Notify.toast(this, getString(R.string.google_verify_needed))
                        startActivity(
                            Intent(this, OtpActivity::class.java).apply {
                                putExtra(OtpActivity.EXTRA_EMAIL, session.email)
                                putExtra(OtpActivity.EXTRA_PURPOSE, OtpActivity.PURPOSE_VERIFY)
                            }
                        )
                    } else if (NutridietApi.googleOnboarded) {
                        // Akun lama (profil sudah lengkap di server): langsung Beranda,
                        // tetapi data akun ini dimuat dulu supaya angka yang tampil benar.
                        Notify.toast(this, getString(R.string.login_welcome, session.name))
                        Thread {
                            AccountData.hydrate(this)
                            com.example.nutridietapp.data.api.SyncQueue.flush(this)
                        }.apply { isDaemon = true }.start()
                        startActivity(Intent(this, MainActivity::class.java))
                    } else {
                        // Akun Google yang profilnya belum lengkap: lanjut isi data.
                        Notify.toast(this, getString(R.string.login_welcome, session.name))
                        startActivity(
                            Intent(this, OnboardingActivity::class.java).apply {
                                putExtra(OnboardingActivity.EXTRA_EDIT, false)
                            }
                        )
                    }
                    finish()
                }.onFailure { error ->
                    val message = error.message ?: getString(R.string.register_err_send)
                    showError(message)
                    // Akun Google ini belum terdaftar: server minta verifikasi keamanan
                    // dulu. Simpan ID token-nya supaya bisa dilanjutkan otomatis setelah
                    // verifikasi selesai (tanpa memilih akun Google lagi).
                    if (butuhCaptcha(message)) {
                        if (captchaMode == "turnstile") {
                            if (captchaAttempts >= MAX_CAPTCHA_ATTEMPTS) {
                                captchaAttempts = 0
                                CaptchaStore.clear()
                                refreshTurnstileStatus()
                                showError(getString(R.string.captcha_loop_help))
                                return@onFailure
                            }
                            captchaAttempts++
                            pendingGoogleIdToken = idToken
                            retryGoogleAfterCaptcha = true
                            CaptchaStore.clear()
                            refreshTurnstileStatus()
                            openTurnstile()
                        } else {
                            loadCaptcha()
                            showError(getString(R.string.google_captcha_first))
                        }
                    }
                }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun setGoogleEnabled(button: View, enabled: Boolean) {
        button.isEnabled = enabled
        button.isClickable = enabled
        button.alpha = if (enabled) 1f else 0.6f
    }

    private fun showError(message: String) {
        tvError.text = message
        tvError.visibility = View.VISIBLE
    }
}
