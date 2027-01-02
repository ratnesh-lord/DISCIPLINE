package com.discipline.app.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.color.ColorProvider
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.discipline.app.MainActivity
import com.discipline.app.R
import com.discipline.app.core.DotFont
import com.discipline.app.core.Logic
import com.discipline.app.data.*
import com.discipline.app.timer.TimerEngine
import kotlinx.coroutines.flow.first

object Widgets {
    suspend fun updateAll(c: Context) {
        StreakWidget().updateAll(c)
        DashboardWidget().updateAll(c)
        FocusWidget().updateAll(c)
        MeditationWidget().updateAll(c)
        HabitsWidget().updateAll(c)
        QuoteWidget().updateAll(c)
    }
}

// Light and dark system themes.
private val bg = ColorProvider(day = Color(0xFFF4F4F2), night = Color(0xFF000000))
private val fg = ColorProvider(day = Color(0xFF111111), night = Color(0xFFFFFFFF))
private val dim = ColorProvider(day = Color(0xFF666666), night = Color(0xFF9A9A9A))
private val red = ColorProvider(day = Color(0xFFD71921), night = Color(0xFFD71921))
private val track = ColorProvider(day = Color(0xFFD8D8D6), night = Color(0xFF2A2A2A))

private val SMALL = DpSize(110.dp, 100.dp)
private val MEDIUM = DpSize(220.dp, 100.dp)
private val LARGE = DpSize(220.dp, 220.dp)

private val isSmall: Boolean @Composable get() = LocalSize.current.width < MEDIUM.width
private val isLarge: Boolean @Composable get() = LocalSize.current.height >= LARGE.height

private fun link(c: Context, route: String) = actionStartActivity(
    Intent(c, MainActivity::class.java).setData(Uri.parse("discipline://$route"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
)

/** Dot-matrix numbers drawn as a white image, then tinted for the theme. */
@Composable
private fun Dots(text: String, height: Dp) {
    val cell = 10
    val bitmap = Bitmap.createBitmap(DotFont.columns(text) * cell, 7 * cell, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    DotFont.forEachDot(text) { x, y -> canvas.drawCircle(x * cell + 5f, y * cell + 5f, 4.2f, paint) }
    val width = height * (DotFont.columns(text) / 7f)
    val available = LocalSize.current.width - 28.dp
    val w = if (width > available) available else width
    Image(
        ImageProvider(bitmap), text, GlanceModifier.width(w).height(w * (7f / DotFont.columns(text))),
        colorFilter = ColorFilter.tint(fg)
    )
}

@Composable
private fun Label(text: String, color: androidx.glance.unit.ColorProvider = dim, size: Int = 12, bold: Boolean = false, lines: Int = 1) {
    Text(text, style = TextStyle(color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal), maxLines = lines)
}

@Composable
private fun Pill(text: String, action: androidx.glance.action.Action, filled: Boolean = true) {
    Box(
        GlanceModifier.background(if (filled) red else track).cornerRadius(18.dp).padding(horizontal = 14.dp, vertical = 8.dp).clickable(action),
        contentAlignment = Alignment.Center
    ) {
        Label(text, if (filled) ColorProvider(day = Color.White, night = Color.White) else fg, 12, true)
    }
}

@Composable
private fun Frame(route: String, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalContext.current
    Column(
        GlanceModifier.fillMaxSize().background(bg).cornerRadius(24.dp).padding(14.dp).clickable(link(c, route)),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        content = content
    )
}

abstract class DataWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = Repo.get(context)
        repo.seed()
        val updates = repo.data()
        val first = updates.first()
        provideContent {
            val data by updates.collectAsState(first)
            Content(data)
        }
    }

    @Composable
    abstract fun Content(data: AppData)
}

class StreakWidget : DataWidget() {
    @Composable
    override fun Content(data: AppData) {
        val now = System.currentTimeMillis()
        val ms = data.currentMs(now)
        val hours = (ms / 3600000) % 24
        Frame("streak") {
            Label("STREAK", red, 11, true)
            Spacer(GlanceModifier.height(6.dp))
            Dots("${Logic.fullDays(ms)}", if (isLarge) 64.dp else 36.dp)
            Label(if (data.current == null) "Tap to start" else "days  ${hours}h", fg)
            if (!isSmall || isLarge) Label("Longest ${Logic.fullDays(data.longestMs(now))} days")
            Spacer(GlanceModifier.height(6.dp))
            LinearProgressIndicator(Logic.milestoneProgress(ms), GlanceModifier.fillMaxWidth(), red, track)
            if (isLarge) Label("Next: ${Logic.nextMilestone(Logic.fullDays(ms))} days")
            if (!isSmall || isLarge) Label(data.quote, lines = 2)
        }
    }
}

class DashboardWidget : DataWidget() {
    @Composable
    override fun Content(data: AppData) {
        val s = data.todayStats
        Frame("home") {
            Label("DISCIPLINE", red, 11, true)
            Spacer(GlanceModifier.height(6.dp))
            Dots("${s.score}", if (isLarge) 56.dp else 32.dp)
            Label("score  ${data.progress}%", fg)
            Spacer(GlanceModifier.height(6.dp))
            LinearProgressIndicator(data.progress / 100f, GlanceModifier.fillMaxWidth(), red, track)
            if (isLarge) {
                Label("Habits ${s.habitsDone}/${s.habits}", fg, 16)
                Label("Focus ${s.focusMin} min", fg, 16)
                Label("Meditation ${s.meditationMin} min", fg, 16)
            } else if (!isSmall) {
                Label("Habits ${s.habitsDone}/${s.habits} · Focus ${s.focusMin}m · Calm ${s.meditationMin}m", fg)
            } else {
                Label("${s.habitsDone}/${s.habits} · ${s.focusMin}m · ${s.meditationMin}m")
            }
        }
    }
}

class FocusWidget : DataWidget() {
    @Composable
    override fun Content(data: AppData) {
        val t = data.timer
        val busy = t.active && t.kind != MEDITATE
        val context = LocalContext.current
        Frame("focus") {
            Label(if (!busy) "FOCUS · READY" else t.label.uppercase() + if (t.running) "" else " · PAUSED", red, 11, true)
            Spacer(GlanceModifier.height(6.dp))
            if (busy && t.running) {
                // Android's own chronometer ticks every second without waking the app.
                val views = RemoteViews(context.packageName, R.layout.widget_chrono)
                val countdown = t.total > 0
                val base = SystemClock.elapsedRealtime() + if (countdown) t.remaining() else -t.elapsed()
                views.setChronometerCountDown(R.id.chrono, countdown)
                views.setChronometer(R.id.chrono, base, null, true)
                AndroidRemoteViews(views, GlanceModifier.fillMaxWidth().height(44.dp))
            } else {
                Dots(if (busy) Logic.clock(if (t.total > 0) t.remaining() else t.elapsed()) else "25:00", 32.dp)
            }
            Label("Today ${data.todayStats.focusMin} min")
            Spacer(GlanceModifier.height(8.dp))
            Row {
                if (!busy) {
                    Pill("START", actionRunCallback<FocusAction>(actionParametersOf(CMD to "start25")))
                    if (!isSmall) {
                        Spacer(GlanceModifier.width(8.dp))
                        Pill("50 MIN", actionRunCallback<FocusAction>(actionParametersOf(CMD to "start50")), false)
                    }
                } else {
                    Pill(
                        if (t.running) "PAUSE" else "RESUME",
                        actionRunCallback<FocusAction>(actionParametersOf(CMD to if (t.running) "pause" else "resume"))
                    )
                    if (!isSmall) {
                        Spacer(GlanceModifier.width(8.dp))
                        Pill("STOP", actionRunCallback<FocusAction>(actionParametersOf(CMD to "stop")), false)
                    }
                }
            }
        }
    }
}

class MeditationWidget : DataWidget() {
    @Composable
    override fun Content(data: AppData) {
        val c = LocalContext.current
        val last = data.meditations.firstOrNull()?.let { it.seconds / 60 } ?: 0
        Frame("meditate") {
            Label("MEDITATE", red, 11, true)
            Spacer(GlanceModifier.height(6.dp))
            Dots("${data.meditationMinutes}", if (isLarge) 56.dp else 28.dp)
            Label("total minutes", fg)
            Label("Last session $last min")
            Spacer(GlanceModifier.height(8.dp))
            Pill(if (isSmall) "BREATHE 5" else "BREATHE 5 MIN", link(c, "breathe5"))
        }
    }
}

class HabitsWidget : DataWidget() {
    @Composable
    override fun Content(data: AppData) {
        val c = LocalContext.current
        Column(GlanceModifier.fillMaxSize().background(bg).cornerRadius(24.dp).padding(12.dp)) {
            Row(GlanceModifier.fillMaxWidth().padding(bottom = 4.dp).clickable(link(c, "habits"))) {
                Label("HABITS  ${data.todayStats.habitsDone}/${data.todayStats.habits}", red, 12, true)
            }
            LazyColumn(GlanceModifier.fillMaxSize()) {
                items(data.habits, itemId = { it.id }) { h ->
                    val done = data.isChecked(h.id)
                    Row(
                        GlanceModifier.fillMaxWidth().padding(vertical = 7.dp)
                            .clickable(actionRunCallback<ToggleHabit>(actionParametersOf(HABIT to h.id))),
                        verticalAlignment = Alignment.Vertical.CenterVertically
                    ) {
                        Label(if (done) "●" else "○", if (done) red else fg, 18)
                        Spacer(GlanceModifier.width(10.dp))
                        Label(h.name, if (done) dim else fg, 14)
                    }
                }
            }
        }
    }
}

class QuoteWidget : DataWidget() {
    @Composable
    override fun Content(data: AppData) {
        Frame("home") {
            Label(data.quote, fg, if (isLarge) 22 else 15, true, if (isLarge) 6 else 3)
            Spacer(GlanceModifier.height(6.dp))
            Box(GlanceModifier.clickable(actionRunCallback<NextQuote>()).padding(vertical = 4.dp)) { Label("↻ NEW", red, 12, true) }
        }
    }
}

private val CMD = ActionParameters.Key<String>("cmd")
private val HABIT = ActionParameters.Key<Long>("habit")

class FocusAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        when (parameters[CMD]) {
            "start25" -> TimerEngine.start(context, FOCUS, "Pomodoro", 25 * 60000L, breakMin = 5)
            "start50" -> TimerEngine.start(context, FOCUS, "Long session", 50 * 60000L, breakMin = 10)
            "pause" -> TimerEngine.pause(context)
            "resume" -> TimerEngine.resume(context)
            "stop" -> TimerEngine.stop(context)
        }
    }
}

class ToggleHabit : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[HABIT] ?: return
        Repo.get(context).toggleHabit(id)
        Widgets.updateAll(context)
    }
}

class NextQuote : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Repo.get(context).edit { it[Keys.quoteShift] = (it[Keys.quoteShift] ?: 0) + 1 }
        Widgets.updateAll(context)
    }
}

class StreakWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StreakWidget()
}

class DashboardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DashboardWidget()
}

class FocusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FocusWidget()
}

class MeditationWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MeditationWidget()
}

class HabitsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HabitsWidget()
}

class QuoteWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuoteWidget()
}
