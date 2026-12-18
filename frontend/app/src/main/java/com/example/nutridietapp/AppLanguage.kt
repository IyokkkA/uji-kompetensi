package com.example.nutridietapp

import android.content.Context

/**
 * Bahasa antarmuka aplikasi.
 *
 * `tag` adalah kode locale Android, `native` nama dalam bahasa itu sendiri, dan `label`
 * nama dalam bahasa Indonesia (supaya jelas bagi pengguna yang belum paham bahasanya).
 *
 * Terjemahan yang tersedia ada di `res/values-<tag>/strings.xml`. Bagian yang belum
 * diterjemahkan otomatis kembali ke bahasa Indonesia, jadi aplikasi tidak pernah
 * menampilkan teks kosong.
 */
enum class AppLanguage(
    val tag: String,
    val native: String,
    val label: String,
    /**
     * Persentase string yang sudah diterjemahkan (dibandingkan dengan `values/strings.xml`).
     *
     * Hanya dua bahasa yang didukung penuh: Indonesia dan Inggris. Daftar bahasa lain
     * dihapus karena cakupannya hanya 27-29% — lebih jujur dua bahasa lengkap daripada
     * dua belas bahasa setengah jadi.
     */
    val coverage: Int
) {
    ID("in", "Bahasa Indonesia", "Indonesia", 100),
    EN("en", "English", "Inggris", 100);

    /** Terjemahan belum penuh: sebagian teks akan tampil dalam Bahasa Indonesia. */
    val incomplete: Boolean get() = coverage < 90

    /** "English (Inggris)" untuk ditampilkan di daftar pilihan. */
    val display: String get() = if (tag == "in") native else "$native ($label)"

    /** Label dengan keterangan cakupan, mis. "Русский (Rusia) · 30%". */
    fun displayWithCoverage(): String =
        if (coverage >= 100) display else "$display · $coverage%"

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: ID
    }
}

/** Menyimpan pilihan bahasa dan menerapkannya ke seluruh aplikasi. */
object LanguageStore {

    private const val PREFS = "nutridiet_language"
    private const val KEY_TAG = "tag"

    fun current(context: Context): AppLanguage =
        AppLanguage.fromTag(prefs(context).getString(KEY_TAG, null))

    /** Menyimpan pilihan; pemanggil membuat ulang layarnya supaya teks ikut berganti. */
    fun set(context: Context, language: AppLanguage) {
        prefs(context).edit().putString(KEY_TAG, language.tag).apply()
    }

    /**
     * Membungkus Context dengan locale pilihan pengguna.
     *
     * Ini cara yang paling bisa diandalkan: setiap Activity mengambil bahasa dari sini
     * saat `attachBaseContext`, jadi teks langsung benar sejak layar pertama dibuat dan
     * tidak bergantung pada penyimpanan locale milik AppCompat.
     */
    fun wrap(context: Context): Context {
        val language = current(context)
        val locale = java.util.Locale.forLanguageTag(
            if (language.tag == "in") "id" else language.tag
        )
        java.util.Locale.setDefault(locale)
        val config = android.content.res.Configuration(context.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return context.createConfigurationContext(config)
    }


    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
