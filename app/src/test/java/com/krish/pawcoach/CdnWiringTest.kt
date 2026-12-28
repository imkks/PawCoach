package com.krish.pawcoach

import com.google.gson.Gson
import com.krish.pawcoach.data.AutoDownloadPlanner
import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.MediaWiring
import com.krish.pawcoach.data.PackImagePaths
import com.krish.pawcoach.data.SearchItemType
import com.krish.pawcoach.data.SearchV2
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lane 3 — CDN media wiring. Counts are against the real bundled
 * core-pack.json and the published packs (packs-manifest.json 1.0.0):
 * 40 GoDog lesson covers/videos, 20 health article covers/thumbs,
 * 3 health topic icons, 9 GoDog programmes reusing first-lesson
 * covers, 75 Woofz programme/plan covers, 48 command covers/icons,
 * 815 breed adult+puppy photos. Woofz lessons show their programme
 * cover; orphan-bucket lessons and screens-only commands resolve
 * to NO media (quiet/animated fallback), never to a pack path that
 * cannot exist.
 */
class CdnWiringTest {

    private val pack: ContentPack by lazy {
        val file = listOf(
            File("src/main/assets/core-pack.json"),
            File("app/src/main/assets/core-pack.json")
        ).firstOrNull { it.isFile }
        assertNotNull("core-pack.json not found", file)
        Gson().fromJson(file!!.readText(), ContentPack::class.java)
    }

    @Test
    fun fortyLessonCoversResolveToCoursePackPaths() {
        val withMedia = pack.lessons.filter {
            MediaWiring.hasPublishedLessonMedia(it.programmeId)
        }
        assertEquals(40, withMedia.size)
        assertEquals(1107, pack.lessons.size)
        for (lesson in withMedia) {
            val packId = AutoDownloadPlanner.packIdForProgramme(lesson.programmeId)
            assertNotNull(packId)
            assertTrue(packId!!.startsWith("gd-video."))
            assertEquals(
                "images/lessons/${lesson.id}.webp",
                PackImagePaths.lessonCover(lesson.id).first()
            )
        }
        // No Woofz lesson claims published media.
        assertTrue(
            pack.lessons.filter { it.programmeId.startsWith("wz-") }
                .none { MediaWiring.hasPublishedLessonMedia(it.programmeId) }
        )
    }

    @Test
    fun fortyArticleCoversResolveToHealthAndCertPacks() {
        val withMedia = pack.articles.filter {
            MediaWiring.hasPublishedArticleMedia(it.id)
        }
        assertEquals(40, withMedia.size)
        val health = withMedia.filter { it.id.startsWith("gd-health-") }
        val certs = withMedia.filter { it.id.startsWith("wz-cert-") }
        assertEquals(20, health.size)
        assertEquals(20, certs.size)
        for (article in health) {
            assertEquals(PackImagePaths.HEALTH_PACK_ID, PackImagePaths.packIdForArticle(article.id))
            assertEquals("images/health/${article.id}.webp", PackImagePaths.articleCover(article.id).first())
            assertEquals("images/health/${article.id}_thumb.webp", PackImagePaths.articleThumb(article.id).first())
        }
        for (article in certs) {
            assertEquals(PackImagePaths.WOOFZ_PACK_ID, PackImagePaths.packIdForArticle(article.id))
            assertTrue(PackImagePaths.articleCover(article.id).contains("images/articles/${article.id}.webp"))
            assertTrue(PackImagePaths.articleThumb(article.id).contains("images/articles/${article.id}_thumb.webp"))
        }
    }

    @Test
    fun threeTopicIconsResolveFromCareChipLabels() {
        val labels = listOf("Vaccination", "Ticks & Fleas", "Deworming")
        val topics = labels.map { MediaWiring.healthTopicForLabel(it) }
        assertEquals(listOf("vaccination", "ticks", "worms"), topics)
        assertEquals(MediaWiring.healthTopics, topics)
        for (topic in topics) {
            assertEquals(
                "images/health/topic_$topic.webp",
                PackImagePaths.healthTopic(topic!!).first()
            )
        }
        assertNull(MediaWiring.healthTopicForLabel("All"))
    }

    @Test
    fun nineGodogProgrammesReuseFirstLessonCover() {
        val withCover = pack.programmes.mapNotNull { programme ->
            MediaWiring.programmeCoverLessonId(programme.id, programme.lessonIds)
                ?.let { programme to it }
        }
        assertEquals(9, withCover.size)
        assertEquals(88, pack.programmes.size)
        for ((programme, coverLessonId) in withCover) {
            assertTrue(programme.id.startsWith("gd-prog-"))
            assertEquals(programme.lessonIds.first(), coverLessonId)
            assertNotNull(pack.lesson(coverLessonId))
            assertEquals(
                "images/lessons/$coverLessonId.webp",
                PackImagePaths.lessonCover(coverLessonId).first()
            )
        }
        // Woofz programmes: no cover slot waiting on a missing pack.
        assertTrue(
            pack.programmes.filter { it.id.startsWith("wz-") }.all {
                MediaWiring.programmeCoverLessonId(it.id, it.lessonIds) == null
            }
        )
        assertNull(MediaWiring.programmeCoverLessonId("gd-prog-basic", emptyList()))
    }

    @Test
    fun searchRowsCarryMediaOnlyWherePublished() {
        val items = SearchV2.index(pack).items
        fun mediaOf(type: SearchItemType) = items
            .filter { it.type == type }
            .mapNotNull {
                MediaWiring.searchMedia(
                    kind = it.type.name,
                    id = it.id,
                    programmeId = it.programmeId.takeIf { p -> p.isNotBlank() },
                    coverLessonId = it.coverLessonId.takeIf { c -> c.isNotBlank() }
                )
            }

        // 40 GoDog lessons show their own cover; 303 Woofz lessons
        // show their programme cover; 764 orphan-bucket lessons have
        // no cover anywhere and stay quiet.
        val lessonMedia = mediaOf(SearchItemType.LESSON)
        assertEquals(343, lessonMedia.size)
        assertEquals(
            40,
            lessonMedia.count {
                it.kind == MediaWiring.SearchMediaKind.LESSON_COVER &&
                    it.programmeId!!.startsWith("gd-prog-")
            }
        )
        assertEquals(
            303,
            lessonMedia.count {
                it.kind == MediaWiring.SearchMediaKind.PROGRAMME_COVER &&
                    it.mediaId == it.programmeId &&
                    MediaWiring.hasPublishedWoofzProgrammeCover(it.mediaId)
            }
        )

        val articleMedia = mediaOf(SearchItemType.ARTICLE)
        // SearchV2 indexes the 20 health articles (wz-cert-* are excluded from search).
        assertEquals(20, articleMedia.size)
        assertTrue(
            articleMedia.all {
                it.kind == MediaWiring.SearchMediaKind.ARTICLE_THUMB &&
                    it.mediaId.startsWith("gd-health-")
            }
        )

        val programmeMedia = mediaOf(SearchItemType.PROGRAMME)
        assertEquals(74, programmeMedia.size)
        assertTrue(
            programmeMedia.all {
                it.kind == MediaWiring.SearchMediaKind.PROGRAMME_COVER
            }
        )

        // 48 commands resolve via woofz-media.all (22 screens-only
        // have no file); breeds resolve to breed-media.all;
        // all 23 solvers resolve to solver-media.all (placeholder
        // until upload: Canvas fallback, no queue/boost).
        assertEquals(815, items.count { it.type == SearchItemType.BREED })
        val breedMedia = mediaOf(SearchItemType.BREED)
        assertEquals(815, breedMedia.size)
        assertTrue(
            breedMedia.all {
                it.kind == MediaWiring.SearchMediaKind.BREED_PHOTO &&
                    PackImagePaths.breedImage(it.mediaId).first() ==
                    "breed/${it.mediaId}-adult.webp" &&
                    PackImagePaths.breedPuppyImage(it.mediaId).first() ==
                    "breed/${it.mediaId}-puppy.webp"
            }
        )
        assertEquals(PackImagePaths.BREED_PACK_ID, "breed-media.all")
        assertEquals(48, mediaOf(SearchItemType.COMMAND).size)
        val solverMedia = mediaOf(SearchItemType.SOLVER)
        assertEquals(23, solverMedia.size)
        assertTrue(
            solverMedia.all {
                it.kind == MediaWiring.SearchMediaKind.SOLVER_IMAGE &&
                    PackImagePaths.solverImage(it.mediaId).first() ==
                    "solver/${it.mediaId}.webp"
            }
        )
    }

    @Test
    fun woofzProgrammeCoverGuardIsExactExceptTwoPlans() {
        val guarded = pack.programmes.filter {
            MediaWiring.hasPublishedWoofzProgrammeCover(it.id)
        }
        // 48 wz-prog covers + 29 wz-plan (27 covers; the 2 coverless
        // plans are not named in core-pack, so they keep fallback).
        assertEquals(77, guarded.size)
        assertFalse(
            MediaWiring.hasPublishedWoofzProgrammeCover("wz-prog-orphan-training")
        )
        assertFalse(
            MediaWiring.hasPublishedWoofzProgrammeCover("wz-prog-orphan-plan")
        )
        assertFalse(MediaWiring.hasPublishedWoofzProgrammeCover("gd-prog-basic"))
    }

    @Test
    fun commandGuardMatchesThe48PublishedCovers() {
        assertEquals(48, MediaWiring.publishedCommandIds.size)
        assertEquals(
            48,
            pack.commands.count { MediaWiring.hasPublishedCommandMedia(it.id) }
        )
        // Every guarded id is a real core-pack command, and vice versa
        // the 22 unguarded are exactly the screens-only commands.
        assertTrue(
            MediaWiring.publishedCommandIds.all { id ->
                pack.commands.any { it.id == id }
            }
        )
        assertFalse(MediaWiring.hasPublishedCommandMedia("wz-cmd-not-real"))
        assertFalse(MediaWiring.hasPublishedCommandMedia("cmd-sit"))
    }

    @Test
    fun coverForLessonPicksLessonThenProgrammeThenNothing() {
        val godog = pack.lessons.first { it.programmeId.startsWith("gd-prog-") }
        val woofz = pack.lessons.first {
            it.programmeId.startsWith("wz-prog-") &&
                it.programmeId != "wz-prog-orphan-training" &&
                it.programmeId != "wz-prog-orphan-plan"
        }
        val orphan = pack.lessons.first {
            it.programmeId == "wz-prog-orphan-training" ||
                it.programmeId == "wz-prog-orphan-plan"
        }
        assertEquals(
            MediaWiring.SearchMediaKind.LESSON_COVER,
            MediaWiring.coverForLesson(godog.id, godog.programmeId)?.kind
        )
        val programmeCover =
            MediaWiring.coverForLesson(woofz.id, woofz.programmeId)
        assertEquals(
            MediaWiring.SearchMediaKind.PROGRAMME_COVER, programmeCover?.kind
        )
        assertEquals(woofz.programmeId, programmeCover?.mediaId)
        assertNull(MediaWiring.coverForLesson(orphan.id, orphan.programmeId))
        assertNull(MediaWiring.coverForLesson(woofz.id, null))
        assertNull(MediaWiring.coverForLesson(woofz.id, ""))
    }

    @Test
    fun puppyPhotoOnlyForPuppyAgeGroup() {
        assertTrue(MediaWiring.breedPhotoPuppy("Puppy"))
        assertTrue(MediaWiring.breedPhotoPuppy(" puppy "))
        assertFalse(MediaWiring.breedPhotoPuppy("Young"))
        assertFalse(MediaWiring.breedPhotoPuppy("Adult"))
        assertFalse(MediaWiring.breedPhotoPuppy("Senior"))
        assertFalse(MediaWiring.breedPhotoPuppy(""))
        assertFalse(MediaWiring.breedPhotoPuppy(null))
    }

    @Test
    fun puppyCandidatesFallBackToAdultPhoto() {
        val puppy = PackImagePaths.breedImageCandidates("wz-breed-beagle", true)
        assertEquals("breed/wz-breed-beagle-puppy.webp", puppy.first())
        assertTrue(puppy.contains("breed/wz-breed-beagle-adult.webp"))
        assertTrue(
            puppy.indexOf("breed/wz-breed-beagle-puppy.webp") <
                puppy.indexOf("breed/wz-breed-beagle-adult.webp")
        )
        val adult = PackImagePaths.breedImageCandidates("wz-breed-beagle", false)
        assertEquals("breed/wz-breed-beagle-adult.webp", adult.first())
        assertFalse(adult.any { it.contains("puppy") })
    }

    @Test
    fun breedIdForNameIsExactMatchOnly() {
        val breed = pack.breeds.first()
        assertEquals(
            breed.id,
            MediaWiring.breedIdForName(breed.name, pack.breeds)
        )
        assertEquals(
            breed.id,
            MediaWiring.breedIdForName(
                " ${breed.name.lowercase()} ", pack.breeds
            )
        )
        assertNull(MediaWiring.breedIdForName("Mixed breed", pack.breeds))
        assertNull(MediaWiring.breedIdForName("Other", pack.breeds))
        assertNull(MediaWiring.breedIdForName("Golden x Poodle", pack.breeds))
        assertNull(MediaWiring.breedIdForName("", pack.breeds))
        assertNull(MediaWiring.breedIdForName(null, pack.breeds))
    }

    @Test
    fun woofzLessonsGetNoVideoRowGodogLessonsDo() {
        val godog = pack.lessons.first { it.programmeId.startsWith("gd-prog-") }
        val woofz = pack.lessons.first { it.programmeId.startsWith("wz-") }
        assertTrue(MediaWiring.showLessonVideoRow(godog.programmeId, false))
        assertFalse(MediaWiring.showLessonVideoRow(woofz.programmeId, false))
        // A local file, if one ever exists, still earns its row.
        assertTrue(MediaWiring.showLessonVideoRow(woofz.programmeId, true))
        assertEquals(
            40,
            pack.lessons.count {
                MediaWiring.showLessonVideoRow(it.programmeId, false)
            }
        )
    }
}
