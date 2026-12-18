package com.example.nutridietapp.data

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Kunci aplikasi: PIN 4 angka, ditambah sidik jari kalau perangkat mendukung.
 *
 * PIN **tidak** dikirim ke server dan tidak disimpan apa adanya. Yang disimpan hanya
 * sidik (hash) SHA-256 dari `pin + salt`, dengan salt acak per pemasangan. Dengan begitu
 * isi berkas preferensi tidak bisa dibaca balik menjadi PIN.
 *
 * Lupa PIN tetap bisa dipulihkan: aplikasi mengirim kode 6 angka ke email akun
 * (`/api/otp/request`) lalu memverifikasinya (`/api/otp/verify`). Jadi kunci tidak
 * pernah mengurung pemilik akun di luar aplikasinya sendiri.
 */
object AppLock {

    private const val PREFS = "nutridiet_lock"
    private const val KEY_HASH = "pin_hash"
    private const val KEY_SALT = "pin_salt"
    private const val KEY_BIOMETRIC = "biometric"
    private const val KEY_FAILED = "failed_attempts"
    private const val KEY_BLOCKED_UNTIL = "blocked_until"

    const val PIN_LENGTH = 4
    private const val PREFIX = "v2:"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val MAX_ATTEMPTS = 5
    private const val BLOCK_MS = 30_000L

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Kunci dianggap aktif kalau sudah ada PIN tersimpan. */
    fun isEnabled(context: Context): Boolean = prefs(context).getString(KEY_HASH, null) != null

    fun isBiometricEnabled(context: Context): Boolean =
        isEnabled(context) && prefs(context).getBoolean(KEY_BIOMETRIC, false)

    fun setBiometricEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BIOMETRIC, enabled && isEnabled(context)).apply()
    }

    /** Menyimpan PIN baru (mengganti yang lama bila ada). */
    fun setPin(context: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.toHex()
        prefs(context).edit()
            .putString(KEY_SALT, salt)
            .putString(KEY_HASH, PREFIX + hash(pin, salt))
            .putInt(KEY_FAILED, 0)
            .putLong(KEY_BLOCKED_UNTIL, 0L)
            .apply()
        AppLockSession.unlock()
    }

    /** Mematikan kunci; sidik jari juga ikut dimatikan. */
    fun disable(context: Context) {
        prefs(context).edit().clear().apply()
        AppLockSession.lock()
    }

    fun isValidPinFormat(pin: String): Boolean =
        pin.length == PIN_LENGTH && pin.all { it.isDigit() }

    /** Hasil pemeriksaan PIN; salah dihitung supaya tidak bisa ditebak berulang. */
    sealed interface Check {
        data object Ok : Check
        data class Wrong(val attemptsLeft: Int) : Check
        data class Blocked(val millisLeft: Long) : Check
    }

    fun check(context: Context, pin: String): Check {
        val p = prefs(context)
        val blockedUntil = p.getLong(KEY_BLOCKED_UNTIL, 0L)
        if (blockedUntil > System.currentTimeMillis()) {
            return Check.Blocked(blockedUntil - System.currentTimeMillis())
        }
        val salt = p.getString(KEY_SALT, null) ?: return Check.Wrong(MAX_ATTEMPTS)
        val saved = p.getString(KEY_HASH, null) ?: return Check.Wrong(MAX_ATTEMPTS)

        val matches = if (saved.startsWith(PREFIX)) {
            hash(pin, salt) == saved.removePrefix(PREFIX)
        } else {
            // PIN lama (SHA-256). Diverifikasi sekali, lalu langsung dinaikkan ke PBKDF2
            // supaya pengguna tidak terkunci di luar aplikasinya sendiri.
            legacyHash(pin, salt) == saved
        }

        return if (matches) {
            if (!saved.startsWith(PREFIX)) {
                p.edit().putString(KEY_HASH, PREFIX + hash(pin, salt)).apply()
            }
            p.edit().putInt(KEY_FAILED, 0).putLong(KEY_BLOCKED_UNTIL, 0L).apply()
            AppLockSession.unlock()
            Check.Ok
        } else {
            val failed = p.getInt(KEY_FAILED, 0) + 1
            if (failed >= MAX_ATTEMPTS) {
                p.edit().putInt(KEY_FAILED, 0)
                    .putLong(KEY_BLOCKED_UNTIL, System.currentTimeMillis() + BLOCK_MS).apply()
                Check.Blocked(BLOCK_MS)
            } else {
                p.edit().putInt(KEY_FAILED, failed).apply()
                Check.Wrong(MAX_ATTEMPTS - failed)
            }
        }
    }

    /**
     * PBKDF2-HMAC-SHA256, 120.000 iterasi.
     *
     * Sebelumnya SHA-256 biasa. Dengan PIN 4 angka (10.000 kemungkinan) dan hash cepat,
     * seluruh ruang PIN bisa dihitung dalam hitungan detik kalau berkas preferensi
     * berhasil disalin keluar perangkat.
     */
    fun hash(pin: String, salt: String): String {
        val spec = javax.crypto.spec.PBEKeySpec(
            (salt + pin).toCharArray(),
            salt.toByteArray(Charsets.UTF_8),
            PBKDF2_ITERATIONS,
            256
        )
        return javax.crypto.SecretKeyFactory
            .getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .encoded
            .joinToString("") { "%02x".format(it) }
    }

    /** Format lama, hanya dipakai untuk memverifikasi PIN yang tersimpan sebelum upgrade. */
    private fun legacyHash(pin: String, salt: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest((salt + pin).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}

/**
 * Status buka-kunci selama aplikasi hidup.
 *
 * Disimpan di memori saja: menutup aplikasi (atau sistem menghentikan prosesnya)
 * otomatis mengunci kembali, tanpa perlu menulis apa pun ke penyimpanan.
 */
object AppLockSession {

    @Volatile
    private var unlocked = false

    /** Jumlah layar yang sedang terbuka; 0 berarti aplikasi di latar belakang. */
    @Volatile
    private var screens = 0

    /** Waktu aplikasi terakhir ditinggal (0 = sedang di depan). */
    @Volatile
    private var leftAt = 0L

    /**
     * Masa tenggang sebelum kunci dipasang lagi.
     *
     * Dulu aplikasi mengunci seketika: pindah ke WhatsApp 2 detik lalu kembali harus
     * memasukkan PIN lagi. Sekarang ada 30 detik untuk hal kecil (salin angka, lihat
     * pesan), tetapi tetap terkunci kalau ditinggal lebih lama.
     */
    var graceMs: Long = 30_000L

    /** Sumber waktu; diganti di unit test supaya bisa menguji tanpa menunggu. */
    internal var clock: () -> Long = { System.currentTimeMillis() }

    fun isUnlocked(): Boolean {
        if (unlocked && leftAt > 0 && clock() - leftAt > graceMs) unlocked = false
        return unlocked
    }

    /** Hanya untuk pengujian: mengembalikan status ke "terkunci, tidak ada layar". */
    fun resetForTesting() {
        unlocked = false
        screens = 0
        leftAt = 0L
        graceMs = 30_000L
        clock = { System.currentTimeMillis() }
    }

    fun unlock() {
        unlocked = true
        leftAt = 0L
    }

    fun lock() {
        unlocked = false
        leftAt = 0L
    }

    /** Dipanggil setiap layar tampil. */
    fun enter() {
        screens++
        // Kembali setelah masa tenggang: kunci lagi sebelum layar apa pun tampil.
        if (unlocked && leftAt > 0 && clock() - leftAt > graceMs) unlocked = false
        leftAt = 0L
    }

    /**
     * Dipanggil saat layar berhenti. Kalau tidak ada layar tersisa, catat waktunya;
     * kunci dipasang saat aplikasi dibuka lagi setelah masa tenggang.
     */
    fun leave() {
        if (screens > 0) screens--
        if (screens == 0) leftAt = clock()
    }
}
