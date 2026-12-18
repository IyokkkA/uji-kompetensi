package com.example.nutridietapp.data

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit test untuk [SecurePrefs] tanpa Android Keystore (tidak tersedia di JVM).
 *
 * Yang diuji adalah bagian yang paling mudah salah dan paling mahal akibatnya:
 * tipe nilai (String/Int/Long/Boolean) harus kembali utuh setelah disandikan,
 * dan nilai lama yang masih teks biasa harus ikut tersandikan saat migrasi.
 */
class SecurePrefsTest {

    /** Penyandi tiruan: cukup menyandikan/melepas dengan pembalikan teks. */
    private class FakeCodec : SecretCodec {
        override fun seal(plain: String): String =
            KeystoreCodec.PREFIX + plain.reversed()

        override fun open(sealed: String): String? =
            sealed.removePrefix(KeystoreCodec.PREFIX).reversed()
    }

    @Test
    fun nilai_bulat_dan_boolean_kembali_sesuai_tipe() {
        val prefs = SecurePrefs(FakePrefs(), FakeCodec())

        prefs.edit()
            .putString("token", "abc-123")
            .putInt("umur", 27)
            .putLong("stamp", 1_700_000_000_000L)
            .putBoolean("premium", true)
            .apply()

        assertEquals("abc-123", prefs.getString("token", null))
        assertEquals(27, prefs.getInt("umur", 0))
        assertEquals(1_700_000_000_000L, prefs.getLong("stamp", 0L))
        assertTrue(prefs.getBoolean("premium", false))
    }

    @Test
    fun key_yang_tidak_ada_memakai_nilai_bawaan() {
        val prefs = SecurePrefs(FakePrefs(), FakeCodec())

        assertNull(prefs.getString("hilang", null))
        assertEquals(9, prefs.getInt("hilang", 9))
        assertFalse(prefs.getBoolean("hilang", false))
    }

    @Test
    fun nilai_tidak_tersimpan_sebagai_teks_biasa() {
        val backing = FakePrefs()
        val prefs = SecurePrefs(backing, FakeCodec())

        prefs.edit().putString("token", "rahasia").apply()

        val raw = backing.all["token"] as String
        assertNotEquals("rahasia", raw)
        assertTrue(raw.startsWith(KeystoreCodec.PREFIX))
    }

    @Test
    fun nilai_lama_yang_masih_polos_ikut_disandikan() {
        val backing = FakePrefs()
        // Kondisi sebelum perbaikan: token ditulis apa adanya ke SharedPreferences.
        backing.edit().putString("token", "token-lama").apply()
        assertEquals("token-lama", backing.all["token"])

        val prefs = SecurePrefs(backing, FakeCodec())
        prefs.migrateLegacy()

        assertTrue((backing.all["token"] as String).startsWith(KeystoreCodec.PREFIX))
        assertEquals("token-lama", prefs.getString("token", null))
    }

    @Test
    fun all_menampilkan_nilai_yang_sudah_didekripsi() {
        val prefs = SecurePrefs(FakePrefs(), FakeCodec())
        prefs.edit().putInt("air", 250).putString("nama", "Iyok").apply()

        assertEquals(250, prefs.all["air"])
        assertEquals("Iyok", prefs.all["nama"])
    }

    @Test
    fun clear_menghapus_semua_kunci() {
        val prefs = SecurePrefs(FakePrefs(), FakeCodec())
        prefs.edit().putString("token", "x").apply()

        prefs.edit().clear().apply()

        assertNull(prefs.getString("token", null))
        assertTrue(prefs.all.isEmpty())
    }


    @Test
    fun baca_setelah_tulis_langsung_mendapat_nilai_baru() {
        val prefs = SecurePrefs(FakePrefs(), FakeCodec())
        prefs.edit().putString("token", "lama").apply()
        assertEquals("lama", prefs.getString("token", null))

        // apply() menulis ke disk secara asynchronous; cache harus sudah memuat nilai
        // baru supaya pembacaan sesudahnya tidak mengembalikan nilai lama.
        prefs.edit().putString("token", "baru").apply()
        assertEquals("baru", prefs.getString("token", null))
    }

    @Test
    fun hapus_dan_clear_langsung_terlihat_di_pembacaan_berikutnya() {
        val prefs = SecurePrefs(FakePrefs(), FakeCodec())
        prefs.edit().putString("a", "1").putString("b", "2").apply()

        prefs.edit().remove("a").apply()
        assertNull(prefs.getString("a", null))
        assertEquals("2", prefs.getString("b", null))

        prefs.edit().clear().apply()
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun pembacaan_berulang_memakai_nilai_cache() {
        val backing = FakePrefs()
        val codec = CountingCodec()
        val prefs = SecurePrefs(backing, codec)
        prefs.edit().putString("token", "abc").apply()

        val sebelum = codec.opens
        repeat(10) { prefs.getString("token", null) }
        val sesudah = codec.opens

        assertEquals("10 pembacaan tidak boleh menambah dekripsi", sebelum, sesudah)
    }

    /** Penyandi yang menghitung berapa kali dekripsi dipanggil. */
    private class CountingCodec : SecretCodec {
        var opens = 0
        override fun seal(plain: String): String = KeystoreCodec.PREFIX + plain
        override fun open(sealed: String): String? {
            opens++
            return sealed.removePrefix(KeystoreCodec.PREFIX)
        }
    }

    /** SharedPreferences tiruan di memori, cukup untuk kebutuhan test di atas. */
    private class FakePrefs : SharedPreferences {
        private val map = HashMap<String, Any?>()

        override fun getAll(): MutableMap<String, *> = HashMap(map)

        override fun getString(key: String, defValue: String?): String? =
            map[key] as? String ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? =
            map[key] as? MutableSet<String> ?: defValues

        override fun getInt(key: String, defValue: Int): Int = map[key] as? Int ?: defValue

        override fun getLong(key: String, defValue: Long): Long = map[key] as? Long ?: defValue

        override fun getFloat(key: String, defValue: Float): Float = map[key] as? Float ?: defValue

        override fun getBoolean(key: String, defValue: Boolean): Boolean =
            map[key] as? Boolean ?: defValue

        override fun contains(key: String): Boolean = map.containsKey(key)

        override fun edit(): SharedPreferences.Editor = FakeEditor(map)

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) = Unit

        private class FakeEditor(private val map: HashMap<String, Any?>) :
            SharedPreferences.Editor {
            private val pending = HashMap<String, Any?>()
            private val removals = HashSet<String>()
            private var clearRequested = false

            override fun putString(key: String, value: String?): SharedPreferences.Editor =
                apply { pending[key] = value }

            override fun putStringSet(
                key: String,
                values: MutableSet<String>?
            ): SharedPreferences.Editor = apply { pending[key] = values }

            override fun putInt(key: String, value: Int): SharedPreferences.Editor =
                apply { pending[key] = value }

            override fun putLong(key: String, value: Long): SharedPreferences.Editor =
                apply { pending[key] = value }

            override fun putFloat(key: String, value: Float): SharedPreferences.Editor =
                apply { pending[key] = value }

            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor =
                apply { pending[key] = value }

            override fun remove(key: String): SharedPreferences.Editor = apply {
                pending.remove(key)
                removals.add(key)
            }

            override fun clear(): SharedPreferences.Editor = apply { clearRequested = true }

            override fun commit(): Boolean {
                if (clearRequested) map.clear()
                removals.forEach { map.remove(it) }
                map.putAll(pending)
                return true
            }

            override fun apply() {
                commit()
            }
        }
    }
}
