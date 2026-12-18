package com.example.nutridietapp.data.api

import android.content.Context
import com.example.nutridietapp.data.ActivityEntry
import com.example.nutridietapp.data.FoodEntry
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.SecurePrefs
import org.json.JSONArray
import org.json.JSONObject

/**
 * Offline-first queue.
 *
 * A log entry is always written to the local store first (so the app never loses what
 * the user typed), then pushed to the backend. If the push fails - no adb reverse, laptop
 * asleep, server down - the payload waits here and is retried on the next sync.
 *
 * Isi antrean memuat nama makanan dan kalori, jadi disimpan lewat [SecurePrefs] seperti
 * catatan lainnya (dulu memakai SharedPreferences biasa sehingga terbaca sebagai teks).
 * Petunjuk (`id`) ikut disimpan supaya jumlah, satuan, dan berat tidak hilang saat
 * pengiriman diulang, dan supaya satu entri tidak masuk dua kali ke antrean.
 */
object SyncQueue {

    private const val PREFS = "nutridiet_sync"
    private const val KEY_PENDING = "pending"
    private const val KIND_FOOD = "nutrition"
    private const val KIND_ACTIVITY = "activity"

    private fun prefs(context: Context): SecurePrefs =
        SecurePrefs.of(context.applicationContext, PREFS)

    private fun pendingRaw(context: Context): JSONArray =
        runCatching { JSONArray(prefs(context).getString(KEY_PENDING, "[]")) }
            .getOrDefault(JSONArray())

    fun pendingCount(context: Context): Int = pendingRaw(context).length()

    /** Menghapus antrean; dipakai saat data akun dibersihkan supaya tidak terkirim ke akun lain. */
    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }

    fun enqueueFood(context: Context, entry: FoodEntry) {
        enqueue(
            context, KIND_FOOD, entry.id, JSONObject().apply {
                put("id", entry.id)
                put("dayKey", entry.dayKey)
                put("foodId", entry.foodId)
                put("name", entry.name)
                put("meal", entry.meal)
                put("portions", entry.portions)
                put("quantity", entry.quantity)
                put("unitLabel", entry.unitLabel ?: JSONObject.NULL)
                put("grams", entry.grams ?: JSONObject.NULL)
                put("kcal", entry.kcal)
                put("proteinG", entry.proteinG)
                put("carbsG", entry.carbsG)
                put("fatG", entry.fatG)
                put("createdAt", entry.createdAt)
            }
        )
    }

    fun enqueueActivity(context: Context, entry: ActivityEntry) {
        enqueue(
            context, KIND_ACTIVITY, entry.id, JSONObject().apply {
                put("id", entry.id)
                put("dayKey", entry.dayKey)
                put("type", entry.type)
                put("minutes", entry.minutes)
                put("kcal", entry.kcal)
                put("note", entry.note)
            }
        )
    }

    /** Satu entri hanya boleh masuk antrean sekali (kunci: id lokal entri). */
    private fun enqueue(context: Context, kind: String, clientId: String, payload: JSONObject) {
        val list = pendingRaw(context)
        for (index in 0 until list.length()) {
            if (list.optJSONObject(index)?.optString("clientId") == clientId) return
        }
        list.put(JSONObject().apply {
            put("kind", kind)
            put("clientId", clientId)
            put("payload", payload)
        })
        prefs(context).edit().putString(KEY_PENDING, list.toString()).apply()
    }

    /**
     * Tries to push everything that is waiting. Stops at the first network failure so a
     * dead connection does not burn through every item.
     *
     * @return number of items that reached the server.
     */
    fun flush(context: Context): Int {
        if (!ApiConfig.isSignedIn(context)) return 0
        val list = pendingRaw(context)
        if (list.length() == 0) return 0

        val remaining = JSONArray()
        var sent = 0
        var offline = false

        for (i in 0 until list.length()) {
            val item = list.getJSONObject(i)
            if (offline) {
                remaining.put(item)
                continue
            }
            val payload = item.getJSONObject("payload")
            val result = when (item.optString("kind")) {
                KIND_FOOD -> NutridietApi.postNutrition(
                    context,
                    FoodEntry(
                        id = payload.optString("id"),
                        dayKey = payload.optString("dayKey"),
                        foodId = payload.optString("foodId"),
                        name = payload.optString("name"),
                        portions = payload.optDouble("portions", 1.0),
                        quantity = payload.optDouble("quantity", 1.0),
                        unitLabel = payload.optString("unitLabel").takeIf {
                            it.isNotBlank() && it != "null"
                        },
                        grams = if (payload.has("grams") && !payload.isNull("grams")) {
                            payload.optDouble("grams")
                        } else null,
                        kcal = payload.optInt("kcal"),
                        proteinG = payload.optDouble("proteinG"),
                        carbsG = payload.optDouble("carbsG"),
                        fatG = payload.optDouble("fatG"),
                        meal = payload.optString("meal", "Sarapan"),
                        createdAt = payload.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                else -> NutridietApi.postActivity(
                    context,
                    ActivityEntry(
                        id = payload.optString("id"),
                        dayKey = payload.optString("dayKey"),
                        type = payload.optString("type"),
                        minutes = payload.optInt("minutes"),
                        kcal = payload.optInt("kcal"),
                        note = payload.optString("note")
                    )
                )
            }
            if (result.isSuccess) {
                sent++
            } else {
                remaining.put(item)
                // Network problems are worth stopping for; validation errors are not.
                val message = result.exceptionOrNull()?.message.orEmpty()
                if (message.contains("menghubungi", true) || message.contains("timeout", true)) {
                    offline = true
                }
            }
        }

        prefs(context).edit().putString(KEY_PENDING, remaining.toString()).apply()
        return sent
    }

    /** Sends one entry right away; falls back to the queue. Returns true if it reached the DB. */
    fun pushFood(context: Context, entry: FoodEntry): Boolean {
        if (!ApiConfig.isSignedIn(context)) {
            enqueueFood(context, entry)
            return false
        }
        val created = NutridietApi.postNutrition(context, entry)
        val serverId = created.getOrNull()
        if (serverId != null && serverId > 0) {
            LogRepository.get(context).mapServerId(entry.id, serverId)
        } else {
            enqueueFood(context, entry)
        }
        return created.isSuccess
    }

    fun pushActivity(context: Context, entry: ActivityEntry): Boolean {
        if (!ApiConfig.isSignedIn(context)) {
            enqueueActivity(context, entry)
            return false
        }
        val ok = NutridietApi.postActivity(context, entry).isSuccess
        if (!ok) enqueueActivity(context, entry)
        return ok
    }
}
