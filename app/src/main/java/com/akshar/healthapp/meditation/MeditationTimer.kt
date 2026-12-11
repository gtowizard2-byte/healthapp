package com.akshar.healthapp.meditation

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.MainActivity
import com.akshar.healthapp.data.MeditationSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** A soft bell made from a few decaying tones (no sound files needed). */
object Bell {
    private const val RATE = 44_100
    private val samples: ShortArray by lazy {
        val seconds = 5.0
        val n = (RATE * seconds).toInt()
        val partials = listOf(432.0 to 1.0, 864.0 to 0.45, 1296.0 to 0.2, 1728.0 to 0.1, 2376.0 to 0.06)
        ShortArray(n) { i ->
            val t = i.toDouble() / RATE
            val attack = (t / 0.01).coerceAtMost(1.0)
            var v = 0.0
            for ((f, a) in partials) v += a * sin(2 * PI * f * t) * exp(-t * (0.9 + f / 1500.0))
            (v * attack * 0.45 * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    fun ring(times: Int = 1) {
        Thread {
            repeat(times) { k ->
                val track = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(samples.size * 2)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep(if (k < times - 1) 1800 else 5200)
                track.release()
            }
        }.start()
    }
}

object MeditationTimer {
    data class State(
        val running: Boolean = false,
        val paused: Boolean = false,
        val totalSec: Int = 0,
        val startedAt: Long = 0,
        val endsAt: Long = 0, // when running
        val remainingMs: Long = 0, // when paused
    ) {
        val active get() = running || paused
        fun remaining(now: Long) = if (paused) remainingMs else (endsAt - now).coerceAtLeast(0)
    }

    internal val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    fun start(context: Context, minutes: Int) =
        context.startForegroundService(Intent(context, MeditationService::class.java).setAction("start").putExtra("min", minutes))
    fun pause(context: Context) = context.startService(Intent(context, MeditationService::class.java).setAction("pause"))
    fun resume(context: Context) = context.startService(Intent(context, MeditationService::class.java).setAction("resume"))
    /** Ends early. Time already meditated is still saved if it's at least a minute. */
    fun stop(context: Context) = context.startService(Intent(context, MeditationService::class.java).setAction("stop"))
}

class MeditationService : Service() {
    private var worker: Thread? = null
    @Volatile private var cancelled = false
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(this, 3, Intent(this, MainActivity::class.java).putExtra("route", "meditate"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, HealthApp.CH_SLEEP)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Meditating")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(open)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val s = MeditationTimer._state
        when (intent?.action) {
            "start" -> {
                val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
                ServiceCompat.startForeground(this, 4, notification("Timer running"), type)
                if (worker != null) return START_NOT_STICKY
                val min = intent.getIntExtra("min", 10)
                val now = System.currentTimeMillis()
                s.value = MeditationTimer.State(running = true, totalSec = min * 60, startedAt = now, endsAt = now + min * 60_000L)
                wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HealthApp:meditate")
                    .apply { acquire((min + 5) * 60_000L) }
                cancelled = false
                val prefs = runBlocking { HealthApp.app.prefs.current() }
                if (prefs.medStartBell) Bell.ring()
                worker = Thread({ loop(prefs.medInterval) }, "meditation").also { it.start() }
            }
            "pause" -> s.value.let { if (it.running) s.value = it.copy(running = false, paused = true, remainingMs = it.endsAt - System.currentTimeMillis()) }
            "resume" -> s.value.let { if (it.paused) s.value = it.copy(running = true, paused = false, endsAt = System.currentTimeMillis() + it.remainingMs) }
            "stop" -> { cancelled = true; worker?.interrupt(); if (worker == null) shutDown() }
        }
        return START_NOT_STICKY
    }

    private fun loop(intervalMin: Int) {
        val s = MeditationTimer._state
        var lastInterval = 0
        try {
            while (!cancelled) {
                val st = s.value
                if (st.running) {
                    val left = st.endsAt - System.currentTimeMillis()
                    if (left <= 0) break
                    val doneSec = st.totalSec - (left / 1000).toInt()
                    if (intervalMin > 0) {
                        val n = doneSec / (intervalMin * 60)
                        if (n > lastInterval && left > 30_000) { lastInterval = n; Bell.ring() }
                    }
                }
                Thread.sleep(250)
            }
        } catch (_: InterruptedException) { }
        val st = s.value
        val doneSec = if (cancelled) st.totalSec - (st.remaining(System.currentTimeMillis()) / 1000).toInt() else st.totalSec
        if (!cancelled) Bell.ring(3)
        if (doneSec >= 60) runBlocking {
            HealthApp.app.db.meditation().upsert(MeditationSession(startedAt = st.startedAt, durationSec = doneSec, source = "timer"))
        }
        worker = null
        shutDown()
    }

    private fun shutDown() {
        MeditationTimer._state.value = MeditationTimer.State()
        wakeLock?.let { if (it.isHeld) it.release() }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
}
