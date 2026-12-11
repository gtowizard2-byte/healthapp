package com.akshar.healthapp.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.navigation.NavHostController
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.StepsState
import com.akshar.healthapp.data.Prefs
import kotlinx.coroutines.launch
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepsScreen(app: HealthApp, nav: NavHostController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by app.steps.state.collectAsState()
    val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        scope.launch { app.steps.refresh() }
    }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Steps") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = {
                IconButton(onClick = { scope.launch { app.steps.refresh() } }) { Icon(Icons.Filled.Refresh, "Refresh") }
                IconButton(onClick = { nav.navigate("settings/steps") }) { Icon(Icons.Filled.Settings, "Step settings") }
            },
        )
    }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (val s = state) {
                StepsState.Loading -> Text("Loading…")
                StepsState.Unavailable -> Text("Health Connect isn't available on this phone.")
                StepsState.NeedsUpdate -> {
                    Text("Health Connect needs an update before steps can be read.")
                    Button(onClick = {
                        val uri = Uri.parse("market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding")
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.android.vending"))
                    }) { Text("Update Health Connect") }
                }
                StepsState.NeedsPermission -> {
                    Text("Allow HealthApp to read your steps. Your phone counts them, no watch needed.")
                    Button(onClick = { launcher.launch(app.steps.permissions) }) { Text("Allow step access") }
                }
                is StepsState.Error -> Text("Couldn't read steps: ${s.message}")
                is StepsState.Ready -> {
                    StatCard {
                        Text(fmt(s.today), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                        Gap()
                        Progress(s.today.toDouble(), prefs.stepGoal.toDouble())
                        Gap()
                        val left = prefs.stepGoal - s.today
                        Text(if (left > 0) "${fmt(left)} to go to your goal of ${fmt(prefs.stepGoal.toLong())}" else "Goal reached!")
                        Gap()
                        Text(
                            s.latest?.let { "Counted up to ${clock(it.endTime)} by ${it.source}. Checked ${clock(s.checkedAt)}." }
                                ?: "No steps recorded yet today. Checked ${clock(s.checkedAt)}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val streak = s.month.reversed().let { days ->
                        // today counts if goal met; otherwise start counting from yesterday
                        val list = if (days.first().steps >= prefs.stepGoal) days else days.drop(1)
                        list.takeWhile { it.steps >= prefs.stepGoal }.size
                    }
                    StatCard {
                        Text("This week", style = MaterialTheme.typography.titleMedium)
                        Gap()
                        Bars(s.week.map { it.steps.toDouble() },
                            s.week.map { it.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()) },
                            goal = prefs.stepGoal.toDouble())
                        Gap()
                        Text("7-day average: ${fmt(s.week.map { it.steps }.average())}", style = MaterialTheme.typography.bodySmall)
                        Text("Goal streak: $streak day${if (streak == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall)
                    }
                    StatCard {
                        Text("Last 30 days", style = MaterialTheme.typography.titleMedium)
                        Gap()
                        Bars(s.month.map { it.steps.toDouble() }, emptyList(), goal = prefs.stepGoal.toDouble(), height = 100)
                        Gap()
                        Text("30-day average: ${fmt(s.month.map { it.steps }.average())} · goal met on ${s.month.count { it.steps >= prefs.stepGoal }} days",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        "Your phone saves steps to Health Connect in batches, so the number can lag your walking by a few minutes. " +
                            "If it's often far behind, open Samsung Health once: it syncs steps when it opens.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
