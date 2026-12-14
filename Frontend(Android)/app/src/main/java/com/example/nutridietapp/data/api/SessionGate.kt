package com.example.nutridietapp.data.api

/**
 * Aturan siapa yang boleh melewati layar Masuk.
 *
 * Dipisah dari [ApiConfig] supaya bisa diuji tanpa Android: pernah ada bug di mana
 * pendaftaran Google yang dibatalkan di layar OTP tetap membuka Beranda karena token
 * setengah jadi dianggap sesi sah.
 */
object SessionGate {

    /**
     * @param signedIn punya token
     * @param pendingVerification token ada tetapi email belum diverifikasi (OTP belum selesai)
     * @param guest memilih mode tamu
     */
    fun canEnterApp(signedIn: Boolean, pendingVerification: Boolean, guest: Boolean): Boolean {
        if (signedIn && !pendingVerification) return true
        return guest
    }
}
