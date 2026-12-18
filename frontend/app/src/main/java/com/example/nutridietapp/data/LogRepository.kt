package com.example.nutridietapp.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * Single source of truth for everything the user logs.
 *
 * Disimpan sebagai JSON di [SecurePrefs] (tersandi Android Keystore): catatan makanan,
 * berat, air, dan langkah adalah data kesehatan, jadi tidak boleh terbaca sebagai
 * teks biasa kalau berkas preferensi disalin keluar perangkat.
 */
class LogRepository private constructor(context: Context) {

    private val prefs = SecurePrefs.of(context, "nutridiet_log")

    private val fmt = DateTimeFormatter.ISO_LOCAL_DATE

    // ---------------------------------------------------------------- profile

    fun loadProfile(): UserProfile = UserProfile.fromJson(prefs.getString(KEY_PROFILE, null))

    /** True kalau wizard onboarding sudah pernah ditawarkan (agar tidak muncul terus). */
    fun wasOnboardingPrompted(): Boolean = prefs.getBoolean("onboarding_prompted", false)

    fun markOnboardingPrompted() {
        prefs.edit().putBoolean("onboarding_prompted", true).apply()
    }

    fun saveProfile(profile: UserProfile) {
        prefs.edit().putString(KEY_PROFILE, profile.toJson()).apply()
    }

    // ------------------------------------------------------------------ dates

    fun todayKey(): String = LocalDate.now().format(fmt)

    fun dayKey(daysAgo: Int): String =
        LocalDate.now().minusDays(daysAgo.toLong()).format(fmt)

    // ------------------------------------------------------------------ foods

    /**
     * Menghapus seluruh catatan milik akun yang keluar.
     *
     * `clear()` dipakai - bukan `remove()` per kunci - karena catatan air disimpan per
     * tanggal (`water_<tanggal>`) dan id server per entri (`srv_<id>`). Sebelumnya kunci
     * dinamis itu tertinggal, sehingga akun berikutnya masih melihat air minum akun
     * sebelumnya pada tanggal yang sama.
     */
    fun clearUserData() {
        prefs.edit().clear().apply()
    }

    /** Mengganti catatan lokal dengan catatan milik akun dari server. */
    fun replaceRemoteHistory(foods: List<FoodEntry>, activities: List<ActivityEntry>) {
        mergeRemoteHistory(foods, activities)
    }

    /**
     * Menggabungkan catatan server dengan catatan yang sudah ada di perangkat.
     *
     * Dulu riwayat lokal diganti seluruhnya dengan jawaban server. Akibatnya entri yang
     * dibuat saat offline (masih di antrean, belum terkirim) bisa hilang lebih dulu, dan
     * riwayat lokal menyusut kalau server hanya mengirim sebagian. Sekarang entri lokal
     * dipertahankan; entri server hanya ditambahkan kalau belum ada padanannya.
     */
    fun mergeRemoteHistory(foods: List<FoodEntry>, activities: List<ActivityEntry>) {
        val localFoodArray = foodsRaw()
        val localFoods = (0 until localFoodArray.length())
            .map { jsonToFood(localFoodArray.getJSONObject(it)) }
        val mergedFoods = mergeBySignature(
            local = localFoods,
            remote = foods,
            signature = { "${it.dayKey}|${it.name.lowercase()}|${it.meal}|${it.kcal}" }
        ).map { foodToJson(it) }

        val localActivityArray = activitiesRaw()
        val localActivities = (0 until localActivityArray.length())
            .map { jsonToActivity(localActivityArray.getJSONObject(it)) }
        val mergedActivities = mergeBySignature(
            local = localActivities,
            remote = activities,
            signature = { "${it.dayKey}|${it.type.lowercase()}|${it.minutes}|${it.kcal}" }
        ).map { activityToJson(it) }

        prefs.edit()
            .putString(KEY_FOODS, JSONArray(mergedFoods).toString())
            .putString(KEY_ACTIVITIES, JSONArray(mergedActivities).toString())
            .apply()
    }

    private fun <T> mergeBySignature(
        local: List<T>,
        remote: List<T>,
        signature: (T) -> String
    ): List<T> {
        val seen = HashSet<String>(local.size + remote.size)
        val result = ArrayList<T>(local.size + remote.size)
        local.forEach { item -> if (seen.add(signature(item))) result.add(item) }
        remote.forEach { item -> if (seen.add(signature(item))) result.add(item) }
        return result
    }

    /** Menggabungkan riwayat berat per tanggal (entri dari server menang). */
    fun mergeWeights(remote: List<WeightEntry>) {
        val byDay = LinkedHashMap<String, WeightEntry>()
        weights().forEach { byDay[it.dayKey] = it }
        remote.forEach { byDay[it.dayKey] = it }
        replaceWeights(byDay.values.sortedBy { it.dayKey })
    }

    fun addFood(entry: FoodEntry) {
        val list = foodsRaw()
        list.put(foodToJson(entry))
        prefs.edit().putString(KEY_FOODS, list.toString()).apply()
    }

    /**
     * Menyimpan pasangan id lokal -> id server.
     *
     * Tanpa ini, catatan yang dibuat di HP tidak bisa dihapus di server (kita tidak tahu
     * baris mana yang harus dihapus), sehingga catatan "hidup lagi" setelah data akun
     * dimuat ulang.
     */
    fun mapServerId(localId: String, serverId: Int) {
        prefs.edit().putInt("srv_$localId", serverId).apply()
    }

    fun serverIdFor(localId: String): Int? =
        prefs.getInt("srv_$localId", 0).takeIf { it > 0 }

    fun removeFood(id: String) {
        val list = foodsRaw()
        val kept = JSONArray()
        for (i in 0 until list.length()) {
            val o = list.getJSONObject(i)
            if (o.optString("id") != id) kept.put(o)
        }
        prefs.edit().putString(KEY_FOODS, kept.toString()).apply()
    }

    fun foodsFor(dayKey: String): List<FoodEntry> =
        foodsRaw().let { list ->
            (0 until list.length()).map { list.getJSONObject(it) }
                .filter { it.optString("dayKey") == dayKey }
                .map { jsonToFood(it) }
                .sortedByDescending { it.createdAt }
        }

    // -------------------------------------------------------------- activities

    fun addActivity(entry: ActivityEntry) {
        val list = activitiesRaw()
        list.put(activityToJson(entry))
        prefs.edit().putString(KEY_ACTIVITIES, list.toString()).apply()
    }

    fun removeActivity(id: String) {
        val list = activitiesRaw()
        val kept = JSONArray()
        for (i in 0 until list.length()) {
            val o = list.getJSONObject(i)
            if (o.optString("id") != id) kept.put(o)
        }
        prefs.edit().putString(KEY_ACTIVITIES, kept.toString()).apply()
    }

    /**
     * Menghapus semua aktivitas yang berasal dari satu tracker.
     *
     * Dipakai saat pengguna memutuskan koneksi: baris `ext:hc-...`
     * dibuang supaya angka di Beranda, Riwayat dan Analisis tidak lagi menghitung
     * aktivitas yang aksesnya sudah dicabut. Catatan manual pengguna tidak disentuh,
     * dan data aslinya tetap ada di aplikasi tracker tersebut.
     *
     * @return jumlah baris yang dihapus
     */
    fun removeActivitiesByPrefix(prefix: String): Int {
        val list = activitiesRaw()
        val kept = JSONArray()
        var removed = 0
        for (i in 0 until list.length()) {
            val o = list.getJSONObject(i)
            if (o.optString("id").startsWith(prefix)) {
                removed++
            } else {
                kept.put(o)
            }
        }
        if (removed > 0) prefs.edit().putString(KEY_ACTIVITIES, kept.toString()).apply()
        return removed
    }

    fun activitiesFor(dayKey: String): List<ActivityEntry> =
        activitiesRaw().let { list ->
            (0 until list.length()).map { list.getJSONObject(it) }
                .filter { it.optString("dayKey") == dayKey }
                .map { jsonToActivity(it) }
                .sortedByDescending { it.createdAt }
        }

    /**
     * Semua aktivitas, terbaru dulu. Dipakai layar Aktivitas untuk menampilkan
     * riwayat dari tracker (Health Connect) yang lebih lama dari kemarin.
     */
    fun allActivities(): List<ActivityEntry> =
        activitiesRaw().let { list ->
            (0 until list.length()).map { list.getJSONObject(it) }
                .map { jsonToActivity(it) }
                .sortedWith(compareByDescending<ActivityEntry> { it.dayKey }
                    .thenByDescending { it.createdAt })
        }

    private fun jsonToActivity(o: JSONObject): ActivityEntry = ActivityEntry(
        id = o.optString("id"),
        dayKey = o.optString("dayKey"),
        type = o.optString("type"),
        minutes = o.optInt("minutes"),
        kcal = o.optInt("kcal"),
        note = o.optString("note"),
        createdAt = o.optLong("createdAt")
    )

    // ------------------------------------------------------------------ water

    /**
     * Air dicatat per SESI (3x sehari), bukan per gelas yang ditambah-tambah.
     * Sesi yang sudah dicentang disimpan sebagai daftar indeks ("0,2").
     */
    fun waterSessions(dayKey: String): Set<Int> =
        prefs.getString("water_sessions_$dayKey", null)
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.toSet()
            ?: emptySet()

    /**
     * Menandai / membatalkan satu sesi minum lalu menyimpan total ml-nya.
     * Total dihitung dari jumlah sesi x porsi sesi, jadi tidak bisa "kelewat" gelas.
     */
    fun setWaterSession(dayKey: String, index: Int, done: Boolean, sessionMl: List<Int>): Int {
        val sessions = waterSessions(dayKey).toMutableSet()
        if (done) sessions.add(index) else sessions.remove(index)

        val total = sessions.sumOf { sessionMl.getOrElse(it) { 0 } }
        prefs.edit()
            .putString("water_sessions_$dayKey", sessions.sorted().joinToString(","))
            .putInt("water_$dayKey", total)
            .apply()
        return total
    }

    fun waterFor(dayKey: String): Int = prefs.getInt("water_$dayKey", 0)

    /**
     * Menimpa total air satu hari dengan angka dari server (dipakai saat hydrate).
     * Sesi minum tidak dipaksakan: yang penting angka hariannya sama dengan akun.
     */
    fun setWaterTotal(dayKey: String, ml: Int) {
        if (ml <= 0) {
            prefs.edit().remove("water_$dayKey").remove("water_sessions_$dayKey").apply()
            return
        }
        prefs.edit().putInt("water_$dayKey", ml).apply()
    }

    // ----------------------------------------------------------------- weight

    fun logWeight(dayKey: String, kg: Double) {
        val list = weightsRaw()
        val kept = JSONArray()
        for (i in 0 until list.length()) {
            val o = list.getJSONObject(i)
            if (o.optString("dayKey") != dayKey) kept.put(o)
        }
        kept.put(JSONObject().apply {
            put("dayKey", dayKey)
            put("kg", kg)
            put("createdAt", System.currentTimeMillis())
        })
        prefs.edit().putString(KEY_WEIGHTS, kept.toString()).apply()
    }

    /** Mengganti riwayat berat lokal dengan riwayat milik akun dari server. */
    fun replaceWeights(entries: List<WeightEntry>) {
        val array = JSONArray()
        entries.forEach {
            array.put(JSONObject().apply {
                put("dayKey", it.dayKey)
                put("kg", it.kg)
                put("createdAt", it.createdAt)
            })
        }
        prefs.edit().putString(KEY_WEIGHTS, array.toString()).apply()
    }

    fun weights(): List<WeightEntry> =
        weightsRaw().let { list ->
            (0 until list.length()).map { list.getJSONObject(it) }
                .map {
                    WeightEntry(
                        dayKey = it.optString("dayKey"),
                        kg = it.optDouble("kg"),
                        createdAt = it.optLong("createdAt")
                    )
                }
                .sortedBy { it.dayKey }
        }

    fun latestWeightKg(fallback: Double): Double =
        weights().lastOrNull()?.kg ?: fallback

    // ----------------------------------------------------------------- totals

    fun totals(dayKey: String): DayTotals {
        val foods = foodsFor(dayKey)
        val acts = activitiesFor(dayKey)
        return DayTotals(
            dayKey = dayKey,
            kcalIn = foods.sumOf { it.kcal },
            proteinG = foods.sumOf { it.proteinG },
            carbsG = foods.sumOf { it.carbsG },
            fatG = foods.sumOf { it.fatG },
            kcalOut = acts.sumOf { it.kcal },
            waterMl = waterFor(dayKey)
        )
    }

    fun lastNDays(n: Int): List<DayTotals> =
        (n - 1 downTo 0).map { totals(dayKey(it)) }

    /** Consecutive days ending today (or yesterday) that have at least one entry. */
    fun streakDays(): Int {
        var streak = 0
        var offset = if (totals(todayKey()).hasAnyEntry()) 0 else 1
        while (offset <= 365) {
            if (totals(dayKey(offset)).hasAnyEntry()) {
                streak++
                offset++
            } else break
        }
        return streak
    }

    /** Intake per day, oldest first; null means "nothing logged that day". */
    fun intakeSeries(n: Int): List<Int?> = lastNDays(n).map {
        if (it.kcalIn > 0) it.kcalIn else null
    }

    /** Least-squares weight trend over the last [n] days, in kg/week. */
    fun weightTrendKgPerWeek(n: Int = 28): Double? {
        val cutoff = LocalDate.now().minusDays(n.toLong())
        val points = weights()
            .mapNotNull { w ->
                val d = runCatching { LocalDate.parse(w.dayKey, fmt) }.getOrNull() ?: return@mapNotNull null
                if (d.isBefore(cutoff)) null
                else ChronoUnit.DAYS.between(cutoff, d).toDouble() to w.kg
            }
        return NutritionMath.weightTrendKgPerWeek(points)
    }

    /** Expenditure estimated from logged intake plus observed weight change. */
    fun adaptiveTdee(days: Int = 14): Int? {
        val series = intakeSeries(days)
        val windowStart = weights().firstOrNull {
            runCatching { LocalDate.parse(it.dayKey, fmt) }.getOrNull()
                ?.isBefore(LocalDate.now().minusDays(days.toLong())) == false
        }
        val weightChange = weights()
            .filter {
                runCatching { LocalDate.parse(it.dayKey, fmt) }.getOrNull()
                    ?.isBefore(LocalDate.now().minusDays(days.toLong())) == false
            }
            .let { list ->
                if (list.size < 2) null else list.last().kg - list.first().kg
            }
        windowStart // kept for readability; the filter above is the real source
        return NutritionMath.adaptiveTdee(series, weightChange)
    }

    // ------------------------------------------------------- program progress

    /** Every day that has at least one entry (food, activity or water), oldest first. */
    fun loggedDayKeys(): List<String> {
        val keys = sortedSetOf<String>()
        foodsAll().forEach { keys.add(it.dayKey) }
        activitiesAll().forEach { keys.add(it.dayKey) }
        // Water is stored as "water_<date>" int keys, so scan the preference file once.
        // Kunci "water_sessions_<date>" (daftar sesi minum) juga berawalan "water_" tetapi
        // isinya String — dulu ini membuat getInt() melempar ClassCastException dan
        // layar Riwayat crash. Sekarang hanya kunci yang benar-benar int yang dibaca.
        // Peta preferensi dibaca SEKALI: sebelumnya `prefs.all` dipanggil tiga kali, dan
        // dengan penyimpanan tersandi setiap panggilan berarti mendekripsi seluruh berkas.
        val allValues = prefs.all
        allValues.keys
            .filter { it.startsWith("water_") && !it.startsWith("water_sessions_") }
            .filter { allValues[it] is Int && (allValues[it] as Int) > 0 }
            .forEach { keys.add(it.removePrefix("water_")) }
        return keys.sorted()
    }

    /** First day the user ever logged something. This starts the program. */
    fun programStartKey(): String? = loggedDayKeys().firstOrNull()

    /** Days between the program start and today, inclusive. */
    fun programDayCount(): Int {
        val start = programStartKey() ?: return 0
        val startDate = runCatching { LocalDate.parse(start, fmt) }.getOrNull() ?: return 0
        return (ChronoUnit.DAYS.between(startDate, LocalDate.now()).toInt() + 1).coerceAtLeast(1)
    }

    /**
     * Programme-wide numbers: how many days were logged, how consistent the user was and
     * what the average intake looked like. Only days with entries count, so a forgotten
     * day cannot drag the averages to zero.
     */
    fun programSummary(targetKcal: Int): ProgramSummary {
        val keys = loggedDayKeys()
        if (keys.isEmpty()) {
            return ProgramSummary(0, 0, programDayCount(), 0, 0, 0.0, 0.0, 0.0, 0)
        }
        val days = keys.map { totals(it) }
        val logged = days.size.toDouble()

        // A day counts as "on target" when intake is within 10% of the daily goal.
        val onTarget = if (targetKcal <= 0) 0 else days.count {
            it.kcalIn > 0 && kotlin.math.abs(it.kcalIn - targetKcal) <= targetKcal * 0.10
        }

        return ProgramSummary(
            loggedDays = days.size,
            onTargetDays = onTarget,
            programDays = programDayCount(),
            avgKcal = days.map { it.kcalIn }.average().toInt(),
            avgKcalOut = days.map { it.kcalOut }.average().toInt(),
            avgProteinG = days.map { it.proteinG }.average(),
            avgCarbsG = days.map { it.carbsG }.average(),
            avgFatG = days.map { it.fatG }.average(),
            totalKcal = days.sumOf { it.kcalIn }
        )
    }

    /** Longest run of consecutive logged days anywhere in the history. */
    fun bestStreak(): Int {
        val dates = loggedDayKeys().mapNotNull {
            runCatching { LocalDate.parse(it, fmt) }.getOrNull()
        }.sorted()
        if (dates.isEmpty()) return 0
        var best = 1
        var run = 1
        for (i in 1 until dates.size) {
            run = if (ChronoUnit.DAYS.between(dates[i - 1], dates[i]) == 1L) run + 1 else 1
            if (run > best) best = run
        }
        return best
    }

    /** Newest-first history for the list, limited to days that have entries. */
    fun recentDays(limit: Int): List<DayTotals> =
        loggedDayKeys().sortedDescending().take(limit).map { totals(it) }

    private fun foodsAll(): List<FoodEntry> =
        foodsRaw().let { list ->
            (0 until list.length()).map { jsonToFood(list.getJSONObject(it)) }
        }

    private fun activitiesAll(): List<ActivityEntry> =
        activitiesRaw().let { list ->
            (0 until list.length()).map {
                val o = list.getJSONObject(it)
                ActivityEntry(
                    id = o.optString("id"),
                    dayKey = o.optString("dayKey"),
                    type = o.optString("type"),
                    minutes = o.optInt("minutes"),
                    kcal = o.optInt("kcal"),
                    note = o.optString("note")
                )
            }
        }

    // ------------------------------------------------------------------ reset

    fun resetAll() {
        prefs.edit().clear().apply()
        synchronized(jsonCache) { jsonCache.clear() }
    }

    // ------------------------------------------------------------------ json

    /**
     * Cache hasil parsing JSON per kunci.
     *
     * Sebelumnya `foodsRaw()`/`activitiesRaw()`/`weightsRaw()` mem-parse ulang seluruh
     * teks JSON setiap kali dipanggil, dan satu kali menggambar Beranda memanggilnya
     * beberapa kali (catatan hari ini, daftar sering dicatat, riwayat, sinyal).
     * Sekarang hasil parsing disimpan beserta teks sumbernya: kalau teksnya tidak
     * berubah, hasil lama dipakai lagi.
     */
    private val jsonCache = HashMap<String, Pair<String, JSONArray>>()

    private fun cachedArray(key: String): JSONArray {
        val raw = prefs.getString(key, "[]") ?: "[]"
        synchronized(jsonCache) {
            jsonCache[key]?.let { (source, parsed) -> if (source == raw) return parsed }
        }
        val parsed = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        synchronized(jsonCache) { jsonCache[key] = raw to parsed }
        return parsed
    }

    private fun foodsRaw(): JSONArray = cachedArray(KEY_FOODS)

    private fun activitiesRaw(): JSONArray = cachedArray(KEY_ACTIVITIES)

    private fun weightsRaw(): JSONArray = cachedArray(KEY_WEIGHTS)

    private fun activityToJson(e: ActivityEntry): JSONObject = JSONObject().apply {
        put("id", e.id)
        put("dayKey", e.dayKey)
        put("type", e.type)
        put("minutes", e.minutes)
        put("kcal", e.kcal)
        put("note", e.note)
        put("createdAt", e.createdAt)
    }

    private fun foodToJson(e: FoodEntry): JSONObject = JSONObject().apply {
        put("id", e.id)
        put("dayKey", e.dayKey)
        put("foodId", e.foodId)
        put("name", e.name)
        put("portions", e.portions)
        put("quantity", e.quantity)
        put("unitLabel", e.unitLabel)
        put("grams", e.grams)
        put("kcal", e.kcal)
        put("proteinG", e.proteinG)
        put("carbsG", e.carbsG)
        put("fatG", e.fatG)
        put("meal", e.meal)
        put("createdAt", e.createdAt)
    }

    private fun jsonToFood(o: JSONObject): FoodEntry = FoodEntry(
        id = o.optString("id"),
        dayKey = o.optString("dayKey"),
        foodId = o.optString("foodId"),
        name = o.optString("name"),
        portions = o.optDouble("portions", 1.0),
        quantity = o.optDouble("quantity", 1.0),
        unitLabel = o.optString("unitLabel").ifBlank { null },
        grams = if (o.has("grams") && !o.isNull("grams")) o.optDouble("grams") else null,
        kcal = o.optInt("kcal"),
        proteinG = o.optDouble("proteinG"),
        carbsG = o.optDouble("carbsG"),
        fatG = o.optDouble("fatG"),
        meal = o.optString("meal", "Sarapan"),
        createdAt = o.optLong("createdAt")
    )

    companion object {
        private const val KEY_PROFILE = "profile_json"
        private const val KEY_FOODS = "foods_json"
        private const val KEY_ACTIVITIES = "activities_json"
        private const val KEY_WEIGHTS = "weights_json"

        @Volatile
        private var instance: LogRepository? = null

        fun get(context: Context): LogRepository =
            instance ?: synchronized(this) {
                instance ?: LogRepository(context).also { instance = it }
            }

        fun newId(): String = UUID.randomUUID().toString()

        /** Meal buckets used by the food log, in the order a day happens. */
        val MEALS = listOf("Sarapan", "Makan Siang", "Makan Malam", "Camilan")
    }
}
