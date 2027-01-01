package com.discipline.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.discipline.app.core.DotFont
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

val Red = Color(0xFFD71921)
val Black = Color(0xFF000000)
val Card1 = Color(0xFF121212)
val Line = Color(0xFF262626)
val Grey = Color(0xFF9A9A9A)
val White = Color(0xFFF5F5F5)

@Composable
fun DisciplineTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Red, onPrimary = Color.White, secondary = White, onSecondary = Black,
            secondaryContainer = Color(0xFF2A2A2A), onSecondaryContainer = White,
            background = Black, onBackground = White, surface = Black, onSurface = White,
            surfaceVariant = Card1, onSurfaceVariant = Grey, outline = Color(0xFF444444),
            surfaceContainer = Color(0xFF0A0A0A), surfaceContainerHigh = Card1, surfaceContainerHighest = Color(0xFF1C1C1C)
        ),
        content = content
    )
}

/** Dot-matrix text. height is the height of one letter; long text shrinks to fit. */
@Composable
fun DotText(text: String, height: Dp, modifier: Modifier = Modifier, color: Color = White) {
    val cols = DotFont.columns(text)
    val natural = height * (cols / 7f)
    BoxWithConstraints(modifier.semantics { contentDescription = text }) {
        val width = if (natural > maxWidth) maxWidth else natural
        Canvas(Modifier.size(width, width * (7f / cols))) {
            val step = size.width / cols
            DotFont.forEachDot(text) { x, y ->
                drawCircle(color, step * 0.42f, Offset((x + 0.5f) * step, (y + 0.5f) * step))
            }
        }
    }
}

@Composable
fun Screen(title: String, onBack: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
            if (onBack != null) TextButton(onClick = onBack) { Text("←", style = MaterialTheme.typography.titleLarge, color = White) }
            DotText(title, 22.dp, Modifier.weight(1f))
            Box(Modifier.size(8.dp).background(Red, CircleShape))
        }
        content()
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier.fillMaxWidth(), title: String? = null, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(24.dp)).background(Card1).border(1.dp, Line, RoundedCornerShape(24.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (title != null) Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = Grey)
        content()
    }
}

@Composable
fun Stat(label: String, value: String, modifier: Modifier, onClick: () -> Unit = {}) {
    Panel(modifier, label, onClick) { DotText(value, 24.dp) }
}

@Composable
fun Ring(progress: Float, size: Dp, stroke: Dp = 10.dp, content: @Composable BoxScope.() -> Unit = {}) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(600), label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val area = Size(this.size.width - s, this.size.height - s)
            val at = Offset(s / 2, s / 2)
            drawArc(Line, 0f, 360f, false, at, area, style = Stroke(s))
            drawArc(Red, -90f, 360f * p, false, at, area, style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

/** Simple bar chart; the last bar is highlighted. */
@Composable
fun Bars(values: List<Int>, labels: Pair<String, String>, unit: String, max: Int = 0) {
    val top = maxOf(max, values.maxOrNull() ?: 0, 1)
    val total = values.sum()
    Text("Total $total $unit · best ${values.maxOrNull() ?: 0} $unit", style = MaterialTheme.typography.bodySmall, color = Grey)
    Canvas(Modifier.fillMaxWidth().height(110.dp).semantics { contentDescription = values.joinToString() }) {
        val slot = size.width / maxOf(1, values.size)
        values.forEachIndexed { i, v ->
            val h = maxOf(3f, size.height * v / top)
            drawRoundRect(
                if (i == values.lastIndex) Red else if (v == 0) Line else White,
                Offset(i * slot + slot * 0.2f, size.height - h), Size(slot * 0.6f, h), CornerRadius(slot * 0.3f)
            )
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(labels.first, style = MaterialTheme.typography.labelSmall, color = Grey)
        Text(labels.second, style = MaterialTheme.typography.labelSmall, color = Grey)
    }
}

@Composable
fun rememberHaptic(): () -> Unit {
    val h = LocalHapticFeedback.current
    return { h.performHapticFeedback(HapticFeedbackType.LongPress) }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier.fillMaxWidth(), enabled: Boolean = true, onClick: () -> Unit) {
    val haptic = rememberHaptic()
    Button(onClick = { haptic(); onClick() }, modifier = modifier.heightIn(min = 52.dp), enabled = enabled) { Text(text) }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    val haptic = rememberHaptic()
    OutlinedButton(onClick = { haptic(); onClick() }, modifier = modifier.heightIn(min = 48.dp)) { Text(text, color = White, textAlign = TextAlign.Center) }
}

/** A row of choices that wraps onto new lines. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Choices(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(o) }) }
    }
}

@Composable
fun CheckRow(text: String, checked: Boolean, detail: String = "", onClick: () -> Unit, onToggle: () -> Unit) {
    val haptic = rememberHaptic()
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(if (checked) Red else Color.Transparent)
                .border(2.dp, if (checked) Red else Grey, CircleShape)
                .clickable { haptic(); onToggle() }.semantics { contentDescription = "Toggle $text" },
            contentAlignment = Alignment.Center
        ) { if (checked) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = Color.White) }
        Spacer(Modifier.width(12.dp))
        Text(text, Modifier.weight(1f), color = if (checked) Grey else White)
        if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = Grey)
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, lines: Int = 1, number: Boolean = false) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, minLines = lines, singleLine = lines == 1,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default
    )
}

@Composable
fun AddRow(label: String, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { Field(text, { text = it }, label) }
        TextButton(enabled = text.isNotBlank(), onClick = { onAdd(text.trim()); text = "" }) { Text("ADD") }
    }
}

@Composable
fun Confirm(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Grey) } }
    )
}

/** Current time that refreshes while a screen is visible. */
@Composable
fun rememberNow(intervalMs: Long = 500): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(intervalMs) {
        while (true) {
            now = System.currentTimeMillis()
            delay(intervalMs)
        }
    }
    return now
}

fun dateTime(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm"))
fun dateLabel(day: Long): String = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEE d MMM"))

fun pickDateTime(context: Context, initial: Long, onPicked: (Long) -> Unit) {
    val z = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(initial).atZone(z)
    val dialog = DatePickerDialog(context, { _, y, m, d ->
        TimePickerDialog(context, { _, h, min ->
            val picked = LocalDateTime.of(y, m + 1, d, h, min).atZone(z).toInstant().toEpochMilli()
            onPicked(minOf(picked, System.currentTimeMillis()))
        }, start.hour, start.minute, true).show()
    }, start.year, start.monthValue - 1, start.dayOfMonth)
    dialog.datePicker.maxDate = System.currentTimeMillis()
    dialog.show()
}

fun pickTime(context: Context, minutes: Int, onPicked: (Int) -> Unit) {
    val m = if (minutes < 0) 8 * 60 else minutes
    TimePickerDialog(context, { _, h, min -> onPicked(h * 60 + min) }, m / 60, m % 60, true).show()
}
