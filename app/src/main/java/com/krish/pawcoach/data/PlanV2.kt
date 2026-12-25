package com.krish.pawcoach.data

import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * PawCoach v2 personalisation logic (Lane B). Pure Kotlin/JVM, no Android imports.
 *
 * This is the explainable, deterministic stand-in for Woofz's server-side plan rules
 * (V2-PRODUCT-PLAN.md feature #1) until Krish's plan-rules export / example
 * profile→plan pairs land. Every recommendation carries human-readable `reasons`
 * ("Because you said …") so the quiz visibly changes the plan — the v1
 * "personalisation theatre" complaint. Swap the scoring weights, not the API,
 * when the real rules arrive.
 *
 * Content is placeholder-tolerant: unknown ids, empty packs and Gson-null
 * collections degrade to sensible fallbacks instead of crashing.
 */

// ------------------------------------------------------------------ quiz input

enum class AgeBandV2 { PUPPY, YOUNG, ADULT, SENIOR, UNKNOWN }

/**
 * Extended onboarding answers. All fields optional so partial quizzes and
 * migrated v1 profiles still produce a plan.
 *
 * @param ageWeeks precise age if known (wins over [ageGroup]); null = unknown.
 * @param minutesPerDay owner's stated daily budget; <= 0 = use age default.
 * @param knownSkills commands/skills the dog already knows (deprioritised).
 * @param shelter recently adopted / rescue dog (settle & confidence weighting).
 * @param esa emotional-support training path (calm / public-manners weighting;
 *   programme only — no certificate, per the v2 plan's legal hold).
 * @param experience owner experience label, e.g. "First dog", "Experienced".
 */
data class QuizAnswers(
    val dogName: String = "",
    val breed: String = "",
    val ageWeeks: Int? = null,
    val ageGroup: String = "",
    val size: String = "",
    val issues: List<String> = emptyList(),
    val goals: List<String> = emptyList(),
    val minutesPerDay: Int = 0,
    val knownSkills: List<String> = emptyList(),
    val shelter: Boolean = false,
    val esa: Boolean = false,
    val experience: String = ""
) {
    companion object {
        /** Build answers from a stored v1 profile (edit-plan / re-plan flows). */
        fun fromDog(
            dog: DogProfile,
            ageWeeks: Int? = null,
            knownSkills: List<String> = emptyList(),
            shelter: Boolean = false,
            esa: Boolean = false,
            experience: String = ""
        ): QuizAnswers = QuizAnswers(
            dogName = dog.name, breed = dog.breed, ageWeeks = ageWeeks,
            ageGroup = dog.ageGroup, size = dog.size,
            issues = dog.issues, goals = dog.goals,
            minutesPerDay = dog.minutesPerDay, knownSkills = knownSkills,
            shelter = shelter, esa = esa, experience = experience
        )
    }
}

fun ageBandOf(answers: QuizAnswers): AgeBandV2 {
    answers.ageWeeks?.let { weeks ->
        return when {
            weeks < 26 -> AgeBandV2.PUPPY          // under ~6 months
            weeks < 78 -> AgeBandV2.YOUNG          // 6–18 months
            weeks >= 364 -> AgeBandV2.SENIOR       // 7+ years
            else -> AgeBandV2.ADULT
        }
    }
    val age = normV2(answers.ageGroup)
    return when {
        age.contains("puppy") || age.contains("<6") || age.contains("under 6") ||
            age.contains("week") || age.contains("0 6") -> AgeBandV2.PUPPY
        age.contains("young") || age.contains("adolescent") || age.contains("teen") ||
            age.contains("6 18") || age.contains("6-18") -> AgeBandV2.YOUNG
        age.contains("senior") || age.contains("old") -> AgeBandV2.SENIOR
        age.contains("adult") -> AgeBandV2.ADULT
        else -> AgeBandV2.UNKNOWN
    }
}

// ------------------------------------------------------------------ plan output

/** One day of the first-week plan (dayOffset 0 = today). Ids may be blank on rest/placeholder days. */
data class PlanDayV2(
    val dayOffset: Int = 0,
    val focus: String = "",
    val lessonId: String = "",
    val solverId: String = "",
    val commandId: String = "",
    val minutes: Int = 10
)

data class PlanRecommendation(
    val programmeId: String = "",
    val solverIds: List<String> = emptyList(),
    val commandIds: List<String> = emptyList(),
    val dailyMinutes: Int = 10,
    val reasons: List<String> = emptyList(),
    val weekPlan: List<PlanDayV2> = emptyList(),
    /** Raw programme scores, best first — for "why not X?" UI / debugging. */
    val programmeScores: Map<String, Int> = emptyMap()
)

object PlanV2 {

    // Synonym expansion so quiz wording need not match catalogue wording.
    private val synonyms: Map<String, List<String>> = mapOf(
        "pulling" to listOf("lead", "leash", "walk", "heel", "loose"),
        "pull" to listOf("lead", "leash", "walk", "heel"),
        "barking" to listOf("bark", "quiet", "calm"),
        "bark" to listOf("barking", "quiet", "calm"),
        "jumping" to listOf("jump", "greeting", "manners", "settle"),
        "chewing" to listOf("chew", "leave", "drop"),
        "toilet" to listOf("house", "soiling", "potty", "training"),
        "soiling" to listOf("house", "toilet", "potty"),
        "separation" to listOf("alone", "anxiety", "settle", "calm"),
        "anxious" to listOf("anxiety", "calm", "confidence", "settle"),
        "recall" to listOf("come", "whistle", "return"),
        "ignoring" to listOf("recall", "come", "focus", "attention"),
        "running" to listOf("recall", "come", "escape"),
        "manners" to listOf("calm", "settle", "greeting", "polite"),
        "tricks" to listOf("trick", "bonding", "fun", "games"),
        "bonding" to listOf("trick", "games", "fun"),
        "basics" to listOf("foundation", "puppy", "basic", "sit"),
        "foundation" to listOf("puppy", "basic"),
        "walks" to listOf("walk", "lead", "leash", "heel"),
        "guarding" to listOf("resource", "drop", "leave", "trade"),
        "reactive" to listOf("calm", "distraction", "passing", "focus"),
        "confidence" to listOf("settle", "calm", "socialisation", "socialization"),
        "esa" to listOf("calm", "settle", "public", "manners", "task"),
        "shelter" to listOf("settle", "confidence", "decompression", "routine")
    )

    private data class Signal(val label: String, val source: String, val weight: Int, val tokens: Set<String>)

    /**
     * Deterministic, explainable recommendation. Scoring is keyword matching over
     * programme/solver/command title, category, outcomes and description, weighted
     * by signal source (first goal > other goals ≈ issues > age/breed/context),
     * plus age-band, breed-trait, shelter, ESA and experience adjustments.
     * Ties break free-before-premium, then title, then id — same answers, same plan.
     */
    fun recommendPlan(answers: QuizAnswers, pack: ContentPack): PlanRecommendation {
        val programmes = safeListV2(pack.programmes)
        val band = ageBandOf(answers)
        val breed = findBreed(answers.breed, pack)
        val signals = buildSignals(answers, band, breed)
        val dailyMinutes = dailyMinutesFor(answers, band)

        // --- programme scoring, keeping the winning contributions for reasons
        val contributions = programmes.associate { p ->
            p.id to signals.mapNotNull { signal ->
                val pts = scoreText(signal, p.title, p.category, p.outcomes.joinToString(" "), p.description + " " + p.level)
                if (pts > 0) signal to pts else null
            }
        }
        val scores = programmes.associate { p ->
            var total = contributions[p.id].orEmpty().sumOf { it.second }
            total += ageProgrammeBonus(band, p)
            total += contextProgrammeBonus(answers, breed, p)
            if (!p.premium) total += 1 // free-first tie nudge, never decisive alone
            p.id to total
        }
        val ranked = programmes.sortedWith(
            compareByDescending<Programme> { scores[it.id] ?: 0 }
                .thenBy { it.premium }.thenBy { it.title.lowercase() }.thenBy { it.id }
        )
        val winner = ranked.firstOrNull()
        // Empty pack: fall back to the v1 canonical choice so the stored id is
        // valid once real content loads.
        val programmeId = winner?.id
            ?: Logic.chooseProgramme(answers.ageGroup, answers.goals, answers.issues, pack)

        val solverIds = rankSolvers(answers, signals, pack)
        val commandIds = rankCommands(answers, signals, band, pack)
        val reasons = buildReasons(answers, band, breed, winner,
            winner?.let { contributions[it.id] }.orEmpty(), dailyMinutes, solverIds, pack)

        return PlanRecommendation(
            programmeId = programmeId,
            solverIds = solverIds,
            commandIds = commandIds,
            dailyMinutes = dailyMinutes,
            reasons = reasons,
            weekPlan = buildWeekPlan(programmeId, solverIds, commandIds, dailyMinutes, pack),
            programmeScores = ranked.associate { it.id to (scores[it.id] ?: 0) }
        )
    }

    private fun buildSignals(answers: QuizAnswers, band: AgeBandV2, breed: Breed?): List<Signal> {
        val out = mutableListOf<Signal>()
        answers.goals.filter { it.isNotBlank() }.forEachIndexed { i, goal ->
            out += Signal(goal.trim(), "goal", if (i == 0) 12 else 9, expand(goal))
        }
        answers.issues.filter { it.isNotBlank() }
            .filterNot { normV2(it).contains("none") || normV2(it).contains("no problem") }
            .forEach { issue -> out += Signal(issue.trim(), "issue", 10, expand(issue)) }
        when (band) {
            AgeBandV2.PUPPY -> out += Signal("puppy age", "age", 10, expand("puppy foundations basics"))
            AgeBandV2.YOUNG -> out += Signal("young dog", "age", 5, expand("foundations manners focus"))
            AgeBandV2.SENIOR -> out += Signal("senior dog", "age", 6, expand("calm gentle tricks bonding"))
            else -> Unit
        }
        if (answers.shelter) out += Signal("recently adopted", "shelter", 8, expand("shelter settle confidence"))
        if (answers.esa) out += Signal("emotional-support training", "esa", 10, expand("esa calm public manners"))
        val exp = normV2(answers.experience)
        when {
            exp.contains("first") || exp.contains("beginner") || exp.contains("new") ->
                out += Signal("first-time owner", "experience", 5, expand("foundations basic beginner"))
            exp.contains("experienced") || exp.contains("advanced") ->
                out += Signal("experienced owner", "experience", 4, expand("advanced tricks"))
            else -> Unit
        }
        breed?.let { b ->
            if (b.energy >= 4) out += Signal("${b.name} energy", "breed", 5, expand("walk recall enrichment games"))
            if (b.barking >= 4) out += Signal("${b.name} barking tendency", "breed", 5, expand("barking calm quiet"))
            if (b.trainability in 1..2) out += Signal("${b.name} independence", "breed", 5, expand("foundations focus motivation"))
        }
        return out
    }

    /** Weighted field match: title 3×, category/outcomes 2×, description 1× (× signal weight ÷ 3). */
    private fun scoreText(signal: Signal, title: String, category: String, outcomes: String, body: String): Int {
        val titleTokens = tokensOf(title)
        val categoryTokens = tokensOf(category)
        val outcomeTokens = tokensOf(outcomes)
        val bodyTokens = tokensOf(body)
        var hits = 0
        for (token in signal.tokens) {
            hits += when {
                token in titleTokens -> 3
                token in categoryTokens || token in outcomeTokens -> 2
                token in bodyTokens -> 1
                else -> 0
            }
        }
        return hits * signal.weight / 3
    }

    private fun ageProgrammeBonus(band: AgeBandV2, p: Programme): Int {
        val hay = normV2("${p.id} ${p.title} ${p.category} ${p.level}")
        return when (band) {
            AgeBandV2.PUPPY -> when {
                hay.contains("puppy") || hay.contains("foundation") -> 18
                hay.contains("advanced") -> -10
                else -> 0
            }
            AgeBandV2.YOUNG -> if (hay.contains("foundation") || hay.contains("basic")) 6 else 0
            AgeBandV2.SENIOR -> when {
                hay.contains("calm") || hay.contains("gentle") || hay.contains("trick") -> 6
                hay.contains("puppy") -> -12
                else -> 0
            }
            AgeBandV2.ADULT -> if (hay.contains("puppy")) -8 else 0
            AgeBandV2.UNKNOWN -> 0
        }
    }

    private fun contextProgrammeBonus(answers: QuizAnswers, breed: Breed?, p: Programme): Int {
        val hay = normV2("${p.id} ${p.title} ${p.category} ${p.description}")
        var bonus = 0
        if (breed != null && breed.programmeId.isNotBlank() && breed.programmeId == p.id) bonus += 6
        if (answers.esa && (hay.contains("calm") || hay.contains("manners") || hay.contains("public"))) bonus += 8
        if (answers.shelter && (hay.contains("settle") || hay.contains("confidence") || hay.contains("foundation"))) bonus += 6
        val exp = normV2(answers.experience)
        val level = normV2(p.level)
        if ((exp.contains("first") || exp.contains("beginner")) && level.contains("beginner")) bonus += 4
        if (exp.contains("experienced") && level.contains("advanced")) bonus += 4
        // Very short daily budget favours shorter programmes the owner can finish.
        if (answers.minutesPerDay in 1..5 && p.days in 1..14) bonus += 3
        return bonus
    }

    private fun rankSolvers(answers: QuizAnswers, signals: List<Signal>, pack: ContentPack): List<String> {
        val issueSignals = signals.filter { it.source == "issue" || it.source == "shelter" || it.source == "esa" }
        val useSignals = issueSignals.ifEmpty { signals }
        return safeListV2(pack.solvers)
            .map { solver ->
                val protocolText = safeListV2(solver.protocol).joinToString(" ") { "${it.title} ${it.task}" }
                val score = useSignals.sumOf { scoreText(it, solver.title, solver.id.replace('-', ' '), "", "${solver.safety} $protocolText") }
                solver to score
            }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<Solver, Int>> { it.second }
                .thenBy { it.first.premium }.thenBy { it.first.title.lowercase() }.thenBy { it.first.id })
            .take(3)
            .map { it.first.id }
    }

    private fun rankCommands(answers: QuizAnswers, signals: List<Signal>, band: AgeBandV2, pack: ContentPack): List<String> {
        val known = answers.knownSkills.map { normV2(it) }.toSet()
        val basics = setOf("sit", "down", "come", "stay", "name", "leave", "drop", "heel")
        return safeListV2(pack.commands)
            .filter { cmd -> normV2(cmd.name) !in known && normV2(cmd.id.replace('-', ' ')) !in known }
            .map { cmd ->
                var score = signals.sumOf { scoreText(it, cmd.name, cmd.level, "", cmd.how) }
                val nameTokens = tokensOf(cmd.name + " " + cmd.id.replace('-', ' '))
                if (band == AgeBandV2.PUPPY && nameTokens.any { it in basics }) score += 6
                if (answers.esa && nameTokens.any { it in setOf("stay", "leave", "settle", "heel", "down") }) score += 6
                if (score == 0 && nameTokens.any { it in basics }) score = 2 // always offer starter commands
                cmd to score
            }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<CommandItem, Int>> { it.second }
                .thenBy { it.first.premium }.thenBy { it.first.name.lowercase() }.thenBy { it.first.id })
            .take(5)
            .map { it.first.id }
    }

    private fun buildReasons(
        answers: QuizAnswers, band: AgeBandV2, breed: Breed?, winner: Programme?,
        contributions: List<Pair<Signal, Int>>, dailyMinutes: Int,
        solverIds: List<String>, pack: ContentPack
    ): List<String> {
        val name = answers.dogName.trim().ifBlank { "your dog" }
        val programmeTitle = winner?.title?.ifBlank { winner.id } ?: "a starter programme"
        val reasons = mutableListOf<String>()
        contributions.sortedByDescending { it.second }.take(3).forEach { (signal, _) ->
            reasons += when (signal.source) {
                "goal" -> "Because you said \"${signal.label}\" is a goal, we picked $programmeTitle."
                "issue" -> "Because you said ${signal.label.lowercase()} is a problem right now, $programmeTitle tackles it early."
                "age" -> "Because $name is ${agePhrase(answers, band)}, $programmeTitle matches this stage."
                "shelter" -> "Because $name is recently adopted, the plan starts with settling and confidence."
                "esa" -> "Because you chose the emotional-support path, calm public manners come first. (Training record only — not a legal certificate.)"
                "experience" -> "Because you're a ${signal.label}, the plan keeps early wins simple."
                "breed" -> "Because of ${signal.label}, the plan channels that trait instead of fighting it."
                else -> "Because you said \"${signal.label}\", we picked $programmeTitle."
            }
        }
        // Shelter/ESA shape the plan even when they didn't drive the winning
        // programme's score, so their reasons always surface (deduped below).
        if (answers.shelter) reasons +=
            "Because $name is recently adopted, the plan starts with settling and confidence."
        if (answers.esa) reasons +=
            "Because you chose the emotional-support path, calm public manners come first. (Training record only — not a legal certificate.)"
        if (reasons.isEmpty()) {
            reasons += "A balanced starter plan for $name — edit it any time as you learn what $name needs."
        }
        breed?.let { reasons += "Tuned for a ${it.name}: energy ${it.energy}/5, trainability ${it.trainability}/5." }
        solverIds.firstOrNull()?.let { id ->
            pack.solver(id)?.let { reasons += "Behaviour solver added: ${it.title} — a short daily protocol alongside lessons." }
        }
        reasons += "Sized to about $dailyMinutes minutes a day, in short successful sessions."
        return reasons.distinct()
    }

    private fun agePhrase(answers: QuizAnswers, band: AgeBandV2): String = when {
        answers.ageWeeks != null && answers.ageWeeks < 52 -> "${answers.ageWeeks} weeks old"
        answers.ageWeeks != null -> "${answers.ageWeeks / 52} years old"
        answers.ageGroup.isNotBlank() -> "in the ${answers.ageGroup.trim()} stage"
        else -> when (band) {
            AgeBandV2.PUPPY -> "still a puppy"
            AgeBandV2.YOUNG -> "young and learning fast"
            AgeBandV2.SENIOR -> "a senior"
            else -> "ready to learn"
        }
    }

    fun dailyMinutesFor(answers: QuizAnswers, band: AgeBandV2 = ageBandOf(answers)): Int {
        if (answers.minutesPerDay > 0) return answers.minutesPerDay.coerceIn(3, 60)
        return when (band) {
            AgeBandV2.PUPPY, AgeBandV2.SENIOR -> 10
            AgeBandV2.YOUNG, AgeBandV2.ADULT -> 15
            AgeBandV2.UNKNOWN -> 10
        }
    }

    /** 7-day starter week: lessons in curriculum order, solver/command rotated in, day 7 light. */
    fun buildWeekPlan(
        programmeId: String, solverIds: List<String>, commandIds: List<String>,
        dailyMinutes: Int, pack: ContentPack
    ): List<PlanDayV2> {
        val programme = pack.programme(programmeId)
        val lessons = if (programme == null) emptyList() else {
            val listed = safeListV2(programme.lessonIds).mapNotNull { pack.lesson(it) }
            listed.ifEmpty {
                safeListV2(pack.lessons).filter { it.programmeId == programme.id }.sortedBy { it.day }
            }
        }
        val focuses = listOf(
            "Learn the game", "Build the habit", "Add a little challenge",
            "Practise somewhere new", "Proof it gently", "Mix and play", "Light review & celebrate"
        )
        return (0..6).map { offset ->
            val lesson = lessons.getOrNull(offset)
            PlanDayV2(
                dayOffset = offset,
                focus = lesson?.title?.ifBlank { focuses[offset] } ?: focuses[offset],
                lessonId = lesson?.id ?: "",
                solverId = if (solverIds.isEmpty()) "" else solverIds[offset % solverIds.size],
                commandId = if (commandIds.isEmpty()) "" else commandIds[offset % commandIds.size],
                minutes = if (offset == 6) maxOf(3, dailyMinutes / 2) else dailyMinutes
            )
        }
    }

    // -------------------------------------------------------------- edit plan

    /** Swap the programme, keeping solvers/commands/minutes; rebuilds the week when [pack] is given. */
    fun swapProgramme(rec: PlanRecommendation, newProgrammeId: String, pack: ContentPack? = null): PlanRecommendation {
        if (newProgrammeId.isBlank() || newProgrammeId == rec.programmeId) return rec
        val title = pack?.programme(newProgrammeId)?.title?.ifBlank { newProgrammeId } ?: newProgrammeId
        return rec.copy(
            programmeId = newProgrammeId,
            reasons = listOf("You switched to $title — solvers, commands and daily minutes carried over.") + rec.reasons,
            weekPlan = if (pack != null) buildWeekPlan(newProgrammeId, rec.solverIds, rec.commandIds, rec.dailyMinutes, pack)
                       else rec.weekPlan.map { it.copy(lessonId = "") }
        )
    }

    /** Adjust the daily budget (clamped 3–60) and rescale the week plan. */
    fun adjustMinutes(rec: PlanRecommendation, minutes: Int): PlanRecommendation {
        val clamped = minutes.coerceIn(3, 60)
        if (clamped == rec.dailyMinutes) return rec
        return rec.copy(
            dailyMinutes = clamped,
            reasons = listOf("Daily target set to $clamped minutes — shorter and finished beats longer and skipped.") + rec.reasons,
            weekPlan = rec.weekPlan.map { day ->
                day.copy(minutes = if (day.dayOffset == 6) maxOf(3, clamped / 2) else clamped)
            }
        )
    }

    /** Combined edit helper for the coordinator's edit-plan screen. */
    fun editPlan(
        rec: PlanRecommendation, programmeId: String? = null,
        minutes: Int? = null, pack: ContentPack? = null
    ): PlanRecommendation {
        var out = rec
        if (programmeId != null) out = swapProgramme(out, programmeId, pack)
        if (minutes != null) out = adjustMinutes(out, minutes)
        return out
    }

    /** Apply a recommendation onto a stored profile. */
    fun applyToDog(dog: DogProfile, rec: PlanRecommendation): DogProfile =
        dog.copy(programmeId = rec.programmeId, minutesPerDay = rec.dailyMinutes)

    // -------------------------------------------------------------- helpers

    internal fun findBreed(breedName: String, pack: ContentPack): Breed? {
        val wanted = normV2(breedName)
        if (wanted.isBlank()) return null
        val breeds = safeListV2(pack.breeds)
        return breeds.firstOrNull { normV2(it.name) == wanted || normV2(it.id.replace('-', ' ')) == wanted }
            ?: breeds.firstOrNull { wanted.contains(normV2(it.name)) || normV2(it.name).contains(wanted) }
    }

    private fun expand(text: String): Set<String> {
        val tokens = tokensOf(text).toMutableSet()
        tokens.toList().forEach { token -> synonyms[token]?.let { tokens.addAll(it) } }
        return tokens
    }

    private fun tokensOf(text: String): Set<String> =
        normV2(text).split(' ').filter { it.length > 2 }
            .map { if (it.length > 3 && it.endsWith('s')) it.dropLast(1) else it } // light stemming: walks→walk
            .toSet()
}

// ------------------------------------------------------------------ adaptive difficulty

data class AdaptiveDifficulty(
    /** -1 easier, 0 hold, +1 step up. */
    val levelDelta: Int = 0,
    val repsMultiplier: Double = 1.0,
    val minutesMultiplier: Double = 1.0,
    val label: String = "Hold steady",
    val reason: String = "Not enough feedback yet — keep sessions as they are.",
    val sampleSize: Int = 0
)

data class AdjustedSession(val reps: Int, val minutes: Int)

object AdaptiveV2 {

    /**
     * Reads recent session feedback ("Too hard" / "Just right" / "Too easy",
     * oldest → newest; only the last 5 count, newest weighted most) and decides
     * whether the next sessions step up, hold, or ease off. Premium feature #6.
     */
    fun adaptiveDifficulty(feedbackHistory: List<String>): AdaptiveDifficulty {
        val recent = feedbackHistory.map { normV2(it) }.filter { it.isNotBlank() }.takeLast(5)
        if (recent.isEmpty()) return AdaptiveDifficulty()
        var hard = 0.0; var easy = 0.0; var right = 0.0
        recent.forEachIndexed { index, feedback ->
            val weight = 1.0 + index * 0.5 // newest counts most
            when {
                feedback.contains("hard") || feedback.contains("struggl") || feedback.contains("frustrat") -> hard += weight
                feedback.contains("easy") || feedback.contains("bored") || feedback.contains("master") -> easy += weight
                else -> right += weight
            }
        }
        return when {
            hard >= 2.0 && hard > easy + right ->
                AdaptiveDifficulty(-1, 0.7, 0.85, "Ease off",
                    "Recent sessions felt too hard — fewer reps, shorter sessions, end on a win.", recent.size)
            easy >= 2.0 && easy > hard && hard == 0.0 ->
                AdaptiveDifficulty(1, 1.25, 1.15, "Step up",
                    "Recent sessions felt easy — add reps and a little more challenge.", recent.size)
            hard > 0.0 && easy > 0.0 ->
                AdaptiveDifficulty(0, 1.0, 1.0, "Hold steady",
                    "Mixed feedback — hold the level until it feels consistently right.", recent.size)
            else ->
                AdaptiveDifficulty(0, 1.0, 1.0, "Hold steady",
                    "Sessions are landing just right — keep building at this level.", recent.size)
        }
    }

    /** Overload for DogProgress.feedback (lessonId → feedback); order is insertion order. */
    fun adaptiveDifficulty(feedbackByLesson: Map<String, String>): AdaptiveDifficulty =
        adaptiveDifficulty(feedbackByLesson.values.toList())

    fun applyAdaptive(baseReps: Int, baseMinutes: Int, adjustment: AdaptiveDifficulty): AdjustedSession =
        AdjustedSession(
            reps = maxOf(1, (baseReps * adjustment.repsMultiplier).roundToInt()),
            minutes = maxOf(2, (baseMinutes * adjustment.minutesMultiplier).roundToInt())
        )
}

// ------------------------------------------------------------------ streak freeze

/**
 * Freeze inventory, kept outside DogProgress (no v1 field) until the coordinator
 * adds persistence. Earn 1 per 7-day streak milestone, hold at most 2.
 */
data class StreakFreezeState(
    val available: Int = 0,
    val usedEpochDays: Set<Long> = emptySet(),
    val lastEarnedStreak: Int = 0
)

data class StreakFreezeResult(
    val progress: DogProgress,
    val state: StreakFreezeState,
    val applied: Boolean,
    val message: String
)

object StreakFreezeV2 {
    const val MAX_HELD = 2
    const val EARN_EVERY = 7

    /** Award freezes for streak milestones not yet rewarded. Call after awardSession. */
    fun updateEarnings(progress: DogProgress, state: StreakFreezeState): StreakFreezeState {
        val milestones = progress.streak / EARN_EVERY
        val alreadyRewarded = state.lastEarnedStreak / EARN_EVERY
        val earned = (milestones - alreadyRewarded).coerceAtLeast(0)
        if (earned == 0) return state
        return state.copy(
            available = minOf(MAX_HELD, state.available + earned),
            lastEarnedStreak = maxOf(state.lastEarnedStreak, progress.streak)
        )
    }

    /** True when exactly yesterday was missed and a freeze can save the streak. */
    fun freezeAvailable(progress: DogProgress, state: StreakFreezeState, today: Long): Boolean =
        state.available > 0 && progress.streak > 0 && progress.lastActiveEpochDay == today - 2

    /** True when the streak is alive but today has no activity yet (nudge, don't freeze). */
    fun streakAtRisk(progress: DogProgress, today: Long): Boolean =
        progress.streak > 0 && progress.lastActiveEpochDay == today - 1

    /**
     * Spend one freeze to cover yesterday: lastActive moves to yesterday so the
     * next real activity continues the streak via Logic.updatedStreak.
     * No-op (applied=false) when not eligible — a freeze never resurrects a
     * streak missed by more than one day.
     */
    fun applyStreakFreeze(progress: DogProgress, state: StreakFreezeState, today: Long): StreakFreezeResult {
        if (!freezeAvailable(progress, state, today)) {
            return StreakFreezeResult(progress, state, false,
                if (state.available <= 0) "No streak freeze available."
                else "Nothing to freeze — the streak is safe or already ended.")
        }
        return StreakFreezeResult(
            progress = progress.copy(lastActiveEpochDay = today - 1),
            state = state.copy(
                available = state.available - 1,
                usedEpochDays = state.usedEpochDays + (today - 1)
            ),
            applied = true,
            message = "Freeze used — your ${progress.streak}-day streak is safe. Train today to keep it going."
        )
    }
}

// ------------------------------------------------------------------ Today variance

enum class TodayCardKind { STREAK, NEXT_LESSON, INSIGHT, SOLVER_NUDGE, BREED_TIP, EXAM, WALK_GOAL, TOMORROW_HOOK }

data class TodayCardV2(
    val id: String,
    val kind: TodayCardKind,
    val title: String,
    val body: String,
    val actionLabel: String = "",
    val refId: String = "",
    val priority: Int = 0
)

object TodayV2 {

    /**
     * Ordered, rotating Today cards (feature #4): streak state, next lesson,
     * insight by day-of-year, solver nudge, breed tip, exam prompt, walk goal
     * by breed energy/age, and a tomorrow hook. Deterministic per date+dog so
     * the screen is stable within a day and different tomorrow.
     */
    fun buildTodayCards(
        epochDay: Long,
        dog: DogProfile,
        progress: DogProgress,
        pack: ContentPack,
        freezeState: StreakFreezeState = StreakFreezeState()
    ): List<TodayCardV2> {
        val name = dog.name.trim().ifBlank { "your dog" }
        val cards = mutableListOf<TodayCardV2>()
        val dayOfYear = LocalDate.ofEpochDay(epochDay).dayOfYear
        val breed = PlanV2.findBreed(dog.breed, pack)

        // Streak state — most urgent first.
        when {
            StreakFreezeV2.freezeAvailable(progress, freezeState, epochDay) -> cards += TodayCardV2(
                "streak-freeze", TodayCardKind.STREAK, "Save your ${progress.streak}-day streak",
                "Yesterday slipped by. Use a streak freeze, then train today to keep it alive.",
                "Use freeze", priority = 100)
            StreakFreezeV2.streakAtRisk(progress, epochDay) -> cards += TodayCardV2(
                "streak-risk", TodayCardKind.STREAK, "${progress.streak}-day streak on the line",
                "One short session with $name today keeps it going.", "Train now", priority = 95)
            progress.lastActiveEpochDay == epochDay && progress.streak > 0 -> cards += TodayCardV2(
                "streak-done", TodayCardKind.STREAK, "${progress.streak}-day streak — done for today",
                "Nice work with $name. Anything extra today is bonus bonding.", priority = 40)
            progress.streak == 0 -> cards += TodayCardV2(
                "streak-start", TodayCardKind.STREAK, "Start a streak with $name",
                "Two minutes counts. Day 1 is the hardest and the most important.",
                "Start day 1", priority = 90)
            else -> cards += TodayCardV2(
                "streak-restart", TodayCardKind.STREAK, "Fresh start for $name",
                "Streaks restart; skills don't disappear. Pick up where you left off.",
                "Train now", priority = 85)
        }

        // Next lesson + tomorrow hook.
        val next = Logic.nextLesson(pack, dog, progress)
        if (next != null) {
            cards += TodayCardV2(
                "next-lesson", TodayCardKind.NEXT_LESSON, next.title.ifBlank { "Next lesson" },
                "About ${maxOf(1, next.minutes)} minutes with $name. Short, successful, end while it's fun.",
                "Start lesson", refId = next.id, priority = 80)
            val programme = pack.programme(dog.programmeId)
            val programmeLessons = if (programme == null) emptyList() else {
                val listed = safeListV2(programme.lessonIds).mapNotNull { pack.lesson(it) }
                listed.ifEmpty { safeListV2(pack.lessons).filter { it.programmeId == programme.id }.sortedBy { it.day } }
            }
            val afterNext = programmeLessons.dropWhile { it.id != next.id }.drop(1)
                .firstOrNull { it.id !in progress.completedLessons }
            cards += TodayCardV2(
                "tomorrow-hook", TodayCardKind.TOMORROW_HOOK, "Tomorrow with $name",
                if (afterNext != null) "Next up: ${afterNext.title.ifBlank { "the following lesson" }}. Finish today and it's unlocked in your plan."
                else "Finish this programme and a new challenge opens for $name.",
                refId = afterNext?.id ?: "", priority = 20)
        } else {
            cards += TodayCardV2(
                "tomorrow-hook", TodayCardKind.TOMORROW_HOOK, "Programme complete",
                "$name finished this programme. Pick the next challenge together — tricks, recall or calm walks.",
                "Browse programmes", priority = 30)
        }

        // Insight by day-of-year (stable all day, rotates through the pack).
        val insights = safeListV2(pack.insights).filter { it.isNotBlank() }
        val insight = if (insights.isEmpty())
            "Short, successful sessions build $name's focus. End while it is still fun."
        else insights[(dayOfYear - 1) % insights.size].replace("Milo", name)
        cards += TodayCardV2("insight", TodayCardKind.INSIGHT, "Today's insight", insight, priority = 60)

        // Solver nudge: issue-matching incomplete solver first.
        solverNudge(dog, progress, pack)?.let { (solver, nextDay) ->
            cards += TodayCardV2(
                "solver-${solver.id}", TodayCardKind.SOLVER_NUDGE, solver.title.ifBlank { "Behaviour solver" },
                "Day $nextDay of ${safeListV2(solver.protocol).size} for $name — small reps, big change.",
                "Continue solver", refId = solver.id, priority = 70)
        }

        // Breed tip, rotating by date through the breed's trait fields.
        breed?.let { b ->
            val tips = listOfNotNull(
                b.care.takeIf { it.isNotBlank() },
                b.temperament.takeIf { it.isNotBlank() }?.let { "${b.name} temperament: $it. Train the dog in front of you." },
                if (b.energy >= 4) "${b.name}s run on high energy (${b.energy}/5) — a tired dog learns faster. Exercise before training."
                else if (b.energy in 1..2) "${b.name}s are lower-energy (${b.energy}/5) — keep sessions short and reward generously."
                else null,
                if (b.barking >= 4) "${b.name}s are vocal (${b.barking}/5) — reward quiet moments before barking starts."
                else null,
                if (b.grooming >= 4) "Grooming is a ${b.grooming}/5 job for a ${b.name} — pair brush time with treats so it stays easy."
                else null
            )
            if (tips.isNotEmpty()) {
                cards += TodayCardV2(
                    "breed-tip", TodayCardKind.BREED_TIP, "${b.name} tip",
                    tips[Math.floorMod(epochDay, tips.size.toLong()).toInt()].replace("Milo", name),
                    "Breed guide", refId = b.id, priority = 50)
            }
        }

        // Exam prompt (rotates; celebrates a pass instead of nagging).
        val questionCount = safeListV2(pack.examQuestions).size
        if (questionCount > 0) {
            cards += if (progress.examPassed || progress.examBest >= 80) TodayCardV2(
                "exam", TodayCardKind.EXAM, "Exam passed — ${progress.examBest}%",
                "Retake any time to chase a perfect score, or try the next programme's exam.",
                "Retake exam", priority = 25)
            else TodayCardV2(
                "exam", TodayCardKind.EXAM, "Test what $name knows",
                "$questionCount questions. ${if (progress.examBest > 0) "Best so far: ${progress.examBest}% — beat it." else "No pressure, just a checkpoint."}",
                "Start exam", priority = 45)
        }

        // Walk goal by breed energy and age.
        val walkMinutes = walkGoalMinutes(dog, breed)
        cards += TodayCardV2(
            "walk-goal", TodayCardKind.WALK_GOAL, "Walk goal: $walkMinutes min",
            walkGoalReason(name, dog, breed, walkMinutes),
            "Start walk", priority = 55)

        return cards.sortedWith(compareByDescending<TodayCardV2> { it.priority }.thenBy { it.id })
    }

    private fun solverNudge(dog: DogProfile, progress: DogProgress, pack: ContentPack): Pair<Solver, Int>? {
        val solvers = safeListV2(pack.solvers).filter { safeListV2(it.protocol).isNotEmpty() }
        if (solvers.isEmpty()) return null
        val issueTokens = dog.issues.flatMap { normV2(it).split(' ') }.filter { it.length > 2 }.toSet()
        val ranked = solvers.sortedWith(
            compareByDescending<Solver> { solver ->
                val hay = normV2("${solver.id.replace('-', ' ')} ${solver.title}")
                issueTokens.count { hay.contains(it) }
            }.thenBy { it.title.lowercase() }.thenBy { it.id }
        )
        for (solver in ranked) {
            val done = progress.solverDays[solver.id] ?: emptySet()
            val nextDay = safeListV2(solver.protocol).map { it.day }.sorted().firstOrNull { it !in done }
            if (nextDay != null) return solver to nextDay
        }
        return null
    }

    /**
     * Daily walk minutes from breed energy (default 3/5) and age band.
     * Puppies are capped (growing joints), seniors eased, high-energy adults
     * get the long walk they need before they can settle.
     */
    fun walkGoalMinutes(dog: DogProfile, breed: Breed?): Int {
        val energy = (breed?.energy ?: 3).coerceIn(1, 5)
        val band = ageBandOf(QuizAnswers(ageGroup = dog.ageGroup))
        val base = when (energy) { 1 -> 20; 2 -> 30; 3 -> 45; 4 -> 60; else -> 75 }
        return when (band) {
            AgeBandV2.PUPPY -> minOf(base, 25)
            AgeBandV2.YOUNG -> (base * 0.85).roundToInt()
            AgeBandV2.SENIOR -> (base * 0.7).roundToInt()
            else -> base
        }.coerceIn(10, 90)
    }

    private fun walkGoalReason(name: String, dog: DogProfile, breed: Breed?, minutes: Int): String {
        val band = ageBandOf(QuizAnswers(ageGroup = dog.ageGroup))
        return when {
            band == AgeBandV2.PUPPY -> "Short and frequent beats one long march for a puppy like $name — sniffing counts as exercise."
            band == AgeBandV2.SENIOR -> "Gentle and steady for $name. Let sniffing set the pace; $minutes minutes is plenty."
            breed != null && breed.energy >= 4 -> "A ${breed.name} with energy ${breed.energy}/5 needs the full $minutes to settle well at home."
            breed != null -> "Matched to a ${breed.name}'s energy (${breed.energy}/5). Split it into two walks if that suits your day."
            else -> "About $minutes minutes total for $name today — split it into two walks if that suits your day."
        }
    }
}

// Shared v2 guards (Gson can leave nulls in non-null Kotlin fields).
internal fun normV2(s: String?): String =
    (s ?: "").lowercase().replace('-', ' ').replace('_', ' ').replace('/', ' ')
        .replace(Regex("\\s+"), " ").trim()

internal fun <T> safeListV2(v: List<T>?): List<T> = v ?: emptyList()
