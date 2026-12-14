package com.example.nutridietapp

import android.app.Activity
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/**
 * Login satu ketuk dengan akun Google.
 *
 * Alurnya: Google mengembalikan **ID token** yang ditandatangani Google, token itu dikirim
 * ke backend kita, lalu backend memverifikasinya ke server Google sebelum membuat/mencari
 * akun. Jadi akun Google benar-benar tercatat di database, bukan sekadar di HP.
 *
 * Tombol hanya muncul kalau `GOOGLE_WEB_CLIENT_ID` sudah diisi
 * (lihat `gradle.properties`), supaya aplikasi tidak menampilkan tombol yang tidak bekerja.
 */
object GoogleAuth {

    private const val TAG = "GoogleAuth"

    private const val PREFS = "google_auth"
    private const val KEY_WEB_CLIENT_ID = "web_client_id"

    /**
     * Client ID efektif: dari BuildConfig (kalau diisi saat build) atau dari
     * `GET /api/config` (kalau diisi di .env backend).
     *
     * Hasil dari server ikut disimpan di perangkat supaya login Google tetap bisa
     * dibuka ketika backend sedang mati — dulu nilainya hanya di memori, jadi
     * begitu server tidak terjangkau tombol Google bilang "belum aktif" padahal
     * sudah dikonfigurasi.
     */
    @Volatile
    private var resolvedClientId: String? = null

    private fun cached(context: android.content.Context): String? =
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .getString(KEY_WEB_CLIENT_ID, null)
            ?.takeIf { it.isNotBlank() }

    private fun clientId(): String? =
        resolvedClientId?.takeIf { it.isNotBlank() }
            ?: BuildConfig.GOOGLE_WEB_CLIENT_ID.takeIf { it.isNotBlank() }

    val isConfigured: Boolean
        get() = clientId() != null

    /**
     * Memastikan client ID tersedia. Kalau belum ada di BuildConfig, nilainya diambil
     * sekali dari server (butuh jaringan; hasilnya di-cache di memori).
     */
    fun prepare(context: android.content.Context, onReady: (Boolean) -> Unit) {
        if (isConfigured) {
            onReady(true)
            return
        }
        // Nilai yang pernah diterima dari server tetap dipakai walau server mati.
        cached(context.applicationContext)?.let {
            resolvedClientId = it
            onReady(true)
            return
        }
        Thread {
            val id = com.example.nutridietapp.data.api.NutridietApi
                .publicConfig(context.applicationContext)
                .getOrNull()
                ?.optString("google_client_id")
                ?.trim()
                .orEmpty()
            if (id.isNotBlank()) {
                resolvedClientId = id
                context.applicationContext
                    .getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
                    .edit().putString(KEY_WEB_CLIENT_ID, id).apply()
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post { onReady(id.isNotBlank()) }
        }.apply { isDaemon = true }.start()
    }

    /**
     * Menampilkan pemilih akun Google (termasuk One Tap otomatis bila pengguna
     * sebelumnya sudah memilih akun).
     */
    fun signIn(
        activity: Activity,
        onToken: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val serverClientId = clientId()
        if (serverClientId == null) {
            onError("Login Google belum diatur. Isi GOOGLE_WEB_CLIENT_ID di server.")
            return
        }

        val option = GetGoogleIdOption.Builder()
            // true = tampilkan juga akun yang belum pernah dipakai di aplikasi ini.
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(serverClientId)
            // Selalu tampilkan pemilih akun: pengguna memilih sendiri akun Google yang
            // mau dipakai (bukan otomatis memakai akun terakhir).
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()

        val manager = CredentialManager.create(activity)
        manager.getCredentialAsync(
            request = request,
            context = activity,
            cancellationSignal = null,
            executor = activity.mainExecutor,
            callback = object : androidx.credentials.CredentialManagerCallback<
                androidx.credentials.GetCredentialResponse, androidx.credentials.exceptions.GetCredentialException> {

                override fun onResult(response: androidx.credentials.GetCredentialResponse) {
                    val credential = response.credential
                    val token = when {
                        credential is CustomCredential &&
                            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL ->
                            GoogleIdTokenCredential.createFrom(credential.data).idToken
                        else -> null
                    }
                    if (token.isNullOrBlank()) {
                        onError("Akun Google tidak mengirim token. Coba lagi.")
                    } else {
                        onToken(token)
                    }
                }

                override fun onError(e: androidx.credentials.exceptions.GetCredentialException) {
                    Log.w(TAG, "gagal masuk Google", e)
                    onError(friendlyMessage(e))
                }
            }
        )
    }

    /** Pesan yang bisa dimengerti pengguna, bukan teks teknis dari library. */
    private fun friendlyMessage(e: androidx.credentials.exceptions.GetCredentialException): String =
        when (e) {
            is androidx.credentials.exceptions.NoCredentialException ->
                "Belum ada akun Google di HP ini. Tambahkan akun dulu di Pengaturan."
            is androidx.credentials.exceptions.GetCredentialCancellationException ->
                "Login Google dibatalkan."
            else -> "Gagal masuk dengan Google. Coba lagi."
        }
}
