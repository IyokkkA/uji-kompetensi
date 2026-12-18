package com.example.nutridietapp.data

import android.content.Context
import com.example.nutridietapp.data.api.ApiConfig
import com.example.nutridietapp.data.api.NutridietApi
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Memastikan data di HP selalu milik akun yang sedang masuk.
 *
 * Sebelumnya catatan disimpan per perangkat, bukan per akun: setelah logout lalu masuk
 * dengan akun lain, angka akun lama masih tampil. Sekarang setiap pergantian akun:
 *
 *  1. seluruh catatan lokal (makanan, aktivitas, berat, profil) dihapus,
 *  2. data akun yang baru diambil dari server (profil + catatan terakhir),
 *  3. baru layar dibuka.
 *
 * Kalau server tidak terjangkau, aplikasi tetap jalan dengan data kosong - bukan data
 * akun sebelumnya.
 */
object AccountData {

    /** Menghapus data milik akun sebelumnya; pengaturan perangkat tidak disentuh. */
    fun clearLocal(context: Context) {
        LogRepository.get(context).clearUserData()
        // Antrean milik akun sebelumnya tidak boleh terkirim memakai token akun berikutnya.
        com.example.nutridietapp.data.api.SyncQueue.clear(context)
        // Status langganan, koneksi kesehatan, dan pengingat juga milik akun/perangkat
        // sebelumnya; jangan sampai akun baru mewarisinya.
        com.example.nutridietapp.data.PremiumStore.clear(context)
        com.example.nutridietapp.data.integrations.IntegrationStore.clearUserState(context)
        ApiConfig.setAge(context, null)
        ApiConfig.setGenderChoice(context, null)
    }

    /**
     * Mengambil profil & catatan milik akun yang sedang masuk lalu menyimpannya lokal.
     * Dijalankan di thread pemanggil (biasanya Thread { ... }).
     */
    fun hydrate(context: Context) {
        val repo = LogRepository.get(context)

        // 1. Profil (dari GET /api/me).
        NutridietApi.me(context).onSuccess { account ->
            val current = repo.loadProfile()
            repo.saveProfile(
                current.copy(
                    name = account.name.ifBlank { current.name },
                    phone = account.phone,
                    age = account.age ?: current.age,
                    sex = when (account.gender) {
                        "female" -> Sex.FEMALE
                        "male" -> Sex.MALE
                        else -> current.sex
                    },
                    heightCm = account.heightCm ?: current.heightCm,
                    weightKg = account.weightKg ?: current.weightKg,
                    goalWeightKg = account.targetWeight ?: current.goalWeightKg,
                    rateKgPerWeek = account.rateKgPerWeek ?: current.rateKgPerWeek,
                    goal = when (account.goal) {
                        "maintain" -> Goal.MAINTAIN
                        "gain" -> Goal.GAIN
                        "lose" -> Goal.LOSE
                        else -> current.goal
                    },
                    profession = Profession.entries
                        .firstOrNull { it.name.lowercase() == account.profession } ?: current.profession,
                    diet = DietPreference.entries
                        .firstOrNull { it.name.lowercase() == account.dietPreference } ?: current.diet,
                    mealsPerDay = account.mealsPerDay ?: current.mealsPerDay,
                    exerciseDays = account.exerciseDays ?: current.exerciseDays,
                    exerciseMinutes = account.exerciseMinutes ?: current.exerciseMinutes,
                    sleepHours = account.sleepHours ?: current.sleepHours,
                    // Server versi lama tidak mengirim `onboarded`; kalau datanya sudah
                    // lengkap (tinggi, berat, target) akun jelas sudah melewati onboarding.
                    onboarded = account.onboarded ||
                        ((account.heightCm ?: 0.0) > 0 && (account.weightKg ?: 0.0) > 0 &&
                            (account.targetWeight ?: 0.0) > 0)
                )
            )
        }

        // 2. Catatan makanan & aktivitas terakhir milik akun ini.
        // Riwayat berat ikut akun; berat terbaru dipakai kalau profil belum punya angka.
        val weightRows = NutridietApi.weightLogs(context).getOrNull().orEmpty()
        val weights = weightRows.mapNotNull { row ->
            val kg = row.optDouble("weight_kg", 0.0)
            if (kg <= 0) null else WeightEntry(
                dayKey = dayKeyFrom(row.optString("log_date")),
                kg = kg,
                createdAt = System.currentTimeMillis()
            )
        }.sortedBy { it.dayKey }
        repo.mergeWeights(weights)
        weights.lastOrNull()?.let { newest ->
            val profile = repo.loadProfile()
            if (profile.weightKg <= 0) repo.saveProfile(profile.copy(weightKg = newest.kg))
        }

        val foodRows = NutridietApi.nutritionLogs(context).getOrNull().orEmpty()
        val activityRows = NutridietApi.activityLogs(context).getOrNull().orEmpty()
        // Air ikut akun: total per hari dikirim server pada setiap baris makanan.
        foodRows.groupBy { dayKeyFrom(it.optString("log_date")) }
            .forEach { (day, rows) ->
                val ml = rows.sumOf { it.optInt("water_ml", 0) }
                repo.setWaterTotal(day, ml)
            }

        repo.replaceRemoteHistory(
            foodRows.mapNotNull { toFoodEntry(it) },
            activityRows.mapNotNull { toActivityEntry(it) }
        )
    }

    // ------------------------------------------------------------ parsing

    /** POST /api/auth/google membalas profil ringkas; dipakai untuk cek akun baru. */
    fun isOnboarded(account: JSONObject): Boolean = account.optBoolean("onboarded", false)

    /** "2026-11-28T00:00:00.000000Z" -> "2026-11-28" (kunci tanggal lokal aplikasi). */
    fun dayKeyFrom(isoDate: String?): String {
        if (isoDate.isNullOrBlank()) return todayKey()
        // Server mengirim waktu UTC. Mengambil 10 karakter pertama membuat catatan
        // pukul 00.00-06.59 WIB jatuh ke tanggal kemarin, jadi konversi ke zona waktu
        // perangkat dulu.
        return runCatching {
            java.time.Instant.parse(isoDate)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate()
                .toString()
        }.getOrElse { isoDate.take(10).ifBlank { todayKey() } }
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())

    /** Ubah satu baris /api/nutrition menjadi entri lokal. */
    fun toFoodEntry(row: JSONObject): FoodEntry? {
        val name = row.optString("food_name").trim()
        if (name.isEmpty()) return null
        val grams = if (row.has("grams") && !row.isNull("grams")) row.optDouble("grams") else null
        val unit = row.optString("unit_label").takeIf { it.isNotBlank() && it != "null" }
        val quantity = if (row.has("quantity") && !row.isNull("quantity")) row.optDouble("quantity") else 1.0
        return FoodEntry(
            id = "srv-" + row.optInt("id"),
            dayKey = dayKeyFrom(row.optString("log_date")),
            foodId = row.optInt("food_id", 0).let { if (it > 0) "api-$it" else "" },
            name = name,
            portions = 1.0,
            quantity = quantity,
            unitLabel = unit,
            grams = grams,
            kcal = row.optInt("calories"),
            proteinG = row.optDouble("protein_g"),
            carbsG = row.optDouble("carbs_g"),
            fatG = row.optDouble("fat_g"),
            meal = mealLabel(row.optString("meal_type")),
            createdAt = System.currentTimeMillis()
        )
    }

    /** Ubah satu baris /api/activities menjadi entri lokal. */
    fun toActivityEntry(row: JSONObject): ActivityEntry? {
        val type = row.optString("activity_type").trim()
        if (type.isEmpty()) return null
        val steps = row.optInt("steps")
        return ActivityEntry(
            id = "srv-a" + row.optInt("id"),
            dayKey = dayKeyFrom(row.optString("log_date")),
            type = type,
            minutes = row.optInt("duration_min"),
            kcal = row.optInt("calories_burned"),
            note = if (steps > 0) "$steps langkah" else "",
            createdAt = System.currentTimeMillis()
        )
    }

    private fun mealLabel(type: String): String = when (type.lowercase()) {
        "breakfast" -> "Sarapan"
        "lunch" -> "Makan Siang"
        "dinner" -> "Makan Malam"
        "snack" -> "Snack"
        else -> if (type.isBlank()) "Makan" else type
    }

    /** JSONArray -> List<JSONObject> tanpa melempar exception. */
    fun rows(array: JSONArray?): List<JSONObject> =
        (0 until (array?.length() ?: 0)).mapNotNull { array?.optJSONObject(it) }
}
