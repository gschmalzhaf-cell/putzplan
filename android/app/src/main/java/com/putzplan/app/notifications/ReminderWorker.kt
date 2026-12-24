package com.putzplan.app.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.putzplan.app.MainActivity
import com.putzplan.app.R
import com.putzplan.app.data.PutzplanDatabase
import com.putzplan.app.logic.PlanIntelligenz

/**
 * Lokaler WorkManager-Worker für smarte Putz-Erinnerungen.
 * Prüft direkt gegen Room, ob Aufgaben heute oder überfällig sind — wenn alles erledigt ist,
 * bleibt es ruhig. Enthält eine „Später (2 Std.)“-Schlummer-Aktion.
 */
class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!hatBenachrichtigungsRecht(applicationContext)) {
            return Result.success()
        }

        val tasks = PutzplanDatabase.get(applicationContext).dao().tasksSnapshot()
        if (tasks.isEmpty()) return Result.success()

        val jetzt = System.currentTimeMillis()
        val heuteGrenze = jetzt + 86_400_000L
        val faellige = tasks
            .filter { t ->
                val faellig = if (t.naechstesFaellig > 0L) t.naechstesFaellig else t.erstelltAm
                faellig <= heuteGrenze
            }
            .sortedByDescending { PlanIntelligenz.prioritaet(it, jetzt) }

        if (faellige.isEmpty()) return Result.success()

        ReminderScheduler.ensureChannel(applicationContext)

        val gesamtMin = faellige.sumOf { it.dauerMin }
        val titel = if (faellige.size == 1) {
            "1 Putzaufgabe wartet auf dich"
        } else {
            "${faellige.size} Putzaufgaben warten (~$gesamtMin Min.)"
        }
        val vorschau = faellige.take(3).joinToString(" · ") { it.titel }
        val inhalt = if (faellige.size > 3) "$vorschau …" else vorschau

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(applicationContext, ReminderSnoozeReceiver::class.java)
        val snoozePending = PendingIntent.getBroadcast(
            applicationContext,
            SNOOZE_REQUEST_CODE,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(titel)
            .setContentText(inhalt)
            .setStyle(NotificationCompat.BigTextStyle().bigText(inhalt))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .addAction(0, "In 2 Std. erinnern", snoozePending)
            .build()

        try {
            NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Berechtigung wurde zwischenzeitlich entzogen
        }
        return Result.success()
    }

    companion object {
        const val NOTIFICATION_ID = 2701
        private const val SNOOZE_REQUEST_CODE = 2702

        fun hatBenachrichtigungsRecht(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }
    }
}

class ReminderSnoozeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        NotificationManagerCompat.from(context).cancel(ReminderWorker.NOTIFICATION_ID)
        ReminderScheduler.schlummern(context)
    }
}
