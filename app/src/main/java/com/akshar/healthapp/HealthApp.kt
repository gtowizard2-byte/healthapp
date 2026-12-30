package com.akshar.healthapp

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.akshar.healthapp.data.AppDatabase
import com.akshar.healthapp.data.PrefsStore
import com.akshar.healthapp.data.Seed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

open class HealthApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db by lazy { AppDatabase.get(this) }
    val prefs by lazy { PrefsStore(this) }
    val steps by lazy { StepsModel(StepsRepository(this)) }
    val restTimer by lazy { RestTimer(this) }

    override fun onCreate() {
        super.onCreate()
        app = this
        com.akshar.healthapp.sync.CloudSync.init(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_SLEEP, "Sleep recording", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_REST, "Rest timer", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_WEIGHT, "Weigh-in reminder", NotificationManager.IMPORTANCE_DEFAULT))
        WeightReminderWorker.schedule(this)
        scope.launch {
            if (db.food().count() == 0) db.food().upsertFoods(Seed.foods)
            if (db.gym().exerciseCount() == 0) db.gym().upsertExercises(Seed.exercises)
            // Akshar's goal is 4 gym sessions a week (was 2): bump the old default once.
            val once = getSharedPreferences("migrations", MODE_PRIVATE)
            if (!once.getBoolean("gym_target_4", false)) {
                if (prefs.current().gymDaysTarget == 2) prefs.update { it.copy(gymDaysTarget = 4) }
                once.edit().putBoolean("gym_target_4", true).apply()
            }
            cleanOldClips()
            // Keep the home-screen widget in step with food logged and steps read in the app.
            launch {
                kotlinx.coroutines.flow.combine(
                    db.food().totals(java.time.LocalDate.now().toString()), prefs.prefs,
                ) { a, b -> a.kcal to (b.lastSteps to b.kcalTarget) }
                    .collect { TodayWidget.render(this@HealthApp) }
            }
            // A night that was cut off (phone restarted, app killed) gets closed at its last save.
            if (com.akshar.healthapp.sleep.SleepRecorder.state.value.phase == com.akshar.healthapp.sleep.SleepRecorder.Phase.IDLE) {
                db.sleep().unfinished().forEach { db.sleep().upsertSession(it.copy(endedAt = it.updatedAt)) }
            }
        }
    }

    /** Deletes snore clips older than the "keep clips" setting. */
    suspend fun cleanOldClips() {
        val days = prefs.current().keepClipsDays
        if (days <= 0) return
        val before = System.currentTimeMillis() - days * 86_400_000L
        for (c in db.sleep().clipsBefore(before)) {
            File(c.path).delete()
            db.sleep().deleteClip(c)
        }
    }

    companion object {
        const val CH_SLEEP = "sleep"
        const val CH_REST = "rest"
        const val CH_WEIGHT = "weight"
        lateinit var app: HealthApp
    }
}
