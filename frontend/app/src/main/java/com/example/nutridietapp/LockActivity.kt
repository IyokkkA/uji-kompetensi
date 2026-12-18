package com.example.nutridietapp

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.example.nutridietapp.data.AppLock
import com.example.nutridietapp.data.AppLockSession
import com.example.nutridietapp.data.api.ApiConfig
import com.example.nutridietapp.data.api.NutridietApi
import com.google.android.material.textfield.TextInputEditText

/**
 * Layar kunci aplikasi.
 *
 * Tiga jalan masuk: PIN 4 angka, sidik jari (kalau diaktifkan), atau kode 6 angka yang
 * dikirim ke email akun ketika PIN lupa. Kode itu memakai jalur OTP backend yang sama
 * dengan perubahan data privat, jadi tidak ada pintu belakang tanpa email pemilik akun.
 */
class LockActivity : AppCompatActivity() {

    private val main = Handler(Looper.getMainLooper())
    private var resetRequested = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageStore.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Tombol kembali tidak membuka aplikasi: pindah ke latar belakang saja.
                moveTaskToBack(true)
            }
        })
        // Data kesehatan dan pesan pribadi tidak boleh ikut terekam screenshot atau
        // screen recorder aplikasi lain.
        window.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE
        )
        setContentView(R.layout.activity_lock)

        val etPin = findViewById<TextInputEditText>(R.id.etPin)
        val hint = findViewById<TextView>(R.id.tvLockHint)

        findViewById<Button>(R.id.btnUnlock).setOnClickListener {
            val pin = etPin.text?.toString().orEmpty()
            if (!AppLock.isValidPinFormat(pin)) {
                hint.text = getString(R.string.lock_pin_length)
                return@setOnClickListener
            }
            when (val result = AppLock.check(this, pin)) {
                is AppLock.Check.Ok -> openApp()
                is AppLock.Check.Wrong -> {
                    etPin.setText("")
                    hint.text = getString(R.string.lock_wrong_pin, result.attemptsLeft)
                    toast(getString(R.string.lock_wrong_pin, result.attemptsLeft))
                }
                is AppLock.Check.Blocked -> {
                    etPin.setText("")
                    val seconds = (result.millisLeft / 1000).toInt().coerceAtLeast(1)
                    hint.text = getString(R.string.lock_blocked, seconds)
                }
            }
        }

        // Sidik jari langsung ditawarkan kalau diaktifkan: begitu layar terbuka, pemilik
        // akun bisa membuka tanpa mengetik apa pun.
        val fingerprintButton = findViewById<View>(R.id.btnFingerprint)
        val canUseBiometric = AppLock.isBiometricEnabled(this) && BiometricHelper.canUse(this)
        fingerprintButton.visibility = if (canUseBiometric) View.VISIBLE else View.GONE
        fingerprintButton.setOnClickListener { promptFingerprint() }
        if (canUseBiometric) {
            main.postDelayed({ promptFingerprint() }, 350)
        }

        setupForgotPin(etPin, hint)

        etPin.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                // Empat angka terisi: langsung dicoba, tanpa perlu menekan tombol.
                if (s?.length == AppLock.PIN_LENGTH && !resetRequested) {
                    findViewById<Button>(R.id.btnUnlock).performClick()
                }
            }
        })
    }


    // ------------------------------------------------------------- sidik jari

    private fun promptFingerprint() {
        BiometricHelper.prompt(this, getString(R.string.lock_fingerprint_title)) {
            AppLockSession.unlock()
            openApp()
        }
    }

    // ---------------------------------------------------------- lupa PIN (OTP)

    private fun setupForgotPin(etPin: EditText, hint: TextView) {
        val panel = findViewById<View>(R.id.resetPanel)
        val info = findViewById<TextView>(R.id.tvResetInfo)
        val etCode = findViewById<TextInputEditText>(R.id.etCode)
        val etNewPin = findViewById<TextInputEditText>(R.id.etNewPin)

        findViewById<View>(R.id.btnForgotPin).setOnClickListener {
            val email = ApiConfig.email(this)
            if (email.isNullOrBlank()) {
                toast(getString(R.string.lock_reset_no_account))
                return@setOnClickListener
            }
            panel.visibility = View.VISIBLE
            info.text = getString(R.string.lock_reset_sending)
            sendCode(email, info)
        }

        findViewById<View>(R.id.btnResendCode).setOnClickListener {
            val email = ApiConfig.email(this) ?: return@setOnClickListener
            info.text = getString(R.string.lock_reset_sending)
            sendCode(email, info)
        }

        findViewById<Button>(R.id.btnResetPin).setOnClickListener {
            val email = ApiConfig.email(this).orEmpty()
            val code = etCode.text?.toString().orEmpty().trim()
            val newPin = etNewPin.text?.toString().orEmpty()

            when {
                code.length != 6 -> {
                    toast(getString(R.string.lock_code_length))
                    return@setOnClickListener
                }
                !AppLock.isValidPinFormat(newPin) -> {
                    toast(getString(R.string.lock_pin_length))
                    return@setOnClickListener
                }
            }

            Thread {
                val verified = NutridietApi.verifyOtp(this, email, code, "reset")
                main.post {
                    verified.onSuccess {
                        // Kode benar: PIN baru menggantikan PIN lama, kunci langsung terbuka.
                        AppLock.setPin(this, newPin)
                        resetRequested = false
                        etPin.setText("")
                        hint.text = getString(R.string.lock_pin_changed)
                        toast(getString(R.string.lock_pin_changed))
                        openApp()
                    }.onFailure {
                        toast(it.message ?: getString(R.string.lock_code_wrong))
                    }
                }
            }.apply { isDaemon = true }.start()
        }

        // Kode kedaluwarsa 5 menit; panel perlu bisa dibatalkan tanpa mengubah PIN.
        panel.setOnLongClickListener {
            panel.visibility = View.GONE
            true
        }
    }

    private fun sendCode(email: String, info: TextView) {
        Thread {
            val result = NutridietApi.requestOtp(this, email, "reset")
            main.post {
                result.onSuccess {
                    info.text = getString(R.string.lock_reset_sent, maskEmail(email))
                }.onFailure {
                    info.text = it.message ?: getString(R.string.lock_reset_failed)
                }
            }
        }.apply { isDaemon = true }.start()
    }

    // ------------------------------------------------------------------ util

    private fun openApp() {
        resetRequested = true
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        startActivity(intent)
        finish()
    }

    private fun toast(message: String) =
        Notify.toast(this, message)

    private fun maskEmail(email: String): String {
        val at = email.indexOf('@')
        if (at <= 1) return email
        val name = email.substring(0, at)
        val domain = email.substring(at)
        val visible = if (name.length <= 3) name.take(1) else name.take(2)
        return visible + "*".repeat((name.length - visible.length).coerceAtLeast(1)) + domain
    }
}

/** Pembungkus kecil BiometricPrompt supaya layar lain bisa memakainya juga. */
object BiometricHelper {

    /** Sidik jari/wajah siap dipakai di perangkat ini? */
    fun canUse(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        return manager.canAuthenticate(ALLOWED) == BiometricManager.BIOMETRIC_SUCCESS
    }

    /*
     * Hanya biometrik, tanpa cadangan PIN/pola perangkat: PIN cadangan sudah ada di
     * aplikasi ini, dan menggabungkan keduanya dilarang BiometricPrompt (tombol "Batal"
     * tidak boleh ada bila kredensial perangkat dipakai).
     */
    private val ALLOWED = BiometricManager.Authenticators.BIOMETRIC_WEAK

    fun prompt(
        activity: androidx.fragment.app.FragmentActivity,
        title: String,
        onSuccess: () -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setNegativeButtonText(activity.getString(android.R.string.cancel))
            .setAllowedAuthenticators(ALLOWED)
            .build()
        prompt.authenticate(info)
    }
}
