package com.example.nutridietapp.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Penyandi nilai preferensi. Dipisah dari [SecurePrefs] supaya format penyimpanan
 * bisa diuji tanpa Android Keystore (yang tidak ada di unit test JVM).
 */
interface SecretCodec {
    /** Mengubah teks biasa menjadi teks tersandi. */
    fun seal(plain: String): String

    /** Mengembalikan teks biasa, atau null kalau kunci sudah tidak berlaku. */
    fun open(sealed: String): String?
}

/**
 * Penyandi berbasis Android Keystore: AES-256-GCM, kunci tidak pernah keluar dari
 * perangkat (di TEE/StrongBox kalau ada).
 *
 * Kenapa bukan `EncryptedSharedPreferences`? Paket itu sudah di-deprecate dan menarik
 * dependensi besar; yang dipakai di sini hanya API standar Android.
 */
object KeystoreCodec : SecretCodec {

    private const val ALIAS = "nutridiet_prefs_v1"
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val TAG_BITS = 128

    /** Versi format + pemisah IV/ciphertext. Naikkan kalau format berubah. */
    const val PREFIX = "v1:"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    override fun seal(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val cipherText = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return PREFIX + Base64.encodeToString(cipher.iv, Base64.NO_WRAP) +
            ":" + Base64.encodeToString(cipherText, Base64.NO_WRAP)
    }

    override fun open(sealed: String): String? = runCatching {
        val body = sealed.removePrefix(PREFIX)
        val separator = body.indexOf(':')
        if (separator <= 0) return null
        val iv = Base64.decode(body.substring(0, separator), Base64.NO_WRAP)
        val data = Base64.decode(body.substring(separator + 1), Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key(), javax.crypto.spec.GCMParameterSpec(TAG_BITS, iv))
        String(cipher.doFinal(data), Charsets.UTF_8)
    }.getOrNull()
}

/**
 * Preferensi dengan **nilai** tersandi (kunci tetap teks biasa).
 *
 * Dipakai untuk data yang tidak boleh terbaca kalau berkas preferensi disalin keluar
 * perangkat: token login, identitas akun, koneksi pihak ketiga, dan catatan kesehatan
 * (makanan, berat, air, langkah).
 *
 * API-nya sengaja menyerupai `SharedPreferences` supaya kode pemanggil tidak perlu
 * ditulis ulang, dan menyediakan migrasi otomatis: nilai lama yang masih teks biasa
 * akan disandikan sekali saat pertama dibaca ([migrated] menandai itu).
 */
class SecurePrefs(
    private val backing: SharedPreferences,
    private val codec: SecretCodec
) {

    /**
     * Cache nilai yang sudah didekripsi.
     *
     * Tanpa cache, setiap `getString`/`getInt` melakukan AES-GCM (dekripsi) lagi. Layar
     * Beranda membaca belasan kunci setiap kali digambar, dan `LogRepository` dipanggil
     * berkali-kali dalam satu render. Cache ini dikosongkan setiap ada penulisan.
     */
    private val cache = HashMap<String, Any?>()

    private fun readKey(key: String): Any? {
        synchronized(cache) {
            if (cache.containsKey(key)) return cache[key]
        }

        // Jalur cepat: satu kunci dibaca langsung, bukan menyalin seluruh peta preferensi
        // (`backing.all` menyalin semua pasangan pada setiap pembacaan).
        val rawString = runCatching { backing.getString(key, null) }.getOrNull()
        val value = if (rawString != null) {
            read(rawString)
        } else {
            // Nilai lama yang masih bertipe native (Int/Boolean/Long) belum jadi String.
            read(backing.all[key])
        }

        synchronized(cache) { cache[key] = value }
        return value
    }

    private fun invalidate() {
        synchronized(cache) { cache.clear() }
    }

    companion object {
        private val cache = HashMap<String, SecurePrefs>()

        @Synchronized
        fun of(context: Context, name: String): SecurePrefs {
            val app = context.applicationContext
            return cache.getOrPut(name) {
                SecurePrefs(
                    app.getSharedPreferences(name, Context.MODE_PRIVATE),
                    KeystoreCodec
                ).apply { migrateLegacy() }
            }
        }
    }

    /** Tipe nilai disimpan ikut tersandi karena SharedPreferences hanya bisa baca/tulis per tipe. */
    private fun encode(type: Char, value: String): String = codec.seal("$type|$value")

    private fun decode(payload: String?): Any? {
        if (payload == null) return null
        val split = payload.indexOf('|')
        if (split <= 0) return null
        val type = payload[0]
        val value = payload.substring(split + 1)
        return when (type) {
            's' -> value
            'i' -> value.toIntOrNull()
            'l' -> value.toLongOrNull()
            'b' -> value == "true"
            else -> null
        }
    }

    /** Membaca nilai apa pun; String lama (belum tersandi) dikembalikan sebagai String. */
    private fun read(raw: Any?): Any? = when (raw) {
        null -> null
        is String ->
            if (raw.startsWith(KeystoreCodec.PREFIX)) decode(codec.open(raw)) else raw
        // Nilai native (Int/Boolean/Long) = sisa penyimpanan lama sebelum disandikan.
        is Int, is Long, is Boolean, is Float -> raw
        else -> null
    }

    fun getString(key: String, defaultValue: String? = null): String? =
        readKey(key) as? String ?: defaultValue

    fun getInt(key: String, defaultValue: Int = 0): Int =
        readKey(key) as? Int ?: defaultValue

    fun getLong(key: String, defaultValue: Long = 0L): Long =
        readKey(key) as? Long ?: defaultValue

    fun getBoolean(key: String, defaultValue: Boolean = false): Boolean =
        readKey(key) as? Boolean ?: defaultValue

    fun contains(key: String): Boolean = backing.contains(key)

    /** Semua pasangan kunci-nilai yang berhasil didekripsi. */
    val all: Map<String, Any>
        get() = backing.all.mapNotNull { (key, raw) ->
            read(raw)?.let { key to it }
        }.toMap()

    fun edit(): Editor = Editor()

    /** Menyandikan nilai lama sekali. Idempoten: nilai tersandi dilewati. */
    fun migrateLegacy() {
        val editor = backing.edit()
        var changed = false
        backing.all.forEach { (key, raw) ->
            if (raw is String && raw.startsWith(KeystoreCodec.PREFIX)) return@forEach
            val encoded = when (raw) {
                is String -> encode('s', raw)
                is Int -> encode('i', raw.toString())
                is Long -> encode('l', raw.toString())
                is Boolean -> encode('b', raw.toString())
                else -> null
            } ?: return@forEach
            editor.putString(key, encoded)
            changed = true
        }
        if (changed) {
            editor.apply()
            invalidate()
        }
    }

    inner class Editor {
        private val pending = backing.edit()

        /** Nilai baru (sudah didekripsi) untuk langsung mengisi cache setelah apply(). */
        private val writes = HashMap<String, Any?>()
        private val removes = HashSet<String>()
        private var clears = false

        fun putString(key: String, value: String?): Editor = apply {
            if (value == null) {
                pending.remove(key)
                removes.add(key)
                writes.remove(key)
            } else {
                pending.putString(key, encode('s', value))
                writes[key] = value
                removes.remove(key)
            }
        }

        fun putInt(key: String, value: Int): Editor = apply {
            pending.putString(key, encode('i', value.toString()))
            writes[key] = value
            removes.remove(key)
        }

        fun putLong(key: String, value: Long): Editor = apply {
            pending.putString(key, encode('l', value.toString()))
            writes[key] = value
            removes.remove(key)
        }

        fun putBoolean(key: String, value: Boolean): Editor = apply {
            pending.putString(key, encode('b', value.toString()))
            writes[key] = value
            removes.remove(key)
        }

        fun remove(key: String): Editor = apply {
            pending.remove(key)
            removes.add(key)
            writes.remove(key)
        }

        fun clear(): Editor = apply {
            pending.clear()
            clears = true
            writes.clear()
            removes.clear()
        }

        fun apply() {
            pending.apply()
            syncCache()
        }

        fun commit(): Boolean {
            val ok = pending.commit()
            syncCache()
            return ok
        }

        /**
         * Cache diperbarui dengan nilai yang baru ditulis, bukan dikosongkan.
         * Mengosongkannya akan memaksa pembacaan berikutnya mengambil dari disk,
         * sementara `apply()` menulis secara asynchronous — nilai lama bisa terbaca
         * lagi sesaat setelah disimpan.
         */
        private fun syncCache() = synchronized(cache) {
            if (clears) cache.clear()
            removes.forEach { cache.remove(it) }
            cache.putAll(writes)
        }
    }
}
