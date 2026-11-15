package com.example.nutridiet

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class FoodEntry(val name: String, val calories: Int, val time: String)

object DailyStore {
    private const val PREF = "nutridiet_daily"
    private const val AUTH = "nutridiet_auth"

    fun userId(context: Context): String {
        val p = context.getSharedPreferences(AUTH, Context.MODE_PRIVATE)
        val email = p.getString("email", null)?.trim()
        if (!email.isNullOrEmpty()) return email.lowercase(Locale.ROOT)
        val name = p.getString("name", null)?.trim()
        if (!name.isNullOrEmpty()) return "name:" + name.lowercase(Locale.ROOT)
        return "guest"
    }

    fun today(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun dateForOffset(daysFromToday: Int): String {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, daysFromToday)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
    }

    fun prettyDate(dateStr: String): String {
        return try {
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateStr) ?: return dateStr
            SimpleDateFormat("EEEE, d MMM yyyy", Locale("in", "ID")).format(d)
        } catch (_: Exception) { dateStr }
    }

    fun nowTime(): String =
        SimpleDateFormat("HH:mm", Locale.US).format(Date())

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    private fun key(context: Context, date: String, suffix: String): String =
        "${userId(context)}|$date|$suffix"

    // ---------- Target kalori per user ----------
    fun getTarget(context: Context): Int {
        val a = context.getSharedPreferences(AUTH, Context.MODE_PRIVATE)
        val custom = a.getInt("target_kcal", 0)
        if (custom > 0) return custom
        return when (a.getString("goal", "weight_loss")) {
            "maintenance" -> 2200
            "healthy_bulk" -> 2600
            else -> 1850
        }
    }

    fun setTarget(context: Context, kcal: Int) {
        context.getSharedPreferences(AUTH, Context.MODE_PRIVATE)
            .edit().putInt("target_kcal", kcal).apply()
    }

    fun getWaterTarget(context: Context): Int =
        context.getSharedPreferences(AUTH, Context.MODE_PRIVATE).getInt("water_target", 2500)

    fun setWaterTarget(context: Context, ml: Int) {
        context.getSharedPreferences(AUTH, Context.MODE_PRIVATE)
            .edit().putInt("water_target", ml).apply()
    }

    // ---------- Kalori ----------
    fun getConsumed(context: Context, date: String = today()): Int =
        prefs(context).getInt(key(context, date, "consumed"), 0)

    fun getProtein(context: Context, date: String = today()): Int =
        prefs(context).getInt(key(context, date, "protein"), 0)

    fun getCarbs(context: Context, date: String = today()): Int =
        prefs(context).getInt(key(context, date, "carbs"), 0)

    fun getFat(context: Context, date: String = today()): Int =
        prefs(context).getInt(key(context, date, "fat"), 0)

    /**
     * Tambah makanan: simpan lokal DAN sinkronkan ke backend (/api/nutrition).
     * Estimasi makro bila tidak diisi: P 20% / K 50% / L 30%
     */
    fun addFood(
        context: Context,
        name: String,
        calories: Int,
        protein: Int? = null,
        carbs: Int? = null,
        fat: Int? = null,
        date: String = today()
    ) {
        if (calories <= 0) return
        val p = prefs(context)
        val k = { s: String -> key(context, date, s) }
        val pr = protein ?: ((calories * 0.20 / 4).toInt())
        val cb = carbs ?: ((calories * 0.50 / 4).toInt())
        val ft = fat ?: ((calories * 0.30 / 9).toInt())
        p.edit()
            .putInt(k("consumed"), p.getInt(k("consumed"), 0) + calories)
            .putInt(k("protein"), p.getInt(k("protein"), 0) + pr)
            .putInt(k("carbs"), p.getInt(k("carbs"), 0) + cb)
            .putInt(k("fat"), p.getInt(k("fat"), 0) + ft)
            .apply()
        val arr = try {
            JSONArray(p.getString(k("foods"), "[]"))
        } catch (_: Exception) { JSONArray() }
        arr.put(JSONObject().put("n", name).put("c", calories).put("t", nowTime()))
        p.edit().putString(k("foods"), arr.toString()).apply()

        // Sinkronkan ke backend
        Thread {
            ApiService.get(context).saveNutrition(name, calories, protein, carbs, fat, date)
        }.start()
    }

    fun getFoods(context: Context, date: String = today()): List<FoodEntry> {
        val raw = prefs(context).getString(key(context, date, "foods"), "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                FoodEntry(o.optString("n", "Makanan"), o.optInt("c", 0), o.optString("t", "-"))
            }
        } catch (_: Exception) { emptyList() }
    }

    fun removeFoodAt(context: Context, index: Int, date: String = today()): Boolean {
        val p = prefs(context)
        val k = key(context, date, "foods")
        return try {
            val arr = JSONArray(p.getString(k, "[]"))
            if (index < 0 || index >= arr.length()) return false
            val removed = arr.getJSONObject(index)
            val cal = removed.optInt("c", 0)
            val pr = (cal * 0.20 / 4).toInt()
            val cb = (cal * 0.50 / 4).toInt()
            val ft = (cal * 0.30 / 9).toInt()
            val nb = JSONArray()
            for (i in 0 until arr.length()) if (i != index) nb.put(arr.get(i))
            p.edit()
                .putString(k, nb.toString())
                .putInt(key(context, date, "consumed"), (p.getInt(key(context, date, "consumed"), 0) - cal).coerceAtLeast(0))
                .putInt(key(context, date, "protein"), (p.getInt(key(context, date, "protein"), 0) - pr).coerceAtLeast(0))
                .putInt(key(context, date, "carbs"), (p.getInt(key(context, date, "carbs"), 0) - cb).coerceAtLeast(0))
                .putInt(key(context, date, "fat"), (p.getInt(key(context, date, "fat"), 0) - ft).coerceAtLeast(0))
                .apply()
            true
        } catch (_: Exception) { false }
    }

    // ---------- Air ----------
    fun getWater(context: Context, date: String = today()): Int =
        prefs(context).getInt(key(context, date, "water"), 0)

    fun addWater(context: Context, ml: Int, date: String = today()): Int {
        val p = prefs(context)
        val k = key(context, date, "water")
        val target = getWaterTarget(context)
        val v = (p.getInt(k, 0) + ml).coerceIn(0, target)
        p.edit().putInt(k, v).apply()
        return v
    }

    // ---------- Aktivitas ----------
    fun getSteps(context: Context, date: String = today()): Int =
        prefs(context).getInt(key(context, date, "steps"), 0)

    fun addSteps(context: Context, steps: Int, date: String = today()): Int {
        val p = prefs(context)
        val k = key(context, date, "steps")
        val v = (p.getInt(k, 0) + steps).coerceAtLeast(0)
        p.edit().putInt(k, v).apply()
        return v
    }

    fun getBurned(context: Context, date: String = today()): Int =
        prefs(context).getInt(key(context, date, "burned"), 0)

    fun addBurned(context: Context, kcal: Int, date: String = today()): Int {
        val p = prefs(context)
        val k = key(context, date, "burned")
        val v = (p.getInt(k, 0) + kcal).coerceAtLeast(0)
        p.edit().putInt(k, v).apply()
        return v
    }

    fun getActivities(context: Context, date: String = today()): List<String> {
        val raw = prefs(context).getString(key(context, date, "acts"), "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { arr.optString(it) }
        } catch (_: Exception) { emptyList() }
    }

    /**
     * Catat aktivitas: simpan lokal DAN sinkronkan ke backend (/api/activities).
     */
    fun logActivity(context: Context, label: String, burnedKcal: Int, date: String = today()) {
        val p = prefs(context)
        val k = key(context, date, "acts")
        val arr = try { JSONArray(p.getString(k, "[]")) } catch (_: Exception) { JSONArray() }
        arr.put("$label • $burnedKcal kkal • ${nowTime()}")
        p.edit().putString(k, arr.toString()).apply()
        addBurned(context, burnedKcal, date)

        // Sinkronkan ke backend
        Thread {
            ApiService.get(context).saveActivity(label, burnedKcal, null, date)
        }.start()
    }
}
