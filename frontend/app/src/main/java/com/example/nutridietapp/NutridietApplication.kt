package com.example.nutridietapp

import android.app.Application

class NutridietApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        ThemePreferences.applySavedMode(this)
        // Notification channel must exist before the first alarm fires.
        com.example.nutridietapp.reminders.Reminders.ensureChannel(this)
        // Pengguna baru langsung dapat pengingat olahraga harian (target 5.000 langkah).
        com.example.nutridietapp.reminders.Reminders.ensureSportReminderDefault(this)
        // Motivasi pagi langsung aktif setelah onboarding; pengguna tetap bisa mematikannya.
        if (com.example.nutridietapp.data.api.ApiConfig.isSignedIn(this)) {
            com.example.nutridietapp.reminders.Reminders.ensureMotivationDefault(this)
        }
        com.example.nutridietapp.reminders.Reminders.rescheduleAll(this)
    }
}
