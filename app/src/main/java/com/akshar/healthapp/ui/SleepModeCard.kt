package com.akshar.healthapp.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.akshar.healthapp.block.SleepBlock
import com.akshar.healthapp.block.SleepBlock.autoStartOnOpen

private data class AppEntry(val pkg: String, val label: String)

@Composable
fun SleepModeCard() {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(SleepBlock.serviceEnabled(ctx)) }
    var apps by remember { mutableStateOf(SleepBlock.apps(ctx)) }
    var auto by remember { mutableStateOf(ctx.autoStartOnOpen) }
    var picking by remember { mutableStateOf(false) }
    var showSteps by remember { mutableStateOf(false) }
    var active by remember { mutableStateOf(SleepBlock.active(ctx)) }
    LifecycleResumeEffect(Unit) {
        enabled = SleepBlock.serviceEnabled(ctx); apps = SleepBlock.apps(ctx); active = SleepBlock.active(ctx)
        onPauseOrDispose {}
    }

    StatCard {
        Text("Sleep mode", style = MaterialTheme.typography.titleMedium)
        Gap(4)
        Text("Tip: leave the phone across the room, face down, in airplane mode. Tracking still works, and you won't be tempted to scroll.",
            style = MaterialTheme.typography.bodyMedium)
        Gap()
        Text("Block apps while you sleep", style = MaterialTheme.typography.titleSmall)
        Text(when {
            !enabled -> "Starting sleep mode can also block apps like YouTube and Instagram until an hour after you wake up. One-time setup needed."
            apps.isEmpty() -> "Allowed. Now pick which apps to block."
            active -> "Blocking is on for ${apps.size} app${if (apps.size == 1) "" else "s"}."
            else -> "Ready: ${apps.size} app${if (apps.size == 1) "" else "s"} will be blocked when you start sleep mode."
        }, style = MaterialTheme.typography.bodySmall)
        Gap(6)
        if (!enabled) {
            Button(onClick = { showSteps = true }, modifier = Modifier.fillMaxWidth()) { Text("Set up app blocking") }
        } else {
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) { Text("Choose apps to block") }
            if (active) TextButton(onClick = { SleepBlock.clear(ctx); active = false }) { Text("Turn blocking off now") }
        }
        Gap()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Start when Samsung Sleep mode opens HealthApp", style = MaterialTheme.typography.titleSmall)
                Text("Samsung won't let apps see Sleep mode directly. Instead: Settings > Modes and Routines > Routines > add one: If Sleep mode is on, Then Open app > HealthApp. With this on, opening HealthApp between 8 pm and 5 am starts tracking.",
                    style = MaterialTheme.typography.bodySmall)
            }
            Switch(auto, { auto = it; ctx.autoStartOnOpen = it })
        }
    }

    if (showSteps) AlertDialog(onDismissRequest = { showSteps = false }, title = { Text("Allow app blocking") },
        text = {
            Text("1. Tap Open settings below, then find HealthApp (under Installed apps) and switch it on.\n\n" +
                "2. If it's greyed out or says \"Restricted setting\": go back, tap Open app info, tap the ⋮ menu at the top right, choose Allow restricted settings, then repeat step 1.\n\n" +
                "HealthApp only notices which app opens. It doesn't read your screen.")
        },
        confirmButton = { TextButton(onClick = { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); showSteps = false }) { Text("Open settings") } },
        dismissButton = {
            Row {
                TextButton(onClick = { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { Text("Open app info") }
                TextButton(onClick = { showSteps = false }) { Text("Close") }
            }
        })

    if (picking) {
        val pm = ctx.packageManager
        val all = remember {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
                .filter { it.pkg != ctx.packageName }.distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
        }
        var chosen by remember {
            mutableStateOf(
                if (SleepBlock.apps(ctx).isNotEmpty()) SleepBlock.apps(ctx)
                else all.filter { it.pkg == "com.google.android.youtube" || it.pkg == "com.instagram.android" }.map { it.pkg }.toSet()
            )
        }
        AlertDialog(onDismissRequest = { picking = false }, title = { Text("Apps to block") },
            text = {
                LazyColumn(Modifier.height(380.dp)) {
                    items(all, key = { it.pkg }) { a ->
                        Row(Modifier.fillMaxWidth().clickable { chosen = if (a.pkg in chosen) chosen - a.pkg else chosen + a.pkg }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(a.pkg in chosen, { chosen = if (it) chosen + a.pkg else chosen - a.pkg })
                            Text(a.label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { SleepBlock.setApps(ctx, chosen); apps = chosen; picking = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } })
    }
}
