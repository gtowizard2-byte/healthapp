package com.akshar.healthapp.ui

import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Switch
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.akshar.healthapp.BuildConfig
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.Updater
import com.akshar.healthapp.data.Export
import com.akshar.healthapp.data.Prefs
import com.akshar.healthapp.sync.CloudSync
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(app: HealthApp, nav: NavHostController, section: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val p by app.prefs.prefs.collectAsState(initial = Prefs())
    val update by Updater.state.collectAsState()
    var editing by remember { mutableStateOf<Pair<String, (Prefs) -> Int>?>(null) }
    var editSetter by remember { mutableStateOf<((Prefs, Int) -> Prefs)?>(null) }
    var editingTags by remember { mutableStateOf(false) }
    fun set(change: (Prefs) -> Prefs) = scope.launch { app.prefs.update(change) }
    fun number(label: String, get: (Prefs) -> Int, put: (Prefs, Int) -> Prefs) { editing = label to get; editSetter = put }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try { ctx.contentResolver.openOutputStream(uri)?.use { it.write(Export.build(app.db).toByteArray()) }; true } catch (e: Exception) { false }
            }
            snack.showSnackbar(if (ok) "Data exported" else "Export failed")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(SETTINGS_TITLES[section] ?: "Settings") },
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (section == "app") {
            // Updates
            StatCard {
                Text("App updates", style = MaterialTheme.typography.titleMedium)
                Text("You have version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)
                Gap()
                when (val u = update) {
                    is Updater.State.Available -> {
                        Text("Version ${u.release.versionName} is available.")
                        if (u.release.notes.isNotBlank()) Text(u.release.notes, style = MaterialTheme.typography.bodySmall)
                        Gap()
                        if (!Updater.canInstall(ctx)) {
                            Text("First, allow HealthApp to install updates. Turn on \"Allow from this source\", then come back.",
                                style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { Updater.openInstallPermission(ctx) }) { Text("Allow updates") }
                        }
                        Button(enabled = Updater.canInstall(ctx), onClick = { scope.launch { Updater.install(ctx, u.release) } }) { Text("Download and install") }
                    }
                    is Updater.State.Downloading -> {
                        Text("Downloading… ${u.percent}%")
                        LinearProgressIndicator(progress = { u.percent / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                    Updater.State.Installing -> Text("Installing. Confirm on the screen that appears.")
                    Updater.State.Checking -> Text("Checking…")
                    Updater.State.UpToDate -> { Text("You're up to date."); TextButton(onClick = { scope.launch { Updater.check() } }) { Text("Check again") } }
                    is Updater.State.Failed -> { Text(u.message, color = MaterialTheme.colorScheme.error); TextButton(onClick = { scope.launch { Updater.check() } }) { Text("Try again") } }
                    Updater.State.Idle -> TextButton(onClick = { scope.launch { Updater.check() } }) { Text("Check for updates") }
                }
            }

            CloudSyncCard()

            }

            if (section == "food") {
            // Goals
            StatCard {
                Text("Daily targets", style = MaterialTheme.typography.titleMedium)
                SettingRow("Calories", "${fmt(p.kcalTarget.toLong())} kcal") { number("Calories (kcal)", { it.kcalTarget }) { x, v -> x.copy(kcalTarget = v) } }
                SettingRow("Protein", "${p.proteinTarget} g") { number("Protein (g)", { it.proteinTarget }) { x, v -> x.copy(proteinTarget = v) } }
                SettingRow("Carbs", "${p.carbsTarget} g") { number("Carbs (g)", { it.carbsTarget }) { x, v -> x.copy(carbsTarget = v) } }
                SettingRow("Fat", "${p.fatTarget} g") { number("Fat (g)", { it.fatTarget }) { x, v -> x.copy(fatTarget = v) } }
                val macroKcal = p.proteinTarget * 4 + p.carbsTarget * 4 + p.fatTarget * 9
                Text("Your macros add up to ${fmt(macroKcal.toLong())} kcal.", style = MaterialTheme.typography.bodySmall)
            }

            }

            if (section == "gym") {
            // Gym
            StatCard {
                Text("Gym", style = MaterialTheme.typography.titleMedium)
                Text("Weight unit")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(!p.useLb, { set { it.copy(useLb = false) } }, { Text("kg") })
                    FilterChip(p.useLb, { set { it.copy(useLb = true) } }, { Text("lb") })
                }
                Gap()
                Text("Rest timer")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(60, 90, 120, 180, 240).forEach { s ->
                        FilterChip(p.restSeconds == s, { set { it.copy(restSeconds = s) } }, { Text(if (s < 120) "${s}s" else "${s / 60} min") })
                    }
                }
                Gap()
                Text("Weekly targets", style = MaterialTheme.typography.titleSmall)
                SettingRow("Gym days a week", "${p.gymDaysTarget}") { number("Gym days a week", { it.gymDaysTarget }) { x, v -> x.copy(gymDaysTarget = v) } }
                SettingRow("Swim & sauna days a week", "${p.extraDaysTarget}") { number("Swim & sauna days", { it.extraDaysTarget }) { x, v -> x.copy(extraDaysTarget = v) } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Buzz when rest is over", Modifier.weight(1f))
                    Switch(p.restBuzz, { v -> set { it.copy(restBuzz = v) } })
                }
            }

            }

            if (section == "sleep") {
            // Sleep
            StatCard {
                Text("Sleep", style = MaterialTheme.typography.titleMedium)
                Text("Start listening after")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 10, 20, 30, 45, 60).forEach { m ->
                        FilterChip(p.sleepDelayMin == m, { set { it.copy(sleepDelayMin = m) } }, { Text(if (m == 0) "No delay" else "$m min") })
                    }
                }
                Gap()
                Text("Snore sensitivity")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SENSITIVITY.forEachIndexed { i, s -> FilterChip(p.sensitivity == i, { set { it.copy(sensitivity = i) } }, { Text(s) }) }
                }
                Text("Use High if quiet snoring is missed, Low if other noises (fan, partner) get counted.", style = MaterialTheme.typography.bodySmall)
                Gap()
                Text("Keep snore clips for")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7, 30, 90, 0).forEach { d ->
                        FilterChip(p.keepClipsDays == d, { set { it.copy(keepClipsDays = d) }; scope.launch { app.cleanOldClips() } },
                            { Text(if (d == 0) "Forever" else "$d days") })
                    }
                }
                Gap()
                SettingRow("Night tags", p.sleepTags.split(",").size.toString() + " tags") { editingTags = true }
                Gap()
                val pm = ctx.getSystemService(PowerManager::class.java)
                if (!pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
                    Text("Your phone may stop sleep tracking overnight to save battery. Allow HealthApp to run in the background:",
                        style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = {
                        ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                    }) { Text("Allow background running") }
                } else Text("Background running is allowed, so tracking won't be stopped overnight.", style = MaterialTheme.typography.bodySmall)
            }

            }

            if (section == "app") {
            // Appearance
            StatCard {
                Text("Appearance", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Match phone", "Light", "Dark").forEachIndexed { i, s -> FilterChip(p.theme == i, { set { it.copy(theme = i) } }, { Text(s) }) }
                }
            }

            }

            if (section == "app") {
            // Data
            StatCard {
                Text("Your data", style = MaterialTheme.typography.titleMedium)
                Text("Everything is stored only on this phone. Export a copy to keep a backup.", style = MaterialTheme.typography.bodySmall)
                Gap()
                OutlinedButton(onClick = { exporter.launch("healthapp-${LocalDate.now()}.json") }) { Text("Export data") }
                Gap()
                Text("Food data from Open Food Facts (openfoodfacts.org).", style = MaterialTheme.typography.bodySmall)
            }
            }

            if (section == "steps") {
                StatCard {
                    Text("Steps", style = MaterialTheme.typography.titleMedium)
                    SettingRow("Daily step goal", fmt(p.stepGoal.toLong())) { number("Step goal", { it.stepGoal }) { x, v -> x.copy(stepGoal = v) } }
                    Text("Steps come from Health Connect, which your phone fills in by itself.", style = MaterialTheme.typography.bodySmall)
                }
            }

            if (section == "meditate") {
                StatCard {
                    Text("Timer", style = MaterialTheme.typography.titleMedium)
                    Text("Default length")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 10, 15, 20, 30).forEach { m -> FilterChip(p.medMinutes == m, { set { it.copy(medMinutes = m) } }, { Text("$m min") }) }
                    }
                    Gap()
                    Text("Interval bell")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 2, 5, 10).forEach { m -> FilterChip(p.medInterval == m, { set { it.copy(medInterval = m) } }, { Text(if (m == 0) "Off" else "Every $m min") }) }
                    }
                    Gap()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Bell when you start", Modifier.weight(1f))
                        Switch(p.medStartBell, { v -> set { it.copy(medStartBell = v) } })
                    }
                    Text("A bell always rings three times at the end.", style = MaterialTheme.typography.bodySmall)
                }
                StatCard {
                    Text("Goal", style = MaterialTheme.typography.titleMedium)
                    SettingRow("Minutes a day", "${p.medGoal} min") { number("Minutes a day", { it.medGoal }) { x, v -> x.copy(medGoal = v) } }
                }
            }
        }
    }

    editing?.let { (label, get) ->
        var v by remember(label) { mutableStateOf(get(p).toString()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(label) },
            text = { NumberField(label, v, { v = it }) },
            confirmButton = {
                TextButton(onClick = {
                    val n = v.toIntOrNull()?.takeIf { it > 0 } ?: return@TextButton
                    val put = editSetter
                    if (put != null) set { put(it, n) }
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }

    if (editingTags) {
        var t by remember { mutableStateOf(p.sleepTags.replace(",", ", ")) }
        AlertDialog(
            onDismissRequest = { editingTags = false },
            title = { Text("Night tags") },
            text = {
                Column {
                    Text("Things that might affect your snoring, separated by commas.", style = MaterialTheme.typography.bodySmall)
                    Gap()
                    OutlinedTextField(t, { t = it }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = t.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(",")
                    set { it.copy(sleepTags = clean) }; editingTags = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingTags = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SettingRow(label: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        TextButton(onClick = onClick) { Text(value) }
    }
}

val SETTINGS_TITLES = mapOf(
    "app" to "App settings", "food" to "Food settings", "gym" to "Gym settings",
    "sleep" to "Sleep settings", "steps" to "Step settings", "meditate" to "Meditation settings",
)

@Composable
private fun CloudSyncCard() {
    val scope = rememberCoroutineScope()
    val st by CloudSync.state.collectAsState()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    StatCard {
        Text("Cloud sync", style = MaterialTheme.typography.titleMedium)
        if (!st.signedIn) {
            Text("Sign in so meals and workouts you log by chatting with Claude appear here. Your data stays private to your account.",
                style = MaterialTheme.typography.bodySmall)
            Gap()
            OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(password, { password = it }, label = { Text("Password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
            message?.let { Gap(4); Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val ready = !busy && email.contains("@") && password.length >= 6
                Button(enabled = ready, onClick = {
                    busy = true; message = null
                    scope.launch { message = CloudSync.signIn(email, password); busy = false }
                }) { Text("Sign in") }
                OutlinedButton(enabled = ready, onClick = {
                    busy = true; message = null
                    scope.launch { message = CloudSync.signUp(email, password); busy = false }
                }) { Text("Create account") }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (password.isNotEmpty() && password.length < 6) Text("Password needs at least 6 characters.", style = MaterialTheme.typography.bodySmall)
        } else {
            Text("Signed in as ${st.email}", style = MaterialTheme.typography.bodySmall)
            Gap(4)
            when {
                st.syncing -> Text("Syncing…", color = MaterialTheme.colorScheme.primary)
                st.error != null -> Text("Sync problem: ${st.error}", color = MaterialTheme.colorScheme.error)
                st.lastSync > 0 -> Text("✓ Synced ${ago(st.lastSync)}", color = MaterialTheme.colorScheme.primary)
                else -> Text("Not synced yet")
            }
            Text("Syncs when you open the app, after every change, and every 15 minutes in the background.",
                style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(enabled = !st.syncing, onClick = { scope.launch { CloudSync.sync() } }) { Text("Sync now") }
                HGap()
                TextButton(onClick = { CloudSync.signOut() }) { Text("Sign out") }
            }
        }
    }
}

private fun ago(t: Long): String {
    val m = (System.currentTimeMillis() - t) / 60_000
    return when {
        m < 1 -> "just now"
        m == 1L -> "1 minute ago"
        m < 60 -> "$m minutes ago"
        else -> "at ${clock(t)}"
    }
}
