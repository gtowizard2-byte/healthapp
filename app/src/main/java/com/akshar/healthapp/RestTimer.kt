package com.akshar.healthapp

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Counts down rest between sets; buzzes and shows a notification when rest is over. */
class RestTimer(private val context: Context) {
    data class State(val endsAt: Long = 0, val total: Int = 0) {
        val running get() = endsAt > System.currentTimeMillis()
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private var job: Job? = null

    fun start(seconds: Int) {
        job?.cancel()
        _state.value = State(System.currentTimeMillis() + seconds * 1000L, seconds)
        job = HealthApp.app.scope.launch {
            delay(seconds * 1000L)
            finish()
        }
    }

    fun add(seconds: Int) {
        val s = _state.value
        if (!s.running) return
        val remaining = ((s.endsAt - System.currentTimeMillis()) / 1000).toInt() + seconds
        if (remaining <= 0) stop() else start(remaining).also { _state.value = _state.value.copy(total = s.total + seconds) }
    }

    fun stop() {
        job?.cancel()
        _state.value = State()
    }

    private fun finish() {
        _state.value = State()
        val buzz = kotlinx.coroutines.runBlocking { HealthApp.app.prefs.current().restBuzz }
        if (!buzz) return
        val vibrator = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
        vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), -1))
        if (canNotify(context)) {
            val n = NotificationCompat.Builder(context, HealthApp.CH_REST)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Rest over")
                .setContentText("Time for your next set")
                .setAutoCancel(true)
                .setTimeoutAfter(60_000)
                .build()
            context.getSystemService(NotificationManager::class.java).notify(2, n)
        }
    }
}

fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
