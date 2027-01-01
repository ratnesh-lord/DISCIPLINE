package com.discipline.app.ui

import android.app.Activity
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
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.discipline.app.core.Logic
import com.discipline.app.data.*
import com.discipline.app.timer.TimerEngine
import kotlinx.coroutines.launch

fun MainViewModel.startFocus(label: String, minutes: Int, task: String, breakMin: Int = 0) {
    val app = getApplication<android.app.Application>()
    viewModelScope.launch {
        if (label == "Stopwatch") TimerEngine.start(app, STOPWATCH, label, 0, task)
        else TimerEngine.start(app, FOCUS, label, minutes * 60000L, task, breakMin = breakMin)
    }
}

fun MainViewModel.timerAction(action: String) {
    val app = getApplication<android.app.Application>()
    viewModelScope.launch {
        when (action) {
            "pause" -> TimerEngine.pause(app)
            "resume" -> TimerEngine.resume(app)
            else -> TimerEngine.stop(app)
        }
    }
}

@Composable
fun TimerDisplay(data: AppData, vm: MainViewModel, size: Int = 240) {
    val t = data.timer
    val now = rememberNow(200)
    val shown = if (t.total > 0) t.remaining(now) + 999 else t.elapsed(now)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Ring(if (t.total > 0) t.elapsed(now).toFloat() / t.total else (t.elapsed(now) % 60000) / 60000f, size.dp, 12.dp) {
            DotText(Logic.clock(shown), 40.dp, Modifier.padding(24.dp))
        }
        Text(t.label + if (t.running) "" else " · paused", color = Grey)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryButton(if (t.running) "Pause" else "Resume", Modifier.width(130.dp)) {
                vm.timerAction(if (t.running) "pause" else "resume")
            }
            SecondaryButton("Finish", Modifier.width(130.dp)) { vm.timerAction("stop") }
        }
    }
}

@Composable
fun FocusScreen(data: AppData, vm: MainViewModel, nav: NavHostController) {
    var task by rememberSaveable { mutableStateOf("") }
    var custom by rememberSaveable { mutableStateOf("30") }
    var target by remember(data.settings.focusTarget) { mutableStateOf("${data.settings.focusTarget}") }
    val t = data.timer
    val s = data.todayStats

    Screen("FOCUS") {
        if (t.active && t.kind != MEDITATE) Panel { TimerDisplay(data, vm) }
        if (!t.active && t.breakMin > 0) PrimaryButton("Start ${t.breakMin}-minute break") {
            val app = vm.getApplication<android.app.Application>()
            vm.viewModelScope.launch { TimerEngine.start(app, BREAK, "Break", t.breakMin * 60000L) }
        }
        PrimaryButton("ENTER MONK MODE") { nav.go("monk") }

        Panel(title = "Start a session") {
            Field(task, { task = it }, "Current task (or tap one below)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Pomodoro 25/5", Modifier.weight(1f)) { vm.startFocus("Pomodoro", 25, task, 5) }
                SecondaryButton("Long 50/10", Modifier.weight(1f)) { vm.startFocus("Long session", 50, task, 10) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Deep Work 90", Modifier.weight(1f)) { vm.startFocus("Deep Work", 90, task, 15) }
                SecondaryButton("Stopwatch", Modifier.weight(1f)) { vm.startFocus("Stopwatch", 0, task) }
            }
            Field(custom, { custom = it.filter(Char::isDigit).take(3) }, "Custom minutes", number = true)
            SecondaryButton("Start custom timer") {
                val m = custom.toIntOrNull() ?: 0
                if (m > 0) vm.startFocus("Custom", m, task)
            }
        }

        Panel(title = "Tasks") { TaskList(data, vm) { task = it.title } }

        Panel(title = "Daily target") {
            Text("${s.focusMin} of ${data.settings.focusTarget} minutes today")
            Field(target, { v ->
                target = v.filter(Char::isDigit).take(4)
                val m = target.toIntOrNull() ?: 0
                if (m > 0) vm.act { edit { it[Keys.focusTarget] = m } }
            }, "Target minutes", number = true)
        }

        Panel(title = "Last 7 days") {
            Bars((6 downTo 0).map { data.stats(data.day - it).focusMin }, dateLabel(data.day - 6) to "Today", "min")
        }
        Panel(title = "Last 30 days") {
            Bars((29 downTo 0).map { data.stats(data.day - it).focusMin }, dateLabel(data.day - 29) to "Today", "min")
        }

        Panel(title = "Distraction log") {
            AddRow("What pulled you away?") { note -> vm.act { dao.put(Distraction(time = System.currentTimeMillis(), note = note)) } }
            data.distractions.take(15).forEach { Text("${dateTime(it.time)} · ${it.note}", color = Grey) }
        }

        Panel(title = "History") {
            if (data.focus.isEmpty()) Text("Finished sessions of a minute or more appear here.", color = Grey)
            data.focus.take(30).forEach {
                Text("${dateTime(it.id)} · ${Logic.minutesLabel(it.seconds / 60)} · ${it.type}")
                if (it.task.isNotEmpty()) Text(it.task, color = Grey, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Full screen: only the timer, the task and a message. */
@Composable
fun MonkScreen(data: AppData, vm: MainViewModel, back: () -> Unit) {
    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = (context as Activity).window
        val bars = WindowCompat.getInsetsController(window, view)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            bars.show(WindowInsetsCompat.Type.systemBars())
            view.keepScreenOn = false
        }
    }
    var goal by remember { mutableStateOf(data.settings.deepGoal) }
    var minutes by rememberSaveable { mutableStateOf("50 min") }
    val t = data.timer
    val sessionsToday = data.focus.count { dayOf(it.id) == data.day && it.type == "Monk Mode" }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        Arrangement.spacedBy(24.dp, Alignment.CenterVertically), Alignment.CenterHorizontally
    ) {
        DotText("MONK MODE", 22.dp)
        if (t.active && t.kind != MEDITATE) {
            Text(t.task.ifEmpty { "One thing at a time" }, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            TimerDisplay(data, vm, 280)
            Text("Stay with this. Everything else can wait.", color = Grey, textAlign = TextAlign.Center)
        } else {
            Field(goal, { goal = it }, "Your deep-work goal", 2)
            Choices(listOf("25 min", "50 min", "90 min"), minutes) { minutes = it }
            PrimaryButton("Begin") {
                val text = goal
                vm.act { edit { it[Keys.deepGoal] = text } }
                vm.startFocus("Monk Mode", minutes.substringBefore(" ").toInt(), text)
            }
        }
        Text("Monk sessions completed today: $sessionsToday", color = Grey)
        TextButton(onClick = back) { Text("Exit", color = Grey) }
    }
}
