package com.putzplan.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Verwaltet lokale Putz-Erinnerungen (Opt-In) über WorkManager.
 * Entkoppelt über einfache Parameter `(context, enabled, stunde)` — die empfohlene Stunde
 * kann direkt aus der Gewohnheits-Analyse übernommen oder manuell gewählt werden.
 */
object ReminderScheduler {

    const val CHANNEL_ID = "putzplan_erinnerungen"
    const val WORK_NAME_PERIODIC = "putzplan_daily_reminder"
    const val WORK_NAME_SNOOZE = "putzplan_snooze_reminder"

    const val PREF_ENABLED = "reminder_enabled"
    const val PREF_HOUR = "reminder_hour"
    const val DEFAULT_HOUR = 10

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val kanal = NotificationChannel(
            CHANNEL_ID,
            "Putzplan-Erinnerungen",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Erinnert dich zur gewünschten Uhrzeit an fällige Aufgaben."
        }
        manager.createNotificationChannel(kanal)
    }

    fun istAktiv(context: Context): Boolean =
        context.getSharedPreferences("putzplan", Context.MODE_PRIVATE)
            .getBoolean(PREF_ENABLED, false)

    fun gespeicherteStunde(context: Context): Int =
        context.getSharedPreferences("putzplan", Context.MODE_PRIVATE)
            .getInt(PREF_HOUR, DEFAULT_HOUR)
            .coerceIn(6, 22)

    fun aktualisiere(
        context: Context,
        enabled: Boolean,
        stunde: Int = DEFAULT_HOUR
    ) {
        val sichereStunde = stunde.coerceIn(6, 22)
        context.getSharedPreferences("putzplan", Context.MODE_PRIVATE)
            .edit()
            .putBoolean(PREF_ENABLED, enabled)
            .putInt(PREF_HOUR, sichereStunde)
            .apply()

        val wm = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            wm.cancelUniqueWork(WORK_NAME_PERIODIC)
            wm.cancelUniqueWork(WORK_NAME_SNOOZE)
            return
        }

        ensureChannel(context)
        val delayMs = berechneInitialDelayMs(sichereStunde)
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()
        wm.enqueueUniquePeriodicWork(
            WORK_NAME_PERIODIC,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun schlummern(context: Context, verzoegerungMinuten: Long = 120L) {
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(verzoegerungMinuten.coerceAtLeast(15L), TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            WORK_NAME_SNOOZE,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    /** Reine Berechnungsfunktion (JVM-testbar): Millisekunden bis zur nächsten vollen Ziel-Stunde. */
    fun berechneInitialDelayMs(
        stunde: Int,
        jetzt: ZonedDateTime = ZonedDateTime.now()
    ): Long {
        val sichereStunde = stunde.coerceIn(0, 23)
        var ziel = jetzt.withHour(sichereStunde).withMinute(0).withSecond(0).withNano(0)
        if (!ziel.isAfter(jetzt)) {
            ziel = ziel.plusDays(1)
        }
        return Duration.between(jetzt, ziel).toMillis().coerceAtLeast(60_000L)
    }
}
