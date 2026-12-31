package com.akshar.healthapp.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation.NavHostController
import com.akshar.healthapp.HealthApp
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Full-day schedule: today's calendar events plus planned times, opened from the Home "Today" tile. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(app: HealthApp, nav: NavHostController) {
    val ctx = LocalContext.current
    val today = remember { LocalDate.now() }
    val plan by app.db.lists().plan(today.toString()).collectAsState(initial = emptyList())
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) }
    var events by remember { mutableStateOf(emptyList<Slot>()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

    LifecycleResumeEffect(granted) {
        if (granted) events = readEvents(ctx, today)
        onPauseOrDispose {}
    }

    val fmt = DateTimeFormatter.ofPattern("HH:mm")
    val slots = (events + plan.map { Slot(runCatching { LocalTime.parse(it.time) }.getOrNull(), it.label, false) })
        .sortedWith(compareBy(nullsFirst()) { it.time })

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Today") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { pad ->
        PagedList(Modifier.padding(pad).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (slots.isEmpty()) item { EmptyNote("Nothing planned today. Tell Claude your lunch, gym and dinner times.") }
            items(slots) { s ->
                StatCard(tight = true) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(s.time?.format(fmt) ?: "All day", Modifier.width(56.dp), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary)
                        Text(s.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        if (s.fromCalendar) Icon(Icons.Filled.CalendarMonth, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (!granted) item {
                OutlinedButton(onClick = { ask.launch(Manifest.permission.READ_CALENDAR) }) { Text("Show my calendar here") }
            }
        }
    }
}
