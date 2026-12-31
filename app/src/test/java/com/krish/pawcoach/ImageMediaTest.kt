package com.krish.pawcoach

import com.krish.pawcoach.data.AutoDownloadPlanner
import com.krish.pawcoach.data.ImageSlotState
import com.krish.pawcoach.data.PackImagePaths
import com.krish.pawcoach.data.PackManifestEntry
import com.krish.pawcoach.data.imageSampleSize
import com.krish.pawcoach.data.imageSlotState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v5 Lane 2 — images don't come.
 *
 * The expected paths below are the ACTUAL zip entries verified
 * 2026-12-27 by downloading all 10 published packs from the CDN base in
 * FeatureFlags (every SHA-256 matched the bundled manifest):
 *   gd-video.essential: images/lessons/gd-lesson-lesson_good_dog.webp,
 *     images/steps/gd-lesson-lesson_good_dog_1.webp, video/...mp4
 *   health-media.all: images/health/gd-health-<id>.webp (+ _thumb),
 *     images/health/topic_vaccination.webp
 * Coverage in those packs: lesson covers 40/40, step images 131/147,
 * article covers 20/122 (gd-health-* only). These tests pin the app's
 * side of that layout so resolver and builder cannot drift again.
 */
class ImageMediaTest {

    private fun pack(
        id: String,
        sizeMb: Double = 10.0,
        contentType: String = "lesson_video",
        mediaTypes: String = "mp4+webp",
        delivery: String = "cdn-one-time",
        version: String = "1.0.0",
        sha256: String = "a".repeat(64)
    ) = PackManifestEntry(
        id = id, name = id, contentType = contentType, mediaTypes = mediaTypes,
        estSizeMb = sizeMb, delivery = delivery, version = version, sha256 = sha256
    )

    /** The 10 real packs, manifest order, plus core + placeholders. */
    private fun manifest() = listOf(
        pack("core", delivery = "bundled", sha256 = ""),
        pack("gd-video.essential", 10.98),
        pack("gd-video.basic", 21.54),
        pack("gd-video.puppy", 16.23),
        pack("gd-video.behavior", 18.57),
        pack("gd-video.behavior-2", 29.57),
        pack("gd-video.socialization", 11.82),
        pack("gd-video.safety", 8.09),
        pack("gd-video.games", 14.77),
        pack("gd-video.games-2", 11.32),
        pack(
            "health-media.all", 0.53,
            contentType = "health_media", mediaTypes = "webp"
        ),
        pack("breed-media.all", version = "0.1.0-placeholder", sha256 = ""),
        pack("lang.de", version = "0.1.0-placeholder", sha256 = "")
    )

    // ---- canonical paths == real pack zip layout ------------------------

    @Test
    fun lessonCoverPathMatchesPackLayout() {
        assertEquals(
            "images/lessons/gd-lesson-lesson_good_dog.webp",
            PackImagePaths.lessonCover("gd-lesson-lesson_good_dog").first()
        )
    }

    @Test
    fun stepImagePathMatchesPackLayout() {
        assertEquals(
            "images/steps/gd-lesson-lesson_good_dog_1.webp",
            PackImagePaths.stepImage("gd-lesson-lesson_good_dog", 1).first()
        )
        assertEquals(
            "images/steps/gd-lesson-lesson_no_6.webp",
            PackImagePaths.stepImage("gd-lesson-lesson_no", 6).first()
        )
    }

    @Test
    fun articleCoverAndThumbPathsMatchPackLayout() {
        // Real id from core-pack.json; case must be preserved verbatim.
        val id = "gd-health-ca6Wd5m7rO4pIUx8HB0h"
        assertEquals(
            "images/health/gd-health-ca6Wd5m7rO4pIUx8HB0h.webp",
            PackImagePaths.articleCover(id).first()
        )
        assertEquals(
            "images/health/gd-health-ca6Wd5m7rO4pIUx8HB0h_thumb.webp",
            PackImagePaths.articleThumb(id).first()
        )
        // Thumb falls back to the full cover when no _thumb shipped.
        assertTrue(
            "images/health/gd-health-ca6Wd5m7rO4pIUx8HB0h.webp" in
                PackImagePaths.articleThumb(id)
        )
    }

    @Test
    fun healthTopicAndBreedPaths() {
        assertEquals(
            "images/health/topic_vaccination.webp",
            PackImagePaths.healthTopic("Vaccination").first()
        )
        // breed-media.all 1.0.0 layout first, legacy layout as fallback.
        assertEquals(
            "breed/wz-breed-affenpinscher-adult.webp",
            PackImagePaths.breedImage("wz-breed-affenpinscher").first()
        )
        assertTrue(
            "images/breeds/wz-breed-affenpinscher.webp" in
                PackImagePaths.breedImage("wz-breed-affenpinscher")
        )
        assertEquals(
            "breed/wz-breed-affenpinscher-puppy.webp",
            PackImagePaths.breedPuppyImage("wz-breed-affenpinscher").first()
        )
        assertTrue(
            "images/breeds/wz-breed-affenpinscher_puppy.webp" in
                PackImagePaths.breedPuppyImage("wz-breed-affenpinscher")
        )
    }

    @Test
    fun webpIsPreferredAndExtensionsCoverFallbacks() {
        assertEquals(
            listOf("webp", "jpg", "jpeg", "png"),
            PackImagePaths.EXTENSIONS
        )
        val candidates = PackImagePaths.lessonCover("gd-lesson-lesson_sit")
        assertEquals(4, candidates.size)
        assertTrue(candidates.all { it.startsWith("images/lessons/gd-lesson-lesson_sit.") })
    }

    @Test
    fun everyManifestImagePackResolvesToExpectedLayout() {
        // Each published pack's images must be addressable by the paths
        // above: course packs via lesson/step, health via article/topic.
        for (entry in manifest().filter { AutoDownloadPlanner.isAutoDownloadable(it) }) {
            when {
                entry.id.startsWith("gd-video.") -> {
                    assertTrue(
                        PackImagePaths.lessonCover("gd-lesson-x").first()
                            .startsWith("images/lessons/")
                    )
                    assertTrue(
                        PackImagePaths.stepImage("gd-lesson-x", 1).first()
                            .startsWith("images/steps/")
                    )
                }
                entry.id == PackImagePaths.HEALTH_PACK_ID -> {
                    assertTrue(
                        PackImagePaths.articleCover("gd-health-x").first()
                            .startsWith("images/health/")
                    )
                    assertTrue(
                        PackImagePaths.healthTopic("ticks").first()
                            .startsWith("images/health/topic_")
                    )
                }
                else -> throw AssertionError("unexpected published pack ${entry.id}")
            }
        }
    }

    // ---- candidate matching (exact, then case-insensitive) --------------

    @Test
    fun matchCandidateExactWins() {
        val existing = setOf(
            "images/health/gd-health-ABC.webp",
            "images/health/gd-health-abc.webp"
        )
        assertEquals(
            "images/health/gd-health-ABC.webp",
            PackImagePaths.matchCandidate(
                PackImagePaths.articleCover("gd-health-ABC"), existing
            )
        )
    }

    @Test
    fun matchCandidateCaseInsensitiveFallback() {
        val existing = setOf("images/steps/GD-LESSON-LESSON_SIT_1.WEBP")
        assertEquals(
            "images/steps/GD-LESSON-LESSON_SIT_1.WEBP",
            PackImagePaths.matchCandidate(
                PackImagePaths.stepImage("gd-lesson-lesson_sit", 1), existing
            )
        )
    }

    @Test
    fun matchCandidateMissingIsNull() {
        assertNull(
            PackImagePaths.matchCandidate(
                PackImagePaths.stepImage("gd-lesson-lesson_trust", 1),
                setOf("images/lessons/gd-lesson-lesson_trust.webp")
            )
        )
    }

    // ---- which pack carries an image ------------------------------------

    @Test
    fun healthAndCertificateArticlesHaveACoverPack() {
        assertEquals(
            "health-media.all",
            PackImagePaths.packIdForArticle("gd-health-ca6Wd5m7rO4pIUx8HB0h")
        )
        assertEquals(
            "woofz-media.all",
            PackImagePaths.packIdForArticle("wz-cert-123")
        )
        // Theory articles have no cover pack today: fallback only.
        assertNull(PackImagePaths.packIdForArticle("wz-article-123"))
        assertNull(PackImagePaths.packIdForArticle("gd-article-123"))
    }

    @Test
    fun programmeMapsToItsCoursePack() {
        assertEquals(
            "gd-video.essential",
            AutoDownloadPlanner.packIdForProgramme("gd-prog-essential")
        )
        assertEquals(
            "gd-video.behavior-2",
            AutoDownloadPlanner.packIdForProgramme("gd-prog-behavior-2")
        )
        assertNull(AutoDownloadPlanner.packIdForProgramme("wz-prog-essential"))
    }

    // ---- fallback logic: never empty, never wait forever ----------------

    @Test
    fun slotStateReadyWhenFileExists() {
        assertEquals(
            ImageSlotState.READY,
            imageSlotState(hasImageFile = true, hasPack = true, packInstalled = true)
        )
        assertEquals(
            ImageSlotState.READY,
            imageSlotState(hasImageFile = true, hasPack = false, packInstalled = false)
        )
    }

    @Test
    fun slotStateArrivingOnlyWhilePackMissing() {
        assertEquals(
            ImageSlotState.ARRIVING,
            imageSlotState(hasImageFile = false, hasPack = true, packInstalled = false)
        )
    }

    @Test
    fun slotStateFallbackOnlyWhenWaitingCannotHelp() {
        // Pack installed but file absent: source never shipped this
        // image (16 GoDog steps, e.g. lesson_trust) — do not wait.
        assertEquals(
            ImageSlotState.FALLBACK_ONLY,
            imageSlotState(hasImageFile = false, hasPack = true, packInstalled = true)
        )
        // No pack exists for this image at all (Woofz, breeds, articles).
        assertEquals(
            ImageSlotState.FALLBACK_ONLY,
            imageSlotState(hasImageFile = false, hasPack = false, packInstalled = false)
        )
    }

    // ---- image packs land first, path order preserved after -------------

    @Test
    fun healthImagePackIsTheOnlyFrontPack() {
        assertEquals(
            listOf("health-media.all"),
            AutoDownloadPlanner.imageFrontPackIds(manifest())
        )
    }

    @Test
    fun fatImagePackDoesNotJumpThePath() {
        val entries = manifest() + pack(
            "breed-media.all", 40.0,
            contentType = "breed_media", mediaTypes = "webp"
        )
        assertEquals(
            listOf("health-media.all"),
            AutoDownloadPlanner.imageFrontPackIds(entries)
        )
        // Over the image-tier cap too: queues in manifest order.
        assertEquals(emptyList<String>(), AutoDownloadPlanner.imagePackIds(entries))
    }

    @Test
    fun breedPackQueuesAfterTinyPacksAndBoostAheadOfVideo() {
        // As published: breed-media.all 1.0.0, 20.33 MB, webp only.
        val entries = manifest().filter { it.id != "breed-media.all" } + listOf(
            pack(
                "woofz-media.all", 0.82,
                contentType = "illustration", mediaTypes = "webp"
            ),
            pack(
                "breed-media.all", 20.33,
                contentType = "breed_media", mediaTypes = "webp"
            )
        )
        // Tiny tier, smallest first; breed is NOT in it.
        assertEquals(
            listOf("health-media.all", "woofz-media.all"),
            AutoDownloadPlanner.imageFrontPackIds(entries)
        )
        assertEquals(
            listOf("breed-media.all"),
            AutoDownloadPlanner.imagePackIds(entries)
        )
        val queue = AutoDownloadPlanner.queue(
            entries = entries,
            pathProgrammeIds = listOf("gd-prog-essential", "gd-prog-basic"),
            installedIds = emptySet(),
            boostPackId = "gd-video.games",
            frontPackIds = AutoDownloadPlanner.imageFrontPackIds(entries),
            imagePackIds = AutoDownloadPlanner.imagePackIds(entries)
        ).map { it.id }
        // Tiny packs, then the boost, then breed photos, then path video.
        assertEquals(
            listOf(
                "health-media.all", "woofz-media.all", "gd-video.games",
                "breed-media.all", "gd-video.essential", "gd-video.basic"
            ),
            queue.take(6)
        )
        assertEquals(queue.size, queue.toSet().size)
    }

    @Test
    fun placeholderBreedPackNeverQueuesOrBoosts() {
        // Today's manifest: breed-media.all is a placeholder (zip built,
        // upload pending) — no queue slot, and a visible breed slot
        // boosting it must no-op instead of chasing a 404.
        assertEquals(
            emptyList<String>(),
            AutoDownloadPlanner.imagePackIds(manifest())
        )
        val placeholder = manifest().first { it.id == "breed-media.all" }
        assertFalse(AutoDownloadPlanner.isBoostable(placeholder))
        assertFalse(AutoDownloadPlanner.isBoostable(null))
        assertTrue(
            AutoDownloadPlanner.isBoostable(
                pack(
                    "breed-media.all", 20.33,
                    contentType = "breed_media", mediaTypes = "webp"
                )
            )
        )
    }

    @Test
    fun queueFrontsHealthThenPathCoursesInOrder() {
        val queue = AutoDownloadPlanner.queue(
            entries = manifest(),
            pathProgrammeIds = listOf("gd-prog-essential", "gd-prog-basic"),
            installedIds = emptySet(),
            frontPackIds = AutoDownloadPlanner.imageFrontPackIds(manifest())
        ).map { it.id }
        assertEquals(
            listOf("health-media.all", "gd-video.essential", "gd-video.basic"),
            queue.take(3)
        )
        assertEquals(10, queue.size)
        assertEquals(queue.size, queue.toSet().size)
    }

    @Test
    fun frontImagePackBeatsBoostAndInstalledFrontPackIsSkipped() {
        val boosted = AutoDownloadPlanner.queue(
            entries = manifest(),
            pathProgrammeIds = listOf("gd-prog-essential"),
            installedIds = emptySet(),
            boostPackId = "gd-video.games",
            frontPackIds = listOf("health-media.all")
        ).map { it.id }
        // Image-first: 0.53 MB health lands in seconds even when the
        // owner just opened a lesson in another course.
        assertEquals(
            listOf("health-media.all", "gd-video.games", "gd-video.essential"),
            boosted.take(3)
        )

        val installed = AutoDownloadPlanner.queue(
            entries = manifest(),
            pathProgrammeIds = listOf("gd-prog-essential"),
            installedIds = setOf("health-media.all"),
            frontPackIds = listOf("health-media.all")
        ).map { it.id }
        assertFalse("health-media.all" in installed)
        assertEquals("gd-video.essential", installed.first())
    }

    @Test
    fun isImageOnlyPackRejectsVideoAndPlaceholderPacks() {
        assertTrue(
            PackImagePaths.isImageOnlyPack(
                pack("health-media.all", 0.53, "health_media", "webp")
            )
        )
        assertFalse(PackImagePaths.isImageOnlyPack(pack("gd-video.basic", 21.54)))
        assertFalse(
            PackImagePaths.isImageOnlyPack(
                pack(
                    "breed-media.all", 1.0, "breed_media", "webp",
                    version = "0.1.0-placeholder", sha256 = ""
                )
            )
        )
    }

    // ---- downsampling -----------------------------------------------------

    @Test
    fun sampleSizeKeepsPackImagesFullQuality() {
        // Real pack sizes: health 960x615, lesson cover 480x480.
        assertEquals(1, imageSampleSize(960, 615, 1080))
        assertEquals(1, imageSampleSize(480, 480, 720))
        assertEquals(2, imageSampleSize(960, 615, 480))
    }

    @Test
    fun sampleSizeTamesOversizedFutureImages() {
        assertEquals(4, imageSampleSize(4000, 3000, 1080))
        assertEquals(8, imageSampleSize(8000, 8000, 1080))
        assertEquals(1, imageSampleSize(0, 0, 1080))
        assertEquals(1, imageSampleSize(960, 615, 0))
    }
}
