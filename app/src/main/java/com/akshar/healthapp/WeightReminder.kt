package com.akshar.healthapp

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/** Once a week-ish, nudges you to log your weight (daytime only). */
class WeightReminderWorker(private val ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = ctx.applicationContext as HealthApp
        val hour = java.time.LocalTime.now().hour
        if (hour < 8 || hour > 20) return Result.success()
        val sp = ctx.getSharedPreferences("weight_reminder", Context.MODE_PRIVATE)
        val last = app.db.lists().weights().first().lastOrNull()
        val lastDay = last?.let { LocalDate.parse(it.date) }
        val due = lastDay == null || ChronoUnit.DAYS.between(lastDay, LocalDate.now()) >= 7
        val notified = sp.getLong("at", 0)
        if (!due || System.currentTimeMillis() - notified < 24 * 3_600_000L) return Result.success()
        val open = PendingIntent.getActivity(ctx, 2, Intent(ctx, MainActivity::class.java).putExtra("route", "summary"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, HealthApp.CH_WEIGHT)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle("Weigh-in time")
            .setContentText("It's been a week. Log your weight in HealthApp.")
            .setContentIntent(open).setAutoCancel(true).build()
        try { ctx.getSystemService(android.app.NotificationManager::class.java).notify(7, n) } catch (_: Exception) {}
        sp.edit().putLong("at", System.currentTimeMillis()).apply()
        return Result.success()
    }

    companion object {
        fun schedule(ctx: Context) {
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                "weight_reminder", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<WeightReminderWorker>(6, TimeUnit.HOURS).build(),
            )
        }
    }
}
