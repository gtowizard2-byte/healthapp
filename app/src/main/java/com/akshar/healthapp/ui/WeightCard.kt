package com.akshar.healthapp.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.data.Prefs
import com.akshar.healthapp.data.WeightEntry
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Weight trend, a quick log box, and a nudge when it's been a week. */
@Composable
fun WeightCard(app: HealthApp) {
    val scope = rememberCoroutineScope()
    val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
    val all by app.db.lists().weights().collectAsState(initial = emptyList())
    var text by remember { mutableStateOf("") }
    val lb = prefs.useLb
    val last = all.lastOrNull()
    val daysSince = last?.let { java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(it.date), LocalDate.now()) }

    StatCard {
        Text("Weight", style = MaterialTheme.typography.titleMedium)
        Gap(6)
        if (last != null) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(showWeight(last.kg, lb), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                HGap(4); Text(unit(lb), Modifier.padding(bottom = 4.dp))
                val first = all.first()
                if (all.size > 1) {
                    val d = last.kg - first.kg
                    Text("  ${if (d >= 0) "+" else ""}${showWeight(Math.abs(d), lb).let { if (d < 0) "-$it" else it.removePrefix("-") }} ${unit(lb)} since ${day(LocalDate.parse(first.date))}",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            Gap()
            LineChart(all.takeLast(30).map { if (lb) it.kg * 2.20462 else it.kg })
            Gap()
        }
        if (daysSince == null || daysSince >= 7) {
            Text(if (daysSince == null) "No weight logged yet." else "It's been $daysSince days since your last weigh-in.",
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
            Gap(4)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberField("Weight (${unit(lb)})", text, { text = it }, Modifier.weight(1f), decimal = true)
            HGap()
            Button(enabled = text.toDoubleOrNull() != null, onClick = {
                val v = text.toDouble()
                scope.launch {
                    val today = LocalDate.now().toString()
                    val existing = app.db.lists().weights().let { all.lastOrNull { it.date == today } }
                    app.db.lists().upsertWeight((existing ?: WeightEntry(date = today, kg = 0.0)).copy(kg = toKg(v, lb), updatedAt = System.currentTimeMillis()))
                    text = ""
                }
            }) { Text("Log") }
        }
    }
}

/** Weight page, opened from its Home tile and from the weekly weigh-in reminder. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun WeightScreen(app: HealthApp, nav: androidx.navigation.NavHostController) {
    androidx.compose.material3.Scaffold(topBar = {
        androidx.compose.material3.TopAppBar(title = { Text("Weight") })
    }) { pad ->
        PagedColumn(Modifier.padding(pad).padding(horizontal = 16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            WeightCard(app)
            Gap()
        }
    }
}
