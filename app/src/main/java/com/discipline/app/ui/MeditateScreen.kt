package com.discipline.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.discipline.app.core.Logic
import com.discipline.app.data.*
import com.discipline.app.timer.Scripts
import com.discipline.app.timer.SoundService
import com.discipline.app.timer.TimerEngine
import kotlinx.coroutines.launch

/** Inhale, hold, exhale, hold in seconds. */
val breathingPatterns = linkedMapOf(
    "Calm breathing" to intArrayOf(4, 2, 6, 0),
    "Box breathing" to intArrayOf(4, 4, 4, 4),
    "4-7-8 breathing" to intArrayOf(4, 7, 8, 0)
)

fun MainViewModel.startMeditation(type: String, minutes: Int, sound: String, voice: Boolean) {
    val app = getApplication<android.app.Application>()
    viewModelScope.launch { TimerEngine.start(app, MEDITATE, type, minutes * 60000L, sound = sound, voice = voice) }
}

fun MainViewModel.startBreathing(type: String, minutes: Int) = startMeditation(type, minutes, "", false)

@Composable
fun BreathingCircle(size: Float, content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.size(280.dp), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val max = this.size.minDimension / 2
            drawCircle(Line, max, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            drawCircle(Red.copy(alpha = 0.25f), max * (0.45f + 0.55f * size))
            drawCircle(Red, max * (0.45f + 0.55f * size), style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx()))
        }
        content()
    }
}

@Composable
fun MeditateScreen(data: AppData, vm: MainViewModel, nav: NavHostController) {
    val context = LocalContext.current
    var minutes by rememberSaveable { mutableStateOf("5 min") }
    var sound by rememberSaveable { mutableStateOf("None") }
    var voice by rememberSaveable { mutableStateOf(true) }
    val mins = minutes.substringBefore(" ").toInt()
    val chosenSound = if (sound == "None") "" else sound

    Screen("MEDITATE") {
        if (data.timer.kind == MEDITATE) PrimaryButton("Return to your session") { nav.go("session") }
        Panel(title = "Length") { Choices(listOf("2 min", "5 min", "10 min", "15 min", "20 min"), minutes) { minutes = it } }
        Panel(title = "Ambient sound") {
            Choices(listOf("None", "Rain", "Ocean", "Forest", "Wind", "White noise"), sound) { sound = it }
            if (data.timer.kind != MEDITATE) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Play sound only", Modifier.weight(1f)) {
                    if (chosenSound.isNotEmpty()) SoundService.start(context, chosenSound, "", 0, 0)
                }
                SecondaryButton("Stop sound", Modifier.weight(1f)) { SoundService.stop(context) }
            }
        }
        Panel(title = "Guided") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Spoken guidance", Modifier.weight(1f))
                Switch(voice, { voice = it })
            }
            Scripts.types.forEach { type ->
                SecondaryButton(type) {
                    vm.startMeditation(type, mins, chosenSound, voice)
                    nav.go("session")
                }
            }
        }
        Panel(title = "Breathing exercises") {
            breathingPatterns.forEach { (name, p) ->
                SecondaryButton("$name · ${p.filter { it > 0 }.joinToString("-")}") {
                    vm.startMeditation(name, mins, chosenSound, false)
                    nav.go("session")
                }
            }
        }
        Panel(title = "Your practice") {
            Text("Today ${data.todayStats.meditationMin} min · all time ${data.meditationMinutes} min")
            Bars((6 downTo 0).map { data.stats(data.day - it).meditationMin }, dateLabel(data.day - 6) to "Today", "min")
            data.meditations.take(10).forEach { Text("${dateTime(it.id)} · ${it.seconds / 60} min · ${it.type}", color = Grey) }
        }
    }
}

@Composable
fun SessionScreen(data: AppData, vm: MainViewModel, back: () -> Unit) {
    val view = LocalView.current
    val t = data.timer
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // Redraws every frame, so the circle is smooth at 120 Hz.
    var frame by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) withFrameMillis { frame = System.currentTimeMillis() }
    }
    val active = t.kind == MEDITATE
    val elapsed = if (active) t.elapsed(frame) else 0L
    val pattern = breathingPatterns[t.label] ?: intArrayOf(4, 1, 6, 0)
    val phase = Logic.breathPhase(pattern, elapsed)
    val haptic = rememberHaptic()
    LaunchedEffect(phase.first) { if (active && t.running && t.label in breathingPatterns) haptic() }
    val lines = Scripts.lines(t.label)

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally
    ) {
        if (!active) {
            DotText("COMPLETE", 28.dp)
            Text("Take one more slow breath before you move on.", color = Grey, textAlign = TextAlign.Center)
            PrimaryButton("Done", onClick = back)
        } else {
            Text(t.label, style = MaterialTheme.typography.titleLarge)
            BreathingCircle(Logic.breathSize(phase.first, phase.second)) {
                DotText(listOf("INHALE", "HOLD", "EXHALE", "HOLD")[phase.first], 20.dp, Modifier.padding(32.dp))
            }
            if (lines.isNotEmpty() && t.total > 0) {
                val i = (elapsed * lines.size / t.total).toInt().coerceIn(0, lines.lastIndex)
                Text(lines[i], textAlign = TextAlign.Center)
            }
            DotText(Logic.clock(t.remaining(frame) + 999), 28.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrimaryButton(if (t.running) "Pause" else "Resume", Modifier.width(130.dp)) {
                    vm.timerAction(if (t.running) "pause" else "resume")
                }
                SecondaryButton("End", Modifier.width(130.dp)) { vm.timerAction("stop"); back() }
            }
            TextButton(onClick = back) { Text("Keep running in background", color = Grey) }
        }
    }
}
