package com.example.nutridietapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** PIN kunci aplikasi: hanya sidik (hash) yang disimpan, dan hanya 4 angka yang diterima. */
class AppLockTest {

    @Before
    fun resetSession() {
        AppLockSession.resetForTesting()
    }

    @Test
    fun hash_selalu_sama_untuk_pin_dan_salt_yang_sama() {
        val salt = "a1b2c3"
        assertEquals(AppLock.hash("1234", salt), AppLock.hash("1234", salt))
    }

    @Test
    fun salt_berbeda_membuat_hash_berbeda() {
        // Tanpa salt, dua pengguna dengan PIN sama akan punya hash sama.
        assertNotEquals(AppLock.hash("1234", "salt-a"), AppLock.hash("1234", "salt-b"))
    }

    @Test
    fun pin_salah_menghasilkan_hash_berbeda() {
        val salt = "abc"
        assertNotEquals(AppLock.hash("1234", salt), AppLock.hash("4321", salt))
    }

    @Test
    fun hash_tidak_memuat_pin_asli() {
        val hashed = AppLock.hash("9876", "salt")
        assertFalse(hashed.contains("9876"))
        assertEquals(64, hashed.length) // SHA-256 dalam hex
    }

    @Test
    fun hanya_empat_angka_diterima() {
        assertTrue(AppLock.isValidPinFormat("1234"))
        assertFalse(AppLock.isValidPinFormat("123"))
        assertFalse(AppLock.isValidPinFormat("12345"))
        assertFalse(AppLock.isValidPinFormat("12a4"))
        assertFalse(AppLock.isValidPinFormat(""))
    }

    @Test
    fun sesi_masih_terbuka_dalam_masa_tenggang() {
        var now = 1_000_000L
        AppLockSession.clock = { now }
        AppLockSession.unlock()
        AppLockSession.enter()
        assertTrue(AppLockSession.isUnlocked())

        // Layar terakhir ditutup: aplikasi di latar belakang, tetapi masih ada tenggang.
        AppLockSession.leave()
        AppLockSession.enter()
        assertTrue("masih dalam 30 detik", AppLockSession.isUnlocked())
    }

    @Test
    fun sesi_terkunci_setelah_masa_tenggang() {
        var now = 1_000_000L
        AppLockSession.clock = { now }
        AppLockSession.unlock()
        AppLockSession.enter()
        AppLockSession.leave()

        now += 31_000L // 31 detik di latar belakang
        AppLockSession.enter()
        assertFalse("harus minta PIN lagi", AppLockSession.isUnlocked())
    }

    @Test
    fun sesi_tetap_terbuka_selama_masih_ada_layar_lain() {
        AppLockSession.unlock()
        AppLockSession.enter()
        AppLockSession.enter()
        AppLockSession.leave()
        assertTrue(AppLockSession.isUnlocked())
    }
}
