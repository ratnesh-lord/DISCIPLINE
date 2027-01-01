package com.discipline.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.discipline.app.core.Logic
import com.discipline.app.data.*
import com.discipline.app.timer.Reminders

@Composable
fun MoreScreen(data: AppData, nav: NavHostController) {
    Screen("MORE") {
        listOf(
            Triple("habits", "Habits", "${data.todayStats.habitsDone} of ${data.todayStats.habits} done today"),
            Triple("journal", "Journal", "${data.journal.size} entries"),
            Triple("analytics", "Analytics", "Graphs of your progress"),
            Triple("awards", "Levels and 90-day challenge", "Level ${Logic.level(data.xp)} · ${data.xp} XP"),
            Triple("routine", "Daily routine", "Morning and night"),
            Triple("widgets", "Widget gallery", "Preview and add home-screen widgets"),
            Triple("settings", "Settings and privacy", "App lock, backup, export")
        ).forEach { (route, title, detail) ->
            Panel(onClick = { nav.go(route) }) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(detail, color = Grey, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun HabitsScreen(data: AppData, vm: MainViewModel, back: () -> Unit) {
    val context = LocalContext.current
    var expanded by rememberSaveable { mutableLongStateOf(-1L) }
    var remove by remember { mutableStateOf<Habit?>(null) }

    Screen("HABITS", back) {
        Panel(title = "Today") {
            data.habits.forEach { h ->
                val days = data.habitDays(h.id)
                CheckRow(h.name, data.isChecked(h.id), "${Logic.currentRun(days, data.day)} day streak",
                    onClick = { expanded = if (expanded == h.id) -1L else h.id }) { vm.act { toggleHabit(h.id) } }
                if (expanded == h.id) {
                    val week = (0..6).count { data.day - it in days }
                    val month = (0..29).count { data.day - it in days }
                    Text("Week $week/7 · month $month/30 (${Logic.percent(month, 30)}%) · best ${Logic.bestRun(days)} days · total ${days.size}", color = Grey)
                    Text("Last 35 days (tap to correct)", color = Grey, style = MaterialTheme.typography.labelSmall)
                    (34 downTo 0).map { data.day - it }.chunked(7).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { d ->
                                Box(Modifier.weight(1f).height(40.dp).clickable { vm.act { toggleHabit(h.id, d) } }, Alignment.Center) {
                                    Box(Modifier.size(if (d == data.day) 22.dp else 16.dp).background(if (d in days) Red else Line, CircleShape))
                                }
                            }
                        }
                    }
                    val reminder = if (h.reminder < 0) "Set reminder"
                    else "Reminder %02d:%02d".format(h.reminder / 60, h.reminder % 60)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(reminder, Modifier.weight(1f)) {
                            pickTime(context, h.reminder) { m ->
                                val changed = h.copy(reminder = m)
                                vm.act { dao.put(changed) }
                                Reminders.schedule(context, changed)
                            }
                        }
                        if (h.reminder >= 0) SecondaryButton("Clear", Modifier.weight(1f)) {
                            val changed = h.copy(reminder = -1)
                            vm.act { dao.put(changed) }
                            Reminders.schedule(context, changed)
                        }
                    }
                    TextButton(onClick = { remove = h }) { Text("Remove habit") }
                }
            }
            AddRow("New habit") { name -> vm.act { dao.put(Habit(name = name, createdDay = data.day)) } }
        }
    }
    remove?.let { h ->
        Confirm("Remove habit?", "\"${h.name}\" will leave your list. Past ticks still count towards XP.", "Remove", {
            val gone = h.copy(archived = true)
            vm.act { dao.put(gone) }
            Reminders.schedule(context, gone)
        }) { remove = null }
    }
}

@Composable
fun JournalScreen(data: AppData, vm: MainViewModel, back: () -> Unit) {
    var day by rememberSaveable { mutableLongStateOf(data.day) }
    val saved = data.journal.firstOrNull { it.day == day }
    var entry by remember(day, saved) { mutableStateOf(saved ?: Journal(day)) }
    val haptic = rememberHaptic()

    Screen("JOURNAL", back) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { day-- }) { Text("‹ Earlier") }
            Text(dateLabel(day), Modifier.weight(1f))
            TextButton(enabled = day < data.day, onClick = { day++ }) { Text("Later ›") }
        }
        Panel(title = "Mood") {
            val moods = listOf("Rough", "Low", "Okay", "Good", "Great")
            Choices(moods, moods[(entry.mood - 1).coerceIn(0, 4)]) { entry = entry.copy(mood = moods.indexOf(it) + 1) }
        }
        Field(entry.thoughts, { entry = entry.copy(thoughts = it) }, "Daily thoughts", 3)
        Field(entry.gratitude, { entry = entry.copy(gratitude = it) }, "Gratitude", 2)
        Field(entry.reflection, { entry = entry.copy(reflection = it) }, "Personal reflections", 2)
        Field(entry.urges, { entry = entry.copy(urges = it) }, "Urges today", 2)
        Field(entry.wins, { entry = entry.copy(wins = it) }, "Daily wins", 2)
        Field(entry.improve, { entry = entry.copy(improve = it) }, "Things I need to improve", 2)
        PrimaryButton(if (entry == saved) "Saved" else "Save entry", enabled = entry != saved) {
            val toSave = entry
            vm.act { dao.put(toSave) }
            haptic()
        }
        Panel(title = "Past entries") {
            if (data.journal.isEmpty()) Text("Your entries stay on this phone.", color = Grey)
            data.journal.take(60).forEach { j ->
                Text(
                    "${dateLabel(j.day)} · ${j.thoughts.ifEmpty { j.wins }.take(40)}",
                    Modifier.fillMaxWidth().clickable { day = j.day }.padding(vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
fun AnalyticsScreen(data: AppData, back: () -> Unit) {
    var range by rememberSaveable { mutableStateOf("Week") }
    val n = if (range == "Week") 7 else 30
    val stats = remember(data, n) { (n - 1 downTo 0).map { data.stats(data.day - it) } }
    val labels = dateLabel(data.day - n + 1) to "Today"

    Screen("ANALYTICS", back) {
        Choices(listOf("Week", "Month"), range) { range = it }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat("Consistency", "${Logic.percent(stats.count { it.score >= 60 }, n)}%", Modifier.weight(1f))
            Stat("Avg score", "${stats.sumOf { it.score } / n}", Modifier.weight(1f))
        }
        Text("Consistency is the share of days scoring 60 or more.", color = Grey, style = MaterialTheme.typography.bodySmall)
        Panel(title = "Discipline score") { Bars(stats.map { it.score }, labels, "pts", 100) }
        Panel(title = "Clean days (NoFap)") { Bars(stats.map { if (it.clean) 1 else 0 }, labels, "days", 1) }
        Panel(title = "Streak lengths") {
            val now = System.currentTimeMillis()
            val lengths = data.streaks.takeLast(12).map { Logic.fullDays(Logic.streakMs(it.start, it.end, now)) }
            if (lengths.isEmpty()) Text("Start a streak to see it here.", color = Grey)
            else Bars(lengths, "Older" to "Current", "days")
        }
        Panel(title = "Focus") { Bars(stats.map { it.focusMin }, labels, "min") }
        Panel(title = "Meditation") { Bars(stats.map { it.meditationMin }, labels, "min") }
        Panel(title = "Habit completion") { Bars(stats.map { Logic.percent(it.habitsDone, it.habits) }, labels, "%", 100) }
    }
}

@Composable
fun AwardsScreen(data: AppData, vm: MainViewModel, back: () -> Unit) {
    var restart by remember { mutableStateOf(false) }
    val xp = data.xp
    val level = Logic.level(xp)
    val from = Logic.levelStart(level)
    val to = Logic.levelStart(level + 1)
    val start = data.settings.challengeStart

    Screen("LEVELS", back) {
        Panel {
            DotText("LEVEL $level", 32.dp)
            Text("${Logic.levelTitle(level)} · $xp XP · ${to - xp} XP to level ${level + 1}", color = Grey)
            LinearProgressIndicator(progress = { (xp - from).toFloat() / (to - from) }, modifier = Modifier.fillMaxWidth())
            Text("Habit 10 XP · focus 1 XP/min · meditation 2 XP/min · daily challenge 50 XP", color = Grey, style = MaterialTheme.typography.bodySmall)
        }
        Panel(title = "90-day transformation") {
            if (start == 0L) {
                Text("Four goals every day for 90 days.")
                PrimaryButton("Start the challenge") { vm.act { edit { it[Keys.challengeStart] = today() } } }
            } else {
                val number = (data.day - start + 1).toInt()
                DotText("DAY ${number.coerceAtMost(90)}/90", 28.dp)
                Text("${data.challengeDaysDone} days fully completed", color = Grey)
                val goals = listOf("Complete 70% of habits", "Focus ${data.settings.focusTarget} minutes", "Meditate 5 minutes", "Write in your journal")
                data.todayStats.goals.forEachIndexed { i, done -> Text((if (done) "● " else "○ ") + goals[i]) }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    Logic.challengeMilestones.take(4).forEach { Badge("$it", "days", data.challengeDaysDone >= it) }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    Logic.challengeMilestones.drop(4).forEach { Badge("$it", "days", data.challengeDaysDone >= it) }
                }
                TextButton(onClick = { restart = true }) { Text("Restart challenge") }
            }
        }
        Panel(title = "Badges") {
            val best = Logic.fullDays(data.longestMs(System.currentTimeMillis()))
            val badges = listOf(
                "First habit tick" to data.checks.isNotEmpty(),
                "100 habit ticks" to (data.checks.size >= 100),
                "First focus session" to data.focus.isNotEmpty(),
                "10 hours focused" to (data.focusMinutes >= 600),
                "100 hours focused" to (data.focusMinutes >= 6000),
                "First meditation" to data.meditations.isNotEmpty(),
                "5 hours meditated" to (data.meditationMinutes >= 300),
                "7 journal entries" to (data.journal.size >= 7),
                "Urge resisted" to data.urges.any { it.resisted },
                "7-day streak" to (best >= 7),
                "30-day streak" to (best >= 30),
                "90-day streak" to (best >= 90)
            )
            badges.forEach { (name, earned) -> Text((if (earned) "● " else "○ ") + name, color = if (earned) White else Grey) }
        }
    }
    if (restart) Confirm("Restart challenge?", "Day 1 becomes today.", "Restart", {
        vm.act { edit { it[Keys.challengeStart] = today() } }
    }) { restart = false }
}

@Composable
fun RoutineScreen(data: AppData, vm: MainViewModel, back: () -> Unit) {
    Screen("ROUTINE", back) {
        listOf(true to "Morning", false to "Night").forEach { (morning, title) ->
            Panel(title = title) {
                data.routine.filter { it.morning == morning }.forEach { item ->
                    val check = RoutineCheck(item.id, data.day)
                    val done = check in data.routineChecks
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            CheckRow(item.title, done, onClick = {}) { vm.act { if (done) dao.delete(check) else dao.put(check) } }
                        }
                        TextButton(onClick = { vm.act { dao.delete(item) } }) { Text("×", color = Grey) }
                    }
                }
                AddRow("Add a step") { text -> vm.act { dao.put(Routine(morning = morning, title = text)) } }
            }
        }
    }
}
