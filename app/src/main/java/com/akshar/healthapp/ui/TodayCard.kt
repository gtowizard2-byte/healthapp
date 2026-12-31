package com.akshar.healthapp.ui

import android.Manifest
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.akshar.healthapp.HealthApp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class Slot(val time: LocalTime?, val label: String, val fromCalendar: Boolean)

/** Today's calendar events (read from the phone) plus the day's planned times (set from chat). */
@Composable
fun TodayCard(app: HealthApp) {
    val ctx = LocalContext.current
    val today = remember { LocalDate.now() }
    val plan by app.db.lists().plan(today.toString()).collectAsState(initial = emptyList())
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) }
    var events by remember { mutableStateOf(emptyList<Slot>()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

    LifecycleResumeEffect(granted) {
        if (granted) {
            // Re-read the calendar each time Home is shown.
            events = readEvents(ctx, today)
        }
        onPauseOrDispose {}
    }

    val fmt = DateTimeFormatter.ofPattern("HH:mm")
    val slots = (events + plan.map { Slot(runCatching { LocalTime.parse(it.time) }.getOrNull(), it.label, false) })
        .sortedWith(compareBy(nullsFirst()) { it.time })
    val nowT = LocalTime.now()
    val upcoming = slots.filter { it.time == null || !it.time.isBefore(nowT.minusMinutes(30)) }.take(4)

    StatCard(Modifier.height(TodayCardHeight * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f))) {
        Text("Today", style = MaterialTheme.typography.titleMedium)
        if (upcoming.isEmpty()) {
            Text(if (slots.isEmpty()) "Nothing planned yet. Tell Claude your lunch, gym and dinner times." else "All done for today.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        } else Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            upcoming.forEach { s ->
                Row(Modifier.fillMaxWidth()) {
                    Text(s.time?.format(fmt) ?: "All day", Modifier.width(56.dp), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary)
                    Text(s.label, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (!granted) TextButton(onClick = { ask.launch(Manifest.permission.READ_CALENDAR) }) { Text("Show my calendar here") }
    }
}

fun readEvents(ctx: android.content.Context, day: LocalDate): List<Slot> =
    runCatching {
        val zone = ZoneId.systemDefault()
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().appendPath(start.toString()).appendPath(end.toString()).build()
        val out = mutableListOf<Slot>()
        ctx.contentResolver.query(uri,
            arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY),
            null, null, CalendarContract.Instances.BEGIN)?.use { c ->
            while (c.moveToNext()) {
                val title = c.getString(0)?.takeIf { it.isNotBlank() } ?: continue
                val allDay = c.getInt(2) == 1
                val t = if (allDay) null else Instant.ofEpochMilli(c.getLong(1)).atZone(zone).toLocalTime()
                out += Slot(t, title, true)
            }
        }
        out
    }.getOrDefault(emptyList())

/** Today's calendar events and planned times, soonest first. Calendar is re-read each time the screen resumes. */
@Composable
fun todaySlots(app: HealthApp): List<Slot> {
    val ctx = LocalContext.current
    val today = remember { LocalDate.now() }
    val plan by app.db.lists().plan(today.toString()).collectAsState(initial = emptyList())
    var events by remember { mutableStateOf(emptyList<Slot>()) }
    LifecycleResumeEffect(Unit) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) events = readEvents(ctx, today)
        onPauseOrDispose {}
    }
    return (events + plan.map { Slot(runCatching { LocalTime.parse(it.time) }.getOrNull(), it.label, false) })
        .sortedWith(compareBy(nullsFirst()) { it.time })
}
