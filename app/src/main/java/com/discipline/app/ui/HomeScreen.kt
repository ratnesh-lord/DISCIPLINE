package com.discipline.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.discipline.app.core.Logic
import com.discipline.app.data.AppData
import com.discipline.app.data.Task

@Composable
fun HomeScreen(data: AppData, vm: MainViewModel, nav: NavHostController) {
    val now = rememberNow(1000)
    val s = data.todayStats
    Screen("DISCIPLINE") {
        Text(data.quote, style = MaterialTheme.typography.titleMedium, color = Grey)
        Panel(onClick = { nav.go("streak") }, title = "NoFap streak") {
            val ms = data.currentMs(now)
            DotText(if (data.current == null) "-- DAYS" else "${Logic.fullDays(ms)} DAYS", 40.dp)
            Text(
                if (data.current == null) "Tap to start your streak"
                else "${Logic.clock(ms % Logic.DAY_MS)} · longest ${Logic.fullDays(data.longestMs(now))} days",
                color = Grey
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel(Modifier.weight(1f), "Discipline score", { nav.go("analytics") }) {
                Box(Modifier.fillMaxWidth(), Alignment.Center) { Ring(s.score / 100f, 104.dp) { DotText("${s.score}", 22.dp) } }
            }
            Panel(Modifier.weight(1f), "Daily progress", { nav.go("routine") }) {
                Box(Modifier.fillMaxWidth(), Alignment.Center) { Ring(data.progress / 100f, 104.dp) { DotText("${data.progress}%", 18.dp) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat("Focus", Logic.minutesLabel(s.focusMin), Modifier.weight(1f)) { nav.go("focus") }
            Stat("Meditation", Logic.minutesLabel(s.meditationMin), Modifier.weight(1f)) { nav.go("meditate") }
            Stat("Habits", "${s.habitsDone}/${s.habits}", Modifier.weight(1f)) { nav.go("habits") }
        }
        PrimaryButton("CONTROL THE URGE") { nav.go("urge") }
        Panel(title = "Today's goals") {
            Text("Focus ${s.focusMin} of ${data.settings.focusTarget} minutes", color = Grey)
            LinearProgressIndicator(
                progress = { (s.focusMin.toFloat() / maxOf(1, data.settings.focusTarget)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
            TaskList(data, vm)
        }
    }
}

@Composable
fun TaskList(data: AppData, vm: MainViewModel, onPick: ((Task) -> Unit)? = null) {
    data.openTasks.forEach { t ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                CheckRow(t.title, t.doneDay != null, onClick = { onPick?.invoke(t) }) {
                    vm.act { dao.put(t.copy(doneDay = if (t.doneDay == null) data.day else null)) }
                }
            }
            TextButton(onClick = { vm.act { dao.delete(t) } }) { Text("×", color = Grey) }
        }
    }
    AddRow("New task or goal") { title -> vm.act { dao.put(Task(title = title, createdDay = data.day)) } }
}
