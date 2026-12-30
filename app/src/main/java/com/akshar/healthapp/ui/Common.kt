package com.akshar.healthapp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

fun fmt(n: Long): String = NumberFormat.getIntegerInstance().format(n)
fun fmt(n: Double): String = fmt(n.roundToInt().toLong())
fun fmt1(n: Double): String = if (n % 1.0 == 0.0) n.toLong().toString() else "%.1f".format(n)

private val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val dateFmt = DateTimeFormatter.ofPattern("EEE d MMM")
fun clock(t: Long): String = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(timeFmt)
fun clock(t: Instant): String = t.atZone(ZoneId.systemDefault()).format(timeFmt)
fun day(t: Long): String = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalDate().format(dateFmt)
fun day(d: LocalDate): String = when (d) {
    LocalDate.now() -> "Today"
    LocalDate.now().minusDays(1) -> "Yesterday"
    else -> d.format(dateFmt)
}
fun toLocalDate(t: Long): LocalDate = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalDate()
fun duration(ms: Long): String {
    val m = (ms / 60_000).toInt()
    return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
}

/** Weight shown in the unit chosen in Settings. Stored in kg. */
fun showWeight(kg: Double, lb: Boolean): String = fmt1(roundHalf(if (lb) kg * 2.20462 else kg))
fun unit(lb: Boolean) = if (lb) "lb" else "kg"
fun toKg(v: Double, lb: Boolean) = if (lb) v / 2.20462 else v
private fun roundHalf(v: Double) = (v * 2).roundToInt() / 2.0

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier.padding(top = 8.dp))
}

@Composable
fun StatCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, tight: Boolean = false, content: @Composable () -> Unit) {
    val m = modifier.fillMaxWidth()
    val pad = if (tight) androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 10.dp) else androidx.compose.foundation.layout.PaddingValues(16.dp)
    if (onClick != null) Card(onClick = onClick, modifier = m) { Column(Modifier.padding(pad)) { content() } }
    else Card(m) { Column(Modifier.padding(pad)) { content() } }
}

@Composable
fun Progress(value: Double, target: Double, color: Color = MaterialTheme.colorScheme.primary) {
    LinearProgressIndicator(
        progress = { if (target <= 0) 0f else (value / target).toFloat().coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(8.dp),
        color = if (value > target * 1.05 && target > 0) MaterialTheme.colorScheme.error else color,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

@Composable
fun MacroRow(label: String, value: Double, target: Int) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text("${fmt(value)} / $target g", style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(4.dp))
        Progress(value, target.toDouble(), MaterialTheme.colorScheme.tertiary)
    }
}

/** Simple bar chart. [goal] draws a dashed-looking line if > 0. */
@Composable
fun Bars(values: List<Double>, labels: List<String>, goal: Double = 0.0, height: Int = 120, highlightLast: Boolean = true) {
    val max = maxOf(goal, values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    val primary = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    val track = MaterialTheme.colorScheme.surfaceVariant
    Column {
        Row(Modifier.fillMaxWidth().height(height.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            values.forEachIndexed { i, v ->
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxSize().background(track, RoundedCornerShape(4.dp)))
                    Box(
                        Modifier.fillMaxWidth()
                            .fillMaxHeight((v / max).toFloat().coerceIn(0.02f, 1f))
                            .background(if (highlightLast && i == values.lastIndex) primary else dim, RoundedCornerShape(4.dp))
                    )
                }
            }
        }
        if (labels.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            labels.forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), maxLines = 1,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

/** Simple line chart for progress over time. */
@Composable
fun LineChart(values: List<Double>, modifier: Modifier = Modifier.fillMaxWidth().height(140.dp)) {
    val color = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    if (values.size < 2) {
        Text("Not enough data for a chart yet.", style = MaterialTheme.typography.bodySmall)
        return
    }
    val lo = values.min(); val hi = values.max()
    val span = (hi - lo).takeIf { it > 0 } ?: 1.0
    Column {
        Text("${fmt1(hi)}", style = MaterialTheme.typography.labelSmall)
        Canvas(modifier) {
            val stepX = size.width / (values.size - 1)
            fun y(v: Double) = (size.height - ((v - lo) / span * size.height * 0.9 + size.height * 0.05)).toFloat()
            drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), 1f)
            val path = Path()
            values.forEachIndexed { i, v -> if (i == 0) path.moveTo(0f, y(v)) else path.lineTo(i * stepX, y(v)) }
            drawPath(path, color, style = Stroke(width = 5f, cap = StrokeCap.Round))
            values.forEachIndexed { i, v -> drawCircle(color, 7f, Offset(i * stepX, y(v))) }
        }
        Text("${fmt1(lo)}", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun NumberField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, decimal: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = { s -> onChange(s.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) }.replace(',', '.')) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
fun EmptyNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp))
}

@Composable
fun Gap(h: Int = 8) = Spacer(Modifier.height(h.dp))
@Composable
fun HGap(w: Int = 8) = Spacer(Modifier.width(w.dp))
