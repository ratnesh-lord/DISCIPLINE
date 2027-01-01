package com.discipline.app.timer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.discipline.app.data.*
import com.discipline.app.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private fun BroadcastReceiver.async(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val c = context.applicationContext
        async {
            when (intent.action) {
                TIMER -> TimerEngine.finishIfDue(c)
                PAUSE -> TimerEngine.pause(c)
                RESUME -> TimerEngine.resume(c)
                STOP -> TimerEngine.stop(c)
                REMIND -> {
                    val id = intent.getLongExtra("habit", -1)
                    val repo = Repo.get(c)
                    val habit = repo.dao.habitsNow().firstOrNull { it.id == id && !it.archived }
                    if (habit != null && repo.dao.checked(id, today()) == 0) Notify.reminder(c, habit)
                    if (habit != null) Reminders.schedule(c, habit)
                }
            }
        }
    }

    companion object {
        const val TIMER = "timer"
        const val PAUSE = "pause"
        const val RESUME = "resume"
        const val STOP = "stop"
        const val REMIND = "remind"
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val c = context.applicationContext
        async {
            Reminders.scheduleAll(c)
            TimerEngine.finishIfDue(c)
            val t = c.store.data.first().timer()
            TimerEngine.schedule(c, t)
            Notify.timer(c, t)
            Widgets.updateAll(c)
        }
    }
}

object Reminders {
    fun schedule(c: Context, h: Habit) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            c, 100 + h.id.toInt(),
            Intent(c, AlarmReceiver::class.java).setAction(AlarmReceiver.REMIND).putExtra("habit", h.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
        if (h.reminder < 0 || h.archived) return
        val time = LocalTime.of(h.reminder / 60, h.reminder % 60)
        var at = LocalDate.now().atTime(time).atZone(ZoneId.systemDefault())
        if (at.toInstant().toEpochMilli() <= System.currentTimeMillis() + 1000) at = at.plusDays(1)
        val ms = at.toInstant().toEpochMilli()
        if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
    }

    suspend fun scheduleAll(c: Context) = Repo.get(c).dao.habitsNow().forEach { schedule(c, it) }
}

/** Hourly refresh so widgets roll over to a new day. */
class RefreshWorker(c: Context, params: WorkerParameters) : CoroutineWorker(c, params) {
    override suspend fun doWork(): Result {
        TimerEngine.finishIfDue(applicationContext)
        Widgets.updateAll(applicationContext)
        return Result.success()
    }
}
