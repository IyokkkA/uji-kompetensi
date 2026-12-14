package com.example.nutridietapp

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowInsetsCompat

/**
 * Layar pembuka.
 *
 * Fungsinya hanya dua: menegaskan merek, dan menyiapkan data akun kalau sesi masih ada.
 * Karena itu isinya sengaja minim — logo, nama, satu kalimat, dan penanda memuat.
 * Tidak ada status bar tiruan atau tulisan teknis yang dulu membingungkan.
 */
class SplashActivity : BaseActivity() {

    private val minimumShowMs = 1100L
    private val startedAt = System.currentTimeMillis()
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        // Splash resmi Android (API 31+) dipasang dulu, supaya tidak ada layar putih
        // dan ikon merek tampil langsung dari sistem.
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Layar sistem ditahan sebentar sampai tata letak kita siap digambar.
        var ready = false
        splashScreen.setKeepOnScreenCondition { !ready }
        ready = true
        setContentView(R.layout.activity_splash)

        val root = findViewById<View>(R.id.splashContainer)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        findViewById<TextView>(R.id.tvSplashVersion)?.text =
            runCatching { "v" + packageManager.getPackageInfo(packageName, 0).versionName }
                .getOrNull() ?: ""

        // Logo muncul dengan sedikit "memantul" supaya pembukaan terasa hidup,
        // bukan sekadar menunggu.
        val badge = findViewById<View>(R.id.logoBadge)
        badge.alpha = 0f
        badge.scaleX = 0.82f
        badge.scaleY = 0.82f
        badge.animate()
            .alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(420)
            .setInterpolator(OvershootInterpolator(1.2f))
            .start()

        val signedIn = com.example.nutridietapp.data.api.ApiConfig.isSignedIn(this)
        // Tidak ada lagi mode tamu: aplikasi hanya bisa dipakai setelah masuk akun.
        if (!signedIn) com.example.nutridietapp.data.api.ApiConfig.setGuest(this, false)
        // Sesi yang emailnya belum diverifikasi (pendaftaran Google yang ditinggal di
        // layar OTP) dibuang di sini: aplikasi selalu mulai dari layar Masuk.
        if (com.example.nutridietapp.data.api.ApiConfig.isPendingVerification(this)) {
            com.example.nutridietapp.data.api.ApiConfig.clearSession(this)
            com.example.nutridietapp.data.api.ApiConfig.setPendingVerification(this, false)
        }
        val hasAccess = signedIn
        findViewById<TextView>(R.id.tvSplashStatus)?.text =
            getString(if (signedIn) R.string.splash_syncing else R.string.splash_preparing)

        if (hasAccess) {
            // Data akun disegarkan sambil layar ini tampil; pengguna tidak melihat layar kosong.
            Thread {
                if (signedIn) com.example.nutridietapp.data.AccountData.hydrate(this)
                main.post { goNext(true) }
            }.apply { isDaemon = true }.start()
        } else {
            main.postDelayed({ goNext(false) }, minimumShowMs)
        }
    }

    /** Pindah layar, tetapi jangan lebih cepat dari [minimumShowMs] supaya tidak berkedip. */
    private fun goNext(signedIn: Boolean) {
        val waited = System.currentTimeMillis() - startedAt
        if (waited < minimumShowMs) {
            main.postDelayed({ goNext(signedIn) }, minimumShowMs - waited)
            return
        }
        if (isFinishing) return
        // Sudah punya akun tetapi belum mengisi data diri -> wajib menyelesaikan
        // survei dulu. Beranda hanya untuk akun yang profilnya lengkap.
        val onboarded = com.example.nutridietapp.data.LogRepository.get(this).loadProfile().onboarded
        val next = when {
            !signedIn -> LoginActivity::class.java
            !onboarded -> OnboardingActivity::class.java
            else -> MainActivity::class.java
        }
        val intent = Intent(this, next)
        if (!signedIn || !onboarded) {
            // Jangan biarkan layar sebelumnya tetap di back stack.
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(intent)
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }
}
