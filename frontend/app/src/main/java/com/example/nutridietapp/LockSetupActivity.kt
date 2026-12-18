package com.example.nutridietapp

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.example.nutridietapp.data.AppLock
import com.google.android.material.textfield.TextInputEditText

/**
 * Membuat atau mengganti PIN kunci aplikasi.
 *
 * Mengganti PIN selalu minta PIN lama; kalau PIN lama lupa, jalurnya lewat layar kunci
 * ("Lupa PIN?" -> kode email) supaya tetap harus membuktikan pemilik email akun.
 */
class LockSetupActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageStore.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_lock_setup)

        val changing = AppLock.isEnabled(this)

        findViewById<View>(R.id.tilCurrentPin)
            .visibility = if (changing) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.tvSetupInfo).text =
            getString(if (changing) R.string.lock_setup_info_change else R.string.lock_setup_info)
        findViewById<View>(R.id.btnTurnOffLock)
            .visibility = if (changing) View.VISIBLE else View.GONE

        val biometricRow = findViewById<View>(R.id.rowBiometric)
        val sw = findViewById<SwitchCompat>(R.id.swBiometric)
        val bioInfo = findViewById<TextView>(R.id.tvBiometricInfo)

        val supported = BiometricHelper.canUse(this)
        sw.isChecked = AppLock.isBiometricEnabled(this)
        sw.isEnabled = supported
        biometricRow.alpha = if (supported) 1f else 0.5f
        if (!supported) bioInfo.text = getString(R.string.lock_biometric_unavailable)

        findViewById<Button>(R.id.btnSavePin).setOnClickListener {
            if (changing) {
                val current = findViewById<TextInputEditText>(R.id.etCurrentPin).text?.toString().orEmpty()
                if (AppLock.check(this, current) !is AppLock.Check.Ok) {
                    toast(getString(R.string.lock_current_pin_wrong))
                    return@setOnClickListener
                }
            }
            savePin(sw.isChecked)
        }

        findViewById<View>(R.id.btnTurnOffLock).setOnClickListener {
            val current = findViewById<TextInputEditText>(R.id.etCurrentPin).text?.toString().orEmpty()
            if (AppLock.check(this, current) !is AppLock.Check.Ok) {
                toast(getString(R.string.lock_current_pin_wrong))
                return@setOnClickListener
            }
            AppLock.disable(this)
            toast(getString(R.string.lock_turned_off))
            finish()
        }
    }

    private fun savePin(withBiometric: Boolean) {
        val newPin = findViewById<TextInputEditText>(R.id.etNewPinSetup).text?.toString().orEmpty()
        val repeat = findViewById<TextInputEditText>(R.id.etRepeatPin).text?.toString().orEmpty()

        if (!AppLock.isValidPinFormat(newPin)) {
            toast(getString(R.string.lock_pin_length))
            return
        }
        if (newPin != repeat) {
            toast(getString(R.string.lock_pin_mismatch))
            return
        }
        if (newPin.all { it == newPin.first() }) {
            toast(getString(R.string.lock_pin_too_simple))
            return
        }

        AppLock.setPin(this, newPin)
        AppLock.setBiometricEnabled(this, withBiometric && BiometricHelper.canUse(this))
        toast(getString(R.string.lock_saved))
        finish()
    }

    private fun toast(message: String) =
        Notify.toast(this, message)
}
