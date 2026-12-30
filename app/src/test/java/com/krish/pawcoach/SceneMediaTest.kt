package com.krish.pawcoach

import com.google.gson.Gson
import com.krish.pawcoach.data.AutoDownloadPlanner
import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.MediaWiring
import com.krish.pawcoach.data.PackImagePaths
import com.krish.pawcoach.data.PackRegistry
import com.krish.pawcoach.data.PackState
import com.krish.pawcoach.data.SceneMedia
import com.krish.pawcoach.data.SearchItemType
import com.krish.pawcoach.data.SearchV2
import com.krish.pawcoach.data.migratePackState
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * scene-media.all wiring (2026-12-28). Zip built — 1,932,877 B,
 * sha256 9c6e7d5f...74b4f, scene/<key>.webp x168 +
 * scene/commands/<id>.webp x22 + manifest.json — upload pending:
 * the packs-manifest entry stays a placeholder (ready 15,
 * never queues/boosts, Canvas/published fallback in every slot).
 * These tests pin the 100% mapping coverage against core-pack.json,
 * the paths, the category/hero keys and the placeholder posture.
 */
class SceneMediaTest {

    private val pack: ContentPack by lazy {
        val file = listOf(
            File("src/main/assets/core-pack.json"),
            File("app/src/main/assets/core-pack.json")
        ).firstOrNull { it.isFile }
        assertNotNull("core-pack.json not found", file)
        Gson().fromJson(file!!.readText(), ContentPack::class.java)
    }

    private val manifest: PackRegistry by lazy {
        val file = listOf(
            File("src/main/assets/packs-manifest.json"),
            File("app/src/main/assets/packs-manifest.json")
        ).firstOrNull { it.isFile }
        assertNotNull("packs-manifest.json not found", file)
        PackRegistry.parseManifest(file!!.readText(Charsets.UTF_8))
    }

    @Test
    fun mappingCoversEveryLessonArticleAndProgramme() {
        assertEquals(1107, pack.lessons.size)
        assertEquals(122, pack.articles.size)
        assertEquals(88, pack.programmes.size)
        assertEquals(
            pack.lessons.map { it.id }.toSet(), SceneMedia.lessonCovers.keys
        )
        assertEquals(
            pack.articles.map { it.id }.toSet(), SceneMedia.articleCovers.keys
        )
        assertEquals(
            pack.programmes.map { it.id }.toSet(),
            SceneMedia.programmeCovers.keys
        )
        // Every mapped key is a real file key in the pack.
        val mapped = SceneMedia.lessonCovers.values +
            SceneMedia.articleCovers.values + SceneMedia.programmeCovers.values
        assertTrue(mapped.all { SceneMedia.hasSceneKey(it) })
        assertTrue(mapped.all { it in SceneMedia.coverKeys })
        // 112 laneB covers; special-exam is the one unused by mapping
        // (kept for exam/progress surfaces).
        assertEquals(112, SceneMedia.coverKeys.size)
        assertEquals(
            setOf("special-exam"),
            SceneMedia.coverKeys.toSet() - mapped.toSet()
        )
        assertNull(SceneMedia.lessonCoverKey("no-such-lesson"))
        assertNull(SceneMedia.articleCoverKey("no-such-article"))
        assertNull(SceneMedia.programmeCoverKey("no-such-programme"))
    }

    @Test
    fun sceneKeysAndCommandCoversAreExact() {
        assertEquals(168, SceneMedia.sceneKeys.size)
        assertEquals(168, SceneMedia.sceneKeys.toSet().size)
        assertEquals(22, SceneMedia.commandIds.size)
        assertTrue(SceneMedia.sceneKeys.none { it in SceneMedia.commandIds })
        // The 22 are exactly the commands with no woofz-media cover:
        // 48 published + 22 scene = all 70 core-pack commands.
        assertEquals(70, pack.commands.size)
        assertTrue(
            pack.commands.all { MediaWiring.hasCommandMedia(it.id) }
        )
        assertEquals(
            pack.commands.map { it.id }.toSet() -
                MediaWiring.publishedCommandIds,
            SceneMedia.commandIds
        )
        assertEquals(
            "scene/today_hero_golden.webp",
            PackImagePaths.sceneImage("today_hero_golden").first()
        )
        val cmd = SceneMedia.commandIds.first()
        assertEquals(
            "scene/commands/$cmd.webp",
            PackImagePaths.sceneCommandImage(cmd).first()
        )
        assertEquals(PackImagePaths.SCENE_PACK_ID, "scene-media.all")
        assertEquals(SceneMedia.PACK_ID, PackImagePaths.SCENE_PACK_ID)
    }

    @Test
    fun categoryAndHeroKeysResolve() {
        assertEquals(4, SceneMedia.shelfKeys.size)
        assertEquals(8, SceneMedia.deeperKeys.size)
        assertEquals(8, SceneMedia.readingKeys.size)
        val categoryKeys = SceneMedia.shelfKeys.values +
            SceneMedia.deeperKeys.values + SceneMedia.readingKeys.values
        assertEquals(20, categoryKeys.toSet().size)
        assertTrue(categoryKeys.all { SceneMedia.hasSceneKey(it) })
        assertEquals("shelf-commands", SceneMedia.shelfKey("Commands"))
        assertEquals(
            "deeper-home-alone", SceneMedia.deeperKey("Home alone")
        )
        assertEquals(
            "reading-safety", SceneMedia.readingKey("Safety")
        )
        assertNull(SceneMedia.shelfKey("Nope"))
        // Reading keys cover exactly the Train reading categories.
        assertEquals(
            setOf(
                "Essential", "Socialization", "Safety", "Nutrition Basics",
                "Nutrition Advanced", "Grooming", "Games", "Relaxation"
            ),
            SceneMedia.readingKeys.keys
        )
        // LaneC heroes/spots named at call sites are real keys.
        val heroes = listOf(
            "today_hero_golden", "today_hero_border_collie",
            "today_hero_dachshund", "onboarding_welcome_corgi",
            "onboarding_building_plan_poodle",
            "onboarding_plan_ready_shepherd", "tool_clicker_beagle",
            "tool_whistle_husky", "tool_walk_harness_shiba",
            "care_health_frenchie", "care_vet_labrador",
            "care_grooming_bichon", "care_nutrition_cavalier",
            "walk_tracker_pug", "walk_route_dalmatian",
            "exam_quiz_boxer", "quiz_correct_corgi",
            "celebration_puppy_golden", "celebration_graduation_collie",
            "puppy_training_aussie", "puppy_chihuahua"
        )
        assertTrue(heroes.all { SceneMedia.hasSceneKey(it) })
        assertTrue(
            SceneMedia.breedSpotKeys.all { SceneMedia.hasSceneKey(it) }
        )
        assertEquals(
            SceneMedia.breedSpotKey(3), SceneMedia.breedSpotKey(3)
        )
    }

    @Test
    fun searchAndLessonSlotsResolveSceneCovers() {
        // Every lesson slot (orphan buckets included) resolves.
        for (lesson in pack.lessons) {
            val cover = MediaWiring.coverForLesson(
                lesson.id, lesson.programmeId
            )
            assertNotNull(lesson.id, cover)
            assertEquals(
                MediaWiring.SearchMediaKind.SCENE_COVER, cover!!.kind
            )
            assertEquals(lesson.id, cover.mediaId)
        }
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
        assertEquals(
            items.count { it.type == SearchItemType.LESSON },
            mediaOf(SearchItemType.LESSON).size
        )
        assertEquals(
            items.count { it.type == SearchItemType.ARTICLE },
            mediaOf(SearchItemType.ARTICLE).size
        )
        assertEquals(
            items.count { it.type == SearchItemType.PROGRAMME },
            mediaOf(SearchItemType.PROGRAMME).size
        )
        assertEquals(70, mediaOf(SearchItemType.COMMAND).size)
    }

    @Test
    fun publishedPostureQueuesAndBoosts() {
        val entry = manifest.byId("scene-media.all")
        assertNotNull(entry)
        entry!!
        assertFalse(entry.isPlaceholder)
        assertEquals("1.0.0", entry.version)
        assertEquals("9c6e7d5fa5ea46f1b1e994b82a13a8425db9af572672a606118a5d5a95574b4f", entry.sha256)
        assertEquals("webp", entry.mediaTypes)
        assertEquals(1.84, entry.estSizeMb!!, 0.001)
        assertTrue(entry.status.contains("published"))
        // Ready 16 including scene + demo-video.
        val ready = manifest.downloadable().filter { !it.isPlaceholder }
        assertEquals(16, ready.size)
        assertTrue(ready.any { it.id == "scene-media.all" })
        assertTrue(AutoDownloadPlanner.isAutoDownloadable(entry))
        assertTrue(AutoDownloadPlanner.isBoostable(entry))
        assertTrue(PackImagePaths.isImageOnlyPack(entry))
        assertEquals(
            PackState.NotDownloaded, migratePackState(null, entry).state
        )
        val queue = AutoDownloadPlanner.queue(
            entries = manifest.entries,
            pathProgrammeIds = listOf("gd-prog-essential"),
            installedIds = emptySet(),
            boostPackId = "scene-media.all",
            frontPackIds = AutoDownloadPlanner.imageFrontPackIds(
                manifest.entries
            ),
            imagePackIds = AutoDownloadPlanner.imagePackIds(manifest.entries)
        ).map { it.id }
        assertTrue("scene-media.all" in queue)
        assertEquals(16, queue.size)
        assertTrue(
            "scene-media.all" in
                AutoDownloadPlanner.imageFrontPackIds(manifest.entries)
        )
        // Built-in registry carries it too, still placeholder.
        val builtIn = PackRegistry.builtIn().byId("scene-media.all")
        assertNotNull(builtIn)
        assertTrue(builtIn!!.isPlaceholder)
    }

    @Test
    fun publishedScenePackFrontsAfterSolverBeforeBreed() {
        // As it will publish: 1.0.0, real checksum, 1.84 MB webp.
        val published = manifest.byId("scene-media.all")!!.copy(
            version = "1.0.0",
            sha256 = "9c6e7d5fa5ea46f1b1e994b82a13a8425db9af572672a606118a5d5a95574b4f",
            status = "published on Cloudflare R2"
        )
        assertFalse(published.isPlaceholder)
        assertTrue(AutoDownloadPlanner.isBoostable(published))
        assertTrue(PackImagePaths.isImageOnlyPack(published))
        val entries = manifest.entries.map {
            if (it.id == published.id) published else it
        }
        assertEquals(
            listOf(
                "health-media.all", "woofz-media.all", "solver-media.all",
                "scene-media.all"
            ),
            AutoDownloadPlanner.imageFrontPackIds(entries)
        )
        val queue = AutoDownloadPlanner.queue(
            entries = entries,
            pathProgrammeIds = listOf("gd-prog-essential", "gd-prog-basic"),
            installedIds = emptySet(),
            boostPackId = "gd-video.games",
            frontPackIds = AutoDownloadPlanner.imageFrontPackIds(entries),
            imagePackIds = AutoDownloadPlanner.imagePackIds(entries)
        ).map { it.id }
        assertEquals(
            listOf(
                "health-media.all", "woofz-media.all", "solver-media.all",
                "scene-media.all", "gd-video.games", "breed-media.all",
                "gd-video.essential", "gd-video.basic"
            ),
            queue.take(8)
        )
        assertEquals(16, queue.size)
        assertEquals(queue.size, queue.toSet().size)
    }
}
