package com.discipline.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Local backup (JSON) and progress export (CSV) through the system file picker. */
object Backup {
    private fun <T> arr(list: List<T>, map: (T) -> JSONObject) = JSONArray().also { a -> list.forEach { a.put(map(it)) } }
    private fun obj(vararg pairs: Pair<String, Any?>) = JSONObject().also { o -> pairs.forEach { o.put(it.first, it.second ?: JSONObject.NULL) } }
    private fun JSONObject.rows(name: String): List<JSONObject> = getJSONArray(name).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    private fun JSONObject.longOrNull(name: String) = if (isNull(name)) null else getLong(name)

    fun toJson(d: AppData): String = obj(
        "version" to 1,
        "streaks" to arr(d.streaks) { obj("id" to it.id, "start" to it.start, "end" to it.end, "note" to it.note) },
        "urges" to arr(d.urges) { obj("id" to it.id, "time" to it.time, "intensity" to it.intensity, "mood" to it.mood, "trigger" to it.trigger, "note" to it.note, "resisted" to it.resisted) },
        "focus" to arr(d.focus) { obj("id" to it.id, "seconds" to it.seconds, "type" to it.type, "task" to it.task) },
        "meditations" to arr(d.meditations) { obj("id" to it.id, "seconds" to it.seconds, "type" to it.type) },
        "distractions" to arr(d.distractions) { obj("id" to it.id, "time" to it.time, "note" to it.note) },
        "tasks" to arr(d.tasks) { obj("id" to it.id, "title" to it.title, "createdDay" to it.createdDay, "doneDay" to it.doneDay) },
        "habits" to arr(d.allHabits) { obj("id" to it.id, "name" to it.name, "createdDay" to it.createdDay, "reminder" to it.reminder, "archived" to it.archived) },
        "checks" to arr(d.checks) { obj("habitId" to it.habitId, "day" to it.day) },
        "journal" to arr(d.journal) { obj("day" to it.day, "mood" to it.mood, "thoughts" to it.thoughts, "gratitude" to it.gratitude, "reflection" to it.reflection, "urges" to it.urges, "wins" to it.wins, "improve" to it.improve) },
        "routine" to arr(d.routine) { obj("id" to it.id, "morning" to it.morning, "title" to it.title) },
        "routineChecks" to arr(d.routineChecks) { obj("itemId" to it.itemId, "day" to it.day) },
        "settings" to obj("focusTarget" to d.settings.focusTarget, "challengeStart" to d.settings.challengeStart, "deepGoal" to d.settings.deepGoal)
    ).toString(2)

    /** Replaces all data with the backup. The whole file is parsed before anything is deleted. */
    suspend fun restore(context: Context, json: String) {
        val o = JSONObject(json)
        require(o.getInt("version") == 1) { "Not a DISCIPLINE backup" }
        val streaks = o.rows("streaks").map { Streak(it.getLong("id"), it.getLong("start"), it.longOrNull("end"), it.getString("note")) }
        val urges = o.rows("urges").map { Urge(it.getLong("id"), it.getLong("time"), it.getInt("intensity"), it.getString("mood"), it.getString("trigger"), it.getString("note"), it.getBoolean("resisted")) }
        val focus = o.rows("focus").map { FocusSession(it.getLong("id"), it.getInt("seconds"), it.getString("type"), it.getString("task")) }
        val meditations = o.rows("meditations").map { Meditation(it.getLong("id"), it.getInt("seconds"), it.getString("type")) }
        val distractions = o.rows("distractions").map { Distraction(it.getLong("id"), it.getLong("time"), it.getString("note")) }
        val tasks = o.rows("tasks").map { Task(it.getLong("id"), it.getString("title"), it.getLong("createdDay"), it.longOrNull("doneDay")) }
        val habits = o.rows("habits").map { Habit(it.getLong("id"), it.getString("name"), it.getLong("createdDay"), it.getInt("reminder"), it.getBoolean("archived")) }
        val checks = o.rows("checks").map { HabitCheck(it.getLong("habitId"), it.getLong("day")) }
        val journal = o.rows("journal").map { Journal(it.getLong("day"), it.getInt("mood"), it.getString("thoughts"), it.getString("gratitude"), it.getString("reflection"), it.getString("urges"), it.getString("wins"), it.getString("improve")) }
        val routine = o.rows("routine").map { Routine(it.getLong("id"), it.getBoolean("morning"), it.getString("title")) }
        val routineChecks = o.rows("routineChecks").map { RoutineCheck(it.getLong("itemId"), it.getLong("day")) }
        val s = o.getJSONObject("settings")

        val db = Db.get(context)
        val dao = db.dao()
        db.withTransaction {
            db.openHelper.writableDatabase.let { raw ->
                listOf("Streak", "Urge", "FocusSession", "Meditation", "Distraction", "Task", "Habit", "HabitCheck", "Journal", "Routine", "RoutineCheck")
                    .forEach { raw.execSQL("DELETE FROM `$it`") }
            }
            streaks.forEach { dao.put(it) }
            urges.forEach { dao.put(it) }
            focus.forEach { dao.put(it) }
            meditations.forEach { dao.put(it) }
            distractions.forEach { dao.put(it) }
            tasks.forEach { dao.put(it) }
            habits.forEach { dao.put(it) }
            checks.forEach { dao.put(it) }
            journal.forEach { dao.put(it) }
            routine.forEach { dao.put(it) }
            routineChecks.forEach { dao.put(it) }
        }
        // Raw SQL deletes do not notify observers on their own.
        db.invalidationTracker.refreshVersionsAsync()
        Repo.get(context).edit {
            it[Keys.focusTarget] = s.getInt("focusTarget")
            it[Keys.challengeStart] = s.getLong("challengeStart")
            it[Keys.deepGoal] = s.getString("deepGoal")
            it[Keys.seeded] = true
        }
    }

    fun toCsv(d: AppData): String {
        val first = listOfNotNull(
            d.streaks.minOfOrNull { dayOf(it.start) }, d.checks.minOfOrNull { it.day },
            d.focus.minOfOrNull { dayOf(it.id) }, d.meditations.minOfOrNull { dayOf(it.id) }, d.journal.minOfOrNull { it.day }
        ).minOrNull() ?: d.day
        val rows = StringBuilder("date,score,habits_done,habits,focus_minutes,meditation_minutes,journal,clean_day\n")
        for (day in maxOf(first, d.day - 3650)..d.day) {
            val s = d.stats(day)
            rows.append("${LocalDate.ofEpochDay(day)},${s.score},${s.habitsDone},${s.habits},${s.focusMin},${s.meditationMin},${s.journal},${s.clean}\n")
        }
        return rows.toString()
    }

    fun write(context: Context, uri: Uri, text: String) {
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
    }

    fun read(context: Context, uri: Uri): String =
        context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
}
