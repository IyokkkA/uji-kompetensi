package com.example.nutridiet

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class ApiService private constructor(context: Context) {
    private val context = context.applicationContext

    companion object {
        private var instance: ApiService? = null
        fun get(context: Context): ApiService {
            if (instance == null) instance = ApiService(context)
            return instance!!
        }
    }

    // ---------- Helper: buat koneksi dengan token ----------
    private fun open(endpoint: String, method: String, body: String? = null): HttpURLConnection {
        val url = URL(endpoint)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 10000
        conn.readTimeout = 10000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Accept", "application/json")
        val token = UserPrefs.getToken(context)
        if (token != null && token.isNotEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer $token")
        }
        body?.let { bodyStr ->
            conn.outputStream.bufferedWriter().use { bw ->
                bw.write(bodyStr)
                bw.flush()
            }
        }
        return conn
    }

    private fun readResponse(conn: HttpURLConnection): String {
        val stream = try {
            conn.inputStream
        } catch (_: Exception) {
            conn.errorStream
        }
        return stream.bufferedReader().use { it.readText() }
    }

    // ---------- Auth ----------
    fun login(identifier: String, password: String): ApiResult {
        return try {
            val isEmail = android.util.Patterns.EMAIL_ADDRESS.matcher(identifier).matches()
            val body = JSONObject()
                .put(if (isEmail) "email" else "phone", identifier)
                .put("password", password)
                .toString()
            val conn = open(ApiConfig.LOGIN_ENDPOINT, "POST", body)
            val code = conn.responseCode
            val resp = readResponse(conn)
            conn.disconnect()
            if (code in 200..299) {
                val j = JSONObject(resp)
                ApiResult.ok(
                    token = j.optString("token", null),
                    name = j.optString("name", null),
                    email = j.optString("email", null),
                    goal = j.optString("goal", "weight_loss"),
                    raw = resp
                )
            } else {
                val msg = try { JSONObject(resp).optString("message", resp.take(200)) } catch (_: Exception) { resp.take(200) }
                ApiResult.fail(code, msg)
            }
        } catch (e: Exception) {
            ApiResult.fail(-1, e.message ?: "Kesalahan jaringan")
        }
    }

    fun register(name: String, email: String, password: String, confirm: String, goal: String): ApiResult {
        return try {
            val body = JSONObject()
                .put("name", name)
                .put("email", email)
                .put("password", password)
                .put("password_confirmation", confirm)
                .put("goal", goal)
                .toString()
            val conn = open(ApiConfig.REGISTER_ENDPOINT, "POST", body)
            val code = conn.responseCode
            val resp = readResponse(conn)
            conn.disconnect()
            if (code in 200..299) {
                val j = JSONObject(resp)
                ApiResult.ok(
                    token = j.optString("token", null),
                    name = j.optString("name", null),
                    email = j.optString("email", null),
                    goal = j.optString("goal", goal),
                    raw = resp
                )
            } else {
                val msg = try { JSONObject(resp).optString("message", resp.take(200)) } catch (_: Exception) { resp.take(200) }
                ApiResult.fail(code, msg)
            }
        } catch (e: Exception) {
            ApiResult.fail(-1, e.message ?: "Kesalahan jaringan")
        }
    }

    fun logout(): ApiResult {
        return try {
            val conn = open(ApiConfig.LOGOUT_ENDPOINT, "POST")
            val code = conn.responseCode
            val resp = readResponse(conn)
            conn.disconnect()
            if (code in 200..299) ApiResult.ok() else ApiResult.fail(code, "Logout gagal ($code)")
        } catch (e: Exception) {
            ApiResult.fail(-1, e.message ?: "Kesalahan jaringan")
        }
    }

    fun getMe(): ApiResult {
        return try {
            val conn = open(ApiConfig.ME_ENDPOINT, "GET")
            val code = conn.responseCode
            val resp = readResponse(conn)
            conn.disconnect()
            if (code in 200..299) {
                ApiResult.ok(data = JSONObject(resp))
            } else {
                ApiResult.fail(code, "Gagal memuat profil ($code)")
            }
        } catch (e: Exception) {
            ApiResult.fail(-1, e.message ?: "Kesalahan jaringan")
        }
    }

    // ---------- Food search ----------
    fun searchFoods(query: String, limit: Int = 20): ApiResult {
        return try {
            val encoded = java.net.URLEncoder.encode(query, "UTF-8")
            val url = "${ApiConfig.FOODS_ENDPOINT}?search=$encoded&limit=$limit"
            val conn = open(url, "GET")
            val code = conn.responseCode
            val resp = readResponse(conn)
            conn.disconnect()
            if (code in 200..299) {
                val j = JSONObject(resp)
                val foods = mutableListOf<JSONObject>()
                if (!j.isNull("data")) {
                    val arr = j.optJSONArray("data")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            foods.add(arr.getJSONObject(i))
                        }
                    }
                }
                ApiResult.ok(data = JSONObject().put("foods", JSONArray(foods)))
            } else {
                ApiResult.fail(code, "Gagal mencari makanan ($code)")
            }
        } catch (e: Exception) {
            ApiResult.fail(-1, e.message ?: "Kesalahan jaringan")
        }
    }

    fun getFoodDetail(foodId: Int): ApiResult {
        return try {
            val conn = open("${ApiConfig.FOOD_DETAIL_ENDPOINT}/$foodId", "GET")
            val code = conn.responseCode
            val resp = readResponse(conn)
            conn.disconnect()
            if (code in 200..299) {
                ApiResult.ok(data = JSONObject(resp))
            } else {
                ApiResult.fail(code, "Makanan tidak ditemukan ($code)")
            }
        } catch (e: Exception) {
            ApiResult.fail(-1, e.message ?: "Kesalahan jaringan")
        }
    }

    // ---------- Nutrition log ----------
    fun saveNutrition(
        foodName: String,
        calories: Int,
        protein: Int?,
        carbs: Int?,
        fat: Int?,
        logDate: String
    ): ApiResult {
        return try {
            val body = JSONObject()
                .put("food_name", foodName)
                .put("calories", calories)
                .put("log_date", logDate)
            if (protein != null) body.put("protein_g", protein)
            if (carbs != null) body.put("carbs_g", carbs)
            if (fat != null) body.put("fat_g", fat)
            val conn = open(ApiConfig.NUTRITION_ENDPOINT, "POST", body.toString())
            val code = conn.responseCode
            val resp = readResponse(conn)
            conn.disconnect()
            if (code in 200..299) ApiResult.ok(data = JSONObject(resp))
            else ApiResult.fail(code, "Gagal menyimpan nutrisi ($code)")
        } catch (e: Exception) {
            ApiResult.fail(-1, e.message ?: "Kesalahan jaringan")
        }
    }

    // ---------- Activity log ----------
    fun saveActivity(
        activityType: String,
        caloriesBurned: Int,
        steps: Int?,
        logDate: String
    ): ApiResult {
        return try {
            val body = JSONObject()
                .put("activity_type", activityType)
                .put("calories_burned", caloriesBurned)
                .put("log_date", logDate)
            if (steps != null) body.put("steps", steps)
            val conn = open(ApiConfig.ACTIVITIES_ENDPOINT, "POST", body.toString())
            val code = conn.responseCode
            val resp = readResponse(conn)
            conn.disconnect()
            if (code in 200..299) ApiResult.ok(data = JSONObject(resp))
            else ApiResult.fail(code, "Gagal menyimpan aktivitas ($code)")
        } catch (e: Exception) {
            ApiResult.fail(-1, e.message ?: "Kesalahan jaringan")
        }
    }
}

data class ApiResult(
    val success: Boolean = false,
    val code: Int = 0,
    val message: String = "",
    val token: String? = null,
    val name: String? = null,
    val email: String? = null,
    val goal: String? = null,
    val data: JSONObject? = null
) {
    companion object {
        fun ok(
            token: String? = null,
            name: String? = null,
            email: String? = null,
            goal: String? = null,
            data: JSONObject? = null,
            raw: String? = null
        ): ApiResult = ApiResult(true, 200, "", token, name, email, goal, data)
        fun fail(code: Int, message: String): ApiResult = ApiResult(false, code, message)
    }
}
