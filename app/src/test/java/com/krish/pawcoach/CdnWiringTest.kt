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
 * core-pack.json and the published packs verified in CDN-AUDIT.md:
 * 40 GoDog lesson covers/videos, 20 health article covers/thumbs,
 * 3 health topic icons, 9 GoDog programmes reusing first-lesson
 * covers. Everything else must resolve to NO media (quiet/animated
 * fallback), never to a pack path that cannot exist.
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

        val lessonMedia = mediaOf(SearchItemType.LESSON)
        assertEquals(40, lessonMedia.size)
        assertTrue(
            lessonMedia.all {
                it.kind == MediaWiring.SearchMediaKind.LESSON_COVER &&
                    it.programmeId!!.startsWith("gd-prog-")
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

        // Commands resolve via woofz-media.all; breeds resolve to
        // breed-media.all (fallback until that pack publishes);
        // solvers stay quiet.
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
        assertEquals(70, mediaOf(SearchItemType.COMMAND).size)
        assertEquals(0, mediaOf(SearchItemType.SOLVER).size)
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
