package com.krish.pawcoach.data

import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * PawCoach v2 personalisation logic (Lane B). Pure Kotlin/JVM, no Android imports.
 *
 * This is the explainable, deterministic stand-in for Woofz's server-side plan rules
 * (V2-PRODUCT-PLAN.md feature #1) until Krish's plan-rules export / example
 * profile→plan pairs land. On the integrated pack it is a curated rule table
 * over the real GoDog course path with Woofz solvers/commands attached (see
 * PlanV2); other packs fall back to whole-token scoring. Every recommendation
 * carries human-readable `reasons` ("Because you said …") so the quiz visibly
 * changes the plan — the v1 "personalisation theatre" complaint.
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
    /** Raw programme scores, best first — for "why not X?" UI / debugging. Quarantined programmes excluded. */
    val programmeScores: Map<String, Int> = emptyMap(),
    /** Next queued course after the target [programmeId] ("" when none / unknown pack). */
    val nextProgrammeId: String = "",
    /**
     * Real lessons attached for a picked issue when no solver covers it
     * (e.g. jumping -> "Don't jump") or alongside a solver. Never lessons
     * already inside [programmeId], never bucket-programme lessons.
     */
    val supportLessonIds: List<String> = emptyList(),
    /**
     * P0 path integrity: [programmeId] is the owner's target course.
     * [queuedProgrammeIds] is the full ordered plan queue actually served
     * (foundations first, then the target, then the remaining reviewed
     * path), and [foundationProgrammeIds] are the prerequisites inserted
     * in front of the target so foundations are never skipped silently.
     * Empty for non-path packs, where the queue is just the programme.
     */
    val queuedProgrammeIds: List<String> = emptyList(),
    val foundationProgrammeIds: List<String> = emptyList()
) {
    /** Explicit alias: the problem/tricks course the owner asked for. */
    val targetProgrammeId: String get() = programmeId
}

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

    // ---------------------------------------------------------- real-pack path
    //
    // Grounded in the integrated core-pack (verified 2026-12-27): the GoDog
    // guided video path, in pack order, is Essential (Good Dog/Emotions/
    // Trust/Targeting) -> Basic (Name/Sit/Down/Stay/No/Paw) -> Puppy
    // (Feeding/Toilet/Collar/Come on Leash) -> Behavior (Come/Heel/Sit &
    // Stay/Don't jump/Self-control/Stop barking/Down 2) -> Behavior 2
    // (Don't Bite/Stop Chewing/Dog Meeting/Leave it/Muzzle) ->
    // Socialization (Learning to be alone/Grooming/Stop Leash Pulling) ->
    // Safety (Road crossing/Walk without a leash) -> Circus -> Circus 2.
    // Woofz supplies the solvers/commands attached alongside. Rules below
    // only fire when the named course actually exists and is eligible in
    // the pack; any other pack falls through to explainable token scoring.

    private const val GD_ESSENTIAL = "gd-prog-essential"
    private const val GD_BASIC = "gd-prog-basic"
    private const val GD_PUPPY = "gd-prog-puppy"
    private const val GD_BEHAVIOR = "gd-prog-behavior"
    private const val GD_BEHAVIOR_2 = "gd-prog-behavior-2"
    private const val GD_SOCIALIZATION = "gd-prog-socialization"
    private const val GD_SAFETY = "gd-prog-safety"
    private const val GD_GAMES = "gd-prog-games"
    private const val GD_GAMES_2 = "gd-prog-games-2"

    private val gdPathOrder = listOf(
        GD_ESSENTIAL, GD_BASIC, GD_PUPPY, GD_BEHAVIOR, GD_BEHAVIOR_2,
        GD_SOCIALIZATION, GD_SAFETY, GD_GAMES, GD_GAMES_2
    )

    /** Orphan buckets holding 764 parentless Woofz lessons — library, never a plan. */
    private val bucketProgrammeIds = setOf("wz-prog-orphan-training", "wz-prog-orphan-plan")
    private val bucketTitles = setOf("more training lessons", "personal plan lessons")

    /** A course an owner can be started on: real lessons, not empty, not a bucket. */
    fun isEligibleProgramme(programme: Programme, pack: ContentPack): Boolean {
        if (programme.id in bucketProgrammeIds) return false
        if (normTitle(programme.title) in bucketTitles) return false
        // Woofz personal-plan nodes (Welcome, plan steps) are fragments of a
        // server-built plan, never a starting course an owner can choose.
        if (normTitle(programme.category) == "personal plan") return false
        val count = programmeLessons(programme, pack).size
        return count in 1..60
    }

    fun programmeLessons(programme: Programme, pack: ContentPack): List<Lesson> {
        val listed = safeListV2(programme.lessonIds).mapNotNull { pack.lesson(it) }
        if (listed.isNotEmpty()) return listed
        return safeListV2(pack.lessons).filter { it.programmeId == programme.id }.sortedBy { it.day }
    }

    /** Display title with converter duplication collapsed ("Puppy Course Course" -> "Puppy Course"). */
    fun displayTitle(title: String): String {
        val words = title.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val out = mutableListOf<String>()
        for (word in words) {
            if (out.lastOrNull()?.lowercase() != word.lowercase()) out += word
        }
        return out.joinToString(" ")
    }

    private enum class IssueKind { BARKING, PULLING, JUMPING, CHEWING, TOILET, SEPARATION, BITING, OTHER }
    private enum class GoalKind { BASICS, MANNERS, RECALL, TRICKS, CALM_WALKS, LESS_BARKING, OTHER }

    /** Whole-token classification: "Welcome" can never classify as recall/come. */
    private fun issueKindOf(label: String): IssueKind? {
        val tokens = tokensOf(label)
        return when {
            tokens.any { it in setOf("none", "smooth", "sailing") } -> null
            tokens.any { it in setOf("biting", "bite", "nipping", "nip", "mouthing") } -> IssueKind.BITING
            tokens.any { it in setOf("toilet", "potty", "soiling") } -> IssueKind.TOILET
            tokens.any { it in setOf("separation", "alone", "anxious", "anxiety") } -> IssueKind.SEPARATION
            tokens.any { it in setOf("pulling", "pull") } -> IssueKind.PULLING
            tokens.any { it in setOf("jumping", "jump") } -> IssueKind.JUMPING
            tokens.any { it in setOf("chewing", "chew") } -> IssueKind.CHEWING
            tokens.any { it in setOf("barking", "bark") } -> IssueKind.BARKING
            else -> IssueKind.OTHER
        }
    }

    private fun goalKindOf(label: String): GoalKind {
        val tokens = tokensOf(label)
        return when {
            "barking" in tokens || "bark" in tokens -> GoalKind.LESS_BARKING
            tokens.any { it in setOf("recall", "come") } -> GoalKind.RECALL
            tokens.any { it in setOf("trick", "bonding", "fun") } -> GoalKind.TRICKS
            tokens.any { it in setOf("manner", "polite", "greeting") } -> GoalKind.MANNERS
            tokens.any { it in setOf("walk", "lead", "leash", "heel") } -> GoalKind.CALM_WALKS
            tokens.any { it in setOf("basic", "foundation", "puppy") } -> GoalKind.BASICS
            else -> GoalKind.OTHER
        }
    }

    private data class CuratedChoice(val programmeId: String, val rule: String)

    /**
     * First-match rule table picking the owner's *target* course (see file
     * header path). Problem-first entry is allowed, but the target is
     * never served before its queued foundations ([CurriculumPath]);
     * urgent help tonight is carried by the attached solver. Tricks are
     * only ever a target when no basics/behaviour/toilet need outranks
     * them, at every age (senior included), and even then Essential +
     * Basic are queued in front of Circus. Never a puppy target.
     */
    private fun curatedChoice(
        answers: QuizAnswers, band: AgeBandV2,
        goals: Set<GoalKind>, issues: Set<IssueKind>, pack: ContentPack
    ): CuratedChoice? {
        fun choice(id: String, rule: String): CuratedChoice? {
            val programme = pack.programme(id) ?: return null
            return if (isEligibleProgramme(programme, pack)) CuratedChoice(id, rule) else null
        }
        val basics = GoalKind.BASICS in goals || GoalKind.MANNERS in goals
        val experienced = normV2(answers.experience).let {
            it.contains("experienced") || it.contains("advanced")
        }
        return when (band) {
            AgeBandV2.PUPPY -> when {
                IssueKind.TOILET in issues || GoalKind.BASICS in goals ->
                    choice(GD_PUPPY, "puppy-basics")
                else -> choice(GD_ESSENTIAL, "puppy-foundation")
            }
            AgeBandV2.SENIOR -> when {
                // Same priority as adults: a senior with tricks + pulling /
                // separation / recall / toilet gets help for that first,
                // never Circus (P0 senior+Tricks fix).
                !basics && (IssueKind.BITING in issues || IssueKind.CHEWING in issues) ->
                    choice(GD_BEHAVIOR_2, "behaviour-2")
                !basics && (IssueKind.BARKING in issues || IssueKind.JUMPING in issues ||
                    GoalKind.LESS_BARKING in goals) -> choice(GD_BEHAVIOR, "behaviour")
                !basics && GoalKind.RECALL in goals -> choice(GD_BEHAVIOR, "recall")
                !basics && (IssueKind.PULLING in issues || IssueKind.SEPARATION in issues ||
                    GoalKind.CALM_WALKS in goals) -> choice(GD_SOCIALIZATION, "walks-alone")
                basics -> choice(GD_BASIC, "basics")
                IssueKind.TOILET in issues -> choice(GD_BASIC, "toilet-basics")
                GoalKind.TRICKS in goals -> choice(GD_GAMES, "tricks")
                else -> choice(GD_ESSENTIAL, "senior-gentle")
            }
            else -> when {
                !basics && (IssueKind.BITING in issues || IssueKind.CHEWING in issues) ->
                    choice(GD_BEHAVIOR_2, "behaviour-2")
                !basics && (IssueKind.BARKING in issues || IssueKind.JUMPING in issues ||
                    GoalKind.LESS_BARKING in goals) -> choice(GD_BEHAVIOR, "behaviour")
                !basics && GoalKind.RECALL in goals -> choice(GD_BEHAVIOR, "recall")
                !basics && (IssueKind.PULLING in issues || IssueKind.SEPARATION in issues ||
                    GoalKind.CALM_WALKS in goals) -> choice(GD_SOCIALIZATION, "walks-alone")
                basics -> choice(GD_BASIC, "basics")
                // Toilet outranks tricks at every age: foundations target,
                // toilet solver tonight, tricks stay queued after basics.
                IssueKind.TOILET in issues -> choice(GD_BASIC, "toilet-basics")
                GoalKind.TRICKS in goals ->
                    if (experienced) choice(GD_GAMES_2, "tricks-advanced")
                    else choice(GD_GAMES, "tricks")
                answers.esa -> choice(GD_BEHAVIOR, "esa")
                answers.shelter -> choice(GD_ESSENTIAL, "shelter")
                band == AgeBandV2.YOUNG -> choice(GD_ESSENTIAL, "young-foundation")
                else -> choice(GD_BASIC, "adult-default")
            }
        }
    }

    /** Canonical reviewed-order successor (CurriculumPath), pack-checked. */
    private fun nextProgrammeId(programmeId: String, band: AgeBandV2, pack: ContentPack): String {
        val next = CurriculumPath.nextCourseId(programmeId, band) ?: return ""
        val programme = pack.programme(next) ?: return ""
        return if (isEligibleProgramme(programme, pack)) next else ""
    }

    /**
     * Ordered plan queue for a target, restricted to courses that actually
     * exist and are eligible in this pack. Non-path targets queue alone.
     */
    private fun queuedFor(
        programmeId: String, band: AgeBandV2, pack: ContentPack
    ): Pair<List<String>, List<String>> {
        if (!CurriculumPath.isPathCourse(programmeId)) {
            return listOf(programmeId).filter { it.isNotBlank() } to emptyList()
        }
        fun usable(id: String): Boolean =
            pack.programme(id)?.let { isEligibleProgramme(it, pack) } == true
        val queue = CurriculumPath.queueForAnchor(programmeId, band).filter { usable(it) }
        val foundations = CurriculumPath.foundationIdsFor(programmeId, band)
            .filter { it in queue }
        return queue to foundations
    }

    /** Next queued course after the target (gap-fill aware), pack-checked. */
    private fun nextQueuedId(queue: List<String>, programmeId: String): String {
        val index = queue.indexOf(programmeId)
        return if (index >= 0) queue.getOrNull(index + 1) ?: "" else ""
    }

    /**
     * Deterministic, explainable recommendation. On the real pack the
     * curated GoDog-path rules above decide the starting course; on any
     * other pack, whole-token scoring over eligible programmes decides
     * (empty and bucket programmes are quarantined either way, and
     * placeholder-heavy programmes are penalised). Same answers, same plan.
     */
    fun recommendPlan(answers: QuizAnswers, pack: ContentPack): PlanRecommendation {
        val band = ageBandOf(answers)
        val breed = findBreed(answers.breed, pack)
        val signals = buildSignals(answers, band, breed)
        val dailyMinutes = dailyMinutesFor(answers, band)
        val goalKinds = answers.goals.filter { it.isNotBlank() }.map { goalKindOf(it) }.toSet()
        val issueKindsInOrder = answers.issues.mapNotNull { issueKindOf(it) }
        val issueKinds = issueKindsInOrder.toSet()

        val eligible = safeListV2(pack.programmes).filter { isEligibleProgramme(it, pack) }
        val contributions = eligible.associate { p ->
            p.id to signals.mapNotNull { signal ->
                val pts = scoreText(signal, p.title, p.category, p.outcomes.joinToString(" "), p.description + " " + p.level)
                if (pts > 0) signal to pts else null
            }
        }
        val scores = eligible.associate { p ->
            var total = contributions[p.id].orEmpty().sumOf { it.second }
            total += ageProgrammeBonus(band, p)
            total += contextProgrammeBonus(answers, breed, p)
            if (placeholderRatio(p, pack) > 0.5) total -= 30
            if (!p.premium) total += 1 // free-first tie nudge, never decisive alone
            p.id to total
        }
        val ranked = eligible.sortedWith(
            compareByDescending<Programme> { scores[it.id] ?: 0 }
                .thenBy { gdPathOrder.indexOf(it.id).let { i -> if (i < 0) 100 else i } }
                .thenBy { it.premium }.thenBy { it.title.lowercase() }.thenBy { it.id }
        )

        val curated = curatedChoice(answers, band, goalKinds, issueKinds, pack)
        var winner = curated?.let { pack.programme(it.programmeId) } ?: ranked.firstOrNull()
        // An adult/senior is never targeted at the parallel Puppy track,
        // however the scored fallback ranked it.
        if (band != AgeBandV2.PUPPY && winner?.id == GD_PUPPY) {
            winner = pack.programme(GD_BASIC)?.takeIf { isEligibleProgramme(it, pack) } ?: winner
        }
        // Empty/quarantined pack: fall back to the v1 canonical choice so the
        // stored id is valid once real content loads.
        val programmeId = winner?.id
            ?: Logic.chooseProgramme(answers.ageGroup, answers.goals, answers.issues, pack)
        // P0: queue foundations in front of the target; next = next queued.
        val (queue, foundations) = queuedFor(programmeId, band, pack)
        val nextId = nextQueuedId(queue, programmeId)
            .ifBlank { nextProgrammeId(programmeId, band, pack) }

        val solverIds = attachedSolvers(answers, band, goalKinds, issueKindsInOrder, signals, pack)
        val supportLessonIds = attachedSupportLessons(issueKindsInOrder, programmeId, pack)
        val commandIds = attachedCommands(answers, band, goalKinds, issueKindsInOrder, signals, pack)
        val reasons = buildReasons(
            answers, band, breed, winner, curated?.rule ?: "scored",
            goalKinds, issueKindsInOrder, dailyMinutes, solverIds, supportLessonIds, nextId, pack,
            queue, foundations
        )

        return PlanRecommendation(
            programmeId = programmeId,
            solverIds = solverIds,
            commandIds = commandIds,
            dailyMinutes = dailyMinutes,
            reasons = reasons,
            weekPlan = buildWeekPlan(programmeId, solverIds, commandIds, dailyMinutes, pack,
                supportLessonIds, nextId, queue),
            programmeScores = ranked.associate { it.id to (scores[it.id] ?: 0) },
            nextProgrammeId = nextId,
            supportLessonIds = supportLessonIds,
            queuedProgrammeIds = queue,
            foundationProgrammeIds = foundations
        )
    }

    /** Share of a programme's lessons whose body is still a labelled placeholder. */
    private fun placeholderRatio(programme: Programme, pack: ContentPack): Double {
        val lessons = programmeLessons(programme, pack)
        if (lessons.isEmpty()) return 1.0
        val placeholder = lessons.count { lesson ->
            safeListV2(lesson.steps).any { it.instruction.contains("PLACEHOLDER") }
        }
        return placeholder.toDouble() / lessons.size
    }

    // ---------------------------------------------------------- attachments
    //
    // Solver titles verified in the real pack. Jumping has no solver, and
    // adult biting/toilet must not be handed puppy-framed solvers — those
    // attach real support lessons instead. Every id returned is checked to
    // exist in the pack it was picked from.

    private fun solverTitlesFor(kind: IssueKind, band: AgeBandV2): List<String> = when (kind) {
        IssueKind.BARKING -> listOf(
            "Doorbell Barking Solution", "Fix Reactive Barking",
            "Stop Territorial Barking", "Bye-Bye, Attention Barking")
        IssueKind.PULLING -> listOf(
            "No More Pulling: Start at Home", "No More Pulling: Take it Outdoors")
        IssueKind.CHEWING -> listOf("Keep Chewing Under Control")
        IssueKind.SEPARATION -> listOf("Separation Anxiety Starter Kit")
        IssueKind.BITING ->
            if (band == AgeBandV2.PUPPY || band == AgeBandV2.YOUNG) listOf("No More Puppy Nips", "Stop Biting & Mouthing")
            else listOf("Stop Biting & Mouthing")
        IssueKind.TOILET ->
            if (band == AgeBandV2.PUPPY || band == AgeBandV2.YOUNG) listOf("Accident-Free Puppy", "Toilet Training, Sorted")
            else listOf("Toilet Training, Sorted")
        IssueKind.JUMPING -> listOf("Stop Jumping Up")
        IssueKind.OTHER -> emptyList()
    }

    private fun attachedSolvers(
        answers: QuizAnswers, band: AgeBandV2, goals: Set<GoalKind>,
        issuesInOrder: List<IssueKind>, signals: List<Signal>, pack: ContentPack
    ): List<String> {
        val solversByTitle = safeListV2(pack.solvers)
            .filter { safeListV2(it.protocol).isNotEmpty() }
            .associateBy { normTitle(it.title) }
        val picked = mutableListOf<String>()
        fun attach(kind: IssueKind) {
            val solver = solverTitlesFor(kind, band)
                .firstNotNullOfOrNull { solversByTitle[normTitle(it)] } ?: return
            if (solver.id !in picked) picked += solver.id
        }
        issuesInOrder.forEach { attach(it) }
        if (GoalKind.LESS_BARKING in goals) attach(IssueKind.BARKING)
        if (picked.isNotEmpty()) return picked.take(3)
        // Pack without the curated solvers (fixtures / future packs): scored
        // fallback, but never invent a solver for jumping alone.
        val scorable = issuesInOrder.filter { it != IssueKind.JUMPING }
        if (scorable.isEmpty() && GoalKind.LESS_BARKING !in goals) return emptyList()
        val puppyOnly = setOf("no more puppy nips", "accident free puppy")
        return rankSolvers(answers, signals, pack)
            .filter { id -> band == AgeBandV2.PUPPY || band == AgeBandV2.YOUNG ||
                normTitle(pack.solver(id)?.title ?: "") !in puppyOnly }
            .take(minOf(3, maxOf(1, scorable.size)))
    }

    private fun supportTitlesFor(kind: IssueKind): List<String> = when (kind) {
        IssueKind.JUMPING -> listOf("Dont jump", "Jumping")
        IssueKind.BITING -> listOf("Dont bite", "Bite Inhibition Training")
        IssueKind.TOILET -> listOf("Toilet", "Potty Training Basics")
        IssueKind.CHEWING -> listOf("Stop Chewing", "Chewing")
        IssueKind.BARKING -> listOf("Stop barking")
        // Heel is the prerequisite lesson, queued before Stop Leash Pulling.
        IssueKind.PULLING -> listOf("Heel", "Stop Leash Pulling")
        IssueKind.SEPARATION -> listOf("Learning to be alone")
        IssueKind.OTHER -> emptyList()
    }

    private fun attachedSupportLessons(
        issuesInOrder: List<IssueKind>, programmeId: String, pack: ContentPack
    ): List<String> {
        val inProgramme = pack.programme(programmeId)
            ?.let { programmeLessons(it, pack).map { lesson -> lesson.id }.toSet() }
            ?: emptySet()
        val picked = mutableListOf<String>()
        for (kind in issuesInOrder) {
            // Pulling attaches both lessons in prerequisite order
            // (Heel first); other issues attach their first real lesson.
            val titles = supportTitlesFor(kind)
            for (title in titles) {
                val lesson = safeListV2(pack.lessons)
                    .filter { normTitle(it.title) == normTitle(title) }
                    .filter { it.programmeId !in bucketProgrammeIds }
                    .sortedBy { if (it.id.startsWith("gd-")) 0 else 1 }
                    .firstOrNull() ?: continue
                if (lesson.id !in inProgramme && lesson.id !in picked) {
                    picked += lesson.id
                    // Alternatives are fallbacks, except pulling's ordered pair.
                    if (kind != IssueKind.PULLING) break
                }
            }
        }
        return picked.take(3)
    }

    private fun commandNamesFor(goals: Set<GoalKind>, issues: List<IssueKind>, band: AgeBandV2): List<String> {
        val names = mutableListOf<String>()
        fun add(vararg values: String) { values.forEach { if (it !in names) names += it } }
        if (GoalKind.RECALL in goals) add("Come", "Level up your recall", "\"Come\" with distractions")
        if (GoalKind.BASICS in goals || band == AgeBandV2.PUPPY) add("Name", "Sit", "Down", "Stay", "Leave it")
        if (GoalKind.MANNERS in goals) add("Sit to Greet Practice", "The \"Four on the Floor\" Game", "Place", "Off")
        if (GoalKind.CALM_WALKS in goals) add("The \"Easy Heel\" Game", "1-2-3 Rhythmic Walking", "Calm at the Front Door")
        if (GoalKind.LESS_BARKING in goals) add("Calm at the Front Door", "Build Strong Focus")
        if (GoalKind.TRICKS in goals) add("High Five", "Spin", "Fetch", "Roll Over")
        for (kind in issues) when (kind) {
            IssueKind.JUMPING -> add("Sit to Greet Practice", "The \"Four on the Floor\" Game", "Off")
            IssueKind.PULLING -> add("The \"Easy Heel\" Game", "1-2-3 Rhythmic Walking")
            IssueKind.BARKING -> add("Calm at the Front Door", "Build Strong Focus")
            IssueKind.TOILET -> add("Pick a potty spot")
            IssueKind.CHEWING, IssueKind.BITING -> add("Leave it", "Drop it")
            IssueKind.SEPARATION -> add("Place", "Stay")
            IssueKind.OTHER -> Unit
        }
        if (names.isEmpty()) add("Sit", "Down", "Stay", "Come")
        return names
    }

    private fun attachedCommands(
        answers: QuizAnswers, band: AgeBandV2, goals: Set<GoalKind>,
        issuesInOrder: List<IssueKind>, signals: List<Signal>, pack: ContentPack
    ): List<String> {
        val known = answers.knownSkills.map { normTitle(it) }.toSet()
        val byName = safeListV2(pack.commands).associateBy { normTitle(it.name) }
        val picked = commandNamesFor(goals, issuesInOrder, band)
            .mapNotNull { byName[normTitle(it)] }
            .filter { normTitle(it.name) !in known }
            .map { it.id }
            .distinct()
        if (picked.isNotEmpty()) return picked.take(5)
        return rankCommands(answers, signals, band, pack)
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

    /** Weighted field match: title 3×, category/outcomes 2×, description 1× (× signal weight ÷ 3). Whole tokens only. */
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
        val tokens = tokensOf("${p.id.replace('-', ' ')} ${p.title} ${p.category} ${p.level}")
        return when (band) {
            AgeBandV2.PUPPY -> when {
                "puppy" in tokens || "foundation" in tokens -> 18
                "advanced" in tokens -> -10
                else -> 0
            }
            AgeBandV2.YOUNG -> if ("foundation" in tokens || "basic" in tokens) 6 else 0
            AgeBandV2.SENIOR -> when {
                tokens.any { it in setOf("calm", "gentle", "trick") } -> 6
                "puppy" in tokens -> -12
                else -> 0
            }
            AgeBandV2.ADULT -> if ("puppy" in tokens) -8 else 0
            AgeBandV2.UNKNOWN -> 0
        }
    }

    private fun contextProgrammeBonus(answers: QuizAnswers, breed: Breed?, p: Programme): Int {
        val tokens = tokensOf("${p.id.replace('-', ' ')} ${p.title} ${p.category} ${p.description}")
        var bonus = 0
        // Breed-linked course is a tie-break only; it must never hijack a
        // puppy into Circus because the breed heuristic said "games".
        if (breed != null && breed.programmeId.isNotBlank() && breed.programmeId == p.id &&
            ageBandOf(answers) != AgeBandV2.PUPPY) bonus += 3
        if (answers.esa && tokens.any { it in setOf("calm", "manner", "public") }) bonus += 8
        if (answers.shelter && tokens.any { it in setOf("settle", "confidence", "foundation") }) bonus += 6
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
            .filter { safeListV2(it.protocol).isNotEmpty() }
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
        rule: String, goals: Set<GoalKind>, issuesInOrder: List<IssueKind>,
        dailyMinutes: Int, solverIds: List<String>, supportLessonIds: List<String>,
        nextId: String, pack: ContentPack,
        queue: List<String> = emptyList(), foundations: List<String> = emptyList()
    ): List<String> {
        val name = answers.dogName.trim().ifBlank { "your dog" }
        val programmeTitle = winner?.let { displayTitle(it.title).ifBlank { it.id } } ?: "a starter programme"
        val firstLessons = winner?.let { programmeLessons(it, pack) }
            ?.take(3)?.joinToString(", ") { displayTitle(it.title) }.orEmpty()
        val reasons = mutableListOf<String>()

        fun courseName(id: String): String =
            CourseGuide.programme(id)?.ownerTitle?.ifBlank { null }
                ?: pack.programme(id)?.let { displayTitle(it.title) } ?: id

        // Age first: it gates the whole path.
        reasons += when (rule) {
            // ADDED (PawCoach): target vs queued-first distinction.
            "puppy-basics" -> "Because $name is ${agePhrase(answers, band)}, $programmeTitle " +
                "is the target track — $firstLessons, with Start here queued first alongside it."
            "puppy-foundation" -> "Because $name is ${agePhrase(answers, band)}, we start with " +
                "$programmeTitle — trust and focus first, harder courses once the basics land."
            "senior-gentle" -> "Because $name is ${agePhrase(answers, band)}, $programmeTitle " +
                "keeps sessions gentle and confidence-building."
            "young-foundation" -> "Because $name is ${agePhrase(answers, band)}, $programmeTitle " +
                "builds focus before adolescent energy peaks."
            "shelter" -> "Because $name is recently adopted, the plan starts with settling and confidence in $programmeTitle."
            "esa" -> "Because you chose the emotional-support path, calm public manners come first in " +
                "$programmeTitle. (Training record only — not a legal certificate.)"
            else -> "Because $name is ${agePhrase(answers, band)}, $programmeTitle is the right-sized start."
        }
        if (answers.shelter && rule != "shelter") reasons +=
            "Because $name is recently adopted, the plan starts with settling and confidence."
        if (answers.esa && rule != "esa") reasons +=
            "Because you chose the emotional-support path, calm public manners come first. (Training record only — not a legal certificate.)"

        // ADDED (PawCoach, P0 path integrity): foundations are queued in
        // front of the target and explained, never skipped silently.
        if (foundations.isNotEmpty()) {
            val foundationNames = foundations.joinToString(" then ") { courseName(it) }
            reasons += "Foundations first, not skipped: $foundationNames " +
                "${if (foundations.size == 1) "is" else "are"} queued before " +
                "${courseName(winner?.id ?: "")}, because the later lessons assume " +
                "the praise marker, treat-hand steering and first commands taught there." +
                if (solverIds.isNotEmpty()) {
                    " The problem solver below still starts tonight, alongside day one."
                } else ""
        } else if (queue.size > 1 && winner != null) {
            reasons += "Your path in order: " +
                queue.take(4).joinToString(" then ") { courseName(it) } +
                if (queue.size > 4) " then the rest of the path in Train." else "."
        }

        // The owner's stated goal, in their words.
        answers.goals.firstOrNull { it.isNotBlank() }?.let { goal ->
            reasons += when {
                rule == "recall" ->
                    "Because you said \"${goal.trim()}\" is a goal, $programmeTitle teaches Come with real distractions."
                rule == "tricks" || rule == "tricks-advanced" ->
                    // ADDED (PawCoach): tricks after basics, never before.
                    "Because you said \"${goal.trim()}\" is a goal, $programmeTitle is your " +
                        "target — queued after Start here and First commands, so tricks " +
                        "build on sit, paw and \"No\" instead of replacing them."
                GoalKind.TRICKS in goals && (rule == "puppy-foundation" || rule == "basics" ||
                    rule == "toilet-basics") ->
                    "Because you said \"${goal.trim()}\" is a goal, tricks are in the path — after foundations, when they build focus instead of chaos."
                else -> "Because you said \"${goal.trim()}\" is a goal, we picked $programmeTitle."
            }
        }

        // Each picked issue: what was attached for it, by name.
        val labelByKind = answers.issues.mapNotNull { label ->
            issueKindOf(label)?.let { it to label.trim().lowercase() }
        }.toMap()
        issuesInOrder.distinct().take(2).forEachIndexed { index, kind ->
            val label = labelByKind[kind] ?: kind.name.lowercase()
            val solver = solverIds.firstNotNullOfOrNull { id ->
                pack.solver(id)?.takeIf { solverTitlesFor(kind, band).any { t -> normTitle(t) == normTitle(it.title) } }
            } ?: if (index == 0) solverIds.firstOrNull()?.let { pack.solver(it) } else null
            val support = supportLessonIds.firstNotNullOfOrNull { id ->
                pack.lesson(id)?.takeIf { lesson ->
                    supportTitlesFor(kind).any { normTitle(it) == normTitle(lesson.title) }
                }
            }
            val inCourse = winner?.let { programmeLessons(it, pack) }
                ?.firstOrNull { lesson -> supportTitlesFor(kind).any { normTitle(it) == normTitle(lesson.title) } }
            reasons += when {
                // ADDED (PawCoach): Heel prerequisite named for pulling.
                kind == IssueKind.PULLING && supportLessonIds.any {
                    normTitle(pack.lesson(it)?.title ?: "") == "heel"
                } -> "Because you picked $label, Heel is queued as the prerequisite " +
                    "before Stop Leash Pulling" +
                    if (solver != null) ", and ${displayTitle(solver.title)} starts tonight alongside foundations."
                    else "."
                solver != null ->
                    "Because you picked $label, ${displayTitle(solver.title)} runs alongside " +
                        "from day one as a short daily protocol — help tonight, while " +
                        "foundations are queued first."
                inCourse != null ->
                    "Because you picked $label, \"${displayTitle(inCourse.title)}\" is inside " +
                        "$programmeTitle, queued after its foundations."
                support != null ->
                    "Because you picked $label, we added the \"${displayTitle(support.title)}\" " +
                        "lesson alongside the queued foundations."
                else ->
                    "Because you picked $label, $programmeTitle tackles it once its foundations are in."
            }
        }

        // Breed/size pacing — only claim traits the pack actually has.
        val size = answers.size.trim().ifBlank { breed?.size ?: "" }
        if (breed != null && breed.size.isNotBlank()) {
            reasons += "Tuned for a ${breed.name}: energy ${breed.energy}/5, trainability " +
                "${breed.trainability}/5 — sessions are paced for that, not a generic dog."
        }
        if (size.equals("Large", true) || size.equals("Giant", true)) {
            reasons += "Because $name will be ${size.lowercase()}, polite greetings and loose-lead " +
                "habits start now, while practice is still easy to manage."
        }

        reasons += when {
            dailyMinutes <= 5 ->
                "Sized to about $dailyMinutes minutes a day — one focus a day, solver practice on alternate days."
            dailyMinutes >= 20 ->
                "Sized to about $dailyMinutes minutes a day — a course lesson plus solver or command practice daily."
            else ->
                "Sized to about $dailyMinutes minutes a day, in short successful sessions."
        }
        pack.programme(nextId)?.let { next ->
            // ADDED (PawCoach): gap-fill courses are named, not dropped.
            val gapFill = CurriculumPath.isPathCourse(nextId) &&
                CurriculumPath.nextCourseId(winner?.id ?: "", band) != nextId &&
                nextId != CurriculumPath.PUPPY
            reasons += "Then: ${courseName(nextId)} — the next course in your queued path " +
                "once $programmeTitle is done" +
                if (gapFill) ", queued so no part of the path is dropped." else "."
        }
        return reasons.distinct().take(8)
    }

    private fun agePhrase(answers: QuizAnswers, band: AgeBandV2): String = when {
        answers.ageWeeks != null && answers.ageWeeks < 52 -> "${answers.ageWeeks} weeks old"
        answers.ageWeeks != null -> "${answers.ageWeeks / 52} years old"
        band == AgeBandV2.PUPPY -> "a puppy (under 6 months)"
        band == AgeBandV2.YOUNG -> "young (6–18 months)"
        band == AgeBandV2.SENIOR -> "a senior (7+ years)"
        band == AgeBandV2.ADULT -> "an adult"
        answers.ageGroup.isNotBlank() -> "in the ${answers.ageGroup.trim()} stage"
        else -> "ready to learn"
    }

    fun dailyMinutesFor(answers: QuizAnswers, band: AgeBandV2 = ageBandOf(answers)): Int {
        if (answers.minutesPerDay > 0) return answers.minutesPerDay.coerceIn(3, 60)
        return when (band) {
            AgeBandV2.PUPPY, AgeBandV2.SENIOR -> 10
            AgeBandV2.YOUNG, AgeBandV2.ADULT -> 15
            AgeBandV2.UNKNOWN -> 10
        }
    }

    /**
     * 7-day starter week. Queued-course lessons fill days in curriculum
     * order — foundations first, then the target course (P0) — with
     * attached solvers and commands rotating alongside from day one
     * (alternate days on a 5-minute budget), so problem help starts
     * tonight without skipping the curriculum. When the queue is shorter
     * than a week, remaining days are honestly filled with the attached
     * support lesson, solver protocol days, command practice, a labelled
     * review, then a labelled preview of the next course — never a blank
     * or invented lesson.
     */
    fun buildWeekPlan(
        programmeId: String, solverIds: List<String>, commandIds: List<String>,
        dailyMinutes: Int, pack: ContentPack,
        supportLessonIds: List<String> = emptyList(), nextProgrammeId: String = "",
        queuedProgrammeIds: List<String> = emptyList()
    ): List<PlanDayV2> {
        val queue = queuedProgrammeIds.ifEmpty { listOf(programmeId) }
        val lessons = queue.flatMap { courseId ->
            pack.programme(courseId)?.let { programmeLessons(it, pack) } ?: emptyList()
        }.distinctBy { it.id }
        val support = supportLessonIds.mapNotNull { pack.lesson(it) }
        val nextLessons = pack.programme(nextProgrammeId)
            ?.let { programmeLessons(it, pack) } ?: emptyList()
        val focuses = listOf(
            "Learn the game", "Build the habit", "Add a little challenge",
            "Practise somewhere new", "Proof it gently", "Mix and play", "Light review & celebrate"
        )
        var supportIndex = 0
        var reviewIndex = 0
        return (0..6).map { offset ->
            val lesson = lessons.getOrNull(offset)
            val solverId = when {
                solverIds.isEmpty() -> ""
                dailyMinutes <= 5 && offset % 2 == 1 && lesson != null -> ""
                else -> solverIds[offset % solverIds.size]
            }
            val commandId = when {
                commandIds.isEmpty() -> ""
                dailyMinutes < 10 && offset % 2 == 1 && lesson != null -> ""
                else -> commandIds[offset % commandIds.size]
            }
            var focus = focuses[offset]
            var lessonId = ""
            when {
                lesson != null -> {
                    focus = displayTitle(lesson.title).ifBlank { focuses[offset] }
                    lessonId = lesson.id
                }
                supportIndex < support.size -> {
                    val supportLesson = support[supportIndex++]
                    focus = displayTitle(supportLesson.title)
                    lessonId = supportLesson.id
                }
                solverId.isNotBlank() -> {
                    val solver = pack.solver(solverId)
                    val protocol = solver?.let { safeListV2(it.protocol) }.orEmpty()
                    val protocolDay = protocol.getOrNull(
                        (offset - lessons.size).coerceAtLeast(0) % maxOf(1, protocol.size))
                    focus = if (solver != null && protocolDay != null) {
                        "${displayTitle(solver.title)}: ${displayTitle(protocolDay.title)}"
                    } else focuses[offset]
                }
                commandId.isNotBlank() -> {
                    val command = pack.commands.firstOrNull { it.id == commandId }
                    focus = command?.let { "Practise: ${displayTitle(it.name)}" } ?: focuses[offset]
                }
                reviewIndex < lessons.size -> {
                    val review = lessons[reviewIndex++]
                    focus = "Review: ${displayTitle(review.title)}"
                    lessonId = review.id
                }
                nextLessons.isNotEmpty() -> {
                    focus = "Next course preview: ${displayTitle(nextLessons.first().title)}"
                    lessonId = nextLessons.first().id
                }
            }
            // A labelled review still beats a generic focus on the last day
            // when the course itself ran out before day 7.
            if (offset == 6 && lesson == null && lessons.isNotEmpty() &&
                !focus.startsWith("Review:") && lessonId !in supportLessonIds &&
                supportIndex >= support.size
            ) {
                val review = lessons.first()
                focus = "Review: ${displayTitle(review.title)}"
                lessonId = review.id
            }
            PlanDayV2(
                dayOffset = offset,
                focus = focus,
                lessonId = lessonId,
                solverId = solverId,
                commandId = commandId,
                minutes = if (offset == 6 && lesson == null) maxOf(3, dailyMinutes / 2) else dailyMinutes
            )
        }
    }

    // -------------------------------------------------------------- edit plan

    /**
     * Swap the target programme, keeping solvers/commands/minutes;
     * rebuilds the queue (foundations re-inserted in front of the new
     * target) and the week when [pack] is given.
     */
    fun swapProgramme(
        rec: PlanRecommendation, newProgrammeId: String, pack: ContentPack? = null,
        band: AgeBandV2 = AgeBandV2.UNKNOWN
    ): PlanRecommendation {
        if (newProgrammeId.isBlank() || newProgrammeId == rec.programmeId) return rec
        val title = pack?.programme(newProgrammeId)?.title?.let { displayTitle(it) }?.ifBlank { newProgrammeId }
            ?: newProgrammeId
        val (queue, foundations) = if (pack != null) queuedFor(newProgrammeId, band, pack)
            else CurriculumPath.queueForAnchor(newProgrammeId, band) to
                CurriculumPath.foundationIdsFor(newProgrammeId, band)
        val nextId = nextQueuedId(queue, newProgrammeId)
            .ifBlank { if (pack != null) nextProgrammeId(newProgrammeId, band, pack) else "" }
        return rec.copy(
            programmeId = newProgrammeId,
            nextProgrammeId = nextId,
            queuedProgrammeIds = queue,
            foundationProgrammeIds = foundations,
            reasons = listOf(
                // ADDED (PawCoach): swap keeps foundations queued.
                "You switched your target to $title — solvers, commands and daily minutes " +
                    "carried over, and its foundations stay queued in front of it."
            ) + rec.reasons,
            weekPlan = if (pack != null) buildWeekPlan(newProgrammeId, rec.solverIds, rec.commandIds,
                rec.dailyMinutes, pack, rec.supportLessonIds, nextId, queue)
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

    /**
     * Rebuild the plan a stored dog is on (Plan Summary after restart).
     * The stored programme wins over a fresh recommendation, so a manual
     * swap is never silently undone by re-deriving from quiz answers.
     */
    fun planForDog(dog: DogProfile, pack: ContentPack): PlanRecommendation {
        val rec = recommendPlan(QuizAnswers.fromDog(dog), pack)
        return if (dog.programmeId.isNotBlank() && dog.programmeId != rec.programmeId &&
            pack.programme(dog.programmeId) != null
        ) swapProgramme(rec, dog.programmeId, pack, ageBandOf(QuizAnswers.fromDog(dog))) else rec
    }

    /** Solver attachment persisted in DogProgress.solverDays: attached, no days checked yet. */
    fun initialSolverDays(rec: PlanRecommendation): Map<String, Set<Int>> =
        rec.solverIds.associateWith { emptySet() }

    // -------------------------------------------------------------- breed picker

    private val popularBreeds = listOf(
        "Labrador Retriever", "Golden Retriever", "French Bulldog", "German Shepherd",
        "Poodle", "Beagle", "Dachshund", "Border Collie", "Shih Tzu", "Pomeranian",
        "Rottweiler", "Boxer", "Cavalier King Charles Spaniel", "Australian Shepherd",
        "Siberian Husky", "Great Dane", "Chihuahua", "Pug", "Doberman Pinscher",
        "English Springer Spaniel"
    )

    /**
     * Capped, searchable breed suggestions for onboarding — never the whole
     * 815-breed list as chips. Blank query: popular breeds that exist in the
     * pack, then trait-enriched breeds, then the rest, alphabetical within
     * each tier. Query: whole-name contains match over every breed,
     * prefix matches first. Always capped at [limit].
     */
    fun breedSuggestions(breeds: List<Breed>, query: String, limit: Int = 24): List<String> {
        val names = safeListV2(breeds).map { it.name }.filter { it.isNotBlank() }.distinct()
        val q = normV2(query)
        if (q.isBlank()) {
            val enriched = safeListV2(breeds).filter { it.size.isNotBlank() }.map { it.name }.toSet()
            val popular = popularBreeds.filter { it in names }
            val rest = names.filter { it !in popular }
                .sortedWith(compareByDescending<String> { it in enriched }.thenBy { it.lowercase() })
            return (popular + rest).take(limit)
        }
        return names.filter { normV2(it).contains(q) }
            .sortedWith(compareByDescending<String> { normV2(it).startsWith(q) }
                .thenBy { it.length }.thenBy { it.lowercase() })
            .take(limit)
    }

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

    /** Title equality key: case/punctuation/apostrophe-insensitive, whole words only. */
    internal fun normTitle(title: String?): String =
        normV2(title).replace("’", "").replace("'", "").replace("\"", "")
            .replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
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
            val programme = pack.programme(next.programmeId)
            val programmeLessons = if (programme == null) emptyList() else {
                val listed = safeListV2(programme.lessonIds).mapNotNull { pack.lesson(it) }
                listed.ifEmpty { safeListV2(pack.lessons).filter { it.programmeId == programme.id }.sortedBy { it.day } }
            }
            val afterNext = programmeLessons.dropWhile { it.id != next.id }.drop(1)
                .firstOrNull {
                    it.id !in progress.completedLessons &&
                        !PlaceholderLessons.isPlaceholder(it)
                }
            cards += TodayCardV2(
                "tomorrow-hook", TodayCardKind.TOMORROW_HOOK, "Tomorrow with $name",
                if (afterNext != null) "Next up: ${afterNext.title.ifBlank { "the following lesson" }}. Finish today and it's unlocked in your plan."
                else "Finish this course and the next course in the path opens for $name.",
                refId = afterNext?.id ?: "", priority = 20)
        } else {
            cards += TodayCardV2(
                "tomorrow-hook", TodayCardKind.TOMORROW_HOOK, "Path complete",
                // ADDED (PawCoach): no backwards fallback at the end of the path.
                "$name finished the queued path. Revisit any course in Train, or keep " +
                    "practising the problem solvers — nothing restarts silently.",
                "Browse programmes", priority = 30)
        }

        // Insight targeted by breed + age (P1-7): never another breed's
        // text, never another age band's text. Stable all day.
        val insight = Logic.insightForDay(pack, epochDay, dog)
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

        // Short-quiz prompt (P0-5): Woofz exams are per-topic mini
        // quizzes, never one pooled sitting — so count quizzes, not
        // the 1,290 pooled questions.
        val quizCount = Exams.availableExams(pack).size
        if (quizCount > 0) {
            cards += if (progress.examPassed || progress.examBest >= 80) TodayCardV2(
                "exam", TodayCardKind.EXAM, "Quiz passed — ${progress.examBest}%",
                "Retake any time to chase a perfect score, or pick another topic's short quiz.",
                "Short quizzes", priority = 25)
            else TodayCardV2(
                "exam", TodayCardKind.EXAM, "Test what $name knows",
                "$quizCount short quizzes, one per topic. ${if (progress.examBest > 0) "Best so far: ${progress.examBest}% — beat it." else "No pressure, just a checkpoint."}",
                "Pick a quiz", priority = 45)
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
