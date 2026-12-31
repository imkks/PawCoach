package com.krish.pawcoach.data

/**
 * P0 content-arrangement rules (2026-12-27 review, P0-2 / P0-6 / P1-7).
 * Pure Kotlin/JVM, no Android imports.
 *
 * Source content and source order are preserved. Everything in this file is
 * PawCoach arrangement logic; owner-facing sentences added here are marked
 * "PawCoach note:" so added text is never passed off as reviewed source copy.
 */

// ---------------------------------------------------------------------------
// Placeholder lessons & quiz-card steps
// ---------------------------------------------------------------------------

object PlaceholderLessons {

    /** Orphan-lesson buckets: searchable lesson-by-lesson, never a programme. */
    val BUCKET_PROGRAMME_IDS: Set<String> =
        setOf("wz-prog-orphan-training", "wz-prog-orphan-plan")

    fun isBucketProgramme(programme: Programme): Boolean =
        programme.id in BUCKET_PROGRAMME_IDS ||
            programme.title.trim().lowercase() in
            setOf("more training lessons", "personal plan lessons")

    /**
     * A placeholder lesson is a source video/parent lesson whose body never
     * shipped in the pack: its single step is converter placeholder text
     * (109 in the current pack, 56 of them in browsable programmes).
     * Detection is by that marker, not by title, so real lessons that merely
     * mention the word in teaching copy are not quarantined.
     */
    fun isPlaceholder(lesson: Lesson): Boolean =
        safeList(lesson.steps).any { step ->
            safeStr(step.instruction).trimStart().startsWith("PLACEHOLDER")
        }

    /**
     * Woofz in-lesson quiz cards converted to steps with a statement title and
     * a blank instruction (339 in the current pack). The pack carries no
     * answer key or options for them, so they cannot be rendered as a graded
     * quiz without inventing answers; they are filtered out of the step list
     * instead of rendering as blank-instruction cards.
     */
    fun isQuizCardStep(step: LessonStep): Boolean =
        safeStr(step.title).isNotBlank() && safeStr(step.instruction).isBlank()

    /** Steps safe to render: real instruction text only, source order kept. */
    fun renderableSteps(lesson: Lesson): List<LessonStep> =
        safeList(lesson.steps).filter { safeStr(it.instruction).isNotBlank() }

    /** Session headline: source step title, else "Step N" (265 lessons
     *  ship blank step titles; never render a blank headline). */
    fun stepHeadline(step: LessonStep, stepIndex: Int): String =
        safeStr(step.title).ifBlank { "Step ${stepIndex + 1}" }

    fun placeholderCount(lessons: List<Lesson>): Int = lessons.count { isPlaceholder(it) }

    fun realLessons(lessons: List<Lesson>): List<Lesson> =
        lessons.filterNot { isPlaceholder(it) }

    /**
     * A programme that is half or more placeholder must not be promoted
     * (Train picks / capped front-door sections) as if it were ready content.
     * It stays reachable, labelled, in expanded lists and Search.
     */
    fun isMostlyPlaceholder(lessons: List<Lesson>): Boolean =
        lessons.isNotEmpty() && placeholderCount(lessons) * 2 >= lessons.size

    /** Points a completion may award. Placeholder lessons award nothing. */
    fun pointsFor(lesson: Lesson, firstTime: Boolean): Int {
        if (isPlaceholder(lesson)) return 0
        val full = if (lesson.points > 0) lesson.points else 10
        return if (firstTime) full else maxOf(2, full / 5)
    }

    /**
     * Index of the lesson the owner should do next in a programme: the first
     * incomplete *real* lesson. Placeholder lessons never become "current",
     * so they can never sequence-gate the real lessons behind them.
     * -1 when every real lesson is complete (or there are none).
     */
    fun currentLessonIndex(lessons: List<Lesson>, completed: Set<String>): Int =
        lessons.indexOfFirst { !isPlaceholder(it) && it.id !in completed }

    /**
     * Sequence lock for programme detail. Only real lessons after the current
     * real lesson lock; placeholder lessons are never locked (they open to an
     * honest not-ready page) and never lock anything else.
     */
    fun isSequenceLocked(lessons: List<Lesson>, index: Int, completed: Set<String>): Boolean {
        val lesson = lessons.getOrNull(index) ?: return false
        if (isPlaceholder(lesson) || lesson.id in completed) return false
        val current = currentLessonIndex(lessons, completed)
        return current >= 0 && index > current
    }

    /** Next real lesson after [lesson] in programme order, skipping placeholders. */
    fun nextRealLessonAfter(lessons: List<Lesson>, lesson: Lesson): Lesson? {
        val index = lessons.indexOfFirst { it.id == lesson.id }
        if (index < 0) return null
        return lessons.drop(index + 1).firstOrNull { !isPlaceholder(it) }
    }

    /**
     * Owner-facing label for a placeholder lesson. Added PawCoach text, marked
     * as such; it makes no download promise (no Woofz video pack exists).
     */
    const val NOT_READY_LABEL: String = "Not ready yet"

    fun notReadyNote(lesson: Lesson): String {
        // Preserve the source outline ("this lesson introduces: A; B; C")
        // where the converter recorded one; drop the false CDN-pack promise.
        val raw = safeList(lesson.steps).firstOrNull()?.instruction.orEmpty()
        val outline = raw.substringAfter("this lesson introduces:", "")
            .trim().removeSuffix(".")
        return if (outline.isNotBlank()) {
            "PawCoach note: this lesson is not in the app yet, so there is " +
                "nothing to practise or complete here. The source lesson covers: $outline."
        } else {
            "PawCoach note: this is a video lesson that is not in the app yet, " +
                "so there is nothing to practise or complete here. " +
                "No download is available for it today."
        }
    }

    /** Short row label, e.g. "16 of 18 lessons not ready yet". */
    fun programmeNote(lessons: List<Lesson>): String {
        val placeholders = placeholderCount(lessons)
        return if (placeholders == 0) ""
        else "$placeholders of ${lessons.size} lessons not ready yet"
    }

    private fun <T> safeList(v: List<T>?): List<T> = v ?: emptyList()
    private fun safeStr(v: String?): String = v ?: ""
}

/** Articles that are real reading material (no certificate/exam templates). */
fun Article.isReadingArticle(): Boolean =
    !isCertificateTemplate && !category.equals("Exams", ignoreCase = true)

// ---------------------------------------------------------------------------
// Insight targeting (P1-7)
// ---------------------------------------------------------------------------

/**
 * The 300 pack insights are bare strings in source order with a verified
 * structure: 100 age-personalised (5 bands x 20: puppy, teen, young adult,
 * adult, senior) then 200 breed-personalised (20 breeds x 10). Serving them
 * by `epochDay % 300` gave every dog another breed's clinical guidance.
 *
 * Targeting rule: a dog only ever receives (a) its own age band's insights
 * and (b) its own breed's insights when the breed is one of the 20. Dogs of
 * any other breed receive the age-band (generic) subset only.
 *
 * The positional structure is used only when it validates against the text
 * (breed/age markers in the expected blocks); otherwise each insight is
 * classified by its own text, with breed-specific text still restricted to
 * the matching breed. Source wording is never altered.
 */
object InsightTargeting {

    enum class AgeBand { PUPPY, TEEN, YOUNG_ADULT, ADULT, SENIOR }

    data class BreedGroup(
        val canonical: String,
        /** Normalised dog-breed names that count as this breed (exact match). */
        val aliases: Set<String>,
        /** Word markers identifying this breed's insight text. */
        val textMarkers: List<String>
    )

    /** The 20 breed blocks, in pack order (insights 100..299, 10 each). */
    val breedGroups: List<BreedGroup> = listOf(
        BreedGroup("Labrador", setOf("labrador", "labrador retriever"), listOf("labrador")),
        BreedGroup("German Shepherd", setOf("german shepherd"), listOf("german shepherd")),
        BreedGroup("Golden Retriever", setOf("golden retriever", "golden"), listOf("golden")),
        BreedGroup("Dachshund", setOf("dachshund", "miniature dachshund"), listOf("dachshund")),
        BreedGroup(
            "Pit Bull Terrier",
            setOf("pit bull terrier", "american pit bull terrier", "pit bull"),
            listOf("pit bull")
        ),
        BreedGroup("Goldendoodle", setOf("goldendoodle", "groodle"), listOf("goldendoodle")),
        BreedGroup("French Bulldog", setOf("french bulldog", "frenchie"), listOf("french bulldog", "frenchie")),
        BreedGroup("Shih Tzu", setOf("shih tzu"), listOf("shih tzu")),
        BreedGroup("Yorkshire Terrier", setOf("yorkshire terrier", "yorkie"), listOf("yorkie")),
        BreedGroup("Cavapoo", setOf("cavapoo"), listOf("cavapoo")),
        BreedGroup(
            "Australian Shepherd",
            setOf("australian shepherd", "aussie"),
            listOf("australian shepherd", "aussie")
        ),
        BreedGroup("Chihuahua", setOf("chihuahua"), listOf("chihuahua")),
        BreedGroup("Poodle", setOf("poodle", "standard poodle"), listOf("poodle")),
        BreedGroup("Border Collie", setOf("border collie"), listOf("border collie")),
        BreedGroup("Cockapoo", setOf("cockapoo"), listOf("cockapoo")),
        BreedGroup("Toy Poodle", setOf("toy poodle"), listOf("toy poodle")),
        BreedGroup("Bernedoodle", setOf("bernedoodle"), listOf("bernedoodle")),
        BreedGroup("Maltipoo", setOf("maltipoo"), listOf("maltipoo")),
        BreedGroup("Rottweiler", setOf("rottweiler"), listOf("rottweiler")),
        BreedGroup("Pomeranian", setOf("pomeranian"), listOf("pomeranian"))
    )

    /** Age bands in pack order (insights 0..99, 20 each). */
    val ageBandsInPackOrder: List<AgeBand> = listOf(
        AgeBand.PUPPY, AgeBand.TEEN, AgeBand.YOUNG_ADULT, AgeBand.ADULT, AgeBand.SENIOR
    )

    /**
     * Exact-alias breed match. Deliberately not substring matching:
     * "Toy Poodle" is not the Poodle block, "Goldendoodle" is not the Golden
     * block, and crosses/mixes get the generic subset rather than another
     * breed's clinical guidance.
     */
    fun breedGroupForDog(breed: String?): BreedGroup? {
        val normalised = normalise(breed).removeSuffix(" dog").trim()
        if (normalised.isBlank()) return null
        return breedGroups.firstOrNull { normalised in it.aliases }
    }

    /** App age groups (Puppy / Young 6-18mo / Adult / Senior) -> source bands. */
    fun ageBandsForDog(ageGroup: String?): List<AgeBand> {
        val age = normalise(ageGroup)
        return when {
            age.contains("puppy") || age.contains("<6") || age.contains("under 6") ||
                age.contains("week") || age.contains("0 6") -> listOf(AgeBand.PUPPY)
            age.contains("young") || age.contains("adolescent") || age.contains("teen") ||
                age.contains("6 18") || age.contains("6-18") ->
                listOf(AgeBand.TEEN, AgeBand.YOUNG_ADULT)
            age.contains("senior") || age.contains("old") -> listOf(AgeBand.SENIOR)
            age.contains("adult") -> listOf(AgeBand.ADULT)
            // Unknown age: the adult band is the generic subset.
            else -> listOf(AgeBand.ADULT)
        }
    }

    /**
     * Insights this dog may be shown, in source order: its age band(s) plus
     * its own breed block when the breed is one of the 20. Never another
     * breed's text, never another age band's text.
     */
    fun eligibleInsights(
        insights: List<String>,
        breed: String?,
        ageGroup: String?
    ): List<String> {
        val clean = insights.filter { it.isNotBlank() }
        if (clean.isEmpty()) return emptyList()
        val dogBreed = breedGroupForDog(breed)
        val dogBands = ageBandsForDog(ageGroup)

        if (hasVerifiedPackStructure(clean)) {
            val out = mutableListOf<String>()
            ageBandsInPackOrder.forEachIndexed { block, band ->
                if (band in dogBands) out += clean.subList(block * 20, block * 20 + 20)
            }
            if (dogBreed != null) {
                val block = breedGroups.indexOf(dogBreed)
                out += clean.subList(100 + block * 10, 100 + block * 10 + 10)
            }
            return out
        }

        // Fallback for packs without the verified structure (seed packs,
        // future exports): classify each insight by its own text.
        return clean.filter { text ->
            val textBreed = breedGroupForText(text)
            if (textBreed != null) {
                textBreed == dogBreed
            } else {
                val textBand = ageBandForText(text)
                textBand == null || textBand in dogBands
            }
        }
    }

    /** Deterministic daily pick from the eligible subset only. */
    fun insightForDay(
        insights: List<String>,
        epochDay: Long,
        breed: String?,
        ageGroup: String?,
        dogName: String
    ): String {
        val name = dogName.trim().ifEmpty { "your dog" }
        val eligible = eligibleInsights(insights, breed, ageGroup)
        if (eligible.isEmpty()) {
            return "Short, successful sessions build $name's focus. End while it is still fun."
        }
        val index = Math.floorMod(epochDay, eligible.size.toLong()).toInt()
        return eligible[index].replace("Milo", name)
    }

    /**
     * True only for the verified 300-insight layout: every breed block's text
     * predominantly names its breed, and the puppy/teen/senior blocks name
     * their life stage. Guards against silently trusting position if a future
     * pack reorders insights.
     */
    fun hasVerifiedPackStructure(insights: List<String>): Boolean {
        val clean = insights.filter { it.isNotBlank() }
        if (clean.size != 300) return false
        val breedBlocksOk = breedGroups.withIndex().all { (block, group) ->
            val texts = clean.subList(100 + block * 10, 100 + block * 10 + 10)
            texts.count { text -> group.textMarkers.any { marker -> hasWord(text, marker) } } >= 8
        }
        if (!breedBlocksOk) return false
        fun blockHas(block: Int, vararg markers: String, atLeast: Int): Boolean =
            clean.subList(block * 20, block * 20 + 20)
                .count { text -> markers.any { hasWord(text, it) } } >= atLeast
        return blockHas(0, "puppy", "puppies", atLeast = 15) &&
            blockHas(1, "teen", "teenage", "teenager", "adolescence", atLeast = 10) &&
            blockHas(4, "senior", "older", "aging", "ageing", atLeast = 10)
    }

    /**
     * Breed named by an insight's own text, longest marker first so
     * "Toy Poodle" / "Goldendoodle" / "French Bulldog" win over the shorter
     * breed names they contain.
     */
    fun breedGroupForText(text: String): BreedGroup? =
        breedGroups
            .flatMap { group -> group.textMarkers.map { marker -> marker to group } }
            .sortedByDescending { it.first.length }
            .firstOrNull { (marker, _) -> hasWord(text, marker) }
            ?.second

    /** Life stage named by an insight's own text; null = generic wording. */
    fun ageBandForText(text: String): AgeBand? = when {
        hasWord(text, "senior") || hasWord(text, "older dog") ||
            hasWord(text, "aging") || hasWord(text, "ageing") -> AgeBand.SENIOR
        hasWord(text, "puppy") || hasWord(text, "puppies") -> AgeBand.PUPPY
        hasWord(text, "teen") || hasWord(text, "teenage") ||
            hasWord(text, "teenager") || hasWord(text, "adolescence") -> AgeBand.TEEN
        hasWord(text, "young") -> AgeBand.YOUNG_ADULT
        hasWord(text, "adult") -> AgeBand.ADULT
        else -> null
    }

    private fun normalise(s: String?): String =
        (s ?: "").lowercase().replace('-', ' ').replace('_', ' ').replace('/', ' ')
            .replace(Regex("\\s+"), " ").trim()

    /** Whole-word/phrase match (plural -s allowed), case-insensitive. */
    private fun hasWord(text: String, marker: String): Boolean {
        val pattern = Regex(
            "(?<![a-z])" + Regex.escape(marker) + "s?(?![a-z])",
            RegexOption.IGNORE_CASE
        )
        return pattern.containsMatchIn(text)
    }
}
