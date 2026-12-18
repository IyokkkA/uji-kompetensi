package com.example.nutridietapp.data.api

import android.content.Context
import com.example.nutridietapp.data.ActivityEntry
import com.example.nutridietapp.data.FoodEntry
import com.example.nutridietapp.data.Goal
import com.example.nutridietapp.data.ProgramPlanner
import com.example.nutridietapp.data.Sex
import com.example.nutridietapp.data.UserProfile
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import android.util.Log

/**
 * Thin REST client for the NutriDiet Laravel API (Sanctum tokens).
 *
 * Deliberately dependency-free: HttpURLConnection + org.json. The app only needs six
 * calls, so Retrofit would add ~1 MB and a build-time dependency for no benefit.
 *
 * Every function blocks, so callers run them on a background thread and post the
 * result back to the UI.
 */
object NutridietApi {

    private const val TAG = "NutridietApi"
    private const val CONNECT_TIMEOUT = 6000
    private const val READ_TIMEOUT = 12000

    /** A food row as served by GET /api/foods. */
    data class ApiFood(
        val id: Int,
        val name: String,
        val category: String,
        val calories: Int,
        val proteinG: Double,
        val carbsG: Double,
        val fatG: Double,
        val serving: String,
        /** "tkpi" = nilai resmi TKPI 2017 Kemenkes, "estimasi" = perkiraan, null = data lokal. */
        val source: String? = null,
        /** Angka gizi di atas berlaku untuk berapa gram. */
        val basisGrams: Int = 100,
        /** Produk pabrik: porsi & gizi tercantum di kemasan, jadi satuan tidak perlu dipilih. */
        val isPackaged: Boolean = false,
        val packageLabel: String? = null,
        /** Nomor izin edar dari kemasan, mis. "BPOM RI MD 231509029002". */
        val packageCode: String? = null,
        val packageCodeType: String? = null,
        /**
         * `false` untuk produk dari katalog BPOM yang belum diisi nilai gizinya.
         * Produk seperti ini boleh dilihat, tetapi belum bisa dicatat.
         */
        val nutritionReady: Boolean = true
    )

    /**
     * Server bisa mengirim `true/false` atau `1/0` untuk `nutrition_ready`.
     *
     * `optBoolean`/`optInt` tidak bisa dipakai apa adanya: keduanya mengembalikan nilai
     * bawaan saat tipe datanya tidak cocok, sehingga `false` bisa terbaca `true`.
     */
    private fun readNutritionReady(o: JSONObject): Boolean {
        val raw = o.opt("nutrition_ready") ?: return true
        return when (raw) {
            is Boolean -> raw
            is Number -> raw.toInt() != 0
            else -> raw.toString().trim().let { text ->
                when (text.lowercase()) {
                    "1", "true", "ya" -> true
                    "0", "false", "tidak" -> false
                    else -> true
                }
            }
        }
    }

    /**
     * org.json mengubah nilai JSON `null` menjadi teks "null" lewat optString.
     * Fungsi ini mengembalikan null yang sebenarnya supaya layar tidak menampilkan "null".
     */
    private fun JSONObject.textOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val value = optString(key).trim()
        return value.ifBlank { null }?.takeIf { it != "null" }
    }

    /** Satu satuan pencatatan, mis. gram (1 g) atau piring (200 g). */
    data class FoodUnit(
        val id: Int,
        val label: String,
        val grams: Double,
        val isEstimate: Boolean,
        val isDefault: Boolean,
        val kind: String
    )

    /** Detail satu makanan beserta daftar satuannya. */
    data class FoodDetail(
        val food: ApiFood,
        val units: List<FoodUnit>
    )

    data class Session(
        val token: String,
        val name: String,
        val email: String,
        val phone: String = "",
        /** true kalau server menyatakan profil akun ini sudah lengkap. */
        val onboarded: Boolean = false,
        /**
         * Pendaftaran Google yang belum selesai: server BELUM membuat akun, hanya
         * mengirim kode OTP. Tiket ini dipakai untuk melanjutkan setelah OTP benar.
         * Selama `token` kosong dan tiket ini ada, pengguna belum punya sesi.
         */
        val pendingToken: String = ""
    )

    /** Thrown for anything the user should see a message about. */
    class ApiException(message: String) : Exception(message)

    // ------------------------------------------------------------------ auth

    fun login(context: Context, email: String, password: String): Result<Session> = run {
        val body = JSONObject().apply {
            put("email", email)
            put("password", password)
        }
        request(context, "POST", "login", body = body.toString(), needsToken = false)
            .map { json ->
                Session(
                    token = json.optString("token"),
                    name = json.optString("name", email.substringBefore('@')),
                    email = json.optString("email", email),
                    phone = json.optJSONObject("user")?.optString("phone").orEmpty(),
                    onboarded = json.optBoolean("onboarded", false)
                )
            }
    }

    /**
     * Hasil GET /api/captcha.
     *
     * `image` adalah PNG dalam bentuk data URI (`data:image/png;base64,...`) supaya
     * aplikasi tidak perlu memuat gambar dari internet atau menyimpan cache file.
     */
    data class Captcha(
        val token: String,
        /** Gambar latar (ada lubangnya) dan potongan yang harus digeser. */
        val bg: String,
        val piece: String,
        val width: Int,
        val height: Int,
        val pieceSize: Int,
        val gapTop: Int,
        /** Toleransi posisi dalam persen (ditampilkan sebagai panduan, bukan dipakai klien). */
        val tolerance: Int = 5
    )

    /**
     * GET /api/captcha - puzzle geser untuk pendaftaran.
     *
     * `needsToken = false` WAJIB: layar Daftar dipakai saat pengguna belum punya sesi,
     * sehingga permintaan bertoken selalu gagal ("Sesi berakhir") dan kotak captcha
     * tidak pernah terisi.
     */
    fun captcha(context: Context): Result<Captcha> =
        request(context, "GET", "captcha", needsToken = false).map { json ->
            Captcha(
                token = json.optString("token"),
                bg = json.optString("bg"),
                piece = json.optString("piece"),
                width = json.optInt("width", 300),
                height = json.optInt("height", 120),
                pieceSize = json.optInt("piece_size", 46),
                gapTop = json.optInt("gap_top", 20),
                tolerance = json.optInt("tolerance", 5)
            )
        }

    fun register(
        context: Context,
        name: String,
        email: String,
        password: String,
        otpToken: String,
        goal: String = "weight_loss",
        captchaToken: String = "",
        captchaAnswer: String = ""
    ): Result<Session> {
        val body = JSONObject().apply {
            put("name", name)
            put("email", email)
            put("password", password)
            put("password_confirmation", password)
            put("goal", goal)
            put("otp_token", otpToken)
            // Server menolak pendaftaran tanpa CAPTCHA yang cocok.
            put("captcha_token", captchaToken)
            put("captcha_answer", captchaAnswer)
        }
        return request(context, "POST", "register", body = body.toString(), needsToken = false)
            .map { json ->
                Session(
                    token = json.optString("token"),
                    name = json.optString("name", name),
                    email = json.optString("email", email)
                )
            }
    }

    /**
     * POST /api/auth/google - menukar ID token Google dengan token sesi aplikasi.
     * Server memverifikasi token ke Google, lalu membuat/mencari akun di database.
     */
    /**
     * GET /api/config - nilai publik yang dibutuhkan sebelum masuk.
     *
     * Client ID Google memang publik (dipakai tombol "Masuk dengan Google"), jadi
     * aplikasi membacanya dari server: cukup isi GOOGLE_WEB_CLIENT_ID di .env, tidak
     * perlu build ulang APK.
     */
    fun publicConfig(context: Context): Result<JSONObject> =
        request(context, "GET", "config", needsToken = false)

    fun loginWithGoogle(
        context: Context,
        idToken: String,
        captchaToken: String? = null,
        captchaAnswer: String? = null,
        captchaTicket: String? = null
    ): Result<Session> {
        val body = JSONObject().apply {
            put("id_token", idToken)
            // Server memakai CAPTCHA ini hanya kalau akunnya benar-benar baru dibuat.
            if (captchaToken != null) put("captcha_token", captchaToken)
            if (captchaAnswer != null) put("captcha_answer", captchaAnswer)
            // Bukti Cloudflare Turnstile yang diterbitkan server setelah widget selesai.
            if (captchaTicket != null) put("captcha_ticket", captchaTicket)
        }
        return request(context, "POST", "auth/google", body = body.toString(), needsToken = false)
            .map { json ->
                Session(
                    token = json.optString("token"),
                    name = json.textOrNull("name").orEmpty(),
                    email = json.textOrNull("email").orEmpty(),
                    phone = "",
                    onboarded = json.optBoolean("onboarded", false),
                    pendingToken = json.textOrNull("pending_token").orEmpty()
                ).also {
                    googleOnboarded = json.optBoolean("onboarded", false)
                    googleNeedsOtp = json.optBoolean("needs_otp", false)
                }
            }
    }

    /** Status onboarding dari login Google terakhir (dipakai untuk memilih layar berikutnya). */
    var googleOnboarded: Boolean = true
        private set

    /** Pendaftaran pertama lewat Google: email masih harus diverifikasi dengan OTP. */
    var googleNeedsOtp: Boolean = false
        private set

    /**
     * POST /api/auth/google/complete
     *
     * Menukar token OTP (purpose=verify) menjadi akun Google yang terverifikasi.
     * @return true kalau profil sudah pernah diisi (langsung ke Beranda).
     */
    fun completeGoogleSignup(
        context: Context,
        otpToken: String,
        pendingToken: String? = null
    ): Result<Session> {
        val body = JSONObject().apply {
            put("otp_token", otpToken)
            if (pendingToken != null) put("pending_token", pendingToken)
        }
        return request(context, "POST", "auth/google/complete", body = body.toString(), needsToken = false)
            .map { json ->
                Session(
                    token = json.optString("token"),
                    name = json.textOrNull("name").orEmpty(),
                    email = json.textOrNull("email").orEmpty(),
                    phone = "",
                    onboarded = json.optBoolean("onboarded", false)
                )
            }
    }

    fun logout(context: Context): Result<Unit> =
        request(context, "POST", "logout", body = "{}").map { }

    /**
     * POST /api/logout-all
     *
     * Mencabut semua token akun di server, termasuk perangkat lain yang mungkin masih
     * login. Dipakai saat HP pengganti/hilang: tanpa ini, sesi lama tetap bisa dipakai
     * sampai token kedaluwarsa (30 hari).
     */
    fun logoutAll(context: Context): Result<String> =
        request(context, "POST", "logout-all", body = "{}").map { it.optString("message") }

    /**
     * DELETE /api/me - menghapus akun beserta seluruh catatan (hak penghapusan data).
     * Token dicabut lebih dulu di server, jadi permintaan ini tidak bisa diulang.
     */
    fun deleteAccount(context: Context, otpToken: String): Result<String> {
        val body = JSONObject().apply { put("otp_token", otpToken) }
        return request(context, "DELETE", "me", body = body.toString())
            .map { it.optString("message") }
    }

    // --------------------------------------------------------------- akun/profil

    /** Nama, telepon, dan foto profil yang tersimpan di akun (GET /api/me). */
    data class Account(
        val name: String,
        val email: String,
        val phone: String,
        /** Path relatif foto di server, null kalau belum pernah unggah. */
        val avatar: String?,
        val age: Int? = null,
        val gender: String? = null,
        val profession: String? = null,
        val heightCm: Double? = null,
        val weightKg: Double? = null,
        val targetWeight: Double? = null,
        val rateKgPerWeek: Double? = null,
        val goal: String? = null,
        val dietPreference: String? = null,
        val mealsPerDay: Int? = null,
        val exerciseDays: Int? = null,
        val exerciseMinutes: Int? = null,
        val sleepHours: Double? = null,
        /** true kalau onboarding di akun ini sudah selesai. */
        val onboarded: Boolean = false
    )

    fun me(context: Context): Result<Account> = request(context, "GET", "me").map { json ->
        Account(
            name = json.textOrNull("name").orEmpty(),
            email = json.textOrNull("email").orEmpty(),
            phone = json.textOrNull("phone").orEmpty(),
            avatar = json.textOrNull("avatar"),
            age = json.optInt("age", 0).takeIf { it > 0 },
            gender = json.textOrNull("gender"),
            profession = json.textOrNull("profession"),
            heightCm = json.optDouble("height_cm").takeIf { !it.isNaN() && it > 0 },
            weightKg = json.optDouble("weight_kg").takeIf { !it.isNaN() && it > 0 },
            targetWeight = json.optDouble("target_weight").takeIf { !it.isNaN() && it > 0 },
            rateKgPerWeek = json.optDouble("rate_kg_per_week").takeIf { !it.isNaN() && it > 0 },
            goal = json.textOrNull("goal"),
            dietPreference = json.textOrNull("diet_preference"),
            mealsPerDay = json.optInt("meals_per_day", 0).takeIf { it > 0 },
            exerciseDays = json.optInt("exercise_days", 0).takeIf { it >= 0 && json.has("exercise_days") },
            exerciseMinutes = json.optInt("exercise_minutes", 0).takeIf { it > 0 },
            sleepHours = json.optDouble("sleep_hours").takeIf { !it.isNaN() && it > 0 },
            onboarded = json.optBoolean("onboarded", false) ||
                (json.has("onboarded_at") && !json.isNull("onboarded_at"))
        )
    }

    /**
     * GET /api/nutrition - catatan makanan milik akun.
     *
     * Endpoint ini membalas array JSON; `request()` membungkusnya menjadi
     * `{"data": [...]}` supaya bisa diurai dengan tipe yang sama.
     */
    fun nutritionLogs(context: Context): Result<List<JSONObject>> =
        request(context, "GET", "nutrition").map { body ->
            rows(body.optJSONArray("data"))
        }

    /** POST /api/weights - simpan satu timbangan ke akun. */
    fun logWeight(context: Context, dayKey: String, kg: Double): Result<Unit> {
        val body = JSONObject().apply {
            put("log_date", dayKey)
            put("weight_kg", kg)
        }
        return request(context, "POST", "weights", body = body.toString()).map { }
    }

    /** GET /api/weights - riwayat berat milik akun. */
    fun weightLogs(context: Context): Result<List<JSONObject>> =
        request(context, "GET", "weights").map { body -> rows(body.optJSONArray("data")) }

    // ------------------------------------------------------------------ premium

    /** Paket langganan yang ditawarkan server. */
    data class PlanOffer(
        val code: String,
        val name: String,
        val amount: Int,
        val note: String?
    )

    /** Status langganan akun + daftar paket (GET /api/plan). */
    data class PlanInfo(
        val plan: String,
        val premiumUntil: String?,
        val isPremium: Boolean,
        val benefits: List<Pair<String, String>>,
        val offers: List<PlanOffer>,
        val pendingAmount: Int?,
        val pendingOrderId: Int? = null,
        /** Halaman pembayaran Xendit milik pesanan yang masih menunggu, kalau ada. */
        val pendingRedirectUrl: String? = null,
        /** true kalau server punya kunci Xendit; false = verifikasi manual admin. */
        val gatewayReady: Boolean = false
    )

    /** Hasil pengajuan paket: pesan + halaman pembayaran (kalau gateway aktif). */
    data class PlanPayment(
        val message: String,
        val redirectUrl: String?,
        val gatewayReady: Boolean
    )

    fun plan(context: Context): Result<PlanInfo> = request(context, "GET", "plan").map { json ->
        val offers = json.optJSONArray("offers") ?: org.json.JSONArray()
        val benefits = json.optJSONArray("benefits") ?: org.json.JSONArray()
        PlanInfo(
            plan = json.optString("plan").ifBlank { "free" },
            premiumUntil = json.textOrNull("premium_until"),
            isPremium = json.optBoolean("is_premium", false),
            benefits = (0 until benefits.length()).map { i ->
                val item = benefits.optJSONObject(i)
                item?.optString("title").orEmpty() to item?.optString("detail").orEmpty()
            },
            offers = (0 until offers.length()).mapNotNull { i ->
                val item = offers.optJSONObject(i) ?: return@mapNotNull null
                PlanOffer(
                    code = item.optString("code"),
                    name = item.optString("name"),
                    amount = item.optInt("amount"),
                    note = item.textOrNull("note")
                )
            },
            pendingAmount = json.optJSONObject("pending_order")?.optInt("amount"),
            pendingOrderId = json.optJSONObject("pending_order")?.optInt("id"),
            pendingRedirectUrl = json.optJSONObject("pending_order")?.textOrNull("redirect_url"),
            gatewayReady = json.optBoolean("gateway_ready", false)
        )
    }

    /** POST /api/plan/orders - pesanan paket, menunggu konfirmasi admin. */
    fun orderPlan(context: Context, planCode: String): Result<PlanPayment> {
        val body = JSONObject().put("plan_code", planCode)
        return request(context, "POST", "plan/orders", body = body.toString())
            .map { json ->
                PlanPayment(
                    message = json.optString("message"),
                    redirectUrl = json.optJSONObject("payment")?.textOrNull("redirect_url"),
                    gatewayReady = json.optBoolean("gateway_ready", false)
                )
            }
    }

    /** POST /api/coach/messages - tanya NutriCoach (khusus premium). */
    fun coachReply(context: Context, message: String): Result<Pair<String, String>> {
        val body = JSONObject().put("message", message)
        return request(context, "POST", "coach/messages", body = body.toString())
            .map { it.optString("answer") to it.optString("source") }
    }

    /** GET /api/coach/export.csv - isi CSV riwayat (khusus premium). */
    fun coachExportCsv(context: Context): Result<String> =
        request(context, "GET", "coach/export.csv").map { it.toString() }

    // ------------------------------------------------------------------ komunitas

    data class CommunityMessage(
        val id: Int,
        val body: String,
        val authorName: String?,
        val createdAtMillis: Long,
        val mine: Boolean,
        /** Penulis pesan berlangganan premium (server yang menentukan). */
        val authorPremium: Boolean = false
    )

    data class CommunityFeed(
        val windowEnds: String,
        val windowDays: Int,
        val canPost: Boolean,
        val banned: Boolean,
        val mutedUntil: String?,
        val messages: List<CommunityMessage>
    )

    /** GET /api/community/messages */
    fun communityMessages(context: Context): Result<CommunityFeed> =
        request(context, "GET", "community/messages").map { json ->
            val array = json.optJSONArray("messages") ?: org.json.JSONArray()
            CommunityFeed(
                windowEnds = json.optString("window_ends"),
                windowDays = json.optInt("window_days", 3),
                canPost = json.optBoolean("can_post", true),
                banned = json.optBoolean("banned", false),
                mutedUntil = json.textOrNull("muted_until"),
                messages = (0 until array.length()).mapNotNull { i ->
                    val item = array.optJSONObject(i) ?: return@mapNotNull null
                    CommunityMessage(
                        id = item.optInt("id"),
                        body = item.optString("body"),
                        authorName = item.optJSONObject("author")?.textOrNull("name"),
                        authorPremium = item.optJSONObject("author")
                            ?.optBoolean("premium", false) == true,
                        createdAtMillis = parseIsoMillis(item.optString("created_at")),
                        mine = item.optBoolean("mine", false)
                    )
                }
            )
        }

    /** POST /api/community/messages */
    fun sendCommunityMessage(context: Context, body: String): Result<Unit> {
        val payload = JSONObject().put("body", body)
        return request(context, "POST", "community/messages", body = payload.toString()).map { }
    }

    /** POST /api/community/report */
    fun reportCommunityMessage(context: Context, messageId: Int, reason: String): Result<String> {
        val payload = JSONObject()
            .put("message_id", messageId)
            .put("reason", reason)
        return request(context, "POST", "community/report", body = payload.toString())
            .map { it.optString("message") }
    }

    /** POST /api/plan/orders/{id}/pay - pembayaran sandbox. */
    fun payPlanOrder(context: Context, orderId: Int): Result<String> =
        request(context, "POST", "plan/orders/$orderId/pay").map { it.optString("message") }

    private fun parseIsoMillis(iso: String): Long = runCatching {
        java.time.OffsetDateTime.parse(iso).toInstant().toEpochMilli()
    }.getOrElse { System.currentTimeMillis() }

    /** Produk hasil pindai barcode (nilai dari label kemasan, per 100 g). */
    data class BarcodeProduct(
        val name: String,
        val brand: String?,
        val kcalPer100g: Double?,
        val proteinPer100g: Double?,
        val carbsPer100g: Double?,
        val fatPer100g: Double?,
        val quantity: String?,
        val source: String
    )

    /** GET /api/barcode/{code} - cari produk lewat barcode kemasan. */
    fun barcode(context: Context, code: String): Result<BarcodeProduct> =
        request(context, "GET", "barcode/" + code).map { json ->
            BarcodeProduct(
                name = json.optString("name").ifBlank { code },
                brand = json.textOrNull("brand"),
                kcalPer100g = json.optDouble("kcal_100g").takeIf { !it.isNaN() },
                proteinPer100g = json.optDouble("protein_g").takeIf { !it.isNaN() },
                carbsPer100g = json.optDouble("carbs_g").takeIf { !it.isNaN() },
                fatPer100g = json.optDouble("fat_g").takeIf { !it.isNaN() },
                quantity = json.textOrNull("quantity"),
                source = json.optString("source").ifBlank { "Open Food Facts" }
            )
        }

    /** GET /api/activities - catatan aktivitas milik akun. */
    fun activityLogs(context: Context): Result<List<JSONObject>> =
        request(context, "GET", "activities").map { body ->
            rows(body.optJSONArray("data"))
        }

    private fun rows(array: JSONArray?): List<JSONObject> =
        (0 until (array?.length() ?: 0)).mapNotNull { array?.optJSONObject(it) }

    /**
     * PATCH /api/profile - ubah nama/telepon/email. Parsial: field yang tidak dikirim
     * tidak diubah server.
     */
    fun updateAccount(
        context: Context,
        name: String? = null,
        phone: String? = null,
        email: String? = null
    ): Result<Unit> {
        val body = JSONObject().apply {
            name?.let { put("name", it) }
            phone?.let { put("phone", it) }
            email?.let { put("email", it) }
        }
        return request(context, "PATCH", "profile", body = body.toString()).map { }
    }

    /**
     * POST /api/profile/avatar - unggah foto profil sebagai multipart.
     *
     * @return path relatif foto di server (mis. "avatars/u58-1.png")
     */
    fun uploadAvatar(context: Context, imageBytes: ByteArray): Result<String> {
        val base = ApiConfig.baseUrl(context)
        val token = ApiConfig.token(context)
            ?: return Result.failure(ApiException("Sesi berakhir, silakan masuk lagi"))
        val boundary = "----nutridiet" + System.currentTimeMillis()
        val url = runCatching { URL(base + "profile/avatar") }.getOrElse {
            return Result.failure(ApiException("Alamat layanan tidak valid"))
        }

        var connection: HttpURLConnection? = null
        return try {
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT
                readTimeout = 30_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            }
            val head = ("--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"avatar\"; filename=\"avatar.jpg\"\r\n" +
                "Content-Type: image/jpeg\r\n\r\n").toByteArray(Charsets.UTF_8)
            val tail = ("\r\n--$boundary--\r\n").toByteArray(Charsets.UTF_8)
            connection.outputStream.use { out ->
                out.write(head)
                out.write(imageBytes)
                out.write(tail)
            }

            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
            if (code !in 200..299) {
                if (code == 401) {
                    // Token dicabut atau kedaluwarsa: hapus sesi supaya layar kembali ke
                    // login, bukan menampilkan "Sesi berakhir" sambil terus menembak API.
                    runCatching {
                        ApiConfig.clearSession(context)
                        ApiConfig.setGuest(context, false)
                    }
                }
                val message = runCatching {
                    JSONObject(text).optString("message")
                }.getOrDefault("")
                return Result.failure(
                    ApiException(message.ifBlank { "Foto gagal diunggah (kode $code)" })
                )
            }
            val json = runCatching { JSONObject(text) }.getOrNull()
                ?: return Result.failure(ApiException("Balasan server tidak dikenali"))
            val path = json.optString("avatar")
            if (path.isBlank()) Result.failure(ApiException("Server tidak menyimpan foto"))
            else Result.success(path)
        } catch (e: Exception) {
            Log.w(TAG, "avatar upload failed", e)
            Result.failure(ApiException("Tidak dapat mengunggah foto. Periksa koneksi."))
        } finally {
            connection?.disconnect()
        }
    }

    // ------------------------------------------------------- data privat (OTP)

    /**
     * POST /api/profile/otp - kode 6 angka dikirim ke email akun yang sedang masuk.
     * Server membalas email yang sudah disamarkan (a***@gmail.com) untuk ditampilkan.
     */
    fun requestProfileOtp(context: Context): Result<String> =
        request(context, "POST", "profile/otp", body = "{}").map {
            it.optString("email").ifBlank { "email akunmu" }
        }

    /**
     * PATCH /api/profile/private - satu-satunya jalan mengubah data privat.
     * `otpToken` berasal dari verifikasi kode, jadi tanpa email akun tidak ada yang bisa diubah.
     */
    fun updatePrivate(
        context: Context,
        otpToken: String,
        field: String,
        value: String
    ): Result<Unit> {
        val body = JSONObject().apply {
            put("otp_token", otpToken)
            if (field == "age") put(field, value.toIntOrNull() ?: return Result.failure(
                ApiException("Umur harus berupa angka")
            )) else put(field, value)
        }
        return request(context, "PATCH", "profile/private", body = body.toString()).map { }
    }

    // -------------------------------------------------------------------- OTP

    /**
     * Asks the backend to e-mail a 6 digit code.
     *
     * Untuk pendaftaran, server memeriksa CAPTCHA lebih dulu: kalau `captchaToken` tidak
     * dikirim atau posisinya salah, tidak ada email yang dikirim. Jadi kode verifikasi tidak
     * pernah dikirim ke bot.
     */
    fun requestOtp(
        context: Context,
        email: String,
        purpose: String,
        captchaToken: String? = null,
        captchaAnswer: String? = null,
        pendingToken: String? = null,
        captchaTicket: String? = null
    ): Result<Int> {
        val body = JSONObject().apply {
            put("email", email)
            put("purpose", purpose)
            if (captchaToken != null) put("captcha_token", captchaToken)
            if (captchaAnswer != null) put("captcha_answer", captchaAnswer)
            // Bukti captcha sudah lolos pada pendaftaran Google yang belum selesai,
            // supaya kode boleh dikirim ulang meski akun belum ada di database.
            if (pendingToken != null) put("pending_token", pendingToken)
            // Bukti Cloudflare Turnstile yang diterbitkan server setelah widget selesai.
            if (captchaTicket != null) put("captcha_ticket", captchaTicket)
        }
        return request(context, "POST", "otp/request", body = body.toString(), needsToken = false)
            .map { it.optInt("expires_in", 300) }
    }

    /**
     * Checks the code. On success the backend returns a one-time token that proves the
     * e-mail belongs to the person - it is required to finish registration or reset.
     */
    fun verifyOtp(
        context: Context,
        email: String,
        code: String,
        purpose: String
    ): Result<String> {
        val body = JSONObject().apply {
            put("email", email)
            put("code", code)
            put("purpose", purpose)
        }
        return request(context, "POST", "otp/verify", body = body.toString(), needsToken = false)
            .map { it.optString("otp_token") }
    }

    fun resetPassword(
        context: Context,
        email: String,
        otpToken: String,
        newPassword: String
    ): Result<Unit> {
        val body = JSONObject().apply {
            put("email", email)
            put("otp_token", otpToken)
            put("password", newPassword)
            put("password_confirmation", newPassword)
        }
        return request(context, "POST", "password/reset", body = body.toString(), needsToken = false)
            .map { }
    }

    // ----------------------------------------------------------------- foods

    fun foods(context: Context, search: String? = null, limit: Int = 40): Result<List<ApiFood>> {
        val query = buildString {
            append("foods?limit=$limit")
            if (!search.isNullOrBlank()) append("&search=").append(encode(search))
        }
        return request(context, "GET", query).map { json ->
            val data: JSONArray = json.optJSONArray("data") ?: JSONArray()
            (0 until data.length()).map { i ->
                val o = data.getJSONObject(i)
                ApiFood(
                    id = o.optInt("id"),
                    name = o.optString("name"),
                    category = o.optString("category"),
                    calories = o.optInt("calories"),
                    proteinG = o.optDouble("protein_g"),
                    carbsG = o.optDouble("carbs_g"),
                    fatG = o.optDouble("fat_g"),
                    serving = servingLabel(o.optInt("serving_size_ml")),
                    source = o.optString("source").ifBlank { null },
                    basisGrams = o.optInt("basis_grams", o.optInt("serving_size_ml", 100)),
                    isPackaged = o.optBoolean("is_packaged", false),
                    packageLabel = o.optString("package_label").ifBlank { null },
                    packageCode = o.optString("package_code").ifBlank { null },
                    packageCodeType = o.optString("package_code_type").ifBlank { null },
                    nutritionReady = readNutritionReady(o)
                )
            }
        }
    }

    /**
     * Public health check (GET /api/ping). Works without a token, so the login screen can
     * tell the user whether the phone reached the database before they type anything.
     */
    fun pingServer(context: Context): Result<Int> =
        request(context, "GET", "ping", needsToken = false)
            .map { it.optInt("foods") }

    /**
     * POST /api/profile - menyimpan jawaban onboarding + hasil perhitungan program.
     *
     * Server menghitung ulang memakai `NutritionPlanner` (rumus identik), jadi angka di
     * database selalu konsisten walaupun aplikasi di-update.
     */
    fun saveProfile(
        context: Context,
        profile: UserProfile,
        plan: ProgramPlanner.ProgramPlan
    ): Result<Unit> {
        val body = JSONObject().apply {
            put("name", profile.name)
            put("gender", if (profile.sex == Sex.MALE) "male" else "female")
            put("age", profile.age)
            put("height_cm", profile.heightCm)
            put("weight_kg", profile.weightKg)
            put("target_weight", profile.goalWeightKg)
            put("rate_kg_per_week", profile.rateKgPerWeek)
            put("goal", when (profile.goal) {
                Goal.GAIN -> "healthy_bulk"
                Goal.MAINTAIN -> "maintenance"
                else -> "weight_loss"
            })
            put("profession", profile.profession.name.lowercase())
            put("exercise_days", profile.exerciseDays)
            put("exercise_minutes", profile.exerciseMinutes)
            put("diet_preference", profile.diet.name.lowercase())
            put("meals_per_day", profile.mealsPerDay)
            put("sleep_hours", profile.sleepHours)
        }

        return request(context, "POST", "profile", body = body.toString()).map { }
    }

    /** Health check used by the Settings screen. Returns how many foods the DB has. */
    fun ping(context: Context): Result<Int> =
        foods(context, limit = 1).map { it.size }

    /**
     * Menguji alamat server yang diketik pengguna di Pengaturan tanpa menyimpannya.
     *
     * Dipakai untuk membedakan "salah ketik alamat" dari "server mati", misalnya saat
     * berpindah dari `adb reverse` (127.0.0.1) ke alamat tunnel HTTPS.
     */
    fun pingUrl(baseUrl: String): Result<Int> {
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        val url = runCatching { URL(normalized + "ping") }.getOrElse {
            return Result.failure(ApiException("Alamat server tidak valid"))
        }
        return try {
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT
                readTimeout = READ_TIMEOUT
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
            connection.disconnect()
            if (code !in 200..299) {
                return Result.failure(ApiException("Server menjawab kode $code"))
            }
            val json = runCatching { JSONObject(text) }.getOrNull()
                ?: return Result.failure(ApiException("Balasan server tidak dikenali"))
            if (json.optString("status") != "ok") {
                return Result.failure(ApiException("Alamat ini bukan server Nutridiet"))
            }
            Result.success(json.optInt("foods"))
        } catch (e: Exception) {
            Result.failure(ApiException("Tidak dapat menyambung ke alamat itu"))
        }
    }

    /** GET /api/foods/{id} - detail + satuan (gram, ons, kg, sdm, sdt, gelas, ...). */
    fun foodDetail(context: Context, id: Int): Result<FoodDetail> =
        request(context, "GET", "foods/$id").map { json ->
            val d = json.optJSONObject("data") ?: JSONObject()
            val unitsJson = d.optJSONArray("units")
            val units = (0 until (unitsJson?.length() ?: 0)).mapNotNull { i ->
                unitsJson?.optJSONObject(i)?.let { u ->
                    FoodUnit(
                        id = u.optInt("id"),
                        label = u.optString("label"),
                        grams = u.optDouble("grams", 1.0),
                        isEstimate = u.optBoolean("is_estimate", false),
                        isDefault = u.optBoolean("is_default", false),
                        kind = u.optString("kind", "massa")
                    )
                }
            }
            FoodDetail(
                food = ApiFood(
                    id = d.optInt("id"),
                    name = d.optString("name"),
                    category = d.optString("category"),
                    calories = d.optInt("calories"),
                    proteinG = d.optDouble("protein_g"),
                    carbsG = d.optDouble("carbs_g"),
                    fatG = d.optDouble("fat_g"),
                    serving = servingLabel(d.optInt("serving_size_ml")),
                    source = d.optString("source").takeIf { it.isNotBlank() },
                    basisGrams = d.optInt("basis_grams", 100),
                    isPackaged = d.optBoolean("is_packaged", false),
                    nutritionReady = readNutritionReady(d),
                    packageLabel = d.optString("package_label").takeIf { it.isNotBlank() },
                    packageCode = d.optString("package_code").takeIf { it.isNotBlank() },
                    packageCodeType = d.optString("package_code_type").takeIf { it.isNotBlank() }
                ),
                units = units
            )
        }

    // ------------------------------------------------------------------- logs

    /**
     * POST /api/nutrition.
     *
     * Kalau makanan berasal dari katalog (food_id numerik + satuan), server menghitung
     * gram dan gizinya sendiri supaya angka di aplikasi dan di database selalu sama.
     * Catatan bebas (air, entri lama) tetap dikirim apa adanya.
     */
    fun postNutrition(context: Context, entry: FoodEntry): Result<Int> {
        val numericId = entry.foodId.removePrefix("api-").toIntOrNull()
        val body = JSONObject().apply {
            put("log_date", entry.dayKey)
            put("meal_type", entry.meal)
            put("food_name", entry.name)
            put("calories", entry.kcal)
            put("protein_g", entry.proteinG)
            put("carbs_g", entry.carbsG)
            put("fat_g", entry.fatG)
            val unitLabel = entry.unitLabel
            if (numericId != null && !unitLabel.isNullOrBlank()) {
                put("food_id", numericId)
                put("quantity", entry.quantity)
                put("unit", unitLabel)
            } else if (!unitLabel.isNullOrBlank()) {
                // Catatan bebas (mis. hasil pindai barcode): simpan jumlah & satuannya juga
                // supaya riwayat di akun sama lengkapnya dengan yang terlihat di aplikasi.
                put("quantity", entry.quantity)
                put("unit", unitLabel)
                put("grams", entry.grams)
            }
        }
        return request(context, "POST", "nutrition", body = body.toString())
            .map { json -> json.optInt("id") }
    }

    /** DELETE /api/nutrition/{id} - hapus satu catatan milik akun. */
    fun deleteNutrition(context: Context, serverId: Int): Result<Unit> =
        request(context, "DELETE", "nutrition/$serverId").map { }

    fun postActivity(context: Context, entry: ActivityEntry): Result<Unit> {
        val body = JSONObject().apply {
            put("log_date", entry.dayKey)
            put("activity_type", entry.type)
            put("duration_min", entry.minutes)
            put("calories_burned", entry.kcal)
            if (entry.note.isNotBlank()) put("notes", entry.note)
        }
        return request(context, "POST", "activities", body = body.toString()).map { }
    }

    // --------------------------------------------------------------- plumbing

    private fun servingLabel(ml: Int): String = when {
        ml <= 0 -> "1 porsi"
        ml >= 1000 -> "${ml / 1000} L"
        else -> "$ml g"
    }

    private fun encode(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8")

    private fun request(
        context: Context,
        method: String,
        path: String,
        body: String? = null,
        needsToken: Boolean = true,
        baseOverride: String? = null
    ): Result<JSONObject> {
        val base = baseOverride ?: ApiConfig.baseUrl(context)
        val url = runCatching { URL(base + path) }.getOrElse {
            return Result.failure(ApiException("Alamat layanan tidak valid"))
        }
        var connection: HttpURLConnection? = null
        return try {
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = CONNECT_TIMEOUT
                readTimeout = READ_TIMEOUT
                // Without this header Laravel redirects unauthenticated calls to an HTML
                // login page instead of answering with a JSON error.
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                if (needsToken) {
                    val token = ApiConfig.token(context)
                        ?: return Result.failure(ApiException("Sesi berakhir, silakan masuk lagi"))
                    setRequestProperty("Authorization", "Bearer $token")
                }
                if (body != null) {
                    doOutput = true
                    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()

            if (code !in 200..299) {
                if (code == 401 && needsToken) {
                    // Token dicabut atau kedaluwarsa: hapus sesi supaya layar kembali ke
                    // login, bukan menampilkan "Sesi berakhir" sambil terus menembak API.
                    runCatching {
                        ApiConfig.clearSession(context)
                        ApiConfig.setGuest(context, false)
                    }
                }
                val message = runCatching {
                    val o = JSONObject(text)
                    o.optString("message").ifBlank {
                        o.optJSONObject("errors")?.let { errs ->
                            errs.keys().asSequence().firstOrNull()?.let { key ->
                                errs.optJSONArray(key)?.optString(0)
                            }
                        }.orEmpty()
                    }
                }.getOrDefault("")
                return Result.failure(
                    ApiException(
                        when {
                            message.isNotBlank() -> message
                            code == 401 -> "Sesi berakhir, silakan masuk lagi"
                            code >= 500 -> "Layanan sedang sibuk, coba lagi sebentar"
                            else -> "Permintaan tidak dapat diproses, coba lagi"
                        }
                    )
                )
            }

            val json = runCatching { JSONObject(text) }.getOrNull()
            if (json == null) {
                val arr = runCatching { JSONArray(text) }.getOrNull()
                return if (arr != null) Result.success(JSONObject().put("data", arr))
                else Result.failure(ApiException("Terjadi kesalahan, coba lagi"))
            }
            Result.success(json)
        } catch (e: java.net.SocketTimeoutException) {
            Log.w(TAG, "timeout", e)
            Result.failure(ApiException("Koneksi lambat. Coba lagi sebentar."))
        } catch (e: java.net.ConnectException) {
            Log.w(TAG, "connect", e)
            Result.failure(ApiException("Tidak dapat menyambung. Periksa koneksi internet."))
        } catch (e: Exception) {
            Log.w(TAG, "request failed", e)
            Result.failure(ApiException("Tidak dapat menyambung. Coba lagi."))
        } finally {
            connection?.disconnect()
        }
    }
}
