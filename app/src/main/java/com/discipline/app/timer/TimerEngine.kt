package com.discipline.app.timer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.datastore.preferences.core.MutablePreferences
import com.discipline.app.data.*
import com.discipline.app.widget.Widgets
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * No UI loop keeps time. The start time is saved, and an exact alarm fires at the end,
 * so the timer stays right when the app is closed or the screen is locked.
 */
object TimerEngine {
    private val lock = Mutex()

    private suspend fun state(c: Context) = c.store.data.first().timer()

    private fun MutablePreferences.write(t: TimerState) {
        this[Keys.tKind] = t.kind
        this[Keys.tLabel] = t.label
        this[Keys.tTask] = t.task
        this[Keys.tSound] = t.sound
        this[Keys.tVoice] = t.voice
        this[Keys.tTotal] = t.total
        this[Keys.tStarted] = t.started
        this[Keys.tAccumulated] = t.accumulated
        this[Keys.tSince] = t.since
        this[Keys.tBreak] = t.breakMin
    }

    private suspend fun save(c: Context, t: TimerState) {
        Repo.get(c).edit { it.write(t) }
        schedule(c, t)
        Notify.timer(c, t)
        Widgets.updateAll(c)
    }

    /** Starts a timer. Anything already running is saved first. totalMs 0 means stopwatch. */
    suspend fun start(
        c: Context, kind: String, label: String, totalMs: Long,
        task: String = "", sound: String = "", voice: Boolean = false, breakMin: Int = 0
    ): Unit = lock.withLock {
        record(c, state(c))
        SoundService.stop(c)
        val now = System.currentTimeMillis()
        val t = TimerState(kind, label, task, sound, voice, totalMs, now, 0, now, breakMin)
        save(c, t)
        if (kind == MEDITATE && (sound.isNotEmpty() || voice)) SoundService.start(c, sound, if (voice) label else "", totalMs, 0)
    }

    suspend fun pause(c: Context): Unit = lock.withLock {
        val t = state(c)
        if (!t.running) return@withLock
        SoundService.stop(c)
        save(c, t.copy(accumulated = t.elapsed(), since = 0))
    }

    suspend fun resume(c: Context): Unit = lock.withLock {
        val t = state(c)
        if (!t.active || t.running) return@withLock
        val next = t.copy(since = System.currentTimeMillis())
        save(c, next)
        if (t.kind == MEDITATE && (t.sound.isNotEmpty() || t.voice)) {
            SoundService.start(c, t.sound, if (t.voice) t.label else "", t.total, t.accumulated)
        }
    }

    suspend fun stop(c: Context): Unit = lock.withLock {
        record(c, state(c))
        SoundService.stop(c)
        save(c, TimerState())
    }

    /** Called by the alarm, and when the app opens in case the alarm was missed. */
    suspend fun finishIfDue(c: Context): Unit = lock.withLock {
        val t = state(c)
        if (!t.running || t.total <= 0 || t.remaining() > 500) return@withLock
        record(c, t)
        SoundService.stop(c)
        // After a focus block, remember the break length so the app can offer it.
        save(c, TimerState(breakMin = if (t.kind == FOCUS) t.breakMin else 0))
        val text = when (t.kind) {
            FOCUS -> "Focus session complete. Well done."
            BREAK -> "Break over. Ready when you are."
            else -> "Meditation complete."
        }
        Notify.done(c, t.label.ifEmpty { "Timer" }, text)
    }

    /** Saves focus or meditation time of at least one minute. */
    private suspend fun record(c: Context, t: TimerState) {
        if (!t.active || t.kind == BREAK) return
        val ms = if (t.total > 0) minOf(t.total, t.elapsed()) else t.elapsed()
        val seconds = ((ms + 500) / 1000).toInt()
        if (seconds < 60) return
        val dao = Repo.get(c).dao
        if (t.kind == MEDITATE) dao.put(Meditation(t.started, seconds, t.label))
        else dao.put(FocusSession(t.started, seconds, t.label, t.task))
    }

    fun schedule(c: Context, t: TimerState) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            c, 1, Intent(c, AlarmReceiver::class.java).setAction(AlarmReceiver.TIMER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
        if (!t.running || t.total <= 0) return
        val at = System.currentTimeMillis() + t.remaining()
        if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }
}
