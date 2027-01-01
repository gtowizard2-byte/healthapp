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
import com.akshar.healthapp.ui.HealthTheme

class MainActivity : ComponentActivity() {
    /** Screen to open when launched from a notification (e.g. the weigh-in reminder). */
    val startRoute = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        startRoute.value = intent?.getStringExtra("route")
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
    }
}
