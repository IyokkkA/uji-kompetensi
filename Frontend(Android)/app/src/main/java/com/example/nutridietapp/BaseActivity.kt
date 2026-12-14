package com.example.nutridietapp

import android.content.Context
import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import com.example.nutridietapp.data.AppLock
import com.example.nutridietapp.data.AppLockSession

/**
 * Dasar semua layar: memasang bahasa pilihan pengguna sebelum tampilan dibuat, dan
 * menjaga kunci aplikasi.
 *
 * Kunci diperiksa di `onStart`, jadi berlaku untuk semua layar tanpa perlu menambahkan
 * pemeriksaan satu per satu. Layar kunci sendiri tidak memakai kelas ini agar tidak
 * memanggil dirinya sendiri.
 */
open class BaseActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageStore.wrap(newBase))
    }

    override fun onStart() {
        super.onStart()
        AppLockSession.enter()
        if (AppLock.isEnabled(this) && !AppLockSession.isUnlocked()) {
            startActivity(Intent(this, LockActivity::class.java))
        }
    }

    override fun onStop() {
        super.onStop()
        AppLockSession.leave()
    }
}
