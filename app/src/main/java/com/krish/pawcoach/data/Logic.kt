package com.krish.pawcoach.data

import com.google.gson.Gson
import com.google.gson.JsonParser
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Pure product logic for PawCoach. No Android imports: JVM unit-testable.
 * All dates are epoch days (see [todayEpochDay]) so callers/tests control "today".
 *
 * Passport stamp ids (Lane 3/4 display these; unknown ids should be shown generically):
 *  - "first-lesson"                 first lesson ever completed
 *  - "lessons-3" / "lessons-5" / "lessons-10" / "lessons-25"   completed-lesson count
 *  - "streak-3" / "streak-7" / "streak-14" / "streak-30"       streak length reached
 *  - "points-100" / "points-250" / "points-500" / "points-1000" lifetime points
 *  - "programme-complete:<id>"      every lesson of that programme completed (derived in [stampsFor])
 *  - "solver-complete:<id>"         every protocol day of that solver checked (derived in [stampsFor])
 *  - "exam-passed"                  exam best >= 80 (or examPassed flag)
 *  - "exam-perfect"                 exam best == 100
 * Count/streak/points stamps are persisted into DogProgress.stamps by [awardSession] at earn
 * time (so a later streak reset does not revoke them); [stampsFor] returns stored ∪ derived.
 */
object Logic {

    private val gson = Gson()

    // Canonical seed programme ids (fallbacks apply when a content pack lacks them).
    private const val FOUNDATIONS = "puppy-foundations"
    private const val CALM_WALKS = "calm-walks"
    private const val RECALL = "recall-reliability"
    private const val TRICKS = "tricks-and-bonding"

    fun todayEpochDay(): Long = LocalDate.now().toEpochDay()

    // ------------------------------------------------------------------ plan choice

    /**
     * Picks a programme from onboarding answers. Matching is whole-token based on normalised
     * labels, so exact UI wording ("Puppy <6mo", "Calm walks", "Pulling", ...) is not load-bearing
     * and "Recall" can never match "Welcome". Primary onboarding planning is PlanV2.recommendPlan;
     * this remains the canonical-id fallback for empty packs and demo state.
     *
     * Rules: a puppy always starts on foundations. Otherwise goals score 3 (first-listed goal
     * +1, it is the owner's stated priority), issues score 1-2, young dogs get +1 foundations,
     * seniors +1 tricks/calm. Ties break towards the free programmes first
     * (foundations > calm walks > recall > tricks). No signal at all: young -> foundations,
     * adult/senior -> calm walks.
     *
     * If the winning id is absent from [content], falls back to a programme whose id/title/
     * category matches the same theme, then the first non-premium programme, then the first
     * programme. With an empty content pack the canonical id is returned unchanged, so the
     * stored plan becomes valid as soon as real content loads.
     */
    fun chooseProgramme(ageGroup: String, goals: List<String>, issues: List<String>, content: ContentPack): String {
        val age = norm(ageGroup)
        val isPuppy = age.contains("puppy") || age.contains("<6") || age.contains("under 6") ||
            age.contains("0 6") || age.contains("weeks")
        if (isPuppy) return resolveProgramme(FOUNDATIONS, content)
        val isYoung = age.contains("young") || age.contains("adolescent") || age.contains("teen") ||
            age.contains("6 18") || age.contains("6-18")
        val isSenior = age.contains("senior") || age.contains("old")

        val scores = mutableMapOf<String, Int>()
        fun add(id: String, pts: Int) { scores[id] = (scores[id] ?: 0) + pts }
        if (isYoung) add(FOUNDATIONS, 1)
        if (isSenior) { add(TRICKS, 1); add(CALM_WALKS, 1) }

        goals.forEachIndexed { index, goal ->
            programmeForGoal(norm(goal), isYoung)?.let { add(it, 3 + if (index == 0) 1 else 0) }
        }
        issues.forEach { issue ->
            issueSignal(norm(issue), isYoung)?.let { (id, pts) -> add(id, pts) }
        }

        val winner = if (scores.isEmpty()) {
            if (isYoung) FOUNDATIONS else CALM_WALKS
        } else {
            // maxByOrNull returns the first maximum, so list order is the tie-break order.
            listOf(FOUNDATIONS, CALM_WALKS, RECALL, TRICKS).maxByOrNull { scores[it] ?: 0 } ?: CALM_WALKS
        }
        return resolveProgramme(winner, content)
    }

    // Whole-token matching only: substring matching once sent Recall owners
    // to "Welcome to Woofz" because Wel-come contains "come".
    private fun tokensOf(label: String): Set<String> =
        norm(label).split(' ').filter { it.isNotEmpty() }.toSet()

    private fun programmeForGoal(goal: String, isYoung: Boolean): String? {
        val tokens = tokensOf(goal)
        return when {
            tokens.any { it in setOf("recall", "come") } -> RECALL
            tokens.any { it in setOf("trick", "tricks", "bond", "bonding", "fun") } -> TRICKS
            tokens.any { it in setOf("puppy", "basic", "basics", "foundation", "foundations") } -> FOUNDATIONS
            tokens.any { it in setOf("manner", "manners") } -> if (isYoung) FOUNDATIONS else CALM_WALKS
            tokens.any { it in setOf("bark", "barking") } -> CALM_WALKS
            tokens.any { it in setOf("walk", "walks", "lead", "leash", "heel", "calm") } -> CALM_WALKS
            else -> null
        }
    }

    private fun issueSignal(issue: String, isYoung: Boolean): Pair<String, Int>? {
        val tokens = tokensOf(issue)
        return when {
            tokens.any { it in setOf("pull", "pulling", "lead", "leash") } -> CALM_WALKS to 2
            tokens.any { it in setOf("ignore", "ignoring", "running", "escape", "recall") } -> RECALL to 2
            tokens.any { it in setOf("separation", "anxious", "anxiety", "alone") } -> CALM_WALKS to 2
            tokens.any { it in setOf("jump", "jumping") } -> (if (isYoung) FOUNDATIONS else CALM_WALKS) to 2
            tokens.any { it in setOf("toilet", "potty", "soiling") } ->
                if (isYoung) FOUNDATIONS to 2 else CALM_WALKS to 1
            tokens.any { it in setOf("chew", "chewing", "bite", "biting", "nipping") } ->
                if (isYoung) FOUNDATIONS to 1 else CALM_WALKS to 1
            tokens.any { it in setOf("bark", "barking") } -> CALM_WALKS to 1
            tokens.any { it in setOf("none", "smooth") } -> TRICKS to 1
            else -> null
        }
    }

    private fun resolveProgramme(id: String, content: ContentPack): String {
        val programmes = safeList(content.programmes)
        if (programmes.isEmpty()) return id
        // Never resolve to an empty programme or an orphan-lesson bucket.
        val eligible = programmes.filter { p ->
            val lessonCount = if (safeList(p.lessonIds).isNotEmpty()) safeList(p.lessonIds).size
                else safeList(content.lessons).count { it.programmeId == p.id }
            lessonCount in 1..60 &&
                p.id !in setOf("wz-prog-orphan-training", "wz-prog-orphan-plan") &&
                norm(p.title) !in setOf("more training lessons", "personal plan lessons")
        }
        val pool = eligible.ifEmpty { programmes }
        pool.firstOrNull { it.id == id }?.let { return it.id }
        val keywords = when (id) {
            FOUNDATIONS -> listOf("foundation", "foundations", "puppy", "basic", "basics")
            CALM_WALKS -> listOf("walk", "walks", "walking", "lead", "leash", "calm")
            RECALL -> listOf("recall", "come")
            else -> listOf("trick", "tricks", "bond", "bonding", "circus", "games")
        }
        val themed = pool.withIndex()
            .filter { (_, p) ->
                val tokens = tokensOf("${p.id} ${p.title} ${p.category}")
                keywords.any { it in tokens }
            }
            // Guided GoDog courses before catalogue fragments, then pack order.
            .sortedWith(compareBy({ if (it.value.id.startsWith("gd-")) 0 else 1 }, { it.index }))
            .firstOrNull()?.value
        return (themed ?: pool.firstOrNull { !it.premium } ?: pool.first()).id
    }

    /** Owner-chosen minutes, clamped to a sane 5..60; age-based default when unset (<= 0). */
    fun dailyGoalMinutes(dog: DogProfile): Int {
        if (dog.minutesPerDay > 0) return dog.minutesPerDay.coerceIn(5, 60)
        val age = norm(dog.ageGroup)
        return when {
            age.contains("puppy") || age.contains("senior") -> 10
            age.contains("young") || age.contains("adult") -> 15
            else -> 10
        }
    }

    // ------------------------------------------------------------------ lessons & streak

    /**
     * Next incomplete lesson in the dog's queued curriculum (P0 path
     * integrity): foundations inserted in front of a problem-first target
     * are served first, then the target, then the remaining reviewed path
     * in order (see [CurriculumPath.queueForAnchor]). Today therefore
     * never falls back backwards to the first lesson in the pack, never
     * restarts a completed foundation unlabelled, and never sends an
     * adult to the parallel Puppy track. Null when the whole queue (or a
     * non-path programme) is complete — the caller shows the named
     * next-course / path-complete hand-off instead of a silent restart.
     *
     * A dog with no/unknown programme on a GoDog pack starts at Essential
     * (the foundation start). Only a pack with no GoDog path at all keeps
     * the old first-incomplete-lesson fallback for seed/demo content.
     */
    fun nextLesson(content: ContentPack, dog: DogProfile, progress: DogProgress): Lesson? {
        val completed = safeSet(progress.completedLessons)
        val band = CurriculumPath.bandOf(dog.ageGroup)
        val anchor = dog.programmeId
        if (CurriculumPath.isPathCourse(anchor)) {
            return nextQueuedLesson(content, anchor, band, completed)
        }
        val programme = safeList(content.programmes).firstOrNull { it.id == anchor }
        if (programme != null) {
            // Placeholder lessons are never "next": they cannot be practised,
            // and must not gate the real lessons behind them (P0-6).
            currentRealLesson(content, programme, completed)?.let { return it }
            // Anchor programme finished, empty (11 Woofz command shells)
            // or all-placeholder: Today used to return null here and
            // claim "All courses done" with the whole GoDog path still
            // untouched. Fall through to the foundation path instead.
            // A pack with no GoDog path (seed/demo) keeps the old null.
            if (safeList(content.programmes).none { it.id == CurriculumPath.ESSENTIAL }) {
                return null
            }
            return nextQueuedLesson(content, CurriculumPath.ESSENTIAL, band, completed)
        }
        // No/unknown programme: foundation start on a GoDog pack.
        if (safeList(content.programmes).any { it.id == CurriculumPath.ESSENTIAL }) {
            return nextQueuedLesson(content, CurriculumPath.ESSENTIAL, band, completed)
        }
        // No GoDog path in this pack (seed/demo): first real incomplete lesson.
        return safeList(content.lessons).firstOrNull {
            it.id !in completed && !PlaceholderLessons.isPlaceholder(it)
        }
    }

    /** First incomplete real lesson in a programme, or null. */
    private fun currentRealLesson(
        content: ContentPack, programme: Programme, completed: Set<String>
    ): Lesson? = lessonsFor(content, programme).firstOrNull {
        it.id !in completed && !PlaceholderLessons.isPlaceholder(it)
    }

    /**
     * First incomplete real lesson across the whole queued curriculum.
     * Walking every queued course (not just the first with an incomplete
     * lesson) means a course whose remainder is placeholder-only can
     * never stall Today while later courses still have real lessons.
     */
    private fun nextQueuedLesson(
        content: ContentPack, anchor: String, band: AgeBandV2, completed: Set<String>
    ): Lesson? {
        for (courseId in CurriculumPath.queueForAnchor(anchor, band)) {
            val programme = safeList(content.programmes)
                .firstOrNull { it.id == courseId } ?: continue
            currentRealLesson(content, programme, completed)?.let { return it }
        }
        return null
    }

    private fun lessonsFor(content: ContentPack, programme: Programme): List<Lesson> {
        // Guard lessonIds: Models.lessonsOf would NPE on a Gson pack that omitted it.
        val listed = if (safeList(programme.lessonIds).isEmpty()) emptyList()
            else content.lessonsOf(programme)
        if (listed.isNotEmpty()) return listed
        return safeList(content.lessons)
            .filter { it.programmeId == programme.id }
            .sortedBy { it.day }
    }

    /**
     * Registers training activity on [today]. Call before awarding (awardSession also calls it,
     * and it is idempotent within a day, so calling both is safe). Do NOT call on mere app open:
     * it would grow the streak without training. For display, a streak whose lastActiveEpochDay
     * is before yesterday is effectively broken even though the stored value is untouched.
     *
     * Same day: streak unchanged. Yesterday: +1. Gap / first ever: resets to 1.
     * todayMinutes resets whenever the stored "today" is not [today].
     * Clock moved backwards (lastActive in the future): progress returned unchanged.
     */
    fun updatedStreak(progress: DogProgress, today: Long): DogProgress {
        if (progress.lastActiveEpochDay > today) return progress
        val newStreak = when {
            progress.lastActiveEpochDay == today -> maxOf(progress.streak, 1)
            progress.lastActiveEpochDay == today - 1 -> progress.streak + 1
            else -> 1
        }
        val sameDay = progress.todayEpochDay == today
        return progress.copy(
            streak = newStreak,
            lastActiveEpochDay = today,
            todayEpochDay = today,
            todayMinutes = if (sameDay) progress.todayMinutes else 0
        )
    }

    /**
     * Awards a finished session: streak (via [updatedStreak]), points, minutes towards today's
     * goal, completion, feedback and any newly earned count/streak/points stamps.
     * First completion earns the lesson's full points; a repeat earns review points
     * (20%, minimum 2) so points cannot be farmed, but minutes always count in full.
     * Blank feedback keeps the previously stored feedback for that lesson.
     */
    fun awardSession(progress: DogProgress, lesson: Lesson, feedback: String, today: Long): DogProgress {
        // Placeholder lessons award no points, minutes, streak or completion:
        // there was no session to complete (P0-6).
        if (PlaceholderLessons.isPlaceholder(lesson)) return progress
        val base = updatedStreak(progress, today)
        val firstTime = lesson.id !in safeSet(base.completedLessons)
        val earned = PlaceholderLessons.pointsFor(lesson, firstTime)
        val minutes = if (lesson.minutes > 0) lesson.minutes else 5
        val trimmed = feedback.trim()
        val awarded = base.copy(
            points = base.points + earned,
            todayMinutes = base.todayMinutes + minutes,
            completedLessons = safeSet(base.completedLessons) + lesson.id,
            feedback = if (trimmed.isEmpty()) safeMap(base.feedback) else safeMap(base.feedback) + (lesson.id to trimmed)
        )
        return awarded.copy(stamps = safeSet(awarded.stamps) + derivedStamps(awarded, null))
    }

    // ------------------------------------------------------------------ scoring

    /** Percent correct, rounded. Missing answers count as wrong; extra answers are ignored. */
    fun examScorePercent(answers: List<Int>, questions: List<ExamQ>): Int {
        if (questions.isEmpty()) return 0
        val correct = questions.indices.count { i -> answers.getOrNull(i) == questions[i].answerIndex }
        return (correct * 100.0 / questions.size).roundToInt().coerceIn(0, 100)
    }

    fun examPassed(percent: Int): Boolean = percent >= 80

    /**
     * Wellness answers are 0..3 per question, higher = better (Lane 4 must order options
     * worst -> best). Returns 0..100; empty answers -> 0 ("no score yet").
     */
    fun wellnessScore(answers: List<Int>): Int {
        if (answers.isEmpty()) return 0
        val sum = answers.sumOf { it.coerceIn(0, 3) }
        return (sum * 100.0 / (3.0 * answers.size)).roundToInt().coerceIn(0, 100)
    }

    /** 1 pt per 2 minutes + 1 pt per 200 m, capped at 60 per walk (GPS-glitch/farm guard). */
    fun walkPoints(seconds: Int, distanceMeters: Int): Int {
        val pts = seconds.coerceAtLeast(0) / 120 + distanceMeters.coerceAtLeast(0) / 200
        return pts.coerceIn(0, 60)
    }

    /**
     * Deterministic daily insight, targeted by breed and age (P1-7): the dog
     * only receives its own age band's insights plus its own breed's when the
     * breed is one of the 20 with a breed block; other breeds receive the
     * generic age-band subset. Seed copy names Milo, swapped for the dog.
     */
    fun insightForDay(content: ContentPack, epochDay: Long, dog: DogProfile): String =
        InsightTargeting.insightForDay(
            safeList(content.insights).filterNotNull(),
            epochDay, dog.breed, dog.ageGroup, dog.name
        )

    /**
     * Name-only overload kept for callers without a profile: generic subset
     * only (no breed block, adult age band), never cross-breed text.
     */
    fun insightForDay(content: ContentPack, epochDay: Long, dogName: String): String =
        InsightTargeting.insightForDay(
            safeList(content.insights).filterNotNull(),
            epochDay, breed = null, ageGroup = null, dogName = dogName
        )

    /** Stored stamps ∪ everything derivable from progress + content. See stamp ids at top. */
    fun stampsFor(progress: DogProgress, content: ContentPack): Set<String> =
        safeSet(progress.stamps) + derivedStamps(progress, content)

    private fun derivedStamps(progress: DogProgress, content: ContentPack?): Set<String> {
        val out = mutableSetOf<String>()
        val lessons = if (content == null) {
            safeSet(progress.completedLessons).size
        } else {
            // Legacy placeholder completions do not count as lessons done.
            safeList(content.lessons).count {
                it.id in safeSet(progress.completedLessons) &&
                    !PlaceholderLessons.isPlaceholder(it)
            }
        }
        if (lessons >= 1) out += "first-lesson"
        for (n in listOf(3, 5, 10, 25)) if (lessons >= n) out += "lessons-$n"
        for (n in listOf(3, 7, 14, 30)) if (progress.streak >= n) out += "streak-$n"
        for (n in listOf(100, 250, 500, 1000)) if (progress.points >= n) out += "points-$n"
        if (progress.examPassed || examPassed(progress.examBest)) out += "exam-passed"
        if (progress.examBest >= 100) out += "exam-perfect"
        if (content != null) {
            for (programme in safeList(content.programmes)) {
                val lessonsOfProgramme =
                    PlaceholderLessons.realLessons(lessonsFor(content, programme))
                if (lessonsOfProgramme.isNotEmpty() &&
                    lessonsOfProgramme.all { it.id in safeSet(progress.completedLessons) }
                ) out += "programme-complete:${programme.id}"
            }
            for (solver in safeList(content.solvers)) {
                val days = safeMap(progress.solverDays)[solver.id] ?: emptySet()
                if (safeList(solver.protocol).isNotEmpty() &&
                    days.containsAll(safeList(solver.protocol).map { it.day })
                ) out += "solver-complete:${solver.id}"
            }
        }
        return out
    }

    // ------------------------------------------------------------------ backup

    /** Backup file format: {"app":"pawcoach","version":1,"user":{...UserState...}} */
    fun encodeBackup(user: UserState): String {
        val root = com.google.gson.JsonObject()
        root.addProperty("app", "pawcoach")
        root.addProperty("version", 1)
        root.add("user", gson.toJsonTree(user))
        return gson.toJson(root)
    }

    /**
     * Strict inverse of [encodeBackup]: null for blank/corrupt JSON, a foreign app tag,
     * a version other than the number 1, a missing/non-object user, or wrongly-typed fields.
     * A structurally valid backup is sanitised (Gson leaves missing Kotlin fields null):
     * null collections/strings become empty, out-of-range settings are clamped, and a dangling
     * activeDogId is repaired to the first dog.
     */
    fun decodeBackup(json: String): UserState? {
        if (json.isBlank()) return null
        return try {
            val root = JsonParser.parseString(json)
            if (!root.isJsonObject) return null
            val obj = root.asJsonObject
            val app = obj.get("app")
            if (app == null || !app.isJsonPrimitive || !app.asJsonPrimitive.isString ||
                app.asString != "pawcoach"
            ) return null
            val version = obj.get("version")
            if (version == null || !version.isJsonPrimitive || !version.asJsonPrimitive.isNumber ||
                version.asDouble != 1.0
            ) return null
            val userEl = obj.get("user")
            if (userEl == null || !userEl.isJsonObject) return null
            val user = gson.fromJson(userEl, UserState::class.java) ?: return null
            sanitizeUser(user)
        } catch (e: Exception) {
            null
        }
    }

    private fun sanitizeUser(user: UserState): UserState {
        val dogs = safeList(user.dogs).mapIndexed { index, dog ->
            dog.copy(
                id = safeStr(dog.id).ifBlank { "dog-${index + 1}" },
                name = safeStr(dog.name).ifBlank { "My dog" },
                breed = safeStr(dog.breed),
                ageGroup = safeStr(dog.ageGroup),
                size = safeStr(dog.size),
                goals = safeList(dog.goals).filterNotNull(),
                issues = safeList(dog.issues).filterNotNull(),
                programmeId = safeStr(dog.programmeId)
            )
        }
        val progress = safeMap(user.progress).entries
            .filter { it.key != null && it.value != null }
            .associate { (dogId, p) ->
                dogId to p.copy(
                    points = p.points.coerceAtLeast(0),
                    streak = p.streak.coerceAtLeast(0),
                    todayMinutes = p.todayMinutes.coerceAtLeast(0),
                    completedLessons = safeSet(p.completedLessons).filterNotNull().toSet(),
                    feedback = safeMap(p.feedback).entries
                        .filter { it.key != null && it.value != null }
                        .associate { it.key to it.value },
                    favourites = safeSet(p.favourites).filterNotNull().toSet(),
                    solverDays = safeMap(p.solverDays).entries
                        .filter { it.key != null && it.value != null }
                        .associate { it.key to safeSet(it.value).filterNotNull().toSet() },
                    // Persisted assessment answers (safety branching must survive
                    // leaving the screen / restarting). -1 = unanswered.
                    solverAnswers = safeMap(p.solverAnswers).entries
                        .filter { it.key != null && it.value != null }
                        .associate { (solverId, answers) ->
                            solverId to safeList(answers).map { (it ?: -1).coerceIn(-1, 20) }
                        },
                    examBest = p.examBest.coerceIn(0, 100),
                    stamps = safeSet(p.stamps).filterNotNull().toSet(),
                    clickerCount = p.clickerCount.coerceAtLeast(0)
                )
            }
        val activeDogId = safeStr(user.activeDogId)
        return user.copy(
            darkMode = user.darkMode.coerceIn(0, 2),
            language = safeStr(user.language).ifBlank { "en" },
            activeDogId = if (dogs.any { it.id == activeDogId }) activeDogId
                else dogs.firstOrNull()?.id ?: "",
            dogs = dogs,
            progress = progress,
            reminders = safeList(user.reminders).filterNotNull().map {
                it.copy(id = safeStr(it.id), dogId = safeStr(it.dogId),
                    title = safeStr(it.title), type = safeStr(it.type).ifBlank { "care" })
            },
            diary = safeList(user.diary).filterNotNull().map {
                it.copy(id = safeStr(it.id), dogId = safeStr(it.dogId),
                    title = safeStr(it.title), note = safeStr(it.note))
            },
            weights = safeList(user.weights).filterNotNull().map {
                it.copy(id = safeStr(it.id), dogId = safeStr(it.dogId))
            },
            wellness = safeList(user.wellness).filterNotNull().map {
                it.copy(id = safeStr(it.id), dogId = safeStr(it.dogId),
                    score = it.score.coerceIn(0, 100),
                    answers = safeList(it.answers).filterNotNull())
            },
            walks = safeList(user.walks).filterNotNull().map {
                it.copy(id = safeStr(it.id), dogId = safeStr(it.dogId))
            }
        )
    }

    // ------------------------------------------------------------------ demo & seeds

    /**
     * Seed reminders for a dog, soonest first, with deterministic ids ("seed-<dogId>-<n>").
     * Seed copy names Milo; it is genericised to "your dog" here (demoState puts Milo back).
     */
    fun seedReminders(content: ContentPack, dogId: String, today: Long): List<Reminder> =
        safeList(content.remindersSeed)
            .filter { safeStr(it.title).isNotBlank() }
            .mapIndexed { index, seed ->
                Reminder(
                    id = "seed-$dogId-${index + 1}",
                    dogId = dogId,
                    title = safeStr(seed.title).replace("Milo's", "your dog's").replace("Milo", "your dog"),
                    type = safeStr(seed.type).ifBlank { "care" },
                    dueEpochDay = today + seed.dueInDays.coerceAtLeast(0),
                    done = false
                )
            }
            .sortedBy { it.dueEpochDay }

    /**
     * Demo dog Milo: 5-month Golden Retriever on Puppy Foundations, 4-day streak,
     * 2 lessons done (next: the third foundations lesson), pulling solver under way,
     * seed reminders, diary/weight/wellness/walk history. Free tier (premium = false)
     * so locks and the paywall are visible in demo. Points are the honest sum of the
     * seeded activity: lessons 20+25, solver days 2x5, walks via [walkPoints].
     */
    fun demoState(content: ContentPack, today: Long): UserState {
        val dogId = "demo-milo"
        val programmeId = if (safeList(content.programmes).any { it.id == FOUNDATIONS }) FOUNDATIONS
            else chooseProgramme("Puppy", listOf("Puppy basics"), emptyList(), content)
        val dog = DogProfile(
            id = dogId, name = "Milo", breed = "Golden Retriever",
            ageGroup = "Puppy (5 months)", size = "Large",
            goals = listOf("Puppy basics", "Calm walks", "Recall"),
            issues = listOf("Pulling", "Jumping"),
            minutesPerDay = 10, programmeId = programmeId
        )
        // Keep only lesson ids this pack actually has (all of them, for the seed pack).
        val known = safeList(content.lessons).map { it.id }.toSet()
        val completed = listOf("name-game", "sit-and-settle")
            .filter { known.isEmpty() || it in known }
        val walks = listOf(
            WalkRecord(id = "demo-walk-1", dogId = dogId, epochDay = today - 1,
                seconds = 25 * 60, distanceMeters = 1800, pee = 3, poo = 1,
                points = walkPoints(25 * 60, 1800), simulated = true),
            WalkRecord(id = "demo-walk-2", dogId = dogId, epochDay = today,
                seconds = 18 * 60, distanceMeters = 1200, pee = 2, poo = 1,
                points = walkPoints(18 * 60, 1200), simulated = true)
        )
        val lessonPoints = completed.sumOf { id ->
            safeList(content.lessons).firstOrNull { it.id == id }?.points ?: 0
        }
        val progress = DogProgress(
            points = lessonPoints + 10 + walks.sumOf { it.points },
            streak = 4,
            lastActiveEpochDay = today,
            todayEpochDay = today,
            todayMinutes = 6,
            completedLessons = completed.toSet(),
            feedback = completed.associateWith { "Just right" },
            favourites = setOf("reading-dog-body-language", "sit"),
            solverDays = mapOf("pulling-on-lead" to setOf(1, 2)),
            examBest = 0, examPassed = false,
            stamps = setOf("first-lesson", "streak-3"),
            clickerCount = 12
        )
        val wellnessAnswers = listOf(3, 2, 3, 2, 3)
        return UserState(
            onboarded = true, demo = true, premium = false,
            darkMode = 0, notifications = true, language = "en",
            activeDogId = dogId,
            dogs = listOf(dog),
            progress = mapOf(dogId to progress),
            reminders = seedReminders(content, dogId, today).map {
                it.copy(title = it.title.replace("your dog's", "Milo's").replace("your dog", "Milo"))
            },
            diary = listOf(
                DiaryEntry(id = "demo-diary-1", dogId = dogId, epochDay = today - 1,
                    title = "First real settle",
                    note = "Milo settled on his mat through dinner. Rewarded calm every minute.")
            ),
            weights = listOf(
                WeightEntry(id = "demo-weight-1", dogId = dogId, epochDay = today - 14, kg = 12.4),
                WeightEntry(id = "demo-weight-2", dogId = dogId, epochDay = today - 7, kg = 13.1),
                WeightEntry(id = "demo-weight-3", dogId = dogId, epochDay = today, kg = 13.8)
            ),
            wellness = listOf(
                WellnessEntry(id = "demo-wellness-1", dogId = dogId, epochDay = today - 2,
                    score = wellnessScore(wellnessAnswers), answers = wellnessAnswers)
            ),
            walks = walks
        )
    }

    // ------------------------------------------------------------------ helpers

    private fun norm(s: String?): String =
        (s ?: "").lowercase().replace('-', ' ').replace('_', ' ').replace('/', ' ')
            .replace(Regex("\\s+"), " ").trim()

    // Gson writes null into non-null Kotlin fields when JSON omits them; these guards
    // (nullable parameters accept the declared non-null types) keep that from crashing.
    private fun <T> safeList(v: List<T>?): List<T> = v ?: emptyList()
    private fun <T> safeSet(v: Set<T>?): Set<T> = v ?: emptySet()
    private fun <K, V> safeMap(v: Map<K, V>?): Map<K, V> = v ?: emptyMap()
    private fun safeStr(v: String?): String = v ?: ""
}
