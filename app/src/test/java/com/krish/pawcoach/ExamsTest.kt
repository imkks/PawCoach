package com.krish.pawcoach

import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.ExamQ
import com.krish.pawcoach.data.Exams
import com.krish.pawcoach.data.Programme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0-5: short exams restored to Woofz structure. Fixtures mirror the
 * core-pack shape (sourceExamId/Title/Order stamped per question,
 * Certificate:/Exam: outcomes per programme); unit tests cannot read
 * assets, so pack-level counts are verified by script in the lane
 * report instead.
 */
class ExamsTest {

    private fun q(
        text: String,
        examId: String = "exam-a",
        examTitle: String = "Home Alone Mini Quiz",
        order: Int = 1,
        options: List<String> = listOf("True", "False"),
        answerIndex: Int = 0,
        sourceType: String = "",
        imageUrl: String = ""
    ) = ExamQ(
        q = text, options = options, answerIndex = answerIndex,
        explanation = "From exam: $examTitle",
        sourceOrder = order, sourceExamId = examId,
        sourceExamTitle = examTitle, sourceType = sourceType,
        imageUrl = imageUrl
    )

    /** Two variants of one quiz + a second quiz, as in the real pack. */
    private val pack = ContentPack(
        programmes = listOf(
            Programme(
                id = "wz-plan-home-alone", title = "Home Alone",
                category = "Personal plan", lessonIds = listOf("l1", "l2"),
                outcomes = listOf("Exam: Home Alone Mini Quiz"),
                sourceType = "course", sourceExamTitle = "Home Alone Mini Quiz"
            ),
            Programme(
                id = "wz-prog-hand-signals", title = "Hand Signals",
                lessonIds = listOf("l3"),
                outcomes = listOf("Certificate: Hand Signals", "9 skills"),
                sourceType = "common"
            ),
            Programme(
                id = "wz-trouble-barking", title = "Fix Reactive Barking",
                lessonIds = listOf("l4"), outcomes = listOf("10 skills"),
                sourceType = "troubleshooting"
            ),
            Programme(
                id = "gd-prog-essential", title = "Essential Course",
                lessonIds = listOf("l5"), outcomes = listOf("Good Dog")
            )
        ),
        examQuestions = listOf(
            // Variant A of Home Alone (3 playable + 1 image question)
            q("Dogs can learn to relax alone.", order = 1),
            q("This illustration shows a tired dog.", order = 2),
            q("Short absences come before long ones.", order = 3),
            q("A stuffed chew can help.", order = 4),
            // Variant B: same title, overlapping questions (plan variant)
            q("Dogs can learn to relax alone.", examId = "exam-b", order = 1),
            q("This dog is scared", examId = "exam-b", order = 2),
            // Hand Signals quiz (programme-title match, certificate programme)
            q("Hand signals help at a distance.", examId = "exam-c",
                examTitle = "Hand Signals Mini Quiz", order = 1),
            q("This is a hand signal for the \"Sit\" command.", examId = "exam-c",
                examTitle = "Hand Signals Mini Quiz", order = 2)
        )
    )

    @Test
    fun sittingIsOneShortSourceExamNeverThePool() {
        val exams = Exams.sourceExams(pack)
        assertEquals(3, exams.size)
        exams.forEach { exam ->
            assertTrue(exam.isSourceExam)
            assertTrue(
                "sitting of ${exam.questions.size} exceeds cap",
                exam.questions.size <= Exams.MAX_SOURCE_QUESTIONS
            )
        }
        // Even a huge single group is capped, never served whole.
        val huge = (1..1290).map { q("Question number $it?", order = it) }
        assertEquals(
            Exams.MAX_SOURCE_QUESTIONS,
            Exams.playableQuestions(huge).size
        )
    }

    @Test
    fun catalogueOffersOneVariantPerTitle() {
        val catalogue = Exams.catalogue(pack)
        assertEquals(2, catalogue.size)
        val homeAlone = catalogue.single { it.title == "Home Alone Mini Quiz" }
        // The fuller variant wins intact; variants are never merged
        // (merging would give 4 unique playable, inventing an exam).
        assertEquals("exam-a", homeAlone.id)
        assertEquals(3, homeAlone.questions.size)
        assertEquals(4, homeAlone.sourceQuestionCount)
    }

    @Test
    fun imageQuestionsWithoutImagesAreNeverPlayable() {
        Exams.sourceExams(pack).forEach { exam ->
            exam.questions.forEach { question ->
                assertFalse(Exams.isImageQuestionWithoutImage(question))
            }
        }
        val homeAlone = Exams.catalogue(pack).single { it.id == "exam-a" }
        assertEquals(1, homeAlone.excludedImageCount)
        // Deictic forms from the real pack (199 "This…" + 3 "These…" = 202).
        assertTrue(Exams.isImageQuestionWithoutImage(q("This illustration shows a Kong toy.")))
        assertTrue(Exams.isImageQuestionWithoutImage(q("These are common signs of fear in dogs")))
        assertTrue(Exams.isImageQuestionWithoutImage(q("This harness is suitable for permanent wear.")))
        // Explicit source type wins even without deictic wording.
        assertTrue(Exams.isImageQuestionWithoutImage(
            q("Which toy is safe?", sourceType = "image")))
        // A restored image makes the question playable again.
        assertFalse(Exams.isImageQuestionWithoutImage(
            q("This illustration shows a tired dog.", imageUrl = "https://cdn.example.invalid/x.webp")))
        // Ordinary questions stay playable.
        assertFalse(Exams.isImageQuestionWithoutImage(
            q("When a dog is scared, they", options = listOf("Stretch", "Hide"))))
    }

    @Test
    fun noDuplicatesWithinASitting() {
        val withDupes = listOf(
            q("When a dog is scared, they", order = 1,
                options = listOf("Stretch", "Hide behind you"), answerIndex = 1),
            q("When a dog is scared, they", order = 2,
                options = listOf("Stretch", "Hide behind you"), answerIndex = 1),
            q("  when a dog is scared, they  ", order = 3,
                options = listOf("Stretch", "Hide behind you"), answerIndex = 1),
            q("A different question?", order = 4)
        )
        val playable = Exams.playableQuestions(withDupes)
        assertEquals(2, playable.size)
        assertEquals(
            playable.size,
            playable.map { Exams.normalize(it.q) }.distinct().size
        )
        Exams.sourceExams(pack).forEach { exam ->
            val texts = exam.questions.map { Exams.normalize(it.q) }
            assertEquals(texts.size, texts.distinct().size)
        }
    }

    @Test
    fun programmeLinkageUsesSourceExamTitle() {
        val plan = pack.programmes[0]
        val exam = Exams.examForProgramme(pack, plan)
        assertNotNull(exam)
        assertEquals("Home Alone Mini Quiz", exam!!.title)
        assertEquals(plan.id, exam.programmeId)
        // Plan-step programmes had an exam, not a certificate.
        assertNull(exam.certificateTitle)
        assertFalse(Exams.hasSourceCertificate(plan))
    }

    @Test
    fun certificateOnlyWhereSourceHadOne() {
        val certificated = pack.programmes[1]
        val troubleshooting = pack.programmes[2]
        val godog = pack.programmes[3]

        assertEquals("Hand Signals", Exams.certificateTitle(certificated))
        assertNull(Exams.certificateTitle(troubleshooting))
        assertNull(Exams.certificateTitle(godog))

        // Earned only by completing the certificated programme.
        assertFalse(Exams.certificateEarned(certificated, emptySet()))
        assertTrue(Exams.certificateEarned(certificated, setOf("l3")))
        // Completing any other programme never earns one.
        assertFalse(Exams.certificateEarned(troubleshooting, setOf("l4")))
        assertFalse(Exams.certificateEarned(godog, setOf("l5")))
        assertFalse(Exams.certificateEarned(pack.programmes[0], setOf("l1", "l2")))

        // The certificated programme's own quiz carries its title.
        val exam = Exams.examForProgramme(pack, certificated)
        assertNotNull(exam)
        assertEquals("Hand Signals", exam!!.certificateTitle)
    }

    @Test
    fun noExamInventedWhereSourceHadNone() {
        // GoDog course and troubleshooting programme: no linked quiz,
        // so entry is never an unconditional gate.
        assertNull(Exams.examForProgramme(pack, pack.programmes[3]))
        assertNull(Exams.examForProgramme(pack, pack.programmes[2]))
    }

    @Test
    fun ungroupedPackFallsBackToCappedLabelledPractice() {
        val seedLike = ContentPack(
            examQuestions = (1..25).map {
                ExamQ(q = "Seed question $it?", options = listOf("a", "b"), answerIndex = 1)
            } + ExamQ(
                q = "This illustration shows a tired dog.",
                options = listOf("True", "False"), answerIndex = 1
            )
        )
        val available = Exams.availableExams(seedLike)
        assertEquals(1, available.size)
        val practice = available.single()
        assertFalse(practice.isSourceExam)
        assertEquals("Practice questions", practice.title)
        assertEquals(Exams.PRACTICE_CAP, practice.questions.size)
        assertEquals(1, practice.excludedImageCount)
        assertNull(practice.certificateTitle)
        // The catalogue entry must resolve back to a sitting.
        assertEquals(practice.id, Exams.examById(seedLike, practice.id)?.id)
    }

    @Test
    fun invalidQuestionsAreDropped() {
        val playable = Exams.playableQuestions(
            listOf(
                q("No options?", options = emptyList()),
                q("Bad answer index?", options = listOf("a", "b"), answerIndex = 5),
                q("Fine?", order = 2)
            )
        )
        assertEquals(listOf("Fine?"), playable.map { it.q })
    }
}
