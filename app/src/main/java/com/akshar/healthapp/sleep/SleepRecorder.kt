package com.akshar.healthapp.sleep

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.MainActivity
import com.akshar.healthapp.data.SleepSession
import com.akshar.healthapp.data.SnoreClip
import com.akshar.healthapp.data.newId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What the overnight recorder is doing right now, for the Sleep screen. */
object SleepRecorder {
    enum class Phase { IDLE, WAITING, RECORDING }
    data class State(
        val phase: Phase = Phase.IDLE,
        val sessionId: String? = null,
        val startedAt: Long = 0,
        val recordingFrom: Long = 0,
        val level: Float = 0f, // dB above background
        val snores: Int = 0,
    )

    internal val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    fun start(context: Context) {
        val i = Intent(context, SleepRecorderService::class.java).setAction(SleepRecorderService.START)
        context.startForegroundService(i)
    }

    fun stop(context: Context) {
        context.startService(Intent(context, SleepRecorderService::class.java).setAction(SleepRecorderService.STOP))
    }

    /** Score from 0 (silent) to 100 (loud snoring all night) from the per-minute timeline. */
    fun score(timeline: String): Int {
        if (timeline.isEmpty()) return 0
        val weighted = timeline.sumOf { it.digitToInt() }
        return (100.0 * weighted / (timeline.length * 1.5)).roundToInt().coerceIn(0, 100)
    }

    /** Restlessness 0-100 from per-minute movement digits (0-3): mostly how many minutes had movement. */
    fun restless(moves: String): Int {
        if (moves.isEmpty()) return 0
        val moving = moves.count { it != '0' }
        val heavy = moves.count { it == '2' || it == '3' }
        return (100.0 * (moving + heavy) * 2.0 / moves.length).roundToInt().coerceIn(0, 100)
    }
}

class SleepRecorderService : Service() {
    companion object {
        const val START = "start"
        const val STOP = "stop"
        private const val RATE = 16_000
        private const val FRAME = RATE / 10 // 100 ms
        private const val MAX_CLIPS = 120
    }

    @Volatile private var stopping = false
    private var worker: Thread? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            START -> if (worker == null) begin()
            STOP -> end()
            else -> if (worker == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra("route", "sleep"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, SleepRecorderService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, HealthApp.CH_SLEEP)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Sleep tracking")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .build()
    }

    private fun begin() {
        val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        ServiceCompat.startForeground(this, 1, notification("Starting…"), type)
        val app = HealthApp.app
        val prefs = runBlocking { app.prefs.current() }
        val now = System.currentTimeMillis()
        val session = SleepSession(id = newId(), startedAt = now, recordingFrom = now + prefs.sleepDelayMin * 60_000L)
        runBlocking { app.db.sleep().upsertSession(session) }
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HealthApp:sleep").apply { acquire(14 * 3_600_000L) }
        stopping = false
        com.akshar.healthapp.block.SleepBlock.start(this)
        SleepRecorder._state.value = SleepRecorder.State(
            SleepRecorder.Phase.WAITING, session.id, session.startedAt, session.recordingFrom,
        )
        worker = Thread({ run(session, prefs.sensitivity) }, "sleep-recorder").also { it.start() }
    }

    private fun end() {
        com.akshar.healthapp.block.SleepBlock.stop(this)
        stopping = true
        worker?.join(5_000)
        worker = null
        wakeLock?.let { if (it.isHeld) it.release() }
        SleepRecorder._state.value = SleepRecorder.State()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopping = true
        super.onDestroy()
    }

    private class Event(val startFrame: Long, var frames: Int = 0, var peak: Double = 0.0, var zcrSum: Double = 0.0, var quietFrames: Int = 0)

    @SuppressLint("MissingPermission")
    private fun run(session: SleepSession, sensitivity: Int) {
        val app = HealthApp.app
        val nm = getSystemService(android.app.NotificationManager::class.java)
        // Wait for the start delay so you're asleep before recording starts.
        var lastNote = 0L
        while (!stopping && System.currentTimeMillis() < session.recordingFrom) {
            if (System.currentTimeMillis() - lastNote > 30_000) {
                val mins = ((session.recordingFrom - System.currentTimeMillis()) / 60_000) + 1
                nm.notify(1, notification("Recording starts in $mins min"))
                lastNote = System.currentTimeMillis()
            }
            try { Thread.sleep(500) } catch (_: InterruptedException) { break }
        }
        if (stopping) { finish(session, StringBuilder(), 0, StringBuilder()); return }

        val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(minBuf, FRAME * 4))
        } catch (e: Exception) { null }
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
            nm.notify(1, notification("Couldn't use the microphone"))
            finish(session, StringBuilder(), 0, StringBuilder()); return
        }
        val recordStart = System.currentTimeMillis()
        SleepRecorder._state.value = SleepRecorder._state.value.copy(phase = SleepRecorder.Phase.RECORDING, recordingFrom = recordStart)
        nm.notify(1, notification("Listening for snoring"))

        val threshold = doubleArrayOf(14.0, 9.0, 6.0)[sensitivity.coerceIn(0, 2)]
        val frame = ShortArray(FRAME)
        val ring = ShortArray(RATE * 2) // last 2 seconds, for the start of each clip
        var ringPos = 0
        var frameNo = 0L
        var floor = Double.NaN
        var event: Event? = null
        val minuteEvents = ArrayList<Double>() // peaks of snore-like sounds this minute
        var lastSnoreFrame = -10_000L
        val timeline = StringBuilder()
        var snores = 0
        var clips = 0
        // clip being captured
        var clip: ShortArray? = null
        var clipLen = 0
        var clipStartTime = 0L
        var clipHadSnore = false
        var clipPeak = 0.0
        var clipEndFrame = -1L
        var lastClipFrame = -10_000L

        // Movement: the phone sits on the bed, so tossing and turning shows up as accelerometer wobble.
        val moves = StringBuilder()
        val sm = getSystemService(SensorManager::class.java)
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var wobbles = 0
        var last = Double.NaN
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val m = sqrt((e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]).toDouble())
                if (!last.isNaN() && Math.abs(m - last) > 0.12) wobbles++
                last = m
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (accel != null) sm!!.registerListener(listener, accel, SensorManager.SENSOR_DELAY_NORMAL)

        rec.startRecording()
        try {
            while (!stopping) {
                var read = 0
                while (read < FRAME && !stopping) {
                    val n = rec.read(frame, read, FRAME - read)
                    if (n <= 0) break
                    read += n
                }
                if (read < FRAME) { if (stopping) break else continue }

                var sum = 0.0
                var crossings = 0
                for (i in 0 until FRAME) {
                    val v = frame[i].toDouble()
                    sum += v * v
                    if (i > 0 && (frame[i] >= 0) != (frame[i - 1] >= 0)) crossings++
                }
                val db = 20 * log10(max(sqrt(sum / FRAME), 1.0) / 32768.0)
                val zcr = crossings.toDouble() / FRAME
                floor = when {
                    floor.isNaN() -> db
                    db < floor -> floor * 0.9 + db * 0.1
                    else -> floor + min(0.05, (db - floor) * 0.005)
                }
                val above = db - floor

                // keep a rolling copy of the last 2 seconds
                for (i in 0 until FRAME) { ring[ringPos] = frame[i]; ringPos = (ringPos + 1) % ring.size }

                // detect loud sounds and decide if they look like snores
                val ev = event
                if (ev == null) {
                    if (above > threshold) event = Event(frameNo, 1, above, zcr)
                } else {
                    ev.frames++; ev.zcrSum += zcr; ev.peak = max(ev.peak, above)
                    ev.quietFrames = if (above < threshold - 3) ev.quietFrames + 1 else 0
                    if (ev.quietFrames >= 2 || ev.frames > 60) {
                        val len = ev.frames - ev.quietFrames
                        val avgZcr = ev.zcrSum / ev.frames
                        if (len in 3..40 && avgZcr < 0.25) {
                            minuteEvents += ev.peak
                            snores++
                            lastSnoreFrame = frameNo
                            if (clip != null) { clipHadSnore = true; clipPeak = max(clipPeak, ev.peak) }
                        }
                        event = null
                    }
                }

                // capture a clip: 2 s before the sound, up to 10 s total, at most one a minute
                if (clip == null && event != null && event?.frames == 1 && clips < MAX_CLIPS && frameNo - lastClipFrame > 600) {
                    clip = ShortArray(RATE * 10)
                    for (i in ring.indices) clip[i] = ring[(ringPos + i) % ring.size]
                    clipLen = ring.size
                    clipStartTime = System.currentTimeMillis() - 2_000
                    clipHadSnore = false; clipPeak = 0.0
                    clipEndFrame = frameNo + 80
                    lastClipFrame = frameNo
                } else if (clip != null) {
                    val n = min(FRAME, clip.size - clipLen)
                    System.arraycopy(frame, 0, clip, clipLen, n)
                    clipLen += n
                    if (clipLen >= clip.size || frameNo >= clipEndFrame) {
                        if (clipHadSnore) {
                            val f = File(filesDir, "clips/${session.id}/${clipStartTime}.wav")
                            writeWav(f, clip, clipLen)
                            runBlocking {
                                app.db.sleep().insertClip(
                                    SnoreClip(sessionId = session.id, at = clipStartTime, durationMs = clipLen * 1000L / RATE, loudness = clipPeak, path = f.path)
                                )
                            }
                            clips++
                        }
                        clip = null
                    }
                }

                frameNo++
                if (frameNo % 600 == 0L) { // each minute
                    val snoring = minuteEvents.size >= 2 || (minuteEvents.size == 1 && frameNo - lastSnoreFrame < 200)
                    val level = if (!snoring) 0 else {
                        val m = minuteEvents.sorted()[minuteEvents.size / 2]
                        when { m < 12 -> 1; m < 20 -> 2; else -> 3 }
                    }
                    timeline.append(level)
                    val w = wobbles; wobbles = 0
                    moves.append(when { w >= 60 -> 3; w >= 15 -> 2; w >= 3 -> 1; else -> 0 })
                    minuteEvents.clear()
                    if (timeline.length % 5 == 0) saveProgress(session, recordStart, timeline, moves)
                }
                if (frameNo % 5 == 0L) {
                    SleepRecorder._state.value = SleepRecorder._state.value.copy(level = above.toFloat(), snores = snores)
                }
            }
        } finally {
            if (accel != null) sm?.unregisterListener(listener)
            try { rec.stop() } catch (_: Exception) {}
            rec.release()
        }
        finish(session.copy(recordingFrom = recordStart), timeline, snores, moves)
    }

    private fun counts(t: CharSequence) = Triple(t.count { it == '1' }, t.count { it == '2' }, t.count { it == '3' })

    private fun saveProgress(s: SleepSession, recordStart: Long, timeline: StringBuilder, moves: StringBuilder) {
        val (q, l, e) = counts(timeline)
        runBlocking {
            HealthApp.app.db.sleep().upsertSession(
                s.copy(recordingFrom = recordStart, timeline = timeline.toString(), quietMin = q, loudMin = l, epicMin = e,
                    score = SleepRecorder.score(timeline.toString()),
                    moves = moves.toString(), restless = SleepRecorder.restless(moves.toString()), updatedAt = System.currentTimeMillis())
            )
        }
    }

    private fun finish(s: SleepSession, timeline: StringBuilder, snores: Int, moves: StringBuilder) {
        val (q, l, e) = counts(timeline)
        val t = timeline.toString()
        runBlocking {
            HealthApp.app.db.sleep().upsertSession(
                s.copy(endedAt = System.currentTimeMillis(), timeline = t, quietMin = q, loudMin = l, epicMin = e,
                    score = SleepRecorder.score(t),
                    moves = moves.toString(), restless = SleepRecorder.restless(moves.toString()), updatedAt = System.currentTimeMillis())
            )
        }
    }

    private fun writeWav(f: File, data: ShortArray, len: Int) {
        f.parentFile?.mkdirs()
        val bytes = len * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + bytes); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1); putInt(RATE); putInt(RATE * 2); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(bytes)
        }
        val body = ByteBuffer.allocate(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until len) body.putShort(data[i])
        RandomAccessFile(f, "rw").use { it.setLength(0); it.write(header.array()); it.write(body.array()) }
    }
}
