package com.example.nutridietapp.data

import com.example.nutridietapp.data.api.SessionGate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionGateTest {

    @Test
    fun sesi_terverifikasi_boleh_masuk() {
        assertTrue(SessionGate.canEnterApp(signedIn = true, pendingVerification = false, guest = false))
    }

    @Test
    fun token_belum_diverifikasi_tidak_boleh_masuk() {
        // Inilah bug yang pernah terjadi: daftar lewat Google lalu tekan kembali di
        // layar OTP, tetapi aplikasi tetap membuka Beranda.
        assertFalse(SessionGate.canEnterApp(signedIn = true, pendingVerification = true, guest = false))
    }

    @Test
    fun tanpa_sesi_tetap_di_layar_masuk() {
        assertFalse(SessionGate.canEnterApp(signedIn = false, pendingVerification = false, guest = false))
    }

    @Test
    fun mode_tamu_tidak_ada_lagi() {
        assertTrue(SessionGate.canEnterApp(signedIn = false, pendingVerification = false, guest = true))
    }
}
