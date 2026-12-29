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
 * demo-video.all placeholder wiring (2026-12-29). 93 own MP4s are
 * being generated (23 solvers + 70 commands,
 * `demo/<kind>-<id>.mp4`) but the pack is not uploaded, so the
 * manifest entry stays a placeholder: ready stays 15, the pack
 * never queues or boosts, and demo slots (solver detail behind
 * the safety gate, command how-to dialog, mapped session intro)
 * keep their existing cover art. Publishing flips version to
 * 1.0.0 with a real checksum (ready 15 -> 16, count tests updated
 * in that same flip) and the slots light up with no call-site
 * change. These tests pin the paths, the lesson mapping, the
 * placeholder posture and the queue exclusion.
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
    fun all93DemosResolveToDemoPackPaths() {
        assertEquals(23, pack.solvers.size)
        assertEquals(70, pack.commands.size)
        assertEquals(PackImagePaths.DEMO_VIDEO_PACK_ID, "demo-video.all")
        assertEquals(listOf("solver", "command"), PackImagePaths.DEMO_VIDEO_KINDS)
        for (solver in pack.solvers) {
            val demo = MediaWiring.demoVideoForSolver(solver.id)
            assertNotNull(solver.id, demo)
            assertEquals("demo/solver-${solver.id}.mp4", demo!!.relativePath)
            assertEquals(
                "demo/solver-${solver.id}.mp4",
                PackImagePaths.demoVideo("solver", solver.id)
            )
        }
        for (command in pack.commands) {
            val demo = MediaWiring.demoVideoForCommand(command.id)
            assertNotNull(command.id, demo)
            assertEquals("demo/command-${command.id}.mp4", demo!!.relativePath)
        }
        assertEquals(
            "demo/solver-solver-biting.mp4",
            PackImagePaths.demoVideo("solver", "solver-biting")
        )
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
        assertEquals(88, mapped.size)
        assertEquals(78, mapped.count { it.second.kind == "solver" })
        assertEquals(10, mapped.count { it.second.kind == "command" })
        assertEquals(1019, pack.lessons.size - mapped.size)
        // Every mapped demo is a real solver/command in the pack.
        val solverIds = pack.solvers.map { it.id }.toSet()
        val commandIds = pack.commands.map { it.id }.toSet()
        for ((_, demo) in mapped) {
            assertTrue(
                demo.id in if (demo.kind == "solver") solverIds else commandIds
            )
            assertNotNull(demo.relativePath)
        }
        // Exact-title command mapping (GoDog Sit lesson).
        val sit = pack.lesson("gd-lesson-lesson_sit")!!
        assertEquals(
            MediaWiring.DemoVideoRef(
                "command", "wz-cmd-a83cc3cc-914e-44b8-b84e-b50aff3916bf"
            ),
            MediaWiring.demoVideoForLesson(sit, pack)
        )
        // Solver link wins over an exact-title command match.
        val calm = pack.lesson(
            "wz-lesson-d42aeab0-f2ed-41de-b975-9cf1a2ce4114"
        )!!
        assertEquals(
            MediaWiring.DemoVideoRef(
                "solver", "wz-solver-911f7ed7-3c36-4749-997a-df8c030cc24f"
            ),
            MediaWiring.demoVideoForLesson(calm, pack)
        )
        // A lesson two solvers share maps to the first in pack order.
        val potty = pack.lesson(
            "wz-lesson-69b7a5b8-2046-40fe-9727-cfadbbedc57f"
        )!!
        assertEquals(
            "wz-solver-889179e2-de4c-4519-93b3-d574fae0bf34",
            MediaWiring.demoVideoForLesson(potty, pack)?.id
        )
        // Unmapped lesson: no slot, no guessed video.
        val goodDog = pack.lesson("gd-lesson-lesson_good_dog")!!
        assertNull(MediaWiring.demoVideoForLesson(goodDog, pack))
    }

    @Test
    fun manifestPlaceholderNeverQueuesOrBoostsReadyStays15() {
        val entry = manifest.byId("demo-video.all")
        assertNotNull(entry)
        entry!!
        assertTrue(entry.isPlaceholder)
        assertEquals("", entry.sha256)
        assertEquals("0.1.0-placeholder", entry.version)
        assertEquals("mp4", entry.mediaTypes)
        assertEquals("demo_video", entry.contentType)
        assertNull(entry.estSizeMb)
        assertTrue(entry.itemCount.contains("23 solvers + 70 commands"))
        assertTrue(entry.status.contains("placeholder"))
        // Built-in catalogue carries the same placeholder row.
        val builtIn = PackRegistry.builtIn().byId("demo-video.all")
        assertNotNull(builtIn)
        assertTrue(builtIn!!.isPlaceholder)
        assertEquals("demo_video", builtIn.contentType)
        // Ready count unchanged by the placeholder.
        val ready = manifest.downloadable().filter { !it.isPlaceholder }
        assertEquals(15, ready.size)
        assertFalse(ready.any { it.id == "demo-video.all" })
        // Never queues, never boosts, not an image-front pack —
        // even when a visible slot asks for it by name.
        assertFalse(AutoDownloadPlanner.isAutoDownloadable(entry))
        assertFalse(AutoDownloadPlanner.isBoostable(entry))
        assertFalse(PackImagePaths.isImageOnlyPack(entry))
        val queue = AutoDownloadPlanner.queue(
            entries = manifest.entries,
            pathProgrammeIds = listOf("gd-prog-essential"),
            installedIds = emptySet(),
            boostPackId = "demo-video.all",
            frontPackIds = AutoDownloadPlanner.imageFrontPackIds(manifest.entries),
            imagePackIds = AutoDownloadPlanner.imagePackIds(manifest.entries)
        ).map { it.id }
        assertEquals(15, queue.size)
        assertFalse("demo-video.all" in queue)
        assertFalse(
            "demo-video.all" in
                AutoDownloadPlanner.imageFrontPackIds(manifest.entries)
        )
        assertFalse(
            "demo-video.all" in
                AutoDownloadPlanner.imagePackIds(manifest.entries)
        )
        val progress = AutoDownloadPlanner.progress(manifest.entries, emptySet())
        assertEquals(15, progress.totalPacks)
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
