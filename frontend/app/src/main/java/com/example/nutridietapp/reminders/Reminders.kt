package com.example.nutridietapp.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.nutridietapp.R
import com.example.nutridietapp.data.LogRepository
import com.example.nutridietapp.data.MealTimes
import com.example.nutridietapp.data.WaterPlan
import com.example.nutridietapp.data.integrations.HealthConnectBridge
import com.example.nutridietapp.data.integrations.IntegrationStore
import com.example.nutridietapp.data.integrations.Provider
import com.example.nutridietapp.data.NutritionMath
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Calendar
import java.util.Locale

/**
 * Local reminders, the "prompts and cues" behaviour-change technique.
 *
 * Everything is scheduled on the device with AlarmManager, so there is no server and
 * no push infrastructure. Notifications are built from the user's own log ("1.750/2.500 ml",
 * "sisa 420 kcal"), which is what makes a reminder useful instead of noise.
 */
object Reminders {

    const val KEY_WATER = "water"
    const val KEY_MEALS = "meals"
    const val KEY_WEEKLY = "weekly"

    /** Pengingat olahraga harian: untuk semua orang, terutama yang belum punya tracker. */
    const val KEY_SPORT = "sport"

    /** Motivasi pagi: satu pesan pendek berisi angka nyata sesuai target pengguna. */
    const val KEY_MOTIVATION = "motivation"

    /** Jam motivasi pagi. */
    const val MOTIVATION_HOUR = 7

    /** Jam pengingat olahraga (sore, setelah jam kerja). */
    const val SPORT_HOUR = 17

    private const val CHANNEL_ID = "nutridiet_reminders"
    private const val PREFS = "nutridiet_reminders"

    /** Reminder blueprints: label shown in Settings and the hour they fire. */
    data class Spec(val key: String, val title: String, val subtitle: String)

    val specs = listOf(
        Spec(KEY_WATER, "Pengingat Minum Air", "3x sehari · 07.00, 13.00, 19.00"),
        Spec(KEY_MEALS, "Pengingat Catat Makanan", "Sarapan, siang, malam"),
        Spec(KEY_WEEKLY, "Laporan Progres Mingguan", "Setiap Minggu · 19.00"),
        Spec(KEY_SPORT, "Pengingat Olahraga", "Setiap hari · 17.00 · target 5.000 langkah"),
        Spec(KEY_MOTIVATION, "Motivasi Harian", "Setiap pagi · 07.00 · sesuai targetmu")
    )

    // ------------------------------------------------------------- preferences

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context, key: String): Boolean =
        prefs(context).getBoolean("on_$key", false)

    /**
     * True kalau pengguna (atau aplikasi) sudah pernah mengatur pengingat ini.
     * Dipakai supaya pengingat air bisa dinyalakan sekali secara otomatis tanpa
     * menimpa pilihan pengguna yang sengaja mematikannya.
     */
    fun hasBeenConfigured(context: Context, key: String): Boolean =
        prefs(context).getBoolean("configured_$key", false)

    fun setEnabled(context: Context, key: String, enabled: Boolean) {
        prefs(context).edit()
            .putBoolean("on_$key", enabled)
            .putBoolean("configured_$key", true)
            .apply()
        if (enabled) schedule(context, key) else cancel(context, key)
    }

    /**
     * Pengingat olahraga dinyalakan sekali secara otomatis: pengguna baru langsung
     * punya dorongan bergerak tanpa harus mencari sakelarnya, tapi kalau dia mematikan
     * sendiri, keputusan itu tidak ditimpa (lihat [hasBeenConfigured]).
     */
    fun ensureSportReminderDefault(context: Context) {
        if (hasBeenConfigured(context, KEY_SPORT)) return
        setEnabled(context, KEY_SPORT, true)
    }

    /**
     * Motivasi pagi dinyalakan sekali secara otomatis setelah onboarding, supaya pengguna
     * langsung merasakan dorongan harian. Kalau dia mematikannya, pilihan itu dihormati.
     */
    fun ensureMotivationDefault(context: Context) {
        if (hasBeenConfigured(context, KEY_MOTIVATION)) return
        setEnabled(context, KEY_MOTIVATION, true)
    }

    /** Re-applies every enabled reminder; call after boot or after the profile changes. */
    fun rescheduleAll(context: Context) {
        specs.forEach { spec ->
            if (isEnabled(context, spec.key)) schedule(context, spec.key) else cancel(context, spec.key)
        }
    }

    // ---------------------------------------------------------------- channels

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Pengingat Nutridiet",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Pengingat air, waktu makan, olahraga dan laporan mingguan"
        }
        manager.createNotificationChannel(channel)
    }

    // ----------------------------------------------------------------- alarms

    private fun pendingIntent(context: Context, key: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = "com.example.nutridietapp.REMIND_$key"
            putExtra("key", key)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode(key),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun requestCode(key: String): Int = when (key) {
        KEY_WATER -> 1001
        KEY_MEALS -> 1002
        KEY_SPORT -> 1004
        KEY_MOTIVATION -> 1005
        else -> 1003
    }

    private fun schedule(context: Context, key: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pendingIntent(context, key)
        when (key) {
            KEY_WATER -> {
                // Tiga sesi minum (07.00, 13.00, 19.00) - bukan tiap 2 jam, supaya
                // pengingatnya pas dengan porsi sesi dan totalnya mencapai target.
                WaterPlan.sessions(1000).forEachIndexed { index, session ->
                    val (hour, minute) = session.time.split('.').map { it.toInt() }
                    val sessionIntent = Intent(context, ReminderReceiver::class.java).apply {
                        action = "com.example.nutridietapp.REMIND_WATER_$index"
                        putExtra("key", KEY_WATER)
                        putExtra("slot", index)
                    }
                    val sessionPi = PendingIntent.getBroadcast(
                        context, 1200 + index, sessionIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    am.setInexactRepeating(
                        AlarmManager.RTC_WAKEUP, nextOccurrence(hour, minute),
                        AlarmManager.INTERVAL_DAY, sessionPi
                    )
                }
            }
            KEY_MEALS -> {
                // Jam makan mengikuti pilihan pengguna (3/4/5 kali sehari), bukan dipukul rata.
                val times = MealTimes.forCount(LogRepository.get(context).loadProfile().mealsPerDay)
                times.forEachIndexed { index, (h, m) ->
                    val mealIntent = Intent(context, ReminderReceiver::class.java).apply {
                        action = "com.example.nutridietapp.REMIND_MEAL_$index"
                        putExtra("key", KEY_MEALS)
                        putExtra("slot", index)
                    }
                    val mealPi = PendingIntent.getBroadcast(
                        context, 1100 + index, mealIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    am.setInexactRepeating(
                        AlarmManager.RTC_WAKEUP, nextOccurrence(h, m),
                        AlarmManager.INTERVAL_DAY, mealPi
                    )
                }
            }
            KEY_WEEKLY -> {
                val next = nextWeekday(Calendar.SUNDAY, 19, 0)
                am.setInexactRepeating(
                    AlarmManager.RTC_WAKEUP, next, AlarmManager.INTERVAL_DAY * 7, pi
                )
            }
            KEY_SPORT -> {
                am.setInexactRepeating(
                    AlarmManager.RTC_WAKEUP,
                    nextOccurrence(SPORT_HOUR, 0),
                    AlarmManager.INTERVAL_DAY,
                    pi
                )
            }
            KEY_MOTIVATION -> {
                am.setInexactRepeating(
                    AlarmManager.RTC_WAKEUP,
                    nextOccurrence(MOTIVATION_HOUR, 0),
                    AlarmManager.INTERVAL_DAY,
                    pi
                )
            }
        }
    }

    private fun cancel(context: Context, key: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        if (key == KEY_WATER) {
            (0..2).forEach { index ->
                val waterIntent = Intent(context, ReminderReceiver::class.java).apply {
                    action = "com.example.nutridietapp.REMIND_WATER_$index"
                }
                am.cancel(
                    PendingIntent.getBroadcast(
                        context, 1200 + index, waterIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            }
            return
        }
        if (key == KEY_MEALS) {
            (0..MealTimes.MAX_SLOTS - 1).forEach { index ->
                val mealIntent = Intent(context, ReminderReceiver::class.java).apply {
                    action = "com.example.nutridietapp.REMIND_MEAL_$index"
                }
                am.cancel(
                    PendingIntent.getBroadcast(
                        context, 1100 + index, mealIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            }
        } else {
            am.cancel(pendingIntent(context, key))
        }
    }

    /** Next time today or tomorrow at [hour]:[minute]. */
    private fun nextOccurrence(hour: Int, minute: Int): Long {
        val now = LocalDateTime.now()
        var target = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        if (target.isBefore(now)) target = target.plusDays(1)
        return target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    /** Next occurrence of a weekday (Calendar.MONDAY..SUNDAY) at the given time. */
    private fun nextWeekday(calendarDay: Int, hour: Int, minute: Int): Long {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val today = calendar.get(Calendar.DAY_OF_WEEK)
        var addDays = (calendarDay - today + 7) % 7
        if (addDays == 0 && calendar.timeInMillis <= System.currentTimeMillis()) addDays = 7
        calendar.add(Calendar.DAY_OF_YEAR, addDays)
        return calendar.timeInMillis
    }

    // ----------------------------------------------------------- notifications

    fun buildNotification(context: Context, key: String, slot: Int): Pair<String, String> {
        val repo = LogRepository.get(context)
        val profile = repo.loadProfile()
        val today = repo.totals(repo.todayKey())
        return when (key) {
            KEY_WATER -> {
                val sessions = WaterPlan.sessions(profile.waterGoalMl)
                val done = repo.waterSessions(repo.todayKey())
                val session = sessions.getOrElse(slot) { sessions.first() }

                when {
                    slot in done ->
                        "Sesi ${session.label} sudah selesai" to
                            "${fmt(today.waterMl)} / ${fmt(profile.waterGoalMl)} ml hari ini. " +
                            "Lanjutkan sesi berikutnya tepat waktu."
                    done.size == sessions.size ->
                        "Target air sudah tercapai" to
                            "Mantap, ${fmt(today.waterMl)} ml hari ini. Jaga tetap di sini."
                    else ->
                        "Sesi minum ${session.label} · ${session.time}" to
                            "Minum ${fmt(session.ml)} ml (${glasses(session.ml)} gelas). " +
                            "Sudah ${done.size}/${sessions.size} sesi, total ${fmt(today.waterMl)} ml."
                }
            }
            KEY_SPORT -> {
                val goal = HealthConnectBridge.DAILY_STEP_GOAL
                val connected = IntegrationStore.isConnected(context, Provider.HEALTH_CONNECT)
                if (!connected) {
                    "Ayo bergerak hari ini" to
                        "Target minimal $goal langkah (jalan cepat 30-40 menit). " +
                        "Hubungkan Health Connect di menu Aktivitas supaya langkahmu terhitung otomatis."
                } else {
                    val steps = IntegrationStore.stepsFor(context, repo.todayKey()) ?: 0
                    if (steps >= goal) {
                        "Target langkah hari ini tercapai" to
                            "Mantap, $steps langkah. Tubuh tetap butuh gerak ringan besok."
                    } else {
                        "Sisa ${goal - steps} langkah lagi" to
                            "Kamu sudah $steps langkah hari ini, target $goal. " +
                            "Jalan kaki 10-15 menit lagi sudah cukup."
                    }
                }
            }
            KEY_MOTIVATION -> {
                val m = com.example.nutridietapp.data.Motivation.forToday(context, repo, profile)
                m.title to m.body
            }
            KEY_MOTIVATION -> {
                // Pesan dihitung dari data pengguna sendiri, bukan kalimat generik.
                val message = com.example.nutridietapp.data.Motivation
                    .forToday(context, repo, profile)
                message.title to message.body
            }
            KEY_WEEKLY -> {
                val days = repo.lastNDays(7).filter { it.kcalIn > 0 }
                val avg = if (days.isEmpty()) 0 else days.sumOf { it.kcalIn } / days.size
                val target = NutritionMath.calorieTarget(profile)
                "Laporan mingguanmu" to
                    "${days.size}/7 hari tercatat · rata-rata ${fmt(avg)} kcal (target ${fmt(target)})."
            }
            else -> {
                val meal = listOf("Sarapan", "Makan siang", "Makan malam")
                    .getOrElse(slot) { "Makan" }
                val target = NutritionMath.calorieTarget(profile)
                val left = (target - today.kcalIn + today.kcalOut).coerceAtLeast(0)
                "Catat $meal" to
                    "Sisa anggaran hari ini ${fmt(left)} kcal. Cukup 30 detik untuk mencatat."
            }
        }
    }

    fun show(context: Context, key: String, slot: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        ensureChannel(context)
        val (title, body) = buildNotification(context, key, slot)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_eco)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context)
                .notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
        }
    }

    /** 1.050 ml -> "4" (1 gelas 250 ml), dipakai pada teks notifikasi. */
    private fun glasses(ml: Int): String =
        String.format(Locale.US, "%.0f", (ml / 250.0).coerceAtLeast(1.0))

    private fun fmt(v: Int): String = String.format(Locale.US, "%,d", v).replace(',', '.')

    /** Milliseconds until today stops being "today", used by the weekly summary copy. */
    fun endOfDayMillis(): Long =
        LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Convenience for tests and debugging. */
    fun isMealSlotValid(slot: Int): Boolean = slot in 0..2
}

/** Alarm target: turns a scheduled alarm into a notification. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra("key") ?: return
        val slot = intent.getIntExtra("slot", 0)
        Reminders.show(context, key, slot)
    }
}
