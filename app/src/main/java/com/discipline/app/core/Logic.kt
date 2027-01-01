package com.discipline.app.core

/** Pure rules with no Android code, so they can be unit tested. */
object Logic {
    const val DAY_MS = 86400000L
    val milestones = intArrayOf(3, 7, 14, 21, 30, 60, 90, 180, 365)
    val challengeMilestones = intArrayOf(7, 14, 30, 45, 60, 75, 90)

    fun streakMs(start: Long, end: Long?, now: Long): Long = Math.max(0L, (end ?: now) - start)

    fun fullDays(ms: Long): Int = (ms / DAY_MS).toInt()

    fun nextMilestone(days: Int): Int {
        for (m in milestones) if (days < m) return m
        return (days / 365 + 1) * 365
    }

    /** 0..1 from the previous milestone to the next one. */
    fun milestoneProgress(ms: Long): Float {
        val next = nextMilestone(fullDays(ms))
        var prev = 0
        for (m in milestones) if (m < next && m <= fullDays(ms)) prev = m
        val span = (next - prev) * DAY_MS
        return Math.min(1f, Math.max(0f, (ms - prev * DAY_MS).toFloat() / span))
    }

    /** Calendar days covered by any streak, not counting days with a relapse. Pairs are inclusive day numbers. */
    fun successfulDays(ranges: List<Pair<Long, Long>>, relapseDays: Set<Long>): Set<Long> {
        val days = HashSet<Long>()
        for (r in ranges) {
            var d = r.first
            while (d <= r.second) {
                if (!relapseDays.contains(d)) days.add(d)
                d++
            }
        }
        return days
    }

    /** Consecutive days up to today. An unticked today does not break the streak yet. */
    fun currentRun(done: Set<Long>, today: Long): Int {
        var d = if (done.contains(today)) today else today - 1
        var n = 0
        while (done.contains(d)) {
            n++
            d--
        }
        return n
    }

    fun bestRun(done: Set<Long>): Int {
        var best = 0
        for (d in done) {
            if (done.contains(d - 1)) continue
            var n = 1
            while (done.contains(d + n)) n++
            if (n > best) best = n
        }
        return best
    }

    private fun ratio(value: Int, target: Int): Float =
        if (target <= 0) 0f else Math.min(1f, value.toFloat() / target)

    /** Score out of 100: habits 40, focus 25, meditation 15, journal 10, clean day 10. */
    fun score(habitsDone: Int, habits: Int, focusMin: Int, focusTarget: Int, meditationMin: Int, journal: Boolean, clean: Boolean): Int {
        var s = ratio(habitsDone, habits) * 40f + ratio(focusMin, focusTarget) * 25f + ratio(meditationMin, 10) * 15f
        if (journal) s += 10f
        if (clean) s += 10f
        return Math.round(s)
    }

    fun percent(done: Int, total: Int): Int = Math.round(ratio(done, total) * 100f)

    /** Daily challenge: four goals. */
    fun challengeGoals(habitsDone: Int, habits: Int, focusMin: Int, focusTarget: Int, meditationMin: Int, journal: Boolean): List<Boolean> =
        listOf(
            habits > 0 && habitsDone * 10 >= habits * 7,
            focusMin >= focusTarget,
            meditationMin >= 5,
            journal
        )

    fun xp(habitChecks: Int, focusMin: Int, meditationMin: Int, challengeDays: Int): Int =
        habitChecks * 10 + focusMin + meditationMin * 2 + challengeDays * 50

    /** Level n starts at 50 * n * (n - 1) XP: 0, 100, 300, 600, 1000... */
    fun levelStart(level: Int): Int = 50 * level * (level - 1)

    fun level(xp: Int): Int {
        var l = 1
        while (xp >= levelStart(l + 1)) l++
        return l
    }

    fun levelTitle(level: Int): String = when {
        level >= 30 -> "Unshakeable"
        level >= 20 -> "Master"
        level >= 12 -> "Warrior"
        level >= 7 -> "Disciplined"
        level >= 3 -> "Apprentice"
        else -> "Beginner"
    }

    /** Timer time used so far. runningSince is 0 while paused. */
    fun elapsed(accumulated: Long, runningSince: Long, now: Long): Long =
        accumulated + if (runningSince > 0L) Math.max(0L, now - runningSince) else 0L

    fun clock(ms: Long): String {
        val s = Math.max(0L, ms) / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        val mm = if (m < 10) "0$m" else "$m"
        val ss = if (sec < 10) "0$sec" else "$sec"
        return if (h > 0) "$h:$mm:$ss" else "$mm:$ss"
    }

    fun minutesLabel(min: Int): String = if (min >= 60) "${min / 60}h ${min % 60}m" else "${min}m"

    /** Breathing pattern: seconds of inhale, hold, exhale, hold. Returns phase index and 0..1 progress. */
    fun breathPhase(pattern: IntArray, elapsedMs: Long): Pair<Int, Float> {
        val cycle = (pattern[0] + pattern[1] + pattern[2] + pattern[3]) * 1000L
        var t = elapsedMs % cycle
        for (i in 0..3) {
            val len = pattern[i] * 1000L
            if (len > 0L && t < len) return Pair(i, t.toFloat() / len)
            t -= len
        }
        return Pair(0, 0f)
    }

    /** Circle size 0..1: grows on inhale, stays, shrinks on exhale, stays small. */
    fun breathSize(phase: Int, progress: Float): Float = when (phase) {
        0 -> progress
        1 -> 1f
        2 -> 1f - progress
        else -> 0f
    }

    val quotes = listOf(
        "Small steps, every day.",
        "You only have to win this minute.",
        "Urges rise, peak and pass.",
        "Discipline is a form of self-respect.",
        "Do the next right thing.",
        "Progress beats perfection.",
        "Your future self is watching kindly.",
        "Start before you feel ready.",
        "A setback is data, not a verdict.",
        "Calm is a skill you can practise.",
        "Focus on one thing. Finish it.",
        "Keep the promise you made to yourself.",
        "Rest is part of the work.",
        "Change the room, change the mood.",
        "Consistency builds what motivation cannot.",
        "Breathe out slowly. You have time.",
        "Today counts, whatever happened yesterday.",
        "Make the good choice the easy one.",
        "Strength grows when it is used.",
        "Begin again, as often as needed."
    )

    fun quote(index: Long): String = quotes[(((index % quotes.size) + quotes.size) % quotes.size).toInt()]
}
