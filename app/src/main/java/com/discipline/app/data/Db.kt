package com.discipline.app.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

/** A NoFap streak. end is null while it is running. */
@Entity
data class Streak(@PrimaryKey(autoGenerate = true) val id: Long = 0, val start: Long, val end: Long? = null, val note: String = "")

@Entity
data class Urge(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long, val intensity: Int, val mood: String, val trigger: String, val note: String, val resisted: Boolean
)

/** id is the start time, so a finished timer can never be saved twice. */
@Entity
data class FocusSession(@PrimaryKey val id: Long, val seconds: Int, val type: String, val task: String)

@Entity
data class Meditation(@PrimaryKey val id: Long, val seconds: Int, val type: String)

@Entity
data class Distraction(@PrimaryKey(autoGenerate = true) val id: Long = 0, val time: Long, val note: String)

@Entity
data class Task(@PrimaryKey(autoGenerate = true) val id: Long = 0, val title: String, val createdDay: Long, val doneDay: Long? = null)

/** reminder is minutes after midnight, or -1 for none. */
@Entity
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, val createdDay: Long, val reminder: Int = -1, val archived: Boolean = false
)

@Entity(primaryKeys = ["habitId", "day"])
data class HabitCheck(val habitId: Long, val day: Long)

@Entity
data class Journal(
    @PrimaryKey val day: Long,
    val mood: Int = 3, val thoughts: String = "", val gratitude: String = "", val reflection: String = "",
    val urges: String = "", val wins: String = "", val improve: String = ""
)

@Entity
data class Routine(@PrimaryKey(autoGenerate = true) val id: Long = 0, val morning: Boolean, val title: String)

@Entity(primaryKeys = ["itemId", "day"])
data class RoutineCheck(val itemId: Long, val day: Long)

@Dao
interface AppDao {
    @Query("SELECT * FROM Streak ORDER BY start") fun streaks(): Flow<List<Streak>>
    @Query("SELECT * FROM Streak WHERE `end` IS NULL LIMIT 1") suspend fun openStreak(): Streak?
    @Upsert suspend fun put(x: Streak)

    @Query("SELECT * FROM Urge ORDER BY time DESC") fun urges(): Flow<List<Urge>>
    @Upsert suspend fun put(x: Urge)

    @Query("SELECT * FROM FocusSession ORDER BY id DESC") fun focus(): Flow<List<FocusSession>>
    @Upsert suspend fun put(x: FocusSession)

    @Query("SELECT * FROM Meditation ORDER BY id DESC") fun meditations(): Flow<List<Meditation>>
    @Upsert suspend fun put(x: Meditation)

    @Query("SELECT * FROM Distraction ORDER BY time DESC") fun distractions(): Flow<List<Distraction>>
    @Upsert suspend fun put(x: Distraction)

    @Query("SELECT * FROM Task ORDER BY id") fun tasks(): Flow<List<Task>>
    @Upsert suspend fun put(x: Task)
    @Delete suspend fun delete(x: Task)

    @Query("SELECT * FROM Habit ORDER BY id") fun habits(): Flow<List<Habit>>
    @Query("SELECT * FROM Habit ORDER BY id") suspend fun habitsNow(): List<Habit>
    @Upsert suspend fun put(x: Habit)

    @Query("SELECT * FROM HabitCheck") fun checks(): Flow<List<HabitCheck>>
    @Query("SELECT COUNT(*) FROM HabitCheck WHERE habitId = :id AND day = :day") suspend fun checked(id: Long, day: Long): Int
    @Upsert suspend fun put(x: HabitCheck)
    @Delete suspend fun delete(x: HabitCheck)

    @Query("SELECT * FROM Journal ORDER BY day DESC") fun journal(): Flow<List<Journal>>
    @Upsert suspend fun put(x: Journal)

    @Query("SELECT * FROM Routine ORDER BY id") fun routine(): Flow<List<Routine>>
    @Upsert suspend fun put(x: Routine)
    @Delete suspend fun delete(x: Routine)

    @Query("SELECT * FROM RoutineCheck") fun routineChecks(): Flow<List<RoutineCheck>>
    @Upsert suspend fun put(x: RoutineCheck)
    @Delete suspend fun delete(x: RoutineCheck)
}

@Database(
    entities = [Streak::class, Urge::class, FocusSession::class, Meditation::class, Distraction::class, Task::class,
        Habit::class, HabitCheck::class, Journal::class, Routine::class, RoutineCheck::class],
    version = 1,
    exportSchema = false
)
abstract class Db : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile
        private var instance: Db? = null

        fun get(context: Context): Db = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, Db::class.java, "discipline.db").build().also { instance = it }
        }
    }
}
