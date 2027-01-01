package com.discipline.app.timer

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.discipline.app.MainActivity
import com.discipline.app.R
import com.discipline.app.data.*

object Notify {
    private const val TIMER_ID = 1
    const val SOUND_ID = 2

    fun channels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("timer", "Running timer", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel("done", "Timer finished", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) })
        nm.createNotificationChannel(NotificationChannel("remind", "Habit reminders", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun allowed(c: Context) = Build.VERSION.SDK_INT < 33 ||
        c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun open(c: Context, route: String): PendingIntent = PendingIntent.getActivity(
        c, route.hashCode(),
        Intent(c, MainActivity::class.java).setData(Uri.parse("discipline://$route"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun action(c: Context, name: String, title: String): Notification.Action {
        val pi = PendingIntent.getBroadcast(
            c, name.hashCode(), Intent(c, AlarmReceiver::class.java).setAction(name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Action.Builder(null, title, pi).build()
    }

    /** The ongoing notification. Android itself counts the time, so nothing runs in the app. */
    fun timer(c: Context, t: TimerState) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.cancel(TIMER_ID)
        if (!t.active || !allowed(c)) return
        val b = Notification.Builder(c, "timer")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(t.label)
            .setContentIntent(open(c, if (t.kind == MEDITATE) "session" else "focus"))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (t.running) {
            b.setContentText(t.task.ifEmpty { "In progress" }).setShowWhen(true).setUsesChronometer(true)
            if (t.total > 0) b.setWhen(System.currentTimeMillis() + t.remaining()).setChronometerCountDown(true)
            else b.setWhen(System.currentTimeMillis() - t.elapsed())
            b.addAction(action(c, AlarmReceiver.PAUSE, "Pause"))
        } else {
            b.setContentText("Paused").addAction(action(c, AlarmReceiver.RESUME, "Resume"))
        }
        b.addAction(action(c, AlarmReceiver.STOP, "Stop"))
        nm.notify(TIMER_ID, b.build())
    }

    private fun post(c: Context, id: Int, channel: String, title: String, text: String, route: String) {
        if (!allowed(c)) return
        c.getSystemService(NotificationManager::class.java).notify(
            id,
            Notification.Builder(c, channel).setSmallIcon(R.drawable.ic_stat).setContentTitle(title)
                .setContentText(text).setContentIntent(open(c, route)).setAutoCancel(true).build()
        )
    }

    fun done(c: Context, title: String, text: String) = post(c, 3, "done", title, text, "home")
    fun reminder(c: Context, habit: Habit) = post(c, 1000 + habit.id.toInt(), "remind", habit.name, "A small step for today.", "habits")
}
