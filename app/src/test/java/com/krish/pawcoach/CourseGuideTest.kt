package com.krish.pawcoach

import com.krish.pawcoach.data.CourseGuide
import com.krish.pawcoach.data.LessonKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * P0-1 (content review 2026-12-27): CourseGuide minutes must match the
 * pack, guide copy must not carry the named overpromises, and the
 * guide-flagged raw tip must be suppressed while source descriptions /
 * extra tips are surfaced exactly once.
 */
class CourseGuideTest {

    private fun packJson(): String {
        // Gradle unit tests run from the module dir (see PackTest).
        val candidates = listOf(
            File("src/main/assets/core-pack.json"),
            File("app/src/main/assets/core-pack.json")
        )
        val file = candidates.firstOrNull { it.exists() }
        assertNotNull("core-pack.json not found from ${File(".").absolutePath}", file)
        return file!!.readText()
    }

    @Test
    fun minutesEstimate_matchesPackLessonMinutes_forEveryGuidedProgramme() {
        val json = packJson()
        // Bounded scans (the pack is one huge line; unbounded regexes
        // over it backtrack badly). Lesson objects carry
        // id, programmeId, title, category, day, minutes in that order.
        val lessonMinutes = mutableMapOf<String, Int>()
        val lessonMarker = Regex(""""id":"([^"]+)","programmeId":""")
        val minutesMarker = Regex(""""minutes":(\d+)""")
        for (match in lessonMarker.findAll(json)) {
            val window = json.substring(
                match.range.last,
                minOf(json.length, match.range.last + 600)
            )
            minutesMarker.find(window)?.let {
                lessonMinutes[match.groupValues[1]] = it.groupValues[1].toInt()
            }
        }
        assertTrue("expected the full lesson catalogue", lessonMinutes.size > 1000)

        // Programme id -> lessonIds (first lessonIds array after the id,
        // inside the programmes section which precedes lessons).
        val programmeLessons = mutableMapOf<String, List<String>>()
        val programmeSection = json.substringBefore("\"lessons\"")
        for (match in Regex(""""id":"([^"]+)","title":""").findAll(programmeSection)) {
            val idsStart = programmeSection.indexOf("\"lessonIds\":[", match.range.last)
            if (idsStart < 0) continue
            val idsEnd = programmeSection.indexOf(']', idsStart)
            val idsText = programmeSection.substring(idsStart, idsEnd)
            programmeLessons[match.groupValues[1]] =
                Regex(""""([^"]+)"""").findAll(idsText)
                    .map { it.groupValues[1] }
                    .filter { it != "lessonIds" }
                    .toList()
        }

        assertEquals(35, CourseGuide.programmes.size)
        for (guide in CourseGuide.programmes) {
            val lessonIds = programmeLessons[guide.id]
            assertNotNull("guided programme ${guide.id} missing from pack", lessonIds)
            assertEquals(
                "lessonCount for ${guide.id}",
                lessonIds!!.size, guide.lessonCount
            )
            val packSum = lessonIds.sumOf { lessonMinutes[it] ?: 0 }
            assertEquals(
                "minutesEstimate for ${guide.id} (${guide.originalTitle})",
                packSum, guide.minutesEstimate
            )
        }
    }

    @Test
    fun guideCopy_hasNoNamedOverpromises() {
        val banned = listOf(
            "reliable come",
            "quieter barking\"",
            "lifesaving",
            "stop at every road",
            "walk beside you with the leash off",
            "without running away",
            "not grabbing dropped medicine or chocolate",
            "fixing problems: biting",
            "building up to being alone calmly",
            "stop departure cues (keys, shoes) triggering panic",
            "do not surface it without review",
            "do not present those lessons as ready",
            "see its lessonguide.note"
        )
        val allText = buildString {
            CourseGuide.programmes.forEach { g ->
                append(g.ownerTitle).append('\n').append(g.subtitle).append('\n')
                    .append(g.whoFor).append('\n').append(g.outcome).append('\n')
                    .append(g.whyNow).append('\n').append(g.needs.joinToString("\n"))
                    .append('\n').append(g.beforeText).append('\n')
                    .append(g.afterText).append('\n').append(g.contentNote).append('\n')
            }
            CourseGuide.lessons.forEach { g ->
                append(g.plainTitle).append('\n').append(g.subtitle).append('\n')
                    .append(g.outcome).append('\n').append(g.why).append('\n')
                    .append(g.needs.joinToString("\n")).append('\n')
                    .append(g.note).append('\n')
            }
        }.lowercase()
        for (phrase in banned) {
            assertFalse("guide copy still contains banned overpromise: $phrase", phrase in allText)
        }
        // The barking lesson must say it rewards barking, not quiets it.
        val barking = CourseGuide.lesson("gd-lesson-lesson_stop_barking")!!
        assertTrue(barking.outcome.lowercase().contains("praised"))
        assertTrue(barking.note.lowercase().contains("not a general"))
    }

    @Test
    fun safetyBoundaries_areMarkedAsPawCoachNotes() {
        // Added boundaries (not in source steps) must be marked, never
        // passed off as source guidance.
        val come = CourseGuide.lesson("gd-lesson-lesson_come")!!
        assertTrue(come.note.contains("PawCoach note"))
        assertTrue(come.subtitle.lowercase().contains("arm"))
        val biting = CourseGuide.programme("gd-prog-behavior-2")!!
        assertTrue(biting.whoFor.contains("PawCoach note"))
        assertTrue(biting.ownerTitle.lowercase().contains("puppy mouthing"))
        val alone = CourseGuide.lesson("gd-lesson-lesson_learn_to_be_alone")!!
        assertTrue(alone.note.contains("PawCoach note"))
        assertTrue(alone.outcome.contains("10–15"))
        val road = CourseGuide.lesson("gd-lesson-lesson_road_crossing")!!
        assertTrue(road.plainTitle.lowercase().contains("on leash"))
        val leash = CourseGuide.lesson("gd-lesson-lesson_walk_without_leach")!!
        assertTrue(leash.why.lowercase().contains("not taught"))
        val no = CourseGuide.lesson("gd-lesson-lesson_no")!!
        assertTrue(no.why.contains("PawCoach note"))
    }

    @Test
    fun suppressedTip_isFlagged_andOthersAreNot() {
        assertTrue(
            CourseGuide.isSuppressedTip(
                "The dog should be slightly hungry. The week before the class " +
                    "reduce the amount of food by 50%."
            )
        )
        assertFalse(CourseGuide.isSuppressedTip("Ensure a calm atmosphere."))
        assertFalse(CourseGuide.isSuppressedTip(""))
    }

    @Test
    fun lessonDescriptionAndExtraTips_surfaceSourceTextOnce() {
        val tips = listOf(
            "Description line.\\nSecond line.",
            "Tip already shown on a step.",
            "Extra tip never shown before.",
            "The week before the class reduce the amount of food by 50%."
        )
        assertEquals(
            "Description line.\nSecond line.",
            CourseGuide.lessonDescription(tips)
        )
        assertEquals(
            listOf("Extra tip never shown before."),
            CourseGuide.extraLessonTips(tips, listOf("Tip already shown on a step."))
        )
        assertNull(CourseGuide.lessonDescription(emptyList()))
        assertTrue(CourseGuide.extraLessonTips(emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun lessonKinds_understandIsNotCaptionRecap() {
        // Only Emotions is caption-only; owner-behaviour reads are UNDERSTAND.
        val videoRequired = CourseGuide.lessons.filter { it.kind == LessonKind.VIDEO_REQUIRED }
        assertEquals(listOf("gd-lesson-lesson_emotions"), videoRequired.map { it.id })
        assertEquals(
            LessonKind.UNDERSTAND,
            CourseGuide.lesson("gd-lesson-lesson_dont_bite")!!.kind
        )
        assertEquals(
            LessonKind.UNDERSTAND,
            CourseGuide.lesson("gd-lesson-lesson_social_meeting")!!.kind
        )
    }
}
