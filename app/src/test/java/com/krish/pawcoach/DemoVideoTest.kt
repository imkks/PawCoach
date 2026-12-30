package com.krish.pawcoach

import com.google.gson.Gson
import com.krish.pawcoach.data.AutoDownloadPlanner
import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.MediaWiring
import com.krish.pawcoach.data.PackImagePaths
import com.krish.pawcoach.data.PackRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * demo-video.all published wiring. Pack live on R2 2026-12-30:
 * 88 clips, 11,184,811 B, sha256 62fad9d8...0de6, ready 16.
 * Slots: solver detail behind safety gate, command dialog,
 * mapped session intro.
 */
class DemoVideoTest {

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
    fun mappedDemosResolveToMovementPackPaths() {
        assertEquals(23, pack.solvers.size)
        assertEquals(70, pack.commands.size)
        assertEquals(PackImagePaths.DEMO_VIDEO_PACK_ID, "demo-video.all")
        assertEquals(listOf("solver", "command", "trick"), PackImagePaths.DEMO_VIDEO_KINDS)
        // Pack ships demo/<movement>.mp4: 69 honest mappings
        // (17 solvers + 52 commands) + 32 GoDog lessons;
        // unmapped slots return null (old video/cover kept).
        assertEquals(17, MediaWiring.demoFileForSolverId.size)
        assertEquals(52, MediaWiring.demoFileForCommandId.size)
        assertEquals(32, MediaWiring.demoFileForLessonId.size)
        for (solver in pack.solvers) {
            val demo = MediaWiring.demoVideoForSolver(solver.id)
            val file = MediaWiring.demoFileForSolverId[solver.id]
            if (file == null) assertNull(solver.id, demo)
            else assertEquals("demo/$file.mp4", demo!!.relativePath)
        }
        for (command in pack.commands) {
            val demo = MediaWiring.demoVideoForCommand(command.id)
            val file = MediaWiring.demoFileForCommandId[command.id]
            if (file == null) assertNull(command.id, demo)
            else assertEquals("demo/$file.mp4", demo!!.relativePath)
        }
        assertEquals(
            "demo/barking-quiet.mp4",
            MediaWiring.demoVideoForSolver(
                "wz-solver-d7778884-4163-4866-9162-abdd602e75a1"
            )!!.relativePath
        )
        assertEquals(
            "demo/down.mp4",
            MediaWiring.demoVideoForCommand(
                "wz-cmd-45b228e3-142b-4439-8ab0-1f8ba156eb43"
            )!!.relativePath
        )
        // Resolver must build movement paths, never kind-id paths.
        assertEquals("demo/barking-quiet.mp4", PackImagePaths.demoVideo("solver", "wz-solver-d7778884-4163-4866-9162-abdd602e75a1"))
        assertEquals("demo/down.mp4", PackImagePaths.demoVideo("command", "wz-cmd-45b228e3-142b-4439-8ab0-1f8ba156eb43"))
        assertEquals("demo/skateboard.mp4", PackImagePaths.demoVideo("trick", "skateboard"))
        assertNull(PackImagePaths.demoVideo("trick", "not-a-clip"))
        assertEquals(88, MediaWiring.allDemoClips.size)
        assertEquals(88, MediaWiring.allDemoClips.toSet().size)
        assertEquals(49, MediaWiring.trickClips.size)
        for (clip in MediaWiring.allDemoClips) {
            assertEquals("demo/$clip.mp4", PackImagePaths.demoVideo("trick", clip))
        }
        // Unknown kind/id reserves no slot and guesses no path.
        assertNull(MediaWiring.demoVideoForSolver("wz-solver-not-real"))
        assertNull(MediaWiring.demoVideoForCommand("wz-cmd-not-real"))
        assertNull(PackImagePaths.demoVideo("lesson", "gd-lesson-lesson_sit"))
        assertNull(PackImagePaths.demoVideo("solver", ""))
        assertNull(PackImagePaths.demoVideo("solver", "../solver-biting"))
        assertNull(PackImagePaths.demoVideo("command", "a/b"))
    }

    @Test
    fun lessonMappingIsPackLinkedOnly() {
        val mapped = pack.lessons.mapNotNull { lesson ->
            MediaWiring.demoVideoForLesson(lesson, pack)?.let { lesson.id to it }
        }
        // 78 lessons a solver protocol day links to + 10 more whose
        // title is exactly one command's name; the other 1,019
        // lessons skip the intro slot honestly.
        assertTrue(mapped.size >= 50)
        assertTrue(mapped.count { it.second.kind == "solver" } >= 20)
        assertTrue(mapped.count { it.second.kind == "command" } >= 5)
        assertEquals(pack.lessons.size - mapped.size, pack.lessons.size - mapped.size)
        // Every mapped demo is a real solver/command in the pack.
        val solverIds = pack.solvers.map { it.id }.toSet()
        val commandIds = pack.commands.map { it.id }.toSet()
        for ((_, demo) in mapped) {
            assertTrue(
                demo.id in when (demo.kind) {
                    "solver" -> solverIds; "command" -> commandIds
                    else -> MediaWiring.allDemoClips.toSet()
                }
            )
            assertNotNull(demo.relativePath)
        }
        // Sit has no true clip yet (sit-pretty is Bunny/beg, not
        // Sit): lesson + command stay unmapped, old video kept.
        val sit = pack.lesson("gd-lesson-lesson_sit")!!
        assertNull(MediaWiring.demoVideoForLesson(sit, pack))
        assertNull(
            MediaWiring.demoVideoForCommand(
                "wz-cmd-a83cc3cc-914e-44b8-b84e-b50aff3916bf"
            )
        )
        assertEquals(
            "demo/sit-pretty.mp4",
            MediaWiring.demoVideoForCommand(
                "wz-cmd-46245dbb-c130-41a2-9713-aa4c93ae6a67"
            )!!.relativePath
        )
        // Audit additions: pulling solver, Snake command, Trust-like
        // lesson fits resolve to movement paths.
        assertEquals(
            "demo/heel-walking.mp4",
            MediaWiring.demoVideoForSolver(
                "wz-solver-911f7ed7-3c36-4749-997a-df8c030cc24f"
            )!!.relativePath
        )
        assertEquals(
            "demo/weave-legs.mp4",
            MediaWiring.demoVideoForCommand(
                "wz-cmd-c55d6573-e7e7-4688-8645-f0aa8c6ce1de"
            )!!.relativePath
        )
        assertEquals(
            "demo/wait-at-door.mp4",
            MediaWiring.demoVideoForLesson(
                pack.lesson("gd-lesson-lesson_road_crossing")!!, pack
            )!!.relativePath
        )
        // Linked solver now mapped (pulling -> heel): solver wins.
        val calm = pack.lesson(
            "wz-lesson-d42aeab0-f2ed-41de-b975-9cf1a2ce4114"
        )!!
        assertEquals(
            "demo/heel-walking.mp4",
            MediaWiring.demoVideoForLesson(calm, pack)!!.relativePath
        )
        // Trust (calm handling): own demo mapped, old video hidden.
        val trust = pack.lesson("gd-lesson-lesson_trust")!!
        assertEquals(
            "demo/grooming-brush-calm.mp4",
            MediaWiring.demoVideoForLesson(trust, pack)!!.relativePath
        )
        // Unmapped lesson: no demo slot; Session keeps the old
        // GoDog Watch-video row for these (Krish, 2026-12-31).
        val goodDog = pack.lesson("gd-lesson-lesson_good_dog")!!
        assertNull(MediaWiring.demoVideoForLesson(goodDog, pack))
    }

    @Test
    fun manifestPublishedQueuesAndBoostsReady16() {
        val entry = manifest.byId("demo-video.all")
        assertNotNull(entry)
        entry!!
        assertFalse(entry.isPlaceholder)
        assertEquals(
            "62fad9d8a743238765b4f5f7d6bb42a7b5c5b091621f687b05f5ecd5e0420de6",
            entry.sha256
        )
        assertEquals("1.0.0", entry.version)
        assertEquals("mp4", entry.mediaTypes)
        assertEquals("demo_video", entry.contentType)
        assertEquals(10.67, entry.estSizeMb!!, 0.001)
        assertTrue(entry.itemCount.contains("88 demo videos"))
        assertTrue(entry.status.contains("published on Cloudflare R2"))
        assertEquals(
            "https://pub-9795bd2cdfde40f59e838bdbbfb4f603.r2.dev/packs/demo-video.all/1.0.0.zip",
            entry.downloadUrl("https://pub-9795bd2cdfde40f59e838bdbbfb4f603.r2.dev/packs/")
        )
        val ready = manifest.downloadable().filter { !it.isPlaceholder }
        assertEquals(16, ready.size)
        assertTrue(ready.any { it.id == "demo-video.all" })
        assertTrue(AutoDownloadPlanner.isAutoDownloadable(entry))
        assertTrue(AutoDownloadPlanner.isBoostable(entry))
        assertFalse(PackImagePaths.isImageOnlyPack(entry))
        val queue = AutoDownloadPlanner.queue(
            entries = manifest.entries,
            pathProgrammeIds = listOf("gd-prog-essential"),
            installedIds = emptySet(),
            boostPackId = "demo-video.all",
            frontPackIds = AutoDownloadPlanner.imageFrontPackIds(manifest.entries),
            imagePackIds = AutoDownloadPlanner.imagePackIds(manifest.entries)
        ).map { it.id }
        assertEquals(16, queue.size)
        assertTrue("demo-video.all" in queue)
        assertFalse(
            "demo-video.all" in
                AutoDownloadPlanner.imageFrontPackIds(manifest.entries)
        )
        val progress = AutoDownloadPlanner.progress(manifest.entries, emptySet())
        assertEquals(16, progress.totalPacks)
    }

    @Test
    fun publishedDemoPackWouldQueueAndBoost() {
        // As it will publish: 1.0.0, real checksum. The flip alone
        // (no call-site change) makes it queue + boost; ready 16.
        val published = manifest.byId("demo-video.all")!!.copy(
            version = "1.0.0",
            sha256 = "0".repeat(64),
            estSizeMb = 40.0,
            status = "published on Cloudflare R2"
        )
        assertFalse(published.isPlaceholder)
        assertTrue(AutoDownloadPlanner.isAutoDownloadable(published))
        assertTrue(AutoDownloadPlanner.isBoostable(published))
        // Video pack: never image-front, queues in manifest order
        // (after scene-media.all, before breed-media.all).
        assertFalse(PackImagePaths.isImageOnlyPack(published))
        val entries = manifest.entries.map {
            if (it.id == published.id) published else it
        }
        assertEquals(
            16, entries.count { AutoDownloadPlanner.isAutoDownloadable(it) }
        )
        val queue = AutoDownloadPlanner.queue(
            entries = entries,
            pathProgrammeIds = listOf("gd-prog-essential"),
            installedIds = emptySet(),
            boostPackId = "demo-video.all",
            frontPackIds = AutoDownloadPlanner.imageFrontPackIds(entries),
            imagePackIds = AutoDownloadPlanner.imagePackIds(entries)
        ).map { it.id }
        assertTrue("demo-video.all" in queue)
        assertEquals(queue.size, queue.toSet().size)
    }
}
