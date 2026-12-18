package com.example.nutridietapp

import android.os.Bundle
import android.os.CountDownTimer
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.nutridietapp.data.api.ApiConfig
import com.example.nutridietapp.data.api.NutridietApi
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.util.Locale

/**
 * Privasi & Keamanan — satu pintu untuk data akun yang rahasia.
 *
 * Aturannya satu: **tidak ada perubahan** nomor telepon, email, nama, umur, jenis kelamin,
 * atau kata sandi tanpa kode verifikasi (OTP) yang dikirim ke email akun. Kode dibuat di
 * server, berlaku 5 menit, dan hangus setelah dipakai, jadi pemegang HP tanpa akses email
 * tetap tidak bisa mengubah apa pun.
 */
class PrivacyActivity : BaseActivity() {

    /** Data yang bisa diubah dari layar ini. */
    private enum class Field(
        val key: String,
        val title: String,
        val hint: String,
        val inputType: Int,
        private val secret: Boolean = false,
        val choices: List<Pair<String, String>> = emptyList()
    ) {
        NAME("name", "Ubah nama pengguna", "Nama baru", InputType.TYPE_CLASS_TEXT),
        PHONE("phone", "Ubah nomor telepon", "08xx xxxx xxxx", InputType.TYPE_CLASS_PHONE, secret = true),
        EMAIL("email", "Ubah email akun", "nama@email.com", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, secret = true),
        AGE("age", "Ubah umur", "Umur (tahun)", InputType.TYPE_CLASS_NUMBER),
        GENDER(
            "gender", "Ubah jenis kelamin", "", InputType.TYPE_NULL,
            choices = listOf("male" to "Laki-laki", "female" to "Perempuan")
        ),
        PASSWORD(
            "password", "Ubah kata sandi", "Kata sandi baru (min. 8 karakter)",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD, secret = true
        )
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
        setContentView(R.layout.activity_privacy)
        applyInsets()

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }

        findViewById<View>(R.id.rowPrivName).setOnClickListener { openSheet(Field.NAME) }
        findViewById<View>(R.id.rowPrivPhone).setOnClickListener { openSheet(Field.PHONE) }
        findViewById<View>(R.id.rowPrivEmail).setOnClickListener { openSheet(Field.EMAIL) }
        findViewById<View>(R.id.rowPrivAge).setOnClickListener { openSheet(Field.AGE) }
        findViewById<View>(R.id.rowPrivGender).setOnClickListener { openSheet(Field.GENDER) }

        // Data & privasi: kebijakan, hapus data lokal, hapus akun (hak penghapusan).
        findViewById<View>(R.id.rowPrivPolicy)?.setOnClickListener { showPolicy() }
        findViewById<View>(R.id.rowPrivWipe)?.setOnClickListener { confirmWipe() }
        findViewById<View>(R.id.rowPrivDelete)?.setOnClickListener { confirmDelete() }
        findViewById<View>(R.id.rowPrivPassword).setOnClickListener { openSheet(Field.PASSWORD) }

        loadAccount()
    }


    // ------------------------------------------------------- data & privasi

    /** Kebijakan privasi versi pendek, ditulis apa adanya (bukan tautan ke situs). */
    private fun showPolicy() {
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.priv_row_policy)
            .setMessage(R.string.priv_policy_body)
            .setPositiveButton(R.string.common_close, null)
            .show()
    }

    /** Menghapus seluruh catatan di perangkat lalu keluar dari akun. */
    private fun confirmWipe() {
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.priv_wipe_title)
            .setMessage(R.string.priv_wipe_body)
            .setNegativeButton(R.string.s_batal, null)
            .setPositiveButton(R.string.priv_row_wipe) { _, _ -> wipeLocalData() }
            .show()
    }

    private fun wipeLocalData() {
        com.example.nutridietapp.data.AccountData.clearLocal(this)
        com.example.nutridietapp.data.FoodCache.clearDisk(this)
        com.example.nutridietapp.data.api.ApiConfig.clearSession(this)
        com.example.nutridietapp.data.api.ApiConfig.setGuest(this, false)
        Notify.toast(this, getString(R.string.priv_wiped))
        goToLogin()
    }

    /**
     * Menghapus akun di server. Server mencabut token lebih dulu, jadi setelah berhasil
     * perangkat tidak punya cara lagi untuk mengakses data itu.
     */
    private fun confirmDelete() {
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.priv_delete_title)
            .setMessage(R.string.priv_delete_body)
            .setNegativeButton(R.string.s_batal, null)
            .setPositiveButton(R.string.priv_row_delete) { _, _ -> requestDeleteCode() }
            .show()
    }

    /**
     * Penghapusan permanen dikonfirmasi dengan kode 6 angka ke email pemilik akun.
     * Layar OTP yang mengirim kode dan mengirim ulang token-nya ke server.
     */
    private fun requestDeleteCode() {
        val email = com.example.nutridietapp.data.api.ApiConfig.email(this).orEmpty()
        if (email.isBlank()) {
            wipeLocalData()
            return
        }
        startActivity(
            android.content.Intent(this, com.example.nutridietapp.OtpActivity::class.java).apply {
                putExtra(com.example.nutridietapp.OtpActivity.EXTRA_EMAIL, email)
                putExtra(
                    com.example.nutridietapp.OtpActivity.EXTRA_PURPOSE,
                    com.example.nutridietapp.OtpActivity.PURPOSE_DELETE
                )
            }
        )
    }

    private fun goToLogin() {
        val intent = android.content.Intent(this, LoginActivity::class.java).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(intent)
        finishAffinity()
    }

    private fun applyInsets() {        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, bars.top, 0, 0)
            findViewById<View>(R.id.privacyScroll).setPadding(
                0, 0, 0, (28 * resources.displayMetrics.density).toInt() + bars.bottom
            )
            insets
        }
    }

    // ------------------------------------------------------------------ data

    /** Mengambil data terbaru dari server; kalau offline, pakai salinan di HP. */
    private fun loadAccount() {
        show(Field.NAME) { ApiConfig.name(this) }
        show(Field.PHONE) { maskPhone(ApiConfig.phone(this)) }
        show(Field.EMAIL) { maskEmail(ApiConfig.email(this)) }
        show(Field.AGE) { null }
        show(Field.GENDER) { null }

        if (!ApiConfig.isSignedIn(this)) return
        Thread {
            val result = NutridietApi.me(this)
            runOnUiThread {
                result.onSuccess { acc ->
                    ApiConfig.setIdentity(
                        this,
                        name = acc.name,
                        phone = acc.phone,
                        avatarPath = null
                    )
                    if (acc.email.isNotBlank()) ApiConfig.setEmail(this, acc.email)
                    show(Field.NAME) { acc.name }
                    show(Field.PHONE) { maskPhone(acc.phone) }
                    show(Field.EMAIL) { maskEmail(acc.email) }
                    show(Field.AGE) { acc.age?.let { "$it tahun" } }
                    show(Field.GENDER) {
                        acc.gender?.let {
                            if (it == "female") "Perempuan" else if (it == "male") "Laki-laki" else null
                        }
                    }
                }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun show(field: Field, value: () -> String?) {
        val id = when (field) {
            Field.NAME -> R.id.tvPrivName
            Field.PHONE -> R.id.tvPrivPhone
            Field.EMAIL -> R.id.tvPrivEmail
            Field.AGE -> R.id.tvPrivAge
            Field.GENDER -> R.id.tvPrivGender
            Field.PASSWORD -> return
        }
        findViewById<TextView>(id).text = value()?.takeIf { it.isNotBlank() } ?: getString(R.string.priv_empty)
    }

    // ---------------------------------------------------- kartu ubah + OTP

    /**
     * Tahap 1: isi nilai baru → minta kode.
     * Tahap 2: masukkan 6 angka → kirim ke server bersama kode.
     */
    private fun openSheet(field: Field) {
        val sheet = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_privacy_edit, null)
        sheet.setContentView(view)

        val valueBox = view.findViewById<View>(R.id.boxValue)
        val otpBox = view.findViewById<View>(R.id.boxOtp)
        val inputValue = view.findViewById<EditText>(R.id.inputValue)
        val inputConfirm = view.findViewById<EditText>(R.id.inputConfirm)
        val inputOtp = view.findViewById<EditText>(R.id.inputOtp)
        val genderBox = view.findViewById<View>(R.id.boxGenderChoice)
        val error = view.findViewById<TextView>(R.id.tvSheetError)
        val primary = view.findViewById<Button>(R.id.btnSheetPrimary)
        val resend = view.findViewById<Button>(R.id.btnResend)
        val title = view.findViewById<TextView>(R.id.tvSheetTitle)
        val subtitle = view.findViewById<TextView>(R.id.tvSheetSubtitle)

        title.text = field.title
        var gender = if (ApiConfig.genderChoice(this) == "female") "female" else "male"

        // Isi awal tiap jenis data
        when (field) {
            Field.NAME -> inputValue.setText(ApiConfig.name(this).orEmpty())
            Field.PHONE -> inputValue.setText(ApiConfig.phone(this).orEmpty())
            Field.EMAIL -> inputValue.setText(ApiConfig.email(this).orEmpty())
            Field.AGE -> inputValue.setText(ApiConfig.age(this)?.toString().orEmpty())
            Field.GENDER -> {
                valueBox.visibility = View.VISIBLE
                inputValue.visibility = View.GONE
                genderBox.visibility = View.VISIBLE
                gender = ApiConfig.genderChoice(this) ?: "male"
            }
            Field.PASSWORD -> {
                inputValue.hint = field.hint
                inputValue.inputType = field.inputType
                inputConfirm.visibility = View.VISIBLE
                inputConfirm.inputType = field.inputType
            }
        }
        if (field != Field.PASSWORD && field != Field.GENDER) {
            inputValue.hint = field.hint
            inputValue.inputType = field.inputType
        }

        fun paintGender() {
            view.findViewById<Button>(R.id.btnGenderMale).alpha = if (gender == "male") 1f else 0.5f
            view.findViewById<Button>(R.id.btnGenderFemale).alpha = if (gender == "female") 1f else 0.5f
        }
        paintGender()
        view.findViewById<Button>(R.id.btnGenderMale).setOnClickListener {
            gender = "male"; paintGender()
        }
        view.findViewById<Button>(R.id.btnGenderFemale).setOnClickListener {
            gender = "female"; paintGender()
        }

        var otpToken: String? = null
        var timer: CountDownTimer? = null

        fun fail(message: String) {
            error.text = message
            error.visibility = View.VISIBLE
        }

        /** Nilai yang akan dikirim; null berarti isian belum sah. */
        fun collect(): String? {
            if (field == Field.GENDER) return gender
            val value = inputValue.text.toString().trim()
            return when {
                value.isEmpty() -> { fail("Isian masih kosong."); null }
                field == Field.EMAIL && (!value.contains('@') || !value.contains('.')) -> {
                    fail("Format email belum benar."); null
                }
                field == Field.PHONE && value.length < 8 -> {
                    fail("Nomor telepon minimal 8 angka."); null
                }
                field == Field.AGE && (value.toIntOrNull() == null ||
                    value.toInt() !in 10..100) -> {
                    fail("Umur harus angka 10–100."); null
                }
                field == Field.PASSWORD && value.length < 8 -> {
                    fail("Kata sandi minimal 8 karakter."); null
                }
                field == Field.PASSWORD && value != inputConfirm.text.toString() -> {
                    fail("Ulangi kata sandi dengan sama."); null
                }
                else -> value
            }
        }

        fun startTimer() {
            timer?.cancel()
            timer = object : CountDownTimer(300_000, 1_000) {
                override fun onTick(millis: Long) {
                    view.findViewById<TextView>(R.id.tvOtpTimer).text =
                        String.format(Locale.US, "Kode berlaku %d:%02d", millis / 60000, (millis / 1000) % 60)
                }

                override fun onFinish() {
                    view.findViewById<TextView>(R.id.tvOtpTimer).text = getString(R.string.s_kode_kedaluwarsa_kirim_ulang)
                    resend.isEnabled = true
                }
            }.also { it.start() }
            resend.isEnabled = false
            object : CountDownTimer(30_000, 1_000) {
                override fun onTick(millis: Long) {
                    resend.text = getString(R.string.s_kirim_ulang_x, millis / 1000)
                }
                override fun onFinish() { resend.isEnabled = true; resend.text = getString(R.string.s_kirim_ulang) }
            }.start()
        }

        fun askOtp(value: String?) {
            error.visibility = View.GONE
            primary.isEnabled = false
            primary.text = getString(R.string.s_mengirim_kode)
            Thread {
                val result = NutridietApi.requestProfileOtp(this)
                runOnUiThread {
                    primary.isEnabled = true
                    result.onSuccess { masked ->
                        otpToken = null
                        valueBox.visibility = View.GONE
                        otpBox.visibility = View.VISIBLE
                        subtitle.text = getString(R.string.s_kode_6_dikirim_ke, masked)
                        view.findViewById<TextView>(R.id.tvOtpInfo).text =
                            getString(R.string.s_belum_terima_kode)
                        primary.text = getString(R.string.s_verifikasi_simpan)
                        inputOtp.requestFocus()
                        startTimer()
                    }.onFailure {
                        primary.text = getString(R.string.s_kirim_kode_verifikasi)
                        fail(it.message ?: "Gagal mengirim kode. Periksa koneksi.")
                    }
                }
            }.apply { isDaemon = true }.start()
        }

        fun save(value: String?, token: String) {
            primary.isEnabled = false
            primary.text = getString(R.string.s_menyimpan_elipsis)
            Thread {
                val result = NutridietApi.updatePrivate(this, token, field.key, value.orEmpty())
                runOnUiThread {
                    primary.isEnabled = true
                    result.onSuccess {
                        when (field) {
                            Field.NAME -> ApiConfig.setIdentity(this, name = value)
                            Field.PHONE -> ApiConfig.setIdentity(this, phone = value)
                            Field.EMAIL -> value?.let { ApiConfig.setEmail(this, it) }
                            Field.AGE -> ApiConfig.setAge(this, value?.toIntOrNull())
                            Field.GENDER -> ApiConfig.setGenderChoice(this, value)
                            Field.PASSWORD -> Unit
                        }
                        timer?.cancel()
                        sheet.dismiss()
                        toast(
                            if (field == Field.PASSWORD) "Kata sandi diperbarui. Pakai saat masuk berikutnya."
                            else "Data diperbarui dan tersimpan di akunmu."
                        )
                        loadAccount()
                    }.onFailure {
                        primary.text = getString(R.string.s_verifikasi_simpan)
                        fail(it.message ?: "Gagal menyimpan.")
                    }
                }
            }.apply { isDaemon = true }.start()
        }

        primary.setOnClickListener {
            error.visibility = View.GONE
            if (otpBox.visibility == View.GONE) {
                val value = collect() ?: return@setOnClickListener
                pendingValue = value
                askOtp(value)
            } else {
                val code = inputOtp.text.toString().trim()
                if (code.length != 6) { fail("Masukkan 6 angka dari email."); return@setOnClickListener }
                primary.isEnabled = false
                primary.text = getString(R.string.s_memeriksa_kode)
                val email = ApiConfig.email(this).orEmpty()
                Thread {
                    val result = NutridietApi.verifyOtp(this, email, code, "profile")
                    runOnUiThread {
                        primary.isEnabled = true
                        result.onSuccess { token ->
                            otpToken = token
                            save(pendingValue, token)
                        }.onFailure {
                            primary.text = getString(R.string.s_verifikasi_simpan)
                            fail(it.message ?: "Kode tidak cocok.")
                        }
                    }
                }.apply { isDaemon = true }.start()
            }
        }

        resend.setOnClickListener {
            if (otpBox.visibility == View.VISIBLE) {
                otpToken = null
                askOtp(pendingValue)
            }
        }

        view.findViewById<Button>(R.id.btnSheetCancelPrivacy).setOnClickListener {
            timer?.cancel()
            sheet.dismiss()
        }
        sheet.setOnDismissListener { timer?.cancel() }
        sheet.show()
    }

    /** Nilai yang sedang menunggu kode verifikasi. */
    private var pendingValue: String? = null

    // ------------------------------------------------------------------ util

    private fun maskEmail(email: String?): String {
        if (email.isNullOrBlank()) return getString(R.string.priv_empty)
        val at = email.indexOf('@')
        if (at <= 0) return email
        val name = email.substring(0, at)
        val domain = email.substring(at)
        val head = name.first()
        val tail = if (name.length > 3) name.last().toString() else ""
        return head + "*".repeat((name.length - 1).coerceAtLeast(2)) + tail + domain
    }

    private fun maskPhone(phone: String?): String {
        if (phone.isNullOrBlank()) return getString(R.string.priv_empty)
        if (phone.length <= 6) return "****"
        return phone.take(4) + "****" + phone.takeLast(2)
    }

    private fun toast(message: String) =
        Notify.toast(this, message)
}
