package com.example.nutridietapp

import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.api.ApiConfig
import com.example.nutridietapp.data.api.NutridietApi
import com.example.nutridietapp.data.api.SyncQueue

/**
 * Real e-mail verification: the backend mails a 6 digit code, this screen checks it and
 * then either finishes the registration or lets the user pick a new password.
 *
 * Mode is chosen with [EXTRA_PURPOSE]:
 *  - PURPOSE_REGISTER: after verifying, the account is created and the user lands on Home.
 *  - PURPOSE_RESET: after verifying, the user types a new password.
 */
class OtpActivity : BaseActivity() {

    companion object {
        const val EXTRA_EMAIL = "email"
        const val EXTRA_PURPOSE = "purpose"
        const val EXTRA_NAME = "name"
        const val EXTRA_PASSWORD = "password"
        const val EXTRA_GOAL = "goal"
        /** Token + jawaban CAPTCHA dari layar Daftar (dipakai saat akun dibuat). */
        const val EXTRA_CAPTCHA_TOKEN = "captcha_token"
        const val EXTRA_CAPTCHA_ANSWER = "captcha_answer"
        /** Tiket pendaftaran Google yang belum selesai (server belum membuat akun). */
        const val EXTRA_PENDING = "pending_token"
        /** true kalau server SUDAH mengirim kode (pendaftaran Google) - jangan kirim lagi. */
        const val EXTRA_CODE_SENT = "code_sent"

        const val PURPOSE_REGISTER = "register"
        const val PURPOSE_RESET = "reset"
        /** Pendaftaran lewat Google: verifikasi email sekali, lalu masuk. */
        const val PURPOSE_VERIFY = "verify"
        /** Konfirmasi penghapusan akun permanen. */
        const val PURPOSE_DELETE = "delete"
    }

    private lateinit var inputOtp: EditText
    private lateinit var btnVerify: Button
    private lateinit var tvError: TextView
    private lateinit var tvExpiry: TextView
    private lateinit var btnResend: TextView
    private lateinit var otpGroup: View
    private lateinit var passwordGroup: View
    private lateinit var inputNewPassword: EditText
    private lateinit var inputConfirmPassword: EditText
    private lateinit var tvPasswordError: TextView
    private lateinit var btnSavePassword: Button
    private lateinit var tvTitle: TextView
    private lateinit var tvSubtitle: TextView

    private var email = ""
    private var purpose = PURPOSE_REGISTER
    private var otpToken: String? = null
    private var pendingToken: String? = null
    private var codeSudahDikirim = false
    private var timer: CountDownTimer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_otp)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        email = intent.getStringExtra(EXTRA_EMAIL).orEmpty()
        purpose = intent.getStringExtra(EXTRA_PURPOSE) ?: PURPOSE_REGISTER
        pendingToken = intent.getStringExtra(EXTRA_PENDING)
        codeSudahDikirim = intent.getBooleanExtra(EXTRA_CODE_SENT, false)

        inputOtp = findViewById(R.id.inputOtp)
        btnVerify = findViewById(R.id.btnVerifyOtp)
        tvError = findViewById(R.id.tvOtpError)
        tvExpiry = findViewById(R.id.tvOtpExpiry)
        btnResend = findViewById(R.id.btnResendOtp)
        otpGroup = findViewById(R.id.otpGroup)
        passwordGroup = findViewById(R.id.passwordGroup)
        inputNewPassword = findViewById(R.id.inputNewPassword)
        inputConfirmPassword = findViewById(R.id.inputConfirmPassword)
        tvPasswordError = findViewById(R.id.tvPasswordError)
        btnSavePassword = findViewById(R.id.btnSavePassword)
        tvTitle = findViewById(R.id.tvOtpTitle)
        tvSubtitle = findViewById(R.id.tvOtpSubtitle)

        tvSubtitle.text = getString(R.string.s_otp_dikirim_ke, email)
        if (purpose == PURPOSE_DELETE) {
            tvTitle.text = getString(R.string.priv_row_delete)
            tvSubtitle.text = getString(R.string.delete_otp_subtitle, email)
        }
        // Verifikasi pendaftaran Google dan penghapusan akun tidak punya layar
        // pengirim kode sebelumnya, jadi kodenya diminta dari sini.
        // Pendaftaran Google: kode sudah dikirim server saat verifikasi selesai, jadi
        // tidak perlu meminta kode baru (menghindari dua email berturut-turut).
        if ((purpose == PURPOSE_DELETE || purpose == PURPOSE_VERIFY) && !codeSudahDikirim) {
            sendCode(showToast = false)
        }
        // Tombol kembali: pendaftaran Google yang belum terverifikasi tidak boleh
        // meninggalkan sesi setengah jadi — sesinya dibuang dan pengguna dikembalikan
        // ke layar Masuk.
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { cancelFlow() }
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = cancelFlow()
        })

        btnVerify.setOnClickListener { verifyCode() }
        btnResend.setOnClickListener { sendCode(showToast = true) }
        btnSavePassword.setOnClickListener { saveNewPassword() }

        startCountdown(300)
    }

    override fun onDestroy() {
        timer?.cancel()
        super.onDestroy()
    }

    private fun startCountdown(seconds: Int) {
        timer?.cancel()
        btnResend.isEnabled = false
        btnResend.alpha = 0.5f
        timer = object : CountDownTimer(seconds * 1000L, 1000L) {
            override fun onTick(millisLeft: Long) {
                val total = millisLeft / 1000
                tvExpiry.text = String.format(
                    java.util.Locale.US, "Kode berlaku %02d:%02d", total / 60, total % 60
                )
            }

            override fun onFinish() {
                tvExpiry.text = getString(R.string.s_otp_kedaluwarsa)
                btnResend.isEnabled = true
                btnResend.alpha = 1f
            }
        }.start()
    }

    private fun sendCode(showToast: Boolean) {
        btnResend.isEnabled = false
        tvError.visibility = View.GONE
        Thread {
            val result = NutridietApi.requestOtp(
                this, email, purpose, pendingToken = pendingToken
            )
            runOnUiThread {
                result.onSuccess { seconds ->
                    startCountdown(seconds)
                    if (showToast) {
                        Notify.toast(this, "Kode baru sudah dikirim ke $email")
                    }
                }.onFailure { error ->
                    btnResend.isEnabled = true
                    showError(tvError, error.message ?: "Gagal mengirim kode")
                }
            }
        }.start()
    }

    private fun verifyCode() {
        val code = inputOtp.text.toString().trim()
        if (code.length != 6) {
            showError(tvError, "Masukkan 6 angka kode verifikasi")
            return
        }
        btnVerify.isEnabled = false
        btnVerify.text = getString(R.string.s_memeriksa)
        tvError.visibility = View.GONE

        Thread {
            val result = NutridietApi.verifyOtp(this, email, code, purpose)
            runOnUiThread {
                btnVerify.isEnabled = true
                btnVerify.text = getString(R.string.s_verifikasi)
                result.onSuccess { token ->
                    otpToken = token
                    when (purpose) {
                        PURPOSE_RESET -> showPasswordStep()
                        PURPOSE_VERIFY -> finishGoogleVerification(token)
                        PURPOSE_DELETE -> confirmDeleteWithToken(token)
                        else -> finishRegistration(token)
                    }
                }.onFailure { error ->
                    inputOtp.setText("")
                    inputOtp.requestFocus()
                    showError(tvError, error.message ?: "Kode tidak cocok")
                }
            }
        }.start()
    }


    /**
     * Menghapus akun setelah kode terbukti. Token OTP dikirim ulang ke server sebagai
     * bukti; tanpa token itu server menolak menghapus (422).
     */
    private fun confirmDeleteWithToken(token: String) {
        btnVerify.isEnabled = false
        btnVerify.text = getString(R.string.s_memeriksa)
        Thread {
            val result = NutridietApi.deleteAccount(this, token)
            runOnUiThread {
                btnVerify.isEnabled = true
                btnVerify.text = getString(R.string.s_verifikasi)
                result.onSuccess {
                    com.example.nutridietapp.data.AccountData.clearLocal(this)
                    com.example.nutridietapp.data.FoodCache.clearDisk(this)
                    com.example.nutridietapp.data.api.ApiConfig.clearSession(this)
                    com.example.nutridietapp.data.api.ApiConfig.setGuest(this, false)
                    Notify.toast(this, getString(R.string.priv_deleted))
                    startActivity(
                        Intent(this, LoginActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        }
                    )
                    finishAffinity()
                }.onFailure { error ->
                    showError(tvError, error.message ?: getString(R.string.priv_delete_failed))
                }
            }
        }.apply { isDaemon = true }.start()
    }

    /**
     * Menyelesaikan pendaftaran Google: token OTP ditukar menjadi status terverifikasi.
     * Setelah itu pengguna dibawa ke pengisian profil (kalau belum) atau langsung Beranda.
     */
    private fun finishGoogleVerification(token: String) {
        btnVerify.isEnabled = false
        btnVerify.text = getString(R.string.s_memeriksa)
        Thread {
            val result = NutridietApi.completeGoogleSignup(this, token, pendingToken)
            runOnUiThread {
                btnVerify.isEnabled = true
                btnVerify.text = getString(R.string.s_verifikasi)
                result.onSuccess { session ->
                    // Akun baru benar-benar dibuat di server pada langkah ini, dan sesi
                    // diterbitkan sekarang — bukan sebelum OTP terbukti.
                    if (session.token.isNotBlank()) {
                        com.example.nutridietapp.data.api.ApiConfig.saveSession(
                            this, session.token, session.name, session.email
                        )
                        com.example.nutridietapp.data.AccountData.clearLocal(this)
                    }
                    com.example.nutridietapp.data.api.ApiConfig.setGuest(this, false)
                    com.example.nutridietapp.data.api.ApiConfig.setPendingVerification(this, false)
                    Notify.toast(this, getString(R.string.google_verified))
                    if (session.onboarded) {
                        startActivity(Intent(this, MainActivity::class.java))
                    } else {
                        startActivity(Intent(this, OnboardingActivity::class.java))
                    }
                    finish()
                }.onFailure { error ->
                    showError(tvError, error.message ?: getString(R.string.google_verify_failed))
                }
            }
        }.apply { isDaemon = true }.start()
    }

    /**
     * Keluar dari layar OTP tanpa menyelesaikan verifikasi.
     *
     * Untuk pendaftaran Google, token sudah tersimpan tetapi email belum terbukti —
     * token itu harus dibuang, kalau tidak pengguna bisa masuk ke Beranda tanpa OTP.
     */
    fun cancelFlow() {
        if (purpose == PURPOSE_VERIFY) {
            com.example.nutridietapp.data.api.ApiConfig.clearSession(this)
            com.example.nutridietapp.data.api.ApiConfig.setPendingVerification(this, false)
            startActivity(
                Intent(this, LoginActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
            )
            finishAffinity()
        } else {
            finish()
        }
    }

    private fun showPasswordStep() {
        timer?.cancel()
        otpGroup.visibility = View.GONE
        passwordGroup.visibility = View.VISIBLE
        tvTitle.text = getString(R.string.s_buat_kata_sandi_baru)
        tvSubtitle.text = getString(R.string.s_min_8_karakter_untuk, email)
        inputNewPassword.requestFocus()
    }

    private fun finishRegistration(token: String) {
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty()
        val password = intent.getStringExtra(EXTRA_PASSWORD).orEmpty()
        val goal = intent.getStringExtra(EXTRA_GOAL) ?: "weight_loss"
        val captchaToken = intent.getStringExtra(EXTRA_CAPTCHA_TOKEN).orEmpty()
        val captchaAnswer = intent.getStringExtra(EXTRA_CAPTCHA_ANSWER).orEmpty()

        btnVerify.isEnabled = false
        btnVerify.text = getString(R.string.s_membuat_akun)
        Thread {
            val result = NutridietApi.register(
                this, name, email, password, token, goal,
                captchaToken = captchaToken, captchaAnswer = captchaAnswer
            )
            runOnUiThread {
                btnVerify.isEnabled = true
                btnVerify.text = getString(R.string.s_verifikasi)
                result.onSuccess { session ->
                    ApiConfig.saveSession(this, session.token, session.name, session.email)
                    val repo = LogRepository.get(this)
                    repo.saveProfile(
                        repo.loadProfile().copy(
                            name = session.name,
                            phone = session.phone,
                            goal = when (goal) {
                                "healthy_bulk" -> com.example.nutridietapp.data.Goal.GAIN
                                "maintenance" -> com.example.nutridietapp.data.Goal.MAINTAIN
                                else -> com.example.nutridietapp.data.Goal.LOSE
                            }
                        )
                    )
                    Thread { SyncQueue.flush(this) }.start()
                    Notify.toast(this, "Akun berhasil dibuat. Selamat bergabung!", true)
                    // Pengguna baru langsung diajak mengisi data pribadi supaya target
                    // kalori & jadwal latihan dihitung dari kondisi sebenarnya.
                    startActivity(Intent(this, OnboardingActivity::class.java))
                    finish()
                }.onFailure { error ->
                    showError(tvError, error.message ?: "Pendaftaran gagal")
                    otpGroup.visibility = View.VISIBLE
                }
            }
        }.start()
    }

    private fun saveNewPassword() {
        val password = inputNewPassword.text.toString()
        val confirm = inputConfirmPassword.text.toString()
        if (password.length < 8) {
            showError(tvPasswordError, "Kata sandi minimal 8 karakter")
            return
        }
        if (password != confirm) {
            showError(tvPasswordError, "Kedua kata sandi belum sama")
            return
        }
        val token = otpToken ?: return
        btnSavePassword.isEnabled = false
        btnSavePassword.text = getString(R.string.s_menyimpan)
        tvPasswordError.visibility = View.GONE

        Thread {
            val result = NutridietApi.resetPassword(this, email, token, password)
            runOnUiThread {
                btnSavePassword.isEnabled = true
                btnSavePassword.text = getString(R.string.s_simpan_kata_sandi)
                result.onSuccess {
                    Notify.toast(this, "Kata sandi diperbarui. Silakan masuk.", true)
                    startActivity(Intent(this, LoginActivity::class.java))
                    finish()
                }.onFailure { error ->
                    showError(tvPasswordError, error.message ?: "Gagal menyimpan kata sandi")
                }
            }
        }.start()
    }

    private fun showError(view: TextView, message: String) {
        view.text = message
        view.visibility = View.VISIBLE
    }

    private fun goHome() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
