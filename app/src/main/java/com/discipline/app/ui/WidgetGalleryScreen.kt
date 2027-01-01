package com.discipline.app.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.discipline.app.core.Logic
import com.discipline.app.data.AppData
import com.discipline.app.widget.*

private fun pin(context: Context, receiver: Class<*>) {
    val manager = context.getSystemService(AppWidgetManager::class.java)
    val asked = manager.isRequestPinAppWidgetSupported &&
        manager.requestPinAppWidget(ComponentName(context, receiver), null, null)
    if (!asked) Toast.makeText(context, "Long-press your home screen, then choose Widgets.", Toast.LENGTH_LONG).show()
}

@Composable
private fun Preview(name: String, sizes: String, receiver: Class<*>, content: @Composable ColumnScope.() -> Unit) {
    val context = LocalContext.current
    Panel(title = "$name · $sizes") {
        Column(
            Modifier.fillMaxWidth().background(Black, RoundedCornerShape(28.dp)).border(1.dp, Line, RoundedCornerShape(28.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp), content = content
        )
        SecondaryButton("Add to home screen") { pin(context, receiver) }
    }
}

@Composable
fun WidgetGalleryScreen(data: AppData, back: () -> Unit) {
    val now = System.currentTimeMillis()
    val s = data.todayStats
    val days = Logic.fullDays(data.currentMs(now))
    Screen("WIDGETS", back) {
        Text("These previews use your data. Every widget can be resized: long-press it on the home screen.", color = Grey)
        Preview("NoFap streak", "2×2 to 4×3", StreakWidgetReceiver::class.java) {
            DotText("$days", 48.dp)
            Text("days · longest ${Logic.fullDays(data.longestMs(now))}", color = Grey)
            LinearProgressIndicator(progress = { Logic.milestoneProgress(data.currentMs(now)) }, modifier = Modifier.fillMaxWidth())
            Text(data.quote, color = Grey)
        }
        Preview("Dashboard", "2×2 to 4×3", DashboardWidgetReceiver::class.java) {
            DotText("${s.score}", 40.dp)
            Text("score · ${data.progress}% of today", color = Grey)
            Text("Habits ${s.habitsDone}/${s.habits} · Focus ${s.focusMin}m · Meditation ${s.meditationMin}m")
        }
        Preview("Focus timer", "2×2 to 4×3", FocusWidgetReceiver::class.java) {
            DotText(if (data.timer.active) Logic.clock(data.timer.remaining(now)) else "25:00", 32.dp)
            Text("Today ${s.focusMin}m", color = Grey)
            Text("▶ START", color = Red)
        }
        Preview("Meditation", "2×2 to 4×2", MeditationWidgetReceiver::class.java) {
            DotText("${data.meditationMinutes}", 32.dp)
            Text("total minutes · last ${data.meditations.firstOrNull()?.let { it.seconds / 60 } ?: 0}m", color = Grey)
            Text("BREATHE 5 MIN", color = Red)
        }
        Preview("Daily habits", "3×2 to 4×5", HabitsWidgetReceiver::class.java) {
            data.habits.take(4).forEach { Text((if (data.isChecked(it.id)) "● " else "○ ") + it.name) }
        }
        Preview("Motivation", "3×1 to 4×2", QuoteWidgetReceiver::class.java) {
            Text(data.quote, style = MaterialTheme.typography.titleMedium)
            Text("↻ NEW", color = Red)
        }
    }
}
