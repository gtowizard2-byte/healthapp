package com.akshar.healthapp.ui

import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.navigation.NavHostController
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.StepsState
import com.akshar.healthapp.Updater
import com.akshar.healthapp.data.DayTotals
import com.akshar.healthapp.data.Prefs
import com.akshar.healthapp.sleep.SleepRecorder
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

val TodayCardHeight = 150.dp
private val LocalTileLong = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> { {} }
private fun tileName(id: String) = id.replaceFirstChar { it.uppercase() }
private val ALL_TILES = listOf("today", "steps", "food", "gym", "sleep", "meditate", "summary")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(app: HealthApp, nav: NavHostController) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
    val steps by app.steps.state.collectAsState()
    val today = remember { LocalDate.now().toString() }
    val totals by app.db.food().totals(today).collectAsState(initial = DayTotals(0.0, 0.0, 0.0, 0.0))
    val lastNight by app.db.sleep().lastSession().collectAsState(initial = null)
    val active by app.db.gym().activeWorkout().collectAsState(initial = null)
    val history by app.db.gym().history(1).collectAsState(initial = emptyList())
    val weekStart = remember { LocalDate.now().minusDays(6).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }
    val weekWorkouts by app.db.gym().workoutDays(weekStart).collectAsState(initial = emptyList())
    val rec by SleepRecorder.state.collectAsState()
    val update by Updater.state.collectAsState()
    val meditations by app.db.meditation().all().collectAsState(initial = emptyList())
    val extras by app.db.extras().all().collectAsState(initial = emptyList())
    val todaySlots = todaySlots(app)

    // Tile order, saved in settings. Unknown or missing tiles are fixed up so new ones always appear.
    val order = remember { mutableStateListOf<String>() }
    LaunchedEffect(prefs.homeOrder) {
        val saved = prefs.homeOrder.split(",").filter { it in ALL_TILES }.distinct()
        val missing = ALL_TILES.filter { it !in saved }
        order.clear(); order.addAll(missing.filter { it == "today" } + saved + missing.filter { it != "today" })
    }
    var moving by remember { mutableStateOf<String?>(null) }
    var pageIds by remember { mutableStateOf<List<List<String>>>(emptyList()) }

    val greeting = when (LocalTime.now().hour) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; else -> "Good evening" }
    fun save() { val s = order.joinToString(","); scope.launch { app.prefs.update { it.copy(homeOrder = s) } } }

    Scaffold(topBar = {
        TopAppBar(
            title = {
                Column {
                    Text(greeting)
                    Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM")), style = MaterialTheme.typography.bodySmall)
                }
            },
            actions = { IconButton(onClick = { nav.navigate("settings/app") }) { Icon(Icons.Filled.Settings, "App settings") } },
        )
    }) { pad ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            val gap = 12.dp
            val cell = (maxWidth - gap) / 2
            val banner = if (update is Updater.State.Available) 60.dp else 0.dp
            val fs = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val tileH = maxOf(cell * 0.85f, 150.dp * fs)
                        // Pack tile rows onto pages by height. The first page also holds the Today card (and the update notice).
            val pagesOfRows = mutableListOf<MutableList<List<String>>>()
            run {
                val allRows = order.chunked(2)
                var used = 0.dp
                var budget = maxHeight - banner
                pagesOfRows.add(mutableListOf())
                allRows.forEach { r ->
                    if (pagesOfRows.last().isNotEmpty() && used + tileH > budget) { pagesOfRows.add(mutableListOf()); used = 0.dp; budget = maxHeight }
                    pagesOfRows.last().add(r)
                    used += tileH + gap
                }
            }
            val pageCount = pagesOfRows.size
            SideEffect { pageIds = pagesOfRows.map { rows -> rows.flatten() } }
            val me = remember { Any() }
            androidx.compose.runtime.DisposableEffect(Unit) { PageNav.claim(me); onDispose { PageNav.release(me) } }
            SideEffect { PageNav.publish(me, pageCount) }
            val page = PageNav.page.coerceIn(0, pageCount - 1)
            var drag by remember { mutableStateOf(0f) }

            Column(
                Modifier.fillMaxSize().pointerInput(pageCount) {
                    detectHorizontalDragGestures(
                        onDragStart = { drag = 0f },
                        onDragEnd = { if (drag < -90) PageNav.swipe(1) else if (drag > 90) PageNav.swipe(-1) },
                        onHorizontalDrag = { _, dx -> drag += dx },
                    )
                },
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (page == 0) {
                    if (update is Updater.State.Available) {
                        Card(onClick = { nav.navigate("settings/app") }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            modifier = Modifier.height(48.dp)) {
                            Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.SystemUpdate, null); HGap(10)
                                Text("Version ${(update as Updater.State.Available).release.versionName} is ready. Tap to update.", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                val rowsOfTiles = pagesOfRows[page]
                rowsOfTiles.forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        pair.forEach { id ->
                            Box(Modifier.width(cell).height(tileH)) {
                              androidx.compose.runtime.CompositionLocalProvider(LocalTileLong provides { haptics.performHapticFeedback(HapticFeedbackType.LongPress); moving = id }) {
                                when (id) {
                                    "today" -> {
                                        val nowT = LocalTime.now().minusMinutes(30)
                                        val next = todaySlots.firstOrNull { it.time == null || !it.time.isBefore(nowT) }
                                        Square(Icons.Filled.CalendarToday, "Today", { nav.navigate("schedule") },
                                            value = next?.time?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: if (next != null) "All day" else "–",
                                            caption = when {
                                                next != null -> next.label
                                                todaySlots.isEmpty() -> "Nothing planned"
                                                else -> "All done today"
                                            })
                                    }
                                    "steps" -> {
                                        val s = steps
                                        Square(Icons.AutoMirrored.Filled.DirectionsWalk, "Steps", { nav.navigate("steps") },
                                            value = if (s is StepsState.Ready) fmt(s.today) else "–",
                                            caption = when (s) {
                                                is StepsState.Ready -> "of ${fmt(prefs.stepGoal.toLong())}"
                                                StepsState.NeedsPermission -> "Tap to allow"
                                                StepsState.Loading -> "Loading…"
                                                else -> "Not available"
                                            },
                                            progress = if (s is StepsState.Ready) s.today.toDouble() / prefs.stepGoal else null)
                                    }
                                    "food" -> {
                                        val eaten = totals.kcal ?: 0.0
                                        val left = prefs.kcalTarget - eaten
                                        Square(Icons.Filled.Restaurant, "Food", { nav.goTab("food") },
                                            value = fmt(eaten), unit = "kcal",
                                            caption = if (left >= 0) "${fmt(left)} left" else "${fmt(-left)} over",
                                            progress = eaten / prefs.kcalTarget)
                                    }
                                    "gym" -> {
                                        val a = active
                                        val last = history.firstOrNull()
                                        Square(Icons.Filled.FitnessCenter, "Gym", { if (a != null) nav.navigate("workout") else nav.goTab("gym") },
                                            value = "${weekWorkouts.count { it >= weekStartMillis() }}", unit = "this week",
                                            caption = when {
                                                a != null -> "In progress: tap"
                                                last != null -> "Last: ${day(last.startedAt)}"
                                                else -> "Tap to start"
                                            })
                                    }
                                    "sleep" -> {
                                        val n = lastNight
                                        Square(Icons.Filled.Bedtime, "Sleep", { n?.let { nav.navigate("night/${it.id}") } ?: nav.goTab("sleep") },
                                            value = when { rec.phase != SleepRecorder.Phase.IDLE -> "On"; n != null -> "${n.score}"; else -> "–" },
                                            unit = if (rec.phase == SleepRecorder.Phase.IDLE && n != null) "score" else "",
                                            caption = when {
                                                rec.phase != SleepRecorder.Phase.IDLE -> "Tracking now"
                                                n != null -> duration((n.endedAt ?: n.startedAt) - n.startedAt) + " in bed"
                                                else -> "Track tonight"
                                            })
                                    }
                                    "summary" -> {
                                        val ws = weekStartMillis()
                                        val wk = weekWorkouts.count { it >= ws }
                                        val ex = extras.count { it.at >= ws }
                                        Square(Icons.Filled.Insights, "Summary", { nav.navigate("summary") },
                                            value = "$wk + $ex", unit = "visits",
                                            caption = "Week, month, year")
                                    }
                                    "meditate" -> {
                                        val m = minutesOn(meditations, LocalDate.now())
                                        val st = meditationStreak(meditations)
                                        Square(Icons.Filled.SelfImprovement, "Meditate", { nav.goTab("meditate") },
                                            value = "$m", unit = "min",
                                            caption = if (st > 0) "$st day streak" else "Goal ${prefs.medGoal} min",
                                            progress = m.toDouble() / prefs.medGoal)
                                    }
                                }
                              }
                            }
                        }
                    }
                }
            }
        }
    }

    moving?.let { id ->
        val idx = order.indexOf(id)
        AlertDialog(
            onDismissRequest = { moving = null },
            title = { Text("Move ${tileName(id)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Tiles move between pages and around a page.", style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(enabled = idx > 0, onClick = { order.removeAt(idx); order.add(idx - 1, id); save(); moving = null }) { Text("Earlier") }
                        TextButton(enabled = idx < order.lastIndex, onClick = { order.removeAt(idx); order.add(idx + 1, id); save(); moving = null }) { Text("Later") }
                    }
                    val total = pageIds.size
                    Text("Send to page", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (p in 0 until total) {
                            val start = pageIds.take(p).sumOf { it.size }
                            TextButton(onClick = {
                                order.removeAt(idx)
                                order.add(start.coerceAtMost(order.size), id)
                                save(); moving = null
                            }) { Text("${p + 1}") }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { moving = null }) { Text("Close") } },
        )
    }
}

/** Guess which meal you're logging from the time of day. */
fun mealNow(): Int = when (LocalTime.now().hour) { in 4..10 -> 0; in 11..15 -> 1; in 16..21 -> 2; else -> 3 }

@Composable
private fun Square(
    icon: ImageVector, title: String, onClick: () -> Unit,
    value: String, unit: String = "", caption: String, progress: Double? = null,
) {
    val onLong = LocalTileLong.current
    val accent = when (title) { "Steps" -> Accent.steps; "Today" -> Accent.today; "Food" -> Accent.food; "Gym" -> Accent.gym; "Sleep" -> Accent.sleep; "Meditate" -> Accent.meditate; else -> Accent.today }
    Card(modifier = Modifier.fillMaxSize().combinedClickable(onClick = onClick, onLongClick = onLong)) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).background(accent.copy(alpha = 0.18f), androidx.compose.foundation.shape.RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
                }
                HGap(8)
                Text(title, style = MaterialTheme.typography.titleSmall)
            }
            Column {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (unit.isNotEmpty()) {
                        HGap(4)
                        Text(unit, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 5.dp), maxLines = 1)
                    }
                }
                Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (progress != null) Progress(progress.coerceAtLeast(0.0), 1.0, accent) else Spacer(Modifier.height(8.dp))
        }
    }
}
