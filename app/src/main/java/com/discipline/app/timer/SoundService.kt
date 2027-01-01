package com.discipline.app.timer

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.IBinder
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import com.discipline.app.R
import kotlinx.coroutines.*

/** Spoken and on-screen guidance for each kind of meditation. */
object Scripts {
    private val all = mapOf(
        "Guided meditation" to listOf("Sit comfortably and close your eyes.", "Notice your breath, without changing it.", "If a thought appears, let it pass and return to the breath.", "Relax your jaw and shoulders.", "Feel the whole body breathing.", "Gently bring your attention back to the room."),
        "Mindfulness" to listOf("Arrive in this moment.", "Name one sound you can hear.", "Notice the contact between your body and the seat.", "Watch thoughts come and go like traffic.", "Return to the present, again and again.", "Carry this attention into what comes next."),
        "Relaxation" to listOf("Let your breathing slow down.", "Tense your feet, then release.", "Soften your legs and hips.", "Release your stomach and chest.", "Let your arms and hands grow heavy.", "Smooth your forehead. Rest here."),
        "Sleep meditation" to listOf("Lie down and let the bed hold you.", "Breathe out longer than you breathe in.", "The day is finished. Nothing else needs solving tonight.", "Relax from your toes to your head.", "Let each breath become quieter.", "Drift when you are ready."),
        "Morning meditation" to listOf("Good morning. Sit tall.", "Take a full breath and feel yourself wake.", "Think of one thing you are grateful for.", "Choose how you want to show up today.", "Picture your most important task, done calmly.", "Open your eyes and begin."),
        "Stress relief" to listOf("You are safe to pause for a few minutes.", "Breathe out slowly, as if through a straw.", "Drop your shoulders away from your ears.", "Name what worries you, then set it aside for now.", "Ask what one small step would help.", "Take that calm with you.")
    )

    fun lines(type: String): List<String> = all[type] ?: emptyList()
    val types get() = all.keys.toList()
}

/** Keeps ambient sound and voice guidance playing with the screen off. */
class SoundService : Service() {
    private var track: AudioTrack? = null
    private var tts: TextToSpeech? = null
    private var wake: PowerManager.WakeLock? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        Notify.channels(this)
        val n = Notification.Builder(this, "timer").setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Meditation sound").setContentIntent(Notify.open(this, "meditate")).setOngoing(true).build()
        startForeground(Notify.SOUND_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)

        release()
        val sound = intent.getStringExtra("sound").orEmpty()
        val script = Scripts.lines(intent.getStringExtra("script").orEmpty())
        val total = intent.getLongExtra("total", 0)
        val done = intent.getLongExtra("done", 0)
        val left = if (total > 0) maxOf(0L, total - done) else 60 * 60000L

        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "discipline:sound").apply { acquire(left + 5000) }
        if (sound.isNotEmpty()) play(sound)
        if (script.isNotEmpty() && total > 0) speak(script, total, done)
        scope.launch {
            delay(left)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun play(name: String) {
        val res = when (name) {
            "Rain" -> R.raw.rain
            "Ocean" -> R.raw.ocean
            "Forest" -> R.raw.forest
            "Wind" -> R.raw.wind
            else -> R.raw.white
        }
        val bytes = resources.openRawResource(res).use { it.readBytes() }
        val size = bytes.size - 44 // WAV header
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(22050).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(size)
            .build()
        t.write(bytes, 44, size)
        t.setLoopPoints(0, size / 2, -1)
        t.play()
        track = t
    }

    private fun speak(lines: List<String>, total: Long, done: Long) {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) readAloud(lines, total, done)
        }
    }

    private fun readAloud(lines: List<String>, total: Long, done: Long) {
        tts?.setSpeechRate(0.85f)
        val gap = total / lines.size
        scope.launch {
            var spent = done
            var i = (done / gap).toInt()
            while (i < lines.size) {
                delay(maxOf(0L, i * gap - spent))
                spent = maxOf(spent, i * gap)
                tts?.speak(lines[i], TextToSpeech.QUEUE_FLUSH, null, "line$i")
                i++
            }
        }
    }

    private fun release() {
        scope.coroutineContext.cancelChildren()
        track?.release()
        track = null
        tts?.shutdown()
        tts = null
        if (wake?.isHeld == true) wake?.release()
        wake = null
    }

    override fun onDestroy() {
        release()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** Call only while the app is on screen. */
        fun start(c: Context, sound: String, script: String, total: Long, done: Long) {
            val i = Intent(c, SoundService::class.java)
                .putExtra("sound", sound).putExtra("script", script).putExtra("total", total).putExtra("done", done)
            try {
                c.startForegroundService(i)
            } catch (e: IllegalStateException) {
                // Android refused a background start; the timer itself still runs.
            }
        }

        fun stop(c: Context) {
            c.stopService(Intent(c, SoundService::class.java))
        }
    }
}
