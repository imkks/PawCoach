package com.krish.pawcoach.data

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * PawCoach v2 insights logic (Lane B). Pure Kotlin/JVM, no Android imports.
 * Covers V2-PRODUCT-PLAN.md features #8 (reminder intelligence), #9 (puppy
 * calendar), #12 (wellness trends), #13 (behaviour diary patterns),
 * #18 (breed-ID-lite) and #19 (family share code), plus weight/growth charts.
 *
 * Language rule throughout: insights describe what was *logged together*,
 * never causation or diagnosis. Health items are placeholders pending vet
 * review / Krish's wellness-scoring export.
 */

// ------------------------------------------------------------------ behaviour diary

/**
 * Rich diary entry for v2. v1 [DiaryEntry] has no tags/hour — use
 * [InsightsV2.fromDiaryEntry] to adapt stored entries (hashtags + keywords).
 */
data class DiaryEntryV2(
    val id: String = "",
    val dogId: String = "",
    val epochDay: Long = 0,
    /** 0–23, or -1 when unknown. */
    val hourOfDay: Int = -1,
    val behaviour: String = "",
    val tags: List<String> = emptyList(),
    val trigger: String = "",
    /** 1 mild … 5 intense; 0 = unrated. */
    val intensity: Int = 0,
    val note: String = ""
)

data class TagCount(val tag: String, val count: Int, val sharePercent: Int)
data class TimeBucketCount(val bucket: String, val count: Int)
data class TriggerCorrelation(
    val tag: String, val trigger: String, val count: Int,
    /** % of this tag's entries that carried this trigger. */
    val shareOfTagPercent: Int
)

data class DiaryInsights(
    val totalEntries: Int = 0,
    val tagFrequency: List<TagCount> = emptyList(),
    val timeOfDay: List<TimeBucketCount> = emptyList(),
    val triggerCorrelations: List<TriggerCorrelation> = emptyList(),
    val mostCommonTag: String = "",
    val peakTimeBucket: String = "",
    val averageIntensity: Double = 0.0,
    val insights: List<String> = emptyList()
)

// ------------------------------------------------------------------ trends & charts

enum class TrendDirection { UP, DOWN, FLAT, INSUFFICIENT }

/** Normalised chart point: x and y in 0..1 (y up). [value] is the raw number. */
data class ChartPoint(val x: Double, val y: Double, val epochDay: Long, val value: Double, val label: String = "")

data class WellnessTrend(
    val entries: Int = 0,
    val latestScore: Int = 0,
    val averageScore: Double = 0.0,
    /** Latest minus first, in score points. */
    val delta: Int = 0,
    /** Latest minus previous entry. */
    val recentDelta: Int = 0,
    val direction: TrendDirection = TrendDirection.INSUFFICIENT,
    val bestScore: Int = 0,
    val chartPoints: List<ChartPoint> = emptyList(),
    val summary: String = "No wellness checks yet — the first one sets the baseline."
)

data class ExpectedBandPoint(val epochDay: Long, val lowKg: Double, val highKg: Double)

data class WeightTrend(
    val entries: Int = 0,
    val latestKg: Double = 0.0,
    val deltaKg: Double = 0.0,
    val kgPerWeek: Double = 0.0,
    val direction: TrendDirection = TrendDirection.INSUFFICIENT,
    val chartPoints: List<ChartPoint> = emptyList(),
    /** Placeholder expected band — editorial/vet data replaces this later. */
    val expectedBand: List<ExpectedBandPoint> = emptyList(),
    val summary: String = "No weight entries yet."
)

// ------------------------------------------------------------------ reminders

data class SnoozeOption(val label: String, val days: Int)

data class ReminderSuggestion(
    val reminderId: String,
    val title: String,
    val suggestedEpochDay: Long,
    /** Higher = deal with sooner. Overdue health/vet items top the list. */
    val priorityScore: Int,
    val overdueDays: Int,
    val reason: String,
    val snoozeOptions: List<SnoozeOption>
)

// ------------------------------------------------------------------ puppy calendar

data class PuppyWeek(
    val week: Int,
    val phase: String,
    val focus: String,
    val socialisation: String,
    val training: String,
    /** Placeholder — confirm schedule with a vet before relying on it. */
    val health: String,
    /** Weeks 8–12 free per the v2 plan; the rest premium. */
    val free: Boolean
)

// ------------------------------------------------------------------ breed-ID-lite

data class BreedIdAnswers(
    val size: String = "",
    /** 1 couch companion … 5 athlete; 0 = no preference. */
    val energyLevel: Int = 0,
    val temperamentKeywords: List<String> = emptyList(),
    /** 1 minimal … 5 happy to groom daily; 0 = no preference. */
    val groomingTolerance: Int = 0,
    /** 1 needs quiet … 5 fine with a vocal dog; 0 = no preference. */
    val barkingTolerance: Int = 0,
    /** 1 independent is fine … 5 wants an eager learner; 0 = no preference. */
    val trainabilityPreference: Int = 0
)

data class BreedIdMatch(
    val breedId: String,
    val breedName: String,
    val score: Int,
    val matchPercent: Int,
    val reasons: List<String>
)

// ------------------------------------------------------------------ family share

data class FamilyShareSummary(
    val dogName: String = "",
    val breed: String = "",
    val programmeId: String = "",
    val streak: Int = 0,
    val points: Int = 0,
    val completedLessons: Int = 0,
    val examBest: Int = 0
)

object InsightsV2 {

    // -------------------------------------------------------------- diary

    private val diaryKeywords = listOf(
        "barking", "pulling", "jumping", "chewing", "soiling", "separation",
        "reactive", "fearful", "settled", "calm", "recall", "guarding",
        "mouthing", "digging", "whining", "excited", "tired", "sick"
    )

    /** Adapt a v1 entry: #hashtags and known behaviour keywords become tags. */
    fun fromDiaryEntry(entry: DiaryEntry): DiaryEntryV2 {
        val text = "${entry.title} ${entry.note}"
        val hashtags = Regex("#([A-Za-z0-9_-]+)").findAll(text)
            .map { normV2(it.groupValues[1]) }.toList()
        val hay = normV2(text)
        val keywords = diaryKeywords.filter { hay.contains(it) }
        return DiaryEntryV2(
            id = entry.id, dogId = entry.dogId, epochDay = entry.epochDay,
            behaviour = entry.title, tags = (hashtags + keywords).distinct(),
            note = entry.note
        )
    }

    fun diaryInsights(entries: List<DiaryEntryV2>, dogName: String = ""): DiaryInsights {
        val name = dogName.trim().ifBlank { "your dog" }
        if (entries.isEmpty()) {
            return DiaryInsights(insights = listOf(
                "No diary entries yet. Log what happened, when, and what came just before — patterns need about a week of notes."))
        }
        val tagCounts = entries.flatMap { e -> e.tags.map { normV2(it) }.filter { it.isNotBlank() }.distinct() }
            .groupingBy { it }.eachCount()
        val tagFrequency = tagCounts.entries
            .map { (tag, count) -> TagCount(tag, count, (count * 100.0 / entries.size).roundToInt()) }
            .sortedWith(compareByDescending<TagCount> { it.count }.thenBy { it.tag })

        val buckets = listOf("Morning (5–11)", "Midday (11–16)", "Evening (16–21)", "Night (21–5)")
        val bucketCounts = IntArray(4)
        entries.forEach { e ->
            if (e.hourOfDay in 0..23) bucketCounts[bucketIndex(e.hourOfDay)]++
        }
        val timeOfDay = buckets.indices
            .map { TimeBucketCount(buckets[it], bucketCounts[it]) }
            .filter { it.count > 0 }
            .sortedByDescending { it.count }

        val correlations = mutableListOf<TriggerCorrelation>()
        val byTag = mutableMapOf<String, MutableList<DiaryEntryV2>>()
        entries.forEach { e ->
            e.tags.map { normV2(it) }.distinct().forEach { tag -> byTag.getOrPut(tag) { mutableListOf() } += e }
        }
        for ((tag, tagged) in byTag) {
            val triggerCounts = tagged.map { normV2(it.trigger) }.filter { it.isNotBlank() }
                .groupingBy { it }.eachCount()
            for ((trigger, count) in triggerCounts) {
                if (count >= 2) {
                    correlations += TriggerCorrelation(
                        tag, trigger, count, (count * 100.0 / tagged.size).roundToInt())
                }
            }
        }
        correlations.sortWith(compareByDescending<TriggerCorrelation> { it.count }
            .thenByDescending { it.shareOfTagPercent }.thenBy { it.tag }.thenBy { it.trigger })

        val rated = entries.filter { it.intensity in 1..5 }
        val averageIntensity = if (rated.isEmpty()) 0.0 else rated.sumOf { it.intensity }.toDouble() / rated.size

        val insights = mutableListOf<String>()
        tagFrequency.firstOrNull()?.let { top ->
            if (top.count >= 3) insights +=
                "\"${top.tag}\" is the most-logged behaviour for $name — ${top.count} of ${entries.size} entries (${top.sharePercent}%)."
            else insights += "Early days: ${entries.size} ${if (entries.size == 1) "entry" else "entries"} logged. Keep noting time and trigger — patterns show up fast."
        }
        correlations.firstOrNull()?.let { c ->
            insights += "\"${c.tag}\" was logged with \"${c.trigger}\" ${c.count} times (${c.shareOfTagPercent}% of \"${c.tag}\" entries). Worth watching what happens just before."
        }
        timeOfDay.firstOrNull()?.let { peak ->
            val timed = bucketCounts.sum()
            if (timed >= 3 && peak.count * 2 >= timed) {
                insights += "Most entries land in the ${peak.bucket.substringBefore(" (").lowercase()} (${peak.count} of $timed timed entries) — plan training and management around that window."
            }
        }
        // Recent-vs-earlier frequency of the top tag (needs a spread of days).
        val sorted = entries.sortedBy { it.epochDay }
        if (sorted.size >= 6 && tagFrequency.isNotEmpty()) {
            val half = sorted.size / 2
            val topTag = tagFrequency.first().tag
            val early = sorted.take(half).count { e -> e.tags.any { normV2(it) == topTag } }
            val late = sorted.drop(half).count { e -> e.tags.any { normV2(it) == topTag } }
            when {
                late < early -> insights += "Good news: \"$topTag\" is showing up less in recent entries ($late vs $early earlier)."
                late > early -> insights += "\"$topTag\" is showing up more in recent entries ($late vs $early earlier) — a solver protocol or trainer check-in may help."
                else -> Unit
            }
        }
        if (rated.size >= 3) {
            insights += "Average logged intensity is ${"%.1f".format(averageIntensity)}/5 across ${rated.size} rated entries."
        }
        if (insights.isEmpty()) insights += "Keep logging — a few more entries and patterns for $name will appear here."

        return DiaryInsights(
            totalEntries = entries.size,
            tagFrequency = tagFrequency,
            timeOfDay = timeOfDay,
            triggerCorrelations = correlations,
            mostCommonTag = tagFrequency.firstOrNull()?.tag ?: "",
            peakTimeBucket = timeOfDay.firstOrNull()?.bucket ?: "",
            averageIntensity = averageIntensity,
            insights = insights
        )
    }

    private fun bucketIndex(hour: Int): Int = when (hour) {
        in 5..10 -> 0
        in 11..15 -> 1
        in 16..20 -> 2
        else -> 3
    }

    // -------------------------------------------------------------- wellness

    fun wellnessTrend(entries: List<WellnessEntry>, dogName: String = ""): WellnessTrend {
        val name = dogName.trim().ifBlank { "your dog" }
        val sorted = entries.sortedWith(compareBy<WellnessEntry> { it.epochDay }.thenBy { it.id })
        if (sorted.isEmpty()) return WellnessTrend()
        val scores = sorted.map { it.score.coerceIn(0, 100) }
        val delta = scores.last() - scores.first()
        val recentDelta = if (scores.size >= 2) scores.last() - scores[scores.size - 2] else 0
        val direction = when {
            scores.size < 2 -> TrendDirection.INSUFFICIENT
            delta >= 5 -> TrendDirection.UP
            delta <= -5 -> TrendDirection.DOWN
            else -> TrendDirection.FLAT
        }
        val summary = when (direction) {
            TrendDirection.INSUFFICIENT -> "Baseline set at ${scores.last()}/100 for $name. Check again in a week to see the trend."
            TrendDirection.UP -> "$name's wellness is trending up: ${scores.first()} → ${scores.last()} (+$delta). Keep doing what's working."
            TrendDirection.DOWN -> "$name's wellness has dipped: ${scores.first()} → ${scores.last()} ($delta). Worth a closer look at sleep, appetite and exercise — and a vet chat if it continues."
            TrendDirection.FLAT -> "$name's wellness is steady around ${scores.last()}/100. Small, consistent care keeps it there."
        }
        return WellnessTrend(
            entries = sorted.size,
            latestScore = scores.last(),
            averageScore = scores.average(),
            delta = delta,
            recentDelta = recentDelta,
            direction = direction,
            bestScore = scores.max(),
            chartPoints = normalisedPoints(sorted.map { it.epochDay }, scores.map { it.toDouble() }, fixedMax = 100.0),
            summary = summary
        )
    }

    // -------------------------------------------------------------- weight / growth

    /**
     * Weight chart + placeholder expected band. With [expectedAdultKg] the band
     * runs from the first entry toward the adult weight (±10%); without it the
     * band hugs the observed trend (±7.5%). Editorial growth curves replace
     * this once breed data lands — the UI should label the band "guide only".
     */
    fun weightTrend(
        entries: List<WeightEntry>,
        expectedAdultKg: Double? = null,
        dogName: String = ""
    ): WeightTrend {
        val name = dogName.trim().ifBlank { "your dog" }
        val sorted = entries.filter { it.kg > 0 }
            .sortedWith(compareBy<WeightEntry> { it.epochDay }.thenBy { it.id })
        if (sorted.isEmpty()) return WeightTrend()
        val first = sorted.first(); val last = sorted.last()
        val deltaKg = last.kg - first.kg
        val spanDays = (last.epochDay - first.epochDay).coerceAtLeast(0)
        val kgPerWeek = if (spanDays > 0) deltaKg * 7.0 / spanDays else 0.0
        val direction = when {
            sorted.size < 2 -> TrendDirection.INSUFFICIENT
            deltaKg >= 0.2 -> TrendDirection.UP
            deltaKg <= -0.2 -> TrendDirection.DOWN
            else -> TrendDirection.FLAT
        }
        val band = sorted.map { entry ->
            val centre = if (expectedAdultKg != null && expectedAdultKg > 0 && spanDays > 0) {
                val t = (entry.epochDay - first.epochDay).toDouble() / spanDays
                first.kg + (expectedAdultKg - first.kg) * t
            } else entry.kg
            val margin = if (expectedAdultKg != null) 0.10 else 0.075
            ExpectedBandPoint(entry.epochDay, centre * (1 - margin), centre * (1 + margin))
        }
        val summary = when (direction) {
            TrendDirection.INSUFFICIENT -> "$name weighs ${formatKg(last.kg)} kg. Weigh weekly, same time of day, for a useful trend."
            TrendDirection.UP -> "$name is gaining about ${formatKg(abs(kgPerWeek))} kg/week (${formatKg(first.kg)} → ${formatKg(last.kg)} kg). Guide band only — your vet knows the right curve."
            TrendDirection.DOWN -> "$name is losing about ${formatKg(abs(kgPerWeek))} kg/week (${formatKg(first.kg)} → ${formatKg(last.kg)} kg). If that wasn't the plan, check in with your vet."
            TrendDirection.FLAT -> "$name's weight is holding steady around ${formatKg(last.kg)} kg."
        }
        return WeightTrend(
            entries = sorted.size,
            latestKg = last.kg,
            deltaKg = deltaKg,
            kgPerWeek = kgPerWeek,
            direction = direction,
            chartPoints = normalisedPoints(sorted.map { it.epochDay }, sorted.map { it.kg }),
            expectedBand = band,
            summary = summary
        )
    }

    /** Growth points with x = age in weeks (for the puppy growth chart). */
    fun growthChartPoints(entries: List<WeightEntry>, birthEpochDay: Long): List<ChartPoint> {
        val sorted = entries.filter { it.kg > 0 }
            .sortedWith(compareBy<WeightEntry> { it.epochDay }.thenBy { it.id })
        if (sorted.isEmpty()) return emptyList()
        val maxKg = sorted.maxOf { it.kg }
        return sorted.map { entry ->
            val ageWeeks = ((entry.epochDay - birthEpochDay).coerceAtLeast(0)) / 7.0
            ChartPoint(
                x = (ageWeeks / 52.0).coerceIn(0.0, 1.0),
                y = if (maxKg > 0) (entry.kg / maxKg).coerceIn(0.0, 1.0) else 0.0,
                epochDay = entry.epochDay, value = entry.kg,
                label = "Week ${ageWeeks.roundToInt()}: ${formatKg(entry.kg)} kg"
            )
        }
    }

    private fun normalisedPoints(days: List<Long>, values: List<Double>, fixedMax: Double? = null): List<ChartPoint> {
        if (days.isEmpty()) return emptyList()
        val minDay = days.min(); val maxDay = days.max()
        val maxValue = fixedMax ?: values.max()
        val minValue = if (fixedMax != null) 0.0 else values.min()
        val valueSpan = (maxValue - minValue).takeIf { it > 0 } ?: 1.0
        return days.indices.map { i ->
            ChartPoint(
                x = if (maxDay > minDay) (days[i] - minDay).toDouble() / (maxDay - minDay)
                    else if (days.size == 1) 0.5 else i.toDouble() / (days.size - 1),
                y = ((values[i] - minValue) / valueSpan).coerceIn(0.0, 1.0),
                epochDay = days[i], value = values[i],
                label = values[i].roundToInt().toString()
            )
        }
    }

    private fun formatKg(kg: Double): String = "%.1f".format(kg)

    // -------------------------------------------------------------- reminder intelligence

    private fun typeWeight(type: String): Int = when (normV2(type)) {
        "vet", "health", "vaccination", "medical" -> 50
        "medication", "flea", "worm" -> 45
        "grooming", "care" -> 25
        "training" -> 15
        else -> 20
    }

    /** Open reminders sorted by urgency: overdue amount × type importance. */
    fun overduePriority(reminders: List<Reminder>, today: Long): List<Reminder> =
        reminders.filter { !it.done }
            .sortedWith(
                compareByDescending<Reminder> { priorityScore(it, today) }
                    .thenBy { it.dueEpochDay }.thenBy { it.title.lowercase() }.thenBy { it.id }
            )

    fun priorityScore(reminder: Reminder, today: Long): Int {
        if (reminder.done) return 0
        val overdue = (today - reminder.dueEpochDay).coerceAtLeast(0)
        val dueSoon = if (reminder.dueEpochDay in today..today + 2) 10 else 0
        return typeWeight(reminder.type) + (overdue * 5).toInt().coerceAtMost(60) + dueSoon
    }

    /**
     * Smart reschedule suggestions for every open reminder that is overdue or
     * due within 2 days. Health/vet items land today; lower-stakes items move
     * to the next free day (avoiding [busyEpochDays], searching 7 days ahead).
     */
    fun reminderIntelligence(
        reminders: List<Reminder>,
        today: Long,
        busyEpochDays: Set<Long> = emptySet()
    ): List<ReminderSuggestion> =
        overduePriority(reminders, today)
            .filter { it.dueEpochDay <= today + 2 }
            .map { reminder ->
                val overdueDays = (today - reminder.dueEpochDay).coerceAtLeast(0).toInt()
                val urgent = typeWeight(reminder.type) >= 45
                val suggested = when {
                    reminder.dueEpochDay > today -> reminder.dueEpochDay
                    urgent -> today
                    else -> nextFreeDay(today + 1, busyEpochDays)
                }
                val reason = when {
                    overdueDays > 0 && urgent ->
                        "${reminder.title} is $overdueDays ${if (overdueDays == 1) "day" else "days"} overdue — health items shouldn't drift. Suggested: today."
                    overdueDays > 0 ->
                        "${reminder.title} slipped by $overdueDays ${if (overdueDays == 1) "day" else "days"}. Suggested: a quieter day soon, no guilt spiral."
                    reminder.dueEpochDay == today -> "${reminder.title} is due today."
                    else -> "${reminder.title} is coming up — a heads-up so it doesn't ambush your week."
                }
                ReminderSuggestion(
                    reminderId = reminder.id,
                    title = reminder.title,
                    suggestedEpochDay = suggested,
                    priorityScore = priorityScore(reminder, today),
                    overdueDays = overdueDays,
                    reason = reason,
                    snoozeOptions = snoozeOptions(reminder)
                )
            }

    /** Snooze choices; health items only offer short snoozes. */
    fun snoozeOptions(reminder: Reminder): List<SnoozeOption> =
        if (typeWeight(reminder.type) >= 45)
            listOf(SnoozeOption("Tomorrow", 1), SnoozeOption("In 3 days", 3))
        else
            listOf(SnoozeOption("Tomorrow", 1), SnoozeOption("In 3 days", 3), SnoozeOption("Next week", 7))

    /** Apply a snooze/reschedule, returning the updated reminder. */
    fun snoozeReminder(reminder: Reminder, today: Long, days: Int): Reminder =
        reminder.copy(dueEpochDay = maxOf(today, reminder.dueEpochDay) + days.coerceAtLeast(1), done = false)

    private fun nextFreeDay(from: Long, busy: Set<Long>): Long {
        var day = from
        while (day in busy && day < from + 7) day++
        return day
    }

    // -------------------------------------------------------------- puppy calendar

    /**
     * Week-by-week puppy calendar, weeks 8–52 (feature #9). Content is
     * placeholder sequencing from the v2 plan — final copy needs trainer +
     * vet review, and health items say so. Deterministic per week.
     */
    fun puppyCalendar(fromWeek: Int = 8, toWeek: Int = 52): List<PuppyWeek> {
        val start = fromWeek.coerceIn(8, 52)
        val end = toWeek.coerceIn(start, 52)
        return (start..end).map { puppyWeek(it) }
    }

    fun puppyWeek(week: Int): PuppyWeek {
        val w = week.coerceIn(8, 52)
        val phase = when {
            w <= 12 -> "Settling in & socialisation window"
            w <= 16 -> "Confidence building"
            w <= 24 -> "Skills & adolescence prep"
            w <= 36 -> "Adolescence — stay consistent"
            else -> "Young adult polish"
        }
        val socialisationBank = listOf(
            "Meet calm adult dogs one at a time; reward looking away politely.",
            "New surfaces and sounds at a distance your puppy can handle — pair with treats.",
            "Short car ride to somewhere boring and pleasant. No big adventures yet.",
            "Visitors practise ignoring the puppy until four paws are on the floor.",
            "Watch the world from a bench: bikes, prams, umbrellas — calm is the goal.",
            "Handling games: ears, paws, collar grabs, each followed by something tasty."
        )
        val trainingBank = listOf(
            "Name game and hand-touch: 10 tiny reps, three times a day.",
            "Sit and settle on a mat while life happens around your puppy.",
            "Recall games indoors, then in the garden — always worth coming back.",
            "Leave-it with boring objects before exciting ones.",
            "Loose-lead steps in the garden: reward position, not perfection.",
            "Drop-it trades: your puppy gives, something better appears."
        )
        val focusBank = listOf(
            "Sleep, routine and tiny wins", "Confidence over obedience",
            "Habits that prevent problems", "Focus around mild distractions",
            "Independence in small doses", "Proofing skills somewhere new"
        )
        val health = when {
            w in 8..12 -> "Placeholder — confirm vaccination & worming schedule with your vet this week."
            w in 13..16 -> "Placeholder — vet check: growth, teeth and socialisation-safe outings."
            w in 17..24 -> "Placeholder — discuss neutering timing and weight curve with your vet."
            w in 25..36 -> "Placeholder — adolescent weight check; adjust food before ribs disappear."
            else -> "Placeholder — annual vet check and booster planning as your puppy turns one."
        }
        return PuppyWeek(
            week = w,
            phase = phase,
            focus = focusBank[(w - 8) % focusBank.size],
            socialisation = socialisationBank[(w - 8) % socialisationBank.size],
            training = trainingBank[(w + 2) % trainingBank.size],
            health = health,
            free = w <= 12
        )
    }

    /** Which calendar week a puppy is in, or null outside 8–52. */
    fun puppyWeekForAge(ageWeeks: Int): PuppyWeek? =
        if (ageWeeks in 8..52) puppyWeek(ageWeeks) else null

    // -------------------------------------------------------------- breed-ID-lite

    /**
     * "Which breed fits your life?" scoring over pack breeds (feature #18).
     * Size and temperament keywords weigh most; energy/grooming/barking/
     * trainability preferences score by closeness. Reasons explain each match.
     */
    fun breedIdMatches(answers: BreedIdAnswers, pack: ContentPack, limit: Int = 5): List<BreedIdMatch> {
        val wantedSize = normV2(answers.size)
        val keywords = answers.temperamentKeywords.map { normV2(it) }.filter { it.isNotBlank() }
        val maxPossible = 100
        return safeListV2(pack.breeds).map { breed ->
            var score = 0
            val reasons = mutableListOf<String>()
            if (wantedSize.isNotBlank()) {
                val breedSize = normV2(breed.size)
                when {
                    breedSize == wantedSize -> { score += 30; reasons += "Size match: ${breed.size}." }
                    breedSize.contains(wantedSize) || wantedSize.contains(breedSize) && breedSize.isNotBlank() -> {
                        score += 18; reasons += "Close on size (${breed.size})."
                    }
                    else -> reasons += "Size differs (${breed.size} vs $wantedSize)."
                }
            }
            if (answers.energyLevel in 1..5) {
                val closeness = 5 - abs(breed.energy.coerceIn(1, 5) - answers.energyLevel)
                score += closeness * 5 // 0–25
                if (closeness >= 4) reasons += "Energy ${breed.energy}/5 fits your pace."
            }
            if (keywords.isNotEmpty()) {
                val temperament = normV2(breed.temperament + " " + breed.care)
                val hits = keywords.filter { temperament.contains(it) }
                if (hits.isNotEmpty()) {
                    score += minOf(25, hits.size * 9)
                    reasons += "Temperament match: ${hits.joinToString(", ")}."
                }
            }
            if (answers.groomingTolerance in 1..5) {
                val over = breed.grooming.coerceIn(1, 5) - answers.groomingTolerance
                score += when { over <= 0 -> 8; over == 1 -> 4; else -> 0 }
                if (over <= 0) reasons += "Grooming ${breed.grooming}/5 is within your tolerance."
            }
            if (answers.barkingTolerance in 1..5) {
                val over = breed.barking.coerceIn(1, 5) - answers.barkingTolerance
                score += when { over <= 0 -> 7; over == 1 -> 3; else -> 0 }
                if (over <= 0) reasons += "Barking ${breed.barking}/5 suits your home."
            }
            if (answers.trainabilityPreference in 1..5) {
                val closeness = 5 - abs(breed.trainability.coerceIn(1, 5) - answers.trainabilityPreference)
                score += closeness // 0–5
                if (closeness >= 4) reasons += "Trainability ${breed.trainability}/5 matches how you like to train."
            }
            if (reasons.isEmpty()) reasons += "A possible fit — read the full ${breed.name} guide."
            BreedIdMatch(
                breedId = breed.id, breedName = breed.name.ifBlank { breed.id },
                score = score,
                matchPercent = (score * 100 / maxPossible).coerceIn(0, 100),
                reasons = reasons
            )
        }.sortedWith(
            compareByDescending<BreedIdMatch> { it.score }
                .thenBy { it.breedName.lowercase() }.thenBy { it.breedId }
        ).take(limit.coerceAtLeast(0))
    }

    // -------------------------------------------------------------- family share code

    /**
     * Share code format: PAW1-XXXX-XXXX-… — Crockford-style base32 of the
     * UTF-8 summary payload plus a 2-char checksum. Pure Kotlin (no Android
     * Base64), tolerant of lowercase / missing dashes when decoding.
     * This is a summary for family, not a backup — full state stays in
     * Logic.encodeBackup.
     */
    private const val SHARE_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ" // no I/L/O/U

    fun encodeShareCode(summary: FamilyShareSummary): String {
        val payload = listOf(
            escapeField(summary.dogName), escapeField(summary.breed),
            escapeField(summary.programmeId), summary.streak.toString(),
            summary.points.toString(), summary.completedLessons.toString(),
            summary.examBest.toString()
        ).joinToString("|")
        val bytes = payload.toByteArray(Charsets.UTF_8)
        val body = base32Encode(bytes)
        val checksum = checksumChars(body)
        val full = body + checksum
        return "PAW1-" + full.chunked(4).joinToString("-")
    }

    /** Summary straight from stored state (active dog). */
    fun shareSummaryOf(user: UserState): FamilyShareSummary {
        val dog = user.activeDog() ?: return FamilyShareSummary()
        val progress = user.progressOf(dog.id)
        return FamilyShareSummary(
            dogName = dog.name, breed = dog.breed, programmeId = dog.programmeId,
            streak = progress.streak, points = progress.points,
            completedLessons = progress.completedLessons.size, examBest = progress.examBest
        )
    }

    fun encodeShareCode(user: UserState): String = encodeShareCode(shareSummaryOf(user))

    /** Null for wrong prefix, bad characters, checksum mismatch or corrupt payload. */
    fun decodeShareCode(code: String): FamilyShareSummary? {
        val cleaned = code.uppercase().replace("-", "").replace(" ", "").trim()
        if (!cleaned.startsWith("PAW1") || cleaned.length < 8) return null
        val full = cleaned.removePrefix("PAW1")
        if (full.any { it !in SHARE_ALPHABET }) return null
        val body = full.dropLast(2)
        val checksum = full.takeLast(2)
        if (checksumChars(body) != checksum) return null
        val bytes = base32Decode(body) ?: return null
        val payload = try { String(bytes, Charsets.UTF_8) } catch (e: Exception) { return null }
        val fields = splitEscaped(payload)
        if (fields.size != 7) return null
        return FamilyShareSummary(
            dogName = fields[0], breed = fields[1], programmeId = fields[2],
            streak = fields[3].toIntOrNull() ?: return null,
            points = fields[4].toIntOrNull() ?: return null,
            completedLessons = fields[5].toIntOrNull() ?: return null,
            examBest = fields[6].toIntOrNull() ?: return null
        )
    }

    private fun escapeField(value: String): String =
        value.replace("\\", "\\\\").replace("|", "\\|")

    private fun splitEscaped(payload: String): List<String> {
        val fields = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        while (i < payload.length) {
            val c = payload[i]
            when {
                c == '\\' && i + 1 < payload.length -> { current.append(payload[i + 1]); i += 2 }
                c == '|' -> { fields += current.toString(); current.clear(); i++ }
                else -> { current.append(c); i++ }
            }
        }
        fields += current.toString()
        return fields
    }

    private fun checksumChars(body: String): String {
        var hash = 5381
        for (c in body) hash = ((hash shl 5) + hash) xor c.code
        val value = hash and 0x3FF // 10 bits → 2 base32 chars
        return "" + SHARE_ALPHABET[value shr 5] + SHARE_ALPHABET[value and 31]
    }

    private fun base32Encode(bytes: ByteArray): String {
        val out = StringBuilder()
        var buffer = 0; var bits = 0
        for (byte in bytes) {
            buffer = (buffer shl 8) or (byte.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                out.append(SHARE_ALPHABET[(buffer shr bits) and 31])
            }
        }
        if (bits > 0) out.append(SHARE_ALPHABET[(buffer shl (5 - bits)) and 31])
        return out.toString()
    }

    private fun base32Decode(text: String): ByteArray? {
        val out = mutableListOf<Byte>()
        var buffer = 0; var bits = 0
        for (c in text) {
            val value = SHARE_ALPHABET.indexOf(c)
            if (value < 0) return null
            buffer = (buffer shl 5) or value
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out += ((buffer shr bits) and 0xFF).toByte()
            }
        }
        return out.toByteArray()
    }
}
