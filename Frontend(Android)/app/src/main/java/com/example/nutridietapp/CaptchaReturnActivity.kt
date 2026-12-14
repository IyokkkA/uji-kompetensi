package com.example.nutridietapp

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Penerima tiket Cloudflare Turnstile dari browser.
 *
 * Alur: layar Daftar membuka halaman verifikasi di browser (`/api/captcha/turnstile`).
 * Setelah widget Cloudflare selesai, server memverifikasi token ke Cloudflare lalu
 * menerbitkan **tiket sekali pakai**, dan browser diarahkan ke
 * `nutridiet://captcha?ticket=...`. Aktivitas ini menangkap tiket itu, menyimpannya
 * sementara di memori, lalu kembali ke layar sebelumnya.
 *
 * Yang disimpan hanya tiket sementara (10 menit, sekali pakai di server). Keputusan
 * "manusia atau bukan" tetap sepenuhnya di server, aplikasi tidak bisa mengarang tiket.
 */
class CaptchaReturnActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val ticket = intent?.data?.getQueryParameter("ticket").orEmpty()
        if (ticket.isNotBlank()) {
            CaptchaStore.save(ticket)
        }

        // Kembali ke layar yang tadi membuka verifikasi. Kalau pendaftaran Google dimulai
        // dari layar Masuk, jangan dilempar ke layar Daftar: lanjutkan saja dari Masuk
        // (setelah ini langsung ke layar kode OTP).
        val tujuan = if (CaptchaStore.returnTarget() == CaptchaStore.TARGET_LOGIN) {
            LoginActivity::class.java
        } else {
            RegisterActivity::class.java
        }
        startActivity(
            Intent(this, tujuan).apply {
                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        )
        finish()
    }
}

/**
 * Penyimpan tiket CAPTCHA di memori proses.
 *
 * Tidak ditulis ke disk dan tidak pernah dikirim ke mana pun kecuali ke server saat
 * meminta kode OTP. Tiket hangus sendiri setelah dipakai (server menghapusnya).
 */
object CaptchaStore {
    const val TARGET_LOGIN = "login"
    const val TARGET_REGISTER = "register"

    @Volatile
    private var ticket: String? = null
    @Volatile
    private var savedAt: Long = 0L
    /** Layar yang membuka verifikasi: `login` atau `register`. */
    @Volatile
    private var target: String = TARGET_REGISTER

    /** Tiket berlaku 10 menit di server; di sini diberi batas 9 menit agar aman. */
    private const val MAX_AGE_MS = 9 * 60 * 1000L

    fun save(value: String) {
        ticket = value
        savedAt = System.currentTimeMillis()
    }

    /** Menandai layar asal sebelum membuka halaman verifikasi. */
    fun setReturnTarget(value: String) {
        target = if (value == TARGET_LOGIN) TARGET_LOGIN else TARGET_REGISTER
    }

    fun returnTarget(): String = target

    fun current(): String? {
        val value = ticket ?: return null
        if (System.currentTimeMillis() - savedAt > MAX_AGE_MS) {
            clear()
            return null
        }
        return value
    }

    fun clear() {
        ticket = null
        savedAt = 0L
    }
}
