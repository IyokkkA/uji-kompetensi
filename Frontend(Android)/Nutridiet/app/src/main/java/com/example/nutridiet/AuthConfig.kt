package com.example.nutridiet

import android.content.Context
import android.content.SharedPreferences

object ApiConfig {
    // URL backend Laravel. Emulator -> 10.0.2.2, HP fisik -> IP LAN (contoh: 192.168.1.5:8001)
    const val BASE_URL = "http://10.0.2.2:8001"

    // Auth
    const val REGISTER_ENDPOINT = "$BASE_URL/api/register"
    const val LOGIN_ENDPOINT = "$BASE_URL/api/login"
    const val LOGOUT_ENDPOINT = "$BASE_URL/api/logout"
    const val ME_ENDPOINT = "$BASE_URL/api/me"

    // Food search (admin-managed database)
    const val FOODS_ENDPOINT = "$BASE_URL/api/foods"
    const val FOOD_DETAIL_ENDPOINT = "$BASE_URL/api/foods"

    // Nutrition & activity logs
    const val NUTRITION_ENDPOINT = "$BASE_URL/api/nutrition"
    const val ACTIVITIES_ENDPOINT = "$BASE_URL/api/activities"
}

object UserPrefs {
    private const val PREF = "nutridiet_auth"

    fun save(context: Context, name: String, email: String, goal: String, token: String?) {
        val p = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        if (!p.contains("weight_kg")) p.edit().putFloat("weight_kg", 58.5f).apply()
        if (!p.contains("height_cm")) p.edit().putInt("height_cm", 165).apply()
        p.edit()
            .putString("name", name)
            .putString("email", email)
            .putString("goal", goal)
            .putString("token", token)
            .putBoolean("is_logged_in", true)
            .apply()
    }

    fun isLoggedIn(context: Context): Boolean =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean("is_logged_in", false)

    fun saveLogin(context: Context, name: String, identifier: String, token: String?, remember: Boolean) {
        val prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val savedName = prefs.getString("name", null)
        val savedGoal = prefs.getString("goal", "weight_loss") ?: "weight_loss"
        prefs.edit()
            .putString("name", name.ifBlank { savedName ?: identifier })
            .putString("email", identifier)
            .putString("goal", savedGoal)
            .putString("token", token)
            .putBoolean("remember_me", remember)
            .putBoolean("is_logged_in", remember)
            .apply()
    }

    fun getToken(context: Context): String? =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("token", null)

    fun clear(context: Context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
