package com.krish.pawcoach.data

import java.text.Normalizer

/**
 * Short exams, restored to the professionally reviewed Woofz structure.
 *
 * Source shape (Woofz 3.21.0 snapshot, via core-pack `source*` fields):
 * 145 exams (140 quiz + 5 commitment); 138 carry questions, each a short
 * check attached to a plan step / programme (mostly 6, 8, 12 or 16
 * questions, max 17). The pack stamps every question with
 * `sourceExamId` / `sourceExamTitle` / `sourceOrder`, and 18 plan-step
 * programmes carry `sourceExamTitle`. Those fields were inert: the UI
 * served all 1,290 questions as one sitting.
 *
 * Rules enforced here (P0-5):
 *  - A sitting is ONE source exam, never a merged pool. Same-titled exams
 *    are plan variants of one quiz; the catalogue offers one intact
 *    variant per title instead of stapling variants together.
 *  - 202 of the 1,290 questions are source type `image` whose
 *    illustration (`cover_url`) was dropped by the converter. The pack
 *    also dropped the type field, but the image questions are exactly
 *    the deictic ones ("This illustration shows…", "This dog is…",
 *    "These are…"): 199 "This…" + 3 "These…" = 202, matching the audit
 *    count. They are excluded from playable sets until images ship —
 *    never shown imageless as if answerable. If a future pack restores
 *    `sourceType`/`imageUrl`, those fields win over the text heuristic.
 *  - No duplicate question text within a sitting (Woofz reuses questions
 *    across plan variants; inside one exam there are none, and we
 *    dedupe defensively anyway).
 *  - Certificates only where the source had one: the 28 `common`
 *    programmes with a `Certificate: …` outcome (28 of 48 source
 *    certificates were programme-linked). Passing a mini quiz never
 *    mints a certificate by itself, and finishing a troubleshooting /
 *    GoDog / plan-step programme never does either.
 *  - If a pack has no source grouping at all (seed fallback), questions
 *    are offered only as a capped practice set, labelled as practice —
 *    never claimed to be a source exam.
 */
object Exams {

    /** Largest real source exam in the pack (Home Alone variant, 17). */
    const val MAX_SOURCE_QUESTIONS = 17

    /** Cap for derived practice sets when no source grouping exists. */
    const val PRACTICE_CAP = 10

    data class ExamSet(
        val id: String,
        val title: String,
        /** Playable questions: image-less image questions and dupes removed. */
        val questions: List<ExamQ>,
        /** Questions in the source exam before exclusions. */
        val sourceQuestionCount: Int,
        /** Image questions held back because their illustration is absent. */
        val excludedImageCount: Int,
        /** True when this is an intact source exam; false = practice set. */
        val isSourceExam: Boolean,
        val programmeId: String? = null,
        /** Source certificate title for the linked programme, if it had one. */
        val certificateTitle: String? = null
    ) {
        val hasCertificate: Boolean get() = certificateTitle != null
    }

    // ------------------------------------------------------------- images

    private val deicticStart = Regex("""^\s*(this|these)\b""", RegexOption.IGNORE_CASE)
    private val imageReference = Regex(
        """\b(illustration|image|picture|photo)\b""", RegexOption.IGNORE_CASE
    )

    /**
     * True when the question cannot be answered without an image we do
     * not have. A restored [ExamQ.imageUrl] makes it playable again.
     */
    fun isImageQuestionWithoutImage(q: ExamQ): Boolean {
        if (q.imageUrl.isNotBlank()) return false
        if (q.sourceType.equals("image", ignoreCase = true)) return true
        val text = q.q.trim()
        return deicticStart.containsMatchIn(text) || imageReference.containsMatchIn(text)
    }

    // ------------------------------------------------------------- sets

    private fun questionKey(q: ExamQ): String =
        normalize(q.q) + "|" + q.options.joinToString("|") { normalize(it) }

    /**
     * The playable subset of [questions]: valid options/answer only, no
     * image questions without images, no duplicates, source order kept,
     * capped at [cap].
     */
    fun playableQuestions(questions: List<ExamQ>, cap: Int = MAX_SOURCE_QUESTIONS): List<ExamQ> =
        questions
            .sortedBy { it.sourceOrder }
            .filter { it.q.isNotBlank() && it.options.size >= 2 && it.answerIndex in it.options.indices }
            .filterNot { isImageQuestionWithoutImage(it) }
            .distinctBy { questionKey(it) }
            .take(cap)

    /** Every intact source exam in the pack (138 in core-pack). */
    fun sourceExams(pack: ContentPack): List<ExamSet> =
        pack.examQuestions
            .filter { it.sourceExamId.isNotBlank() || it.sourceExamTitle.isNotBlank() }
            .groupBy { it.sourceExamId.ifBlank { "title:" + normalize(it.sourceExamTitle) } }
            .map { (id, group) ->
                ExamSet(
                    id = id,
                    title = group.firstOrNull { it.sourceExamTitle.isNotBlank() }
                        ?.sourceExamTitle?.trim().orEmpty().ifBlank { "Mini quiz" },
                    questions = playableQuestions(group),
                    sourceQuestionCount = group.size,
                    excludedImageCount = group.count { isImageQuestionWithoutImage(it) },
                    isSourceExam = true
                )
            }
            .filter { it.questions.isNotEmpty() }
            .sortedWith(compareBy({ normalize(it.title) }, { it.id }))

    /**
     * One intact variant per exam title (104 titles in core-pack).
     * Same-titled exams are plan variants reusing questions; offering
     * every variant would show the owner duplicate quizzes, and merging
     * them would invent an exam Woofz never reviewed. The variant with
     * the most playable questions wins; ties break on exam id so the
     * choice is deterministic.
     */
    fun catalogue(pack: ContentPack): List<ExamSet> =
        sourceExams(pack)
            .groupBy { normalize(it.title) }
            .values
            .map { variants ->
                variants.sortedWith(
                    compareByDescending<ExamSet> { it.questions.size }.thenBy { it.id }
                ).first()
            }
            .sortedBy { normalize(it.title) }

    fun examById(pack: ContentPack, examId: String?): ExamSet? =
        examId?.let { id -> availableExams(pack).firstOrNull { it.id == id }
            ?: sourceExams(pack).firstOrNull { it.id == id } }

    /**
     * Practice fallback for packs with no source grouping (seed pack):
     * a capped, deduped set explicitly NOT a source exam.
     */
    fun practiceSet(pack: ContentPack): ExamSet? {
        val ungrouped = pack.examQuestions.filter {
            it.sourceExamId.isBlank() && it.sourceExamTitle.isBlank()
        }
        val playable = playableQuestions(ungrouped, cap = PRACTICE_CAP)
        if (playable.isEmpty()) return null
        return ExamSet(
            id = "practice",
            title = "Practice questions",
            questions = playable,
            sourceQuestionCount = ungrouped.size,
            excludedImageCount = ungrouped.count { isImageQuestionWithoutImage(it) },
            isSourceExam = false
        )
    }

    /** Catalogue for display: source exams, or the practice set alone. */
    fun availableExams(pack: ContentPack): List<ExamSet> =
        catalogue(pack).ifEmpty { listOfNotNull(practiceSet(pack)) }

    // ------------------------------------------------- programme linkage

    /**
     * Source certificate title for [programme], or null. Only the 28
     * `common` programmes carry a `Certificate: …` outcome; the other
     * 60 programmes (troubleshooting, GoDog, plan steps, commands,
     * buckets) were never certificated in Woofz.
     */
    fun certificateTitle(programme: Programme): String? =
        programme.outcomes
            .firstOrNull { it.startsWith("Certificate:", ignoreCase = true) }
            ?.substringAfter(":")?.trim()?.ifBlank { null }

    fun hasSourceCertificate(programme: Programme): Boolean =
        certificateTitle(programme) != null

    /**
     * A certificate is earned only by completing a programme the source
     * certificated. A quiz pass alone — and completion of any other
     * programme — is not a certificate.
     */
    fun certificateEarned(programme: Programme, completedLessonIds: Set<String>): Boolean =
        hasSourceCertificate(programme) &&
            programme.lessonIds.isNotEmpty() &&
            programme.lessonIds.all { it in completedLessonIds }

    /**
     * The short exam linked to [programme], if the source linked one:
     * explicit `sourceExamTitle` (18 plan steps), an `Exam: …` outcome,
     * or the programme's own "… Mini Quiz" / "… Quiz". Returns null
     * when Woofz had no exam for it — no exam is invented and entry is
     * never an unconditional gate. (25 of 88 programmes link in
     * core-pack; the 9 GoDog courses and most troubleshooting
     * programmes correctly have none.)
     */
    fun examForProgramme(pack: ContentPack, programme: Programme): ExamSet? {
        val candidates = buildList {
            if (programme.sourceExamTitle.isNotBlank()) add(programme.sourceExamTitle)
            programme.outcomes
                .filter { it.startsWith("Exam:", ignoreCase = true) }
                .forEach { add(it.substringAfter(":").trim()) }
            add("${programme.title} Mini Quiz")
            add("${programme.title} Quiz")
        }
        val byTitle = catalogue(pack).associateBy { normalize(it.title) }
        val match = candidates.firstNotNullOfOrNull { byTitle[normalize(it)] } ?: return null
        return match.copy(
            programmeId = programme.id,
            certificateTitle = certificateTitle(programme)
        )
    }

    // ------------------------------------------------------------- util

    /**
     * Case/punctuation/apostrophe-insensitive key. Also folds the
     * Cyrillic "е" that appears in one source title, and strips
     * diacritics, so "Speak Your Pet's…" matches its curly-apostrophe
     * exam title.
     */
    fun normalize(text: String): String {
        val folded = text.replace('е', 'e').replace('Е', 'E')
            .replace('’', '\'').replace('‘', '\'')
        val stripped = Normalizer.normalize(folded, Normalizer.Form.NFKD)
            .replace(Regex("\\p{Mn}+"), "")
        return stripped.lowercase().replace(Regex("[^a-z0-9]+"), "")
    }
}
