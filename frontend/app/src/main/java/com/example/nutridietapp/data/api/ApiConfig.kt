package com.example.nutridietapp.data.api

import android.content.Context
import com.example.nutridietapp.data.SecurePrefs

/**
 * Where the app talks to the Laravel backend, and who it is signed in as.
 *
 * The token and identity fields are stored through [SecurePrefs] (Android Keystore,
 * AES-GCM), so copying the preferences file off the device does not expose a login.
 *
 * The backend runs on the developer machine, so the base URL points at localhost.
 * A USB-connected phone reaches it through `adb reverse tcp:8000 tcp:8000`
 * (see docs/backend-integration.md), which is why localhost is the default.
 */
object ApiConfig {

    const val DEFAULT_BASE_URL = "http://127.0.0.1:8000/api/"

    private const val PREFS = "nutridiet_api"
    private const val KEY_TOKEN = "token"
    private const val KEY_NAME = "name"
    private const val KEY_EMAIL = "email"
    private const val KEY_PHONE = "phone"
    /** Path relatif foto profil di server, mis. "avatars/u58-123.png". */
    private const val KEY_AVATAR = "avatar"
    private const val KEY_AGE = "age"
    private const val KEY_GENDER = "gender"
    private const val KEY_BASE_URL = "base_url"
    /**
     * Mode tamu: pengguna memilih memakai aplikasi tanpa akun (backend tidak dijangkau).
     *
     * Tanpa penanda ini, setiap peluncuran aplikasi kembali ke layar login sehingga
     * catatan yang tersimpan di perangkat tidak bisa dibuka tanpa server.
     */
    private const val KEY_GUEST = "guest_mode"

    /**
     * Sesi yang sudah diterima tetapi emailnya belum diverifikasi (pendaftaran Google).
     *
     * Token seperti ini TIDAK boleh membuka Beranda: dulu pengguna bisa menutup layar
     * OTP lalu masuk ke halaman utama dengan akun yang belum terverifikasi.
     */
    private const val KEY_PENDING = "pending_verification"

    private fun prefs(context: Context) = SecurePrefs.of(context, PREFS)

    /**
     * Host yang boleh memakai HTTP polos. Selain ini, alamat server wajib https.
     * Loopback hanya dipakai untuk `adb reverse` saat demo lewat kabel USB.
     */
    private val LOOPBACK_HOSTS = setOf("127.0.0.1", "localhost", "::1", "10.0.2.2")

    /**
     * Memeriksa alamat server sebelum disimpan.
     *
     * Tanpa ini, siapa pun bisa mengetik `http://situs-lain/api/` lalu aplikasi
     * mengirim email, kata sandi, dan token Bearer sebagai teks polos ke server itu.
     *
     * @return null kalau alamat sah, atau pesan kesalahan yang siap ditampilkan.
     */
    fun validateBaseUrl(raw: String): String? {
        val url = raw.trim()
        if (url.isEmpty()) return "Alamat server tidak boleh kosong."

        val parsed = runCatching { java.net.URI(url) }.getOrNull()
            ?: return "Alamat server tidak valid."
        val scheme = parsed.scheme?.lowercase() ?: return "Sertakan http:// atau https://."
        if (scheme != "http" && scheme != "https") return "Hanya http atau https yang didukung."

        val host = parsed.host?.lowercase()
            ?: return "Alamat server harus memuat nama host."

        if (scheme == "http" && host !in LOOPBACK_HOSTS) {
            return "Gunakan https untuk server selain localhost. Data login tidak boleh dikirim tanpa enkripsi."
        }
        return null
    }

    fun baseUrl(context: Context): String {
        val saved = prefs(context).getString(KEY_BASE_URL, DEFAULT_BASE_URL)
            ?.takeIf { it.isNotBlank() } ?: DEFAULT_BASE_URL
        // Alamat lama yang tersimpan sebelum validasi ada (mis. http ke IP LAN)
        // diabaikan supaya tidak ada sesi yang berjalan tanpa enkripsi.
        return if (validateBaseUrl(saved) == null) saved else DEFAULT_BASE_URL
    }

    /** @return true kalau alamat diterima dan tersimpan. */
    fun setBaseUrl(context: Context, url: String): Boolean {
        if (validateBaseUrl(url) != null) return false
        val trimmed = url.trim()
        val normalized = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        prefs(context).edit().putString(KEY_BASE_URL, normalized).apply()
        return true
    }

    fun token(context: Context): String? =
        prefs(context).getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun email(context: Context): String? =
        prefs(context).getString(KEY_EMAIL, null)?.clean()

    fun name(context: Context): String? =
        prefs(context).getString(KEY_NAME, null)?.clean()

    fun phone(context: Context): String? =
        prefs(context).getString(KEY_PHONE, null)?.clean()

    fun avatar(context: Context): String? = prefs(context).getString(KEY_AVATAR, null)?.clean()

    fun age(context: Context): Int? =
        prefs(context).getInt(KEY_AGE, 0).takeIf { it > 0 }

    fun setAge(context: Context, age: Int?) {
        prefs(context).edit().putInt(KEY_AGE, age ?: 0).apply()
    }

    fun genderChoice(context: Context): String? =
        prefs(context).getString(KEY_GENDER, null)?.takeIf { it.isNotBlank() }

    fun setGenderChoice(context: Context, gender: String?) {
        prefs(context).edit().putString(KEY_GENDER, gender).apply()
    }

    fun isSignedIn(context: Context): Boolean =
        token(context) != null && !isPendingVerification(context)

    /** True kalau ada token yang menunggu verifikasi email. */
    fun isPendingVerification(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PENDING, false)

    fun setPendingVerification(context: Context, pending: Boolean) {
        if (pending) prefs(context).edit().putBoolean(KEY_PENDING, true).apply()
        else prefs(context).edit().remove(KEY_PENDING).apply()
    }

    /** Mode tamu disimpan permanen sampai pengguna benar-benar masuk akun. */
    fun isGuest(context: Context): Boolean = prefs(context).getBoolean(KEY_GUEST, false)

    fun setGuest(context: Context, guest: Boolean) {
        if (guest) prefs(context).edit().putBoolean(KEY_GUEST, true).apply()
        else prefs(context).edit().remove(KEY_GUEST).apply()
    }

    /** Boleh melewati layar login: sesi sudah lengkap (terverifikasi), atau mode tamu. */
    fun hasAccess(context: Context): Boolean = SessionGate.canEnterApp(
        signedIn = token(context) != null,
        pendingVerification = isPendingVerification(context),
        guest = isGuest(context)
    )

    /**
     * Nilai dari server bisa tersimpan sebagai teks "null" (kebiasaan org.json pada
     * versi lama). Anggap sama dengan kosong supaya layar tidak menampilkan "null".
     */
    private fun String.clean(): String? =
        trim().takeIf { it.isNotEmpty() && it != "null" }

    /** Nama/telepon/foto bisa berubah dari layar Profil tanpa login ulang. */
    fun setEmail(context: Context, email: String) {
        prefs(context).edit().putString(KEY_EMAIL, email).apply()
    }

    fun setIdentity(
        context: Context,
        name: String? = null,
        phone: String? = null,
        avatarPath: String? = null
    ) {
        val editor = prefs(context).edit()
        name?.let { editor.putString(KEY_NAME, it) }
        phone?.let { editor.putString(KEY_PHONE, it) }
        // String kosong = server menyatakan tidak ada foto -> kembali ke foto bawaan.
        if (avatarPath != null) {
            if (avatarPath.isBlank()) editor.remove(KEY_AVATAR)
            else editor.putString(KEY_AVATAR, avatarPath)
        }
        editor.apply()
    }

    /**
     * URL publik sebuah file di server, dibentuk dari base URL yang sedang dipakai.
     * Contoh: base "http://127.0.0.1:8000/api/" + "avatars/x.png"
     *         -> "http://127.0.0.1:8000/storage/avatars/x.png"
     */
    fun storageUrl(context: Context, path: String): String {
        val root = baseUrl(context).substringBefore("/api")
        val clean = path.trimStart('/')
        return "$root/storage/$clean"
    }

    fun saveSession(context: Context, token: String, name: String, email: String) {
        prefs(context).edit()
            // Sesi baru selalu dianggap sudah lengkap; penanda "menunggu verifikasi"
            // dipasang lagi khusus oleh alur pendaftaran Google.
            .remove(KEY_PENDING)
            .putString(KEY_TOKEN, token)
            .putString(KEY_NAME, name)
            .putString(KEY_EMAIL, email)
            // Akun baru mulai dari foto bawaan: jangan mewarisi foto akun sebelumnya
            // yang pernah masuk di HP ini.
            .remove(KEY_AVATAR)
            .remove(KEY_PHONE)
            .remove(KEY_AGE)
            .remove(KEY_GENDER)
            .apply()
    }

    fun clearSession(context: Context) {
        prefs(context).edit()
            .remove(KEY_TOKEN)
            .remove(KEY_AVATAR)
            .remove(KEY_PHONE)
            .remove(KEY_AGE)
            .remove(KEY_GENDER)
            .apply()
    }}
