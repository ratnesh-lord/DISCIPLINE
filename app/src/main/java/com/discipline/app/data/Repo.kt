package com.discipline.app.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.discipline.app.core.Logic
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

val Context.store by preferencesDataStore("settings")

object Keys {
    val focusTarget = intPreferencesKey("focusTarget")
    val appLock = booleanPreferencesKey("appLock")
    val challengeStart = longPreferencesKey("challengeStart")
    val deepGoal = stringPreferencesKey("deepGoal")
    val quoteShift = longPreferencesKey("quoteShift")
    val seeded = booleanPreferencesKey("seeded")

    val tKind = stringPreferencesKey("tKind")
    val tLabel = stringPreferencesKey("tLabel")
    val tTask = stringPreferencesKey("tTask")
    val tSound = stringPreferencesKey("tSound")
    val tVoice = booleanPreferencesKey("tVoice")
    val tTotal = longPreferencesKey("tTotal")
    val tStarted = longPreferencesKey("tStarted")
    val tAccumulated = longPreferencesKey("tAccumulated")
    val tSince = longPreferencesKey("tSince")
    val tBreak = intPreferencesKey("tBreak")
}

data class Settings(
    val focusTarget: Int = 120,
    val appLock: Boolean = false,
    val challengeStart: Long = 0,
    val deepGoal: String = "",
    val quoteShift: Long = 0
)

const val IDLE = "IDLE"
const val FOCUS = "FOCUS"
const val BREAK = "BREAK"
const val MEDITATE = "MEDITATE"
const val STOPWATCH = "STOPWATCH"

/** The single running timer. Stored as wall-clock times, so it survives the app being closed. */
data class TimerState(
    val kind: String = IDLE,
    val label: String = "",
    val task: String = "",
    val sound: String = "",
    val voice: Boolean = false,
    val total: Long = 0,
    val started: Long = 0,
    val accumulated: Long = 0,
    val since: Long = 0,
    val breakMin: Int = 0
) {
    val active get() = kind != IDLE
    val running get() = active && since > 0
    fun elapsed(now: Long = System.currentTimeMillis()) = Logic.elapsed(accumulated, since, now)
    fun remaining(now: Long = System.currentTimeMillis()) = maxOf(0L, total - elapsed(now))
}

fun Preferences.timer() = TimerState(
    this[Keys.tKind] ?: IDLE, this[Keys.tLabel] ?: "", this[Keys.tTask] ?: "", this[Keys.tSound] ?: "",
    this[Keys.tVoice] ?: false, this[Keys.tTotal] ?: 0, this[Keys.tStarted] ?: 0,
    this[Keys.tAccumulated] ?: 0, this[Keys.tSince] ?: 0, this[Keys.tBreak] ?: 0
)

fun Preferences.settings() = Settings(
    this[Keys.focusTarget] ?: 120, this[Keys.appLock] ?: false, this[Keys.challengeStart] ?: 0,
    this[Keys.deepGoal] ?: "", this[Keys.quoteShift] ?: 0
)

fun dayOf(ms: Long): Long = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
fun today(): Long = LocalDate.now().toEpochDay()

data class DayStats(
    val day: Long, val habitsDone: Int, val habits: Int, val focusMin: Int, val meditationMin: Int,
    val journal: Boolean, val clean: Boolean, val score: Int, val goals: List<Boolean>
)

/** Everything the app and widgets show, read in one go. */
data class AppData(
    val streaks: List<Streak> = emptyList(),
    val urges: List<Urge> = emptyList(),
    val focus: List<FocusSession> = emptyList(),
    val meditations: List<Meditation> = emptyList(),
    val distractions: List<Distraction> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val allHabits: List<Habit> = emptyList(),
    val checks: List<HabitCheck> = emptyList(),
    val journal: List<Journal> = emptyList(),
    val routine: List<Routine> = emptyList(),
    val routineChecks: List<RoutineCheck> = emptyList(),
    val settings: Settings = Settings(),
    val timer: TimerState = TimerState(),
    val day: Long = today(),
    val loaded: Boolean = false
) {
    val habits get() = allHabits.filter { !it.archived }
    val current get() = streaks.lastOrNull { it.end == null }
    val relapses get() = streaks.filter { it.end != null }.sortedByDescending { it.end }

    private val focusByDay by lazy { focus.groupBy { dayOf(it.id) }.mapValues { e -> e.value.sumOf { it.seconds } / 60 } }
    private val meditationByDay by lazy { meditations.groupBy { dayOf(it.id) }.mapValues { e -> e.value.sumOf { it.seconds } / 60 } }
    private val checksByDay by lazy { checks.groupBy { it.day }.mapValues { e -> e.value.map { it.habitId }.toSet() } }
    private val journalDays by lazy { journal.map { it.day }.toSet() }
    private val relapseDays by lazy { streaks.mapNotNull { s -> s.end?.let { dayOf(it) } }.toSet() }
    val cleanDays by lazy {
        Logic.successfulDays(streaks.map { dayOf(it.start) to (it.end?.let { e -> dayOf(e) } ?: day) }, relapseDays)
    }

    fun currentMs(now: Long) = current?.let { Logic.streakMs(it.start, null, now) } ?: 0L
    fun longestMs(now: Long) = streaks.maxOfOrNull { Logic.streakMs(it.start, it.end, now) } ?: 0L
    fun relapsedOn(d: Long) = d in relapseDays

    fun isChecked(habitId: Long, d: Long = day) = checksByDay[d]?.contains(habitId) == true
    fun habitDays(habitId: Long) = checks.filter { it.habitId == habitId }.map { it.day }.toSet()

    fun stats(d: Long): DayStats {
        val done = checksByDay[d] ?: emptySet()
        // A habit counts from the day it was created (or earlier, if it was ticked then).
        val list = habits.filter { it.createdDay <= d || it.id in done }
        val hd = list.count { it.id in done }
        val f = focusByDay[d] ?: 0
        val m = meditationByDay[d] ?: 0
        val j = d in journalDays
        val clean = d in cleanDays
        return DayStats(
            d, hd, list.size, f, m, j, clean,
            Logic.score(hd, list.size, f, settings.focusTarget, m, j, clean),
            Logic.challengeGoals(hd, list.size, f, settings.focusTarget, m, j)
        )
    }

    val todayStats by lazy { stats(day) }
    val openTasks get() = tasks.filter { it.doneDay == null || it.doneDay == day }

    /** Habits, today's tasks and routine steps completed. */
    val progress: Int
        get() {
            val done = todayStats.habitsDone + openTasks.count { it.doneDay != null } +
                routineChecks.count { c -> c.day == day && routine.any { it.id == c.itemId } }
            return Logic.percent(done, habits.size + openTasks.size + routine.size)
        }

    /** Days since the start of the 90-day challenge on which all four goals were met. */
    val challengeDaysDone: Int
        get() = if (settings.challengeStart == 0L) 0
        else (settings.challengeStart..minOf(day, settings.challengeStart + 89)).count { d -> stats(d).goals.all { it } }

    val focusMinutes get() = focus.sumOf { it.seconds } / 60
    val meditationMinutes get() = meditations.sumOf { it.seconds } / 60
    val xp get() = Logic.xp(checks.size, focusMinutes, meditationMinutes, challengeDaysDone)
    val quote get() = Logic.quote(day + settings.quoteShift)
}

class Repo private constructor(private val context: Context) {
    val dao = Db.get(context).dao()

    private val minuteTicker = flow {
        while (true) {
            emit(today())
            delay(60000)
        }
    }.distinctUntilChanged()

    @Suppress("UNCHECKED_CAST")
    fun data(): Flow<AppData> = combine(
        listOf<Flow<Any>>(
            dao.streaks(), dao.urges(), dao.focus(), dao.meditations(), dao.distractions(), dao.tasks(),
            dao.habits(), dao.checks(), dao.journal(), dao.routine(), dao.routineChecks(),
            context.store.data, minuteTicker
        )
    ) { v ->
        val p = v[11] as Preferences
        AppData(
            v[0] as List<Streak>, v[1] as List<Urge>, v[2] as List<FocusSession>, v[3] as List<Meditation>,
            v[4] as List<Distraction>, v[5] as List<Task>, v[6] as List<Habit>, v[7] as List<HabitCheck>,
            v[8] as List<Journal>, v[9] as List<Routine>, v[10] as List<RoutineCheck>,
            p.settings(), p.timer(), v[12] as Long, true
        )
    }

    suspend fun now(): AppData = data().first()

    private val seedLock = Mutex()

    suspend fun seed(): Unit = seedLock.withLock {
        if (context.store.data.first()[Keys.seeded] == true) return@withLock
        listOf(
            "Wake up early", "Exercise", "Read books", "Meditate", "No pornography", "Deep work", "Drink water",
            "Sleep on time", "Avoid excessive social media", "Journal"
        ).forEach { dao.put(Habit(name = it, createdDay = today())) }
        listOf("Wake up", "Drink water", "Exercise", "Meditation", "Plan the day")
            .forEach { dao.put(Routine(morning = true, title = it)) }
        listOf("Review daily progress", "Journal", "Prepare tomorrow's tasks", "Meditation", "Sleep")
            .forEach { dao.put(Routine(morning = false, title = it)) }
        context.store.edit { it[Keys.seeded] = true }
        Unit
    }

    suspend fun toggleHabit(id: Long, day: Long = today()) {
        if (dao.checked(id, day) > 0) dao.delete(HabitCheck(id, day)) else dao.put(HabitCheck(id, day))
    }

    /** Starts the first streak, or ends the running one and begins again. */
    suspend fun restartStreak(at: Long, note: String) {
        dao.openStreak()?.let { dao.put(it.copy(end = maxOf(at, it.start), note = note)) }
        dao.put(Streak(start = at))
    }

    /** Moves the start of the running streak, for correcting the date. */
    suspend fun setStreakStart(at: Long) {
        val open = dao.openStreak()
        dao.put(open?.copy(start = at) ?: Streak(start = at))
    }

    suspend fun edit(block: (MutablePreferences) -> Unit) {
        context.store.edit { block(it) }
    }

    companion object {
        @Volatile
        private var instance: Repo? = null

        fun get(context: Context): Repo = instance ?: synchronized(this) {
            instance ?: Repo(context.applicationContext).also { instance = it }
        }
    }
}
