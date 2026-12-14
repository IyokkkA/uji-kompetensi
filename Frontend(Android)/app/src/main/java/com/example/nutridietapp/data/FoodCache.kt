package com.example.nutridietapp.data

import android.content.Context
import com.example.nutridietapp.FoodRow

/**
 * Cache katalog makanan di memori.
 *
 * Katalog berisi ±3.900 baris. Sebelumnya setiap kali tab Makanan dibuka, aplikasi
 * mengunduh ulang seluruh katalog (±1,2 MB) lalu memetakannya lagi menjadi [FoodRow].
 * Dengan cache ini, membuka tab berulang kali dalam satu sesi tidak memicu unduhan baru.
 *
 * Masa berlaku dibuat pendek (10 menit) supaya perubahan data di panel admin tetap
 * terlihat tanpa perlu menutup aplikasi. Kalau admin menambah makanan, cache bisa
 * dikosongkan lewat [invalidate] (mis. dari tombol "Muat ulang").
 */
object FoodCache {

    private const val TTL_MS = 10 * 60 * 1000L

    @Volatile
    private var rows: List<FoodRow>? = null

    @Volatile
    private var savedAt: Long = 0L

    /** Sumber waktu; diganti di unit test supaya kedaluwarsa bisa diuji tanpa menunggu. */
    internal var clock: () -> Long = { System.currentTimeMillis() }

    fun get(): List<FoodRow>? {
        val value = rows ?: return null
        if (clock() - savedAt > TTL_MS) {
            invalidate()
            return null
        }
        return value
    }

    fun put(value: List<FoodRow>) {
        rows = value
        savedAt = clock()
    }

    fun invalidate() {
        rows = null
        savedAt = 0L
    }

    // ------------------------------------------------------- salinan di penyimpanan

    /**
     * Katalog yang terakhir berhasil diunduh, disimpan ke berkas supaya pencarian tetap
     * bekerja saat server tidak terjangkau — termasuk setelah aplikasi ditutup.
     *
     * Sebelumnya katalog hanya ada di memori: begitu aplikasi ditutup atau jaringan mati,
     * layar Makanan jatuh ke 7 makanan contoh. Isi katalog bukan data pribadi (nama dan
     * angka gizi publik), jadi tidak perlu disandikan dan tidak ikut terhapus saat logout.
     */
    fun disk(context: Context): List<FoodRow>? = runCatching {
        val file = java.io.File(context.filesDir, FILE_NAME)
        if (!file.exists()) return null
        val array = org.json.JSONArray(file.readText())
        (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.toRow()
        }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    /** Menyimpan katalog ke berkas. Berjalan di thread pemanggil. */
    fun persist(context: Context, value: List<FoodRow>) {
        runCatching {
            val array = org.json.JSONArray()
            value.forEach { row -> array.put(row.toJson()) }
            val target = java.io.File(context.filesDir, FILE_NAME)
            val temp = java.io.File(context.filesDir, "$FILE_NAME.tmp")
            temp.writeText(array.toString())
            if (!temp.renameTo(target)) {
                target.writeText(array.toString())
                temp.delete()
            }
        }
    }

    /** Menghapus salinan di penyimpanan (dipakai saat data akun dibersihkan manual). */
    fun clearDisk(context: Context) {
        runCatching { java.io.File(context.filesDir, FILE_NAME).delete() }
    }

    private fun FoodRow.toJson(): org.json.JSONObject = org.json.JSONObject().apply {
        put("id", id)
        put("name", name)
        put("category", category)
        put("kcal", kcal)
        put("proteinG", proteinG)
        put("carbsG", carbsG)
        put("fatG", fatG)
        put("serving", serving)
        put("source", source ?: org.json.JSONObject.NULL)
        put("basisGrams", basisGrams)
        put("isPackaged", isPackaged)
        put("packageLabel", packageLabel ?: org.json.JSONObject.NULL)
        put("packageCode", packageCode ?: org.json.JSONObject.NULL)
        put("packageCodeType", packageCodeType ?: org.json.JSONObject.NULL)
        put("nutritionReady", nutritionReady)
    }

    private fun org.json.JSONObject.toRow(): FoodRow = FoodRow(
        id = optString("id"),
        name = optString("name"),
        category = optString("category"),
        kcal = optInt("kcal"),
        proteinG = optDouble("proteinG", 0.0),
        carbsG = optDouble("carbsG", 0.0),
        fatG = optDouble("fatG", 0.0),
        serving = optString("serving"),
        source = optString("source").takeIf { it.isNotBlank() && it != "null" },
        basisGrams = optInt("basisGrams", 100),
        isPackaged = optBoolean("isPackaged", false),
        packageLabel = optString("packageLabel").takeIf { it.isNotBlank() && it != "null" },
        packageCode = optString("packageCode").takeIf { it.isNotBlank() && it != "null" },
        packageCodeType = optString("packageCodeType").takeIf { it.isNotBlank() && it != "null" },
        nutritionReady = optBoolean("nutritionReady", true)
    )

    private const val FILE_NAME = "food_catalog.json"
}
