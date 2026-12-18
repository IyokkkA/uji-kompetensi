package com.example.nutridietapp

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Penerima pengembalian dari browser setelah pembayaran.
 *
 * Halaman pembayaran dibuka di browser supaya bisa layar penuh, jadi setelah pembayaran
 * selesai halaman penutup backend mengarahkan ke `nutridiet://payment/done`. Skema itulah
 * yang ditangkap aktivitas ini, lalu status paket diperiksa ulang di layar Premium.
 *
 * Tidak ada tampilan sama sekali (`Theme.NoDisplay`) dan tidak menyimpan apa pun: seluruh
 * keputusan ada di server, aplikasi hanya memeriksa status.
 */
class PaymentReturnActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(PremiumActivity.intentFor(this, checkPayment = true))
        finish()
    }
}
