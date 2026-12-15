package com.akshar.healthapp

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.akshar.healthapp.sync.CloudSync
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.akshar.healthapp.data.Prefs
import com.akshar.healthapp.ui.AppRoot

class MainActivity : ComponentActivity() {
    /** Screen to open when launched from a notification (e.g. the sleep recorder). */
    val startRoute = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        startRoute.value = intent?.getStringExtra("route")
        maybeAutoStart(intent)
        val app = application as HealthApp
        // While the app is on screen, pick up anything logged from chat every minute.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) { CloudSync.sync(); delay(60_000) }
            }
        }
        setContent {
            val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
            HealthTheme(prefs.theme) { AppRoot(app, startRoute) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("route")?.let { startRoute.value = it }
        maybeAutoStart(intent)
    }

    /**
     * For Samsung Modes and Routines: "When Sleep mode turns on -> Open app HealthApp". If that's enabled in sleep
     * settings and the app is opened at night with no destination, sleep tracking starts (android won't let it start from the background).
     */
    private fun maybeAutoStart(i: Intent?) {
        if (i?.hasExtra("route") == true) return
        val sp = getSharedPreferences("sleep_block", MODE_PRIVATE)
        if (!sp.getBoolean("auto_open", false)) return
        val hour = java.time.LocalTime.now().hour
        if (hour in 5..19) return
        if (com.akshar.healthapp.sleep.SleepRecorder.state.value.phase != com.akshar.healthapp.sleep.SleepRecorder.Phase.IDLE) return
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        com.akshar.healthapp.sleep.SleepRecorder.start(this)
        startRoute.value = "sleep"
    }
}

private val Brand = Color(0xFF0E7C66)

@Composable
fun HealthTheme(theme: Int, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val dark = when (theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val scheme = if (android.os.Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else {
        if (dark) darkColorScheme(primary = Brand) else lightColorScheme(primary = Brand)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
