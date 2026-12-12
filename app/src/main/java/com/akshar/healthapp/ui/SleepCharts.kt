package com.akshar.healthapp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.akshar.healthapp.data.SleepSession
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Minutes after 18:00 (so a night that crosses midnight stays in one piece). */
private fun offset(t: Long): Int {
    val z = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault())
    return ((z.hour * 60 + z.minute - 18 * 60) % 1440 + 1440) % 1440
}

private fun hm(offsetMin: Int): String {
    val m = (offsetMin + 18 * 60) % 1440
    return "%02d:%02d".format(m / 60, m % 60)
}

private fun sd(v: List<Int>): Int {
    if (v.size < 2) return 0
    val mean = v.average()
    return sqrt(v.sumOf { (it - mean) * (it - mean) } / v.size).roundToInt()
}

/** Bedtime, wake time, duration, restlessness and consistency over the recent nights (phone only). */
@Composable
fun SleepInsights(sessions: List<SleepSession>) {
    val nights = sessions.filter { (it.endedAt ?: 0) - it.startedAt > 30 * 60_000L }.take(14).reversed()
    if (nights.size < 2) return
    val beds = nights.map { offset(it.startedAt) }
    val wakes = nights.map { beds[nights.indexOf(it)] + (((it.endedAt ?: it.startedAt) - it.startedAt) / 60_000).toInt() }
    val durs = nights.map { ((it.endedAt ?: it.startedAt) - it.startedAt) / 3_600_000.0 }

    StatCard {
        Text("Bedtime and wake-up, last ${nights.size} nights", style = MaterialTheme.typography.titleMedium)
        Gap()
        val bar = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
        val track = MaterialTheme.colorScheme.surfaceVariant
        val lo = (beds.min() - 30).coerceAtLeast(0)
        val hi = wakes.max() + 30
        val span = (hi - lo).coerceAtLeast(60).toFloat()
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            val slot = size.width / nights.size
            val bw = slot * 0.6f
            for (i in nights.indices) {
                val x = i * slot + (slot - bw) / 2
                drawRoundRect(track, Offset(x, 0f), Size(bw, size.height), CornerRadius(6f))
                val top = (beds[i] - lo) / span * size.height
                val bottom = (wakes[i] - lo) / span * size.height
                drawRoundRect(bar, Offset(x, top), Size(bw, (bottom - top).coerceAtLeast(4f)), CornerRadius(6f))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            nights.forEach { Text(toLocalDate(it.startedAt).dayOfMonth.toString(), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
        Gap(4)
        Text("Top of each bar is when you went to bed, bottom is when you woke. Axis runs ${hm(lo)} to ${hm(hi)}.", style = MaterialTheme.typography.bodySmall)
    }

    StatCard {
        Text("Sleep duration", style = MaterialTheme.typography.titleMedium)
        Gap()
        Bars(durs, nights.map { toLocalDate(it.startedAt).dayOfMonth.toString() })
        Gap()
        Text("Average ${"%.1f".format(durs.average())} h · shortest ${"%.1f".format(durs.min())} h · longest ${"%.1f".format(durs.max())} h",
            style = MaterialTheme.typography.bodySmall)
    }

    val rest = nights.map { it.restless.toDouble() }
    if (nights.any { it.moves.isNotEmpty() }) StatCard {
        Text("Restlessness", style = MaterialTheme.typography.titleMedium)
        Gap()
        Bars(rest, nights.map { toLocalDate(it.startedAt).dayOfMonth.toString() }, goal = 0.0)
        Gap()
        Text("Average ${rest.average().roundToInt()} · from how much your bed moves overnight (phone on the mattress). 0 is still, 100 is very restless.",
            style = MaterialTheme.typography.bodySmall)
    }

    StatCard {
        Text("Consistency", style = MaterialTheme.typography.titleMedium)
        Gap(6)
        val bedSd = sd(beds); val wakeSd = sd(wakes)
        val avgBed = beds.average().roundToInt(); val avgWake = (wakes.average().roundToInt())
        Row { Text("Usual bedtime", Modifier.weight(1f)); Text(hm(avgBed)) }
        Row { Text("Usual wake-up", Modifier.weight(1f)); Text(hm(avgWake)) }
        Row { Text("Bedtime varies by", Modifier.weight(1f)); Text("±$bedSd min") }
        Row { Text("Wake-up varies by", Modifier.weight(1f)); Text("±$wakeSd min") }
        Gap(4)
        Text(when { bedSd <= 30 -> "Very regular bedtime."; bedSd <= 60 -> "Fairly regular bedtime."; else -> "Bedtime is all over the place: a steadier time helps sleep." },
            style = MaterialTheme.typography.bodySmall)
    }
}
