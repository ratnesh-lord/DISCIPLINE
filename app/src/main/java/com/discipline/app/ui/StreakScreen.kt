package com.discipline.app.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.discipline.app.core.Logic
import com.discipline.app.data.AppData
import com.discipline.app.data.Urge
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.ceil

@Composable
fun StreakScreen(data: AppData, vm: MainViewModel, nav: NavHostController) {
    val context = LocalContext.current
    val now = rememberNow(500)
    val ms = data.currentMs(now)
    val days = Logic.fullDays(ms)
    var confirm by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var month by rememberSaveable { mutableIntStateOf(0) }

    Screen("STREAK") {
        PrimaryButton("CONTROL THE URGE") { nav.go("urge") }
        Panel {
            val current = data.current
            Box(Modifier.fillMaxWidth(), Alignment.Center) {
                Ring(Logic.milestoneProgress(ms), 240.dp, 12.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        DotText("$days", 56.dp)
                        Text("DAYS", color = Grey)
                        Spacer(Modifier.height(8.dp))
                        val h = (ms / 3600000) % 24
                        val m = (ms / 60000) % 60
                        val s = (ms / 1000) % 60
                        Text("${h}h ${m}m ${s}s")
                    }
                }
            }
            if (current == null) {
                PrimaryButton("Start streak now") { vm.act { restartStreak(System.currentTimeMillis(), "") } }
                SecondaryButton("I started earlier") { pickDateTime(context, System.currentTimeMillis()) { at -> vm.act { setStreakStart(at) } } }
            } else {
                Text("Started ${dateTime(current.start)}", color = Grey)
                Text("Next milestone: ${Logic.nextMilestone(days)} days", color = Grey)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Edit start", Modifier.weight(1f)) {
                        pickDateTime(context, current.start) { at -> vm.act { setStreakStart(at) } }
                    }
                    SecondaryButton("Restart streak", Modifier.weight(1f)) { confirm = true }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat("Longest", "${Logic.fullDays(data.longestMs(now))}D", Modifier.weight(1f))
            Stat("Successful days", "${data.cleanDays.size}", Modifier.weight(1f))
        }

        Panel(title = "History") {
            val shown = LocalDate.ofEpochDay(data.day).withDayOfMonth(1).plusMonths(month.toLong())
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { month-- }) { Text("‹") }
                Text(shown.format(DateTimeFormatter.ofPattern("MMMM yyyy")), Modifier.weight(1f), textAlign = TextAlign.Center)
                TextButton(enabled = month < 0, onClick = { month++ }) { Text("›") }
            }
            val lead = shown.dayOfWeek.value - 1
            val cells = List(lead) { 0 } + (1..shown.lengthOfMonth()).toList()
            cells.chunked(7).forEach { week ->
                Row {
                    for (i in 0..6) {
                        val d = week.getOrElse(i) { 0 }
                        Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), Alignment.Center) {
                            if (d > 0) {
                                val day = shown.toEpochDay() + d - 1
                                val back = when {
                                    data.relapsedOn(day) -> Color.Transparent
                                    day in data.cleanDays -> Red
                                    else -> Color.Transparent
                                }
                                Box(
                                    Modifier.fillMaxSize().background(back, CircleShape)
                                        .then(if (data.relapsedOn(day)) Modifier.border(2.dp, White, CircleShape) else Modifier),
                                    Alignment.Center
                                ) { Text("$d", style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
            }
            Text("Red = successful day · ring = reset day", style = MaterialTheme.typography.labelSmall, color = Grey)
        }

        Panel(title = "Milestones and badges") {
            val best = Logic.fullDays(data.longestMs(now))
            Logic.milestones.toList().chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    row.forEach { m -> Badge("$m", if (best >= m) "Earned" else "Locked", best >= m) }
                }
            }
        }

        Panel(title = "Urge tracker and trigger journal") {
            UrgeForm(vm)
            data.urges.take(20).forEach { u ->
                Text("${dateTime(u.time)} · ${u.intensity}/10 · ${if (u.resisted) "resisted" else "acted on"}")
                Text(listOf(u.mood, u.trigger, u.note).filter { it.isNotEmpty() }.joinToString(" · "), color = Grey, style = MaterialTheme.typography.bodySmall)
            }
        }

        Panel(title = "Relapse history") {
            if (data.relapses.isEmpty()) Text("Nothing recorded.", color = Grey)
            data.relapses.forEach { s ->
                Text("${dateTime(s.end ?: 0)} · after ${Logic.fullDays(Logic.streakMs(s.start, s.end, now))} days")
                if (s.note.isNotEmpty()) Text(s.note, color = Grey, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Begin a new streak?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("A reset does not erase what you built. Your history and longest streak are kept.")
                Field(note, { note = it }, "What happened? (optional)", 2)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val text = note
                vm.act { restartStreak(System.currentTimeMillis(), text) }
                note = ""
                confirm = false
            }) { Text("Begin again") }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel", color = Grey) } }
    )
}

@Composable
fun Badge(value: String, caption: String, earned: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
        Box(
            Modifier.size(64.dp).background(if (earned) Red else Color.Transparent, CircleShape).border(2.dp, if (earned) Red else Line, CircleShape),
            Alignment.Center
        ) { DotText(value, 16.dp, color = if (earned) White else Grey) }
        Text(caption, style = MaterialTheme.typography.labelSmall, color = Grey)
    }
}

@Composable
fun UrgeForm(vm: MainViewModel, onSaved: () -> Unit = {}) {
    var intensity by rememberSaveable { mutableFloatStateOf(5f) }
    var mood by rememberSaveable { mutableStateOf("Restless") }
    var trigger by rememberSaveable { mutableStateOf("Boredom") }
    var note by rememberSaveable { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    val haptic = rememberHaptic()

    Text("Strength ${intensity.toInt()}/10")
    Slider(intensity, { intensity = it; saved = false }, valueRange = 1f..10f, steps = 8)
    Text("Mood", color = Grey)
    Choices(listOf("Calm", "Restless", "Stressed", "Lonely", "Tired", "Sad"), mood) { mood = it; saved = false }
    Text("Trigger", color = Grey)
    Choices(listOf("Boredom", "Social media", "Late night", "Stress", "Alone", "Other"), trigger) { trigger = it; saved = false }
    Field(note, { note = it; saved = false }, "Notes (optional)")
    fun save(resisted: Boolean) {
        val u = Urge(time = System.currentTimeMillis(), intensity = intensity.toInt(), mood = mood, trigger = trigger, note = note, resisted = resisted)
        vm.act { dao.put(u) }
        haptic()
        note = ""
        saved = true
        onSaved()
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryButton("I resisted", Modifier.weight(1f)) { save(true) }
        SecondaryButton("I acted on it", Modifier.weight(1f)) { save(false) }
    }
    if (saved) Text("Saved. Noticing it is progress.", color = Grey)
}

/** 60-second breathing, encouragement, a change of activity and a 5-minute challenge. */
@Composable
fun UrgeScreen(vm: MainViewModel, back: () -> Unit) {
    val now = rememberNow(50)
    var breathStart by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var challengeEnd by rememberSaveable { mutableLongStateOf(0L) }
    var idea by rememberSaveable { mutableIntStateOf((System.currentTimeMillis() % 6).toInt()) }
    val view = LocalView.current
    val haptic = rememberHaptic()
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    val messages = listOf(
        "This feeling is a wave. It will pass.", "You noticed it. That is already strength.",
        "Breathe out slowly. No need to act.", "Think of how you want to feel in one hour.",
        "One minute at a time.", "You are doing it right now."
    )
    val ideas = listOf(
        "Stand up and drink a glass of water.", "Take a 10-minute walk outside.", "Do 20 push-ups or squats.",
        "Wash your face with cool water and move to a shared room.", "Message or call someone you trust.", "Put the phone in another room and read 5 pages."
    )
    val elapsed = now - breathStart
    val done = elapsed >= 60000
    val phase = Logic.breathPhase(intArrayOf(4, 2, 6, 0), maxOf(0L, elapsed))
    LaunchedEffect(phase.first, done) { if (!done) haptic() }

    Screen("BREATHE", back) {
        Box(Modifier.fillMaxWidth(), Alignment.Center) {
            BreathingCircle(if (done) 0.5f else Logic.breathSize(phase.first, phase.second)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    DotText(if (done) "DONE" else listOf("IN", "HOLD", "OUT", "HOLD")[phase.first], 24.dp)
                    if (!done) Text("${ceil((60000 - elapsed) / 1000.0).toInt()}s", color = Grey)
                }
            }
        }
        Text(
            messages[((maxOf(0L, elapsed) / 10000) % messages.size).toInt()],
            Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium
        )
        if (done) SecondaryButton("Breathe for another minute") { breathStart = System.currentTimeMillis() }
        Panel(title = "Change of activity") {
            Text(ideas[idea % ideas.size])
            TextButton(onClick = { idea++ }) { Text("Another idea") }
        }
        Panel(title = "5-minute distraction challenge") {
            val left = challengeEnd - now
            when {
                challengeEnd == 0L -> {
                    Text("Do the activity above until the timer ends.", color = Grey)
                    PrimaryButton("Accept challenge") { challengeEnd = System.currentTimeMillis() + 300000 }
                }
                left > 0 -> DotText(Logic.clock(left + 999), 40.dp)
                else -> Text("Challenge complete. The urge did not decide for you.")
            }
        }
        Panel(title = "How are you, and what set it off?") { UrgeForm(vm) }
        SecondaryButton("Close", onClick = back)
    }
}
