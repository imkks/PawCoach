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
 * solver-media.all wiring (2026-12-28). Zip built — 363,253 B,
 * sha256 a588ccd8...380a, solver/<id>.webp x23 + empty/<name>.webp
 * x6 — but upload pending via Ajam to packs/solver-media.all/
 * 1.0.0.zip, so the manifest entry stays a PLACEHOLDER: slots are
 * wired (detail hero, Train cells/rows, search/favourite rows,
 * Today urgent cells, EmptyState) and show Canvas art until the
 * pack publishes; it never queues and never boosts. These tests
 * pin the paths, the empty-state mapping, the placeholder posture
 * and the queue slot it takes once published (image-front tier,
 * after woofz-media, before breed).
 */
class SolverMediaTest {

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
    fun all23SolversResolveToSolverPackPaths() {
        assertEquals(23, pack.solvers.size)
        assertEquals(23, MediaWiring.solverMediaIds.size)
        // Guard set is exactly the core-pack solvers, both ways.
        assertEquals(
            pack.solvers.map { it.id }.toSet(),
            MediaWiring.solverMediaIds
        )
        for (solver in pack.solvers) {
            assertTrue(MediaWiring.hasSolverMedia(solver.id))
            assertEquals(
                "solver/${solver.id}.webp",
                PackImagePaths.solverImage(solver.id).first()
            )
        }
        assertEquals(
            "solver/solver-biting.webp",
            PackImagePaths.solverImage("solver-biting").first()
        )
        assertFalse(MediaWiring.hasSolverMedia("wz-solver-not-real"))
        assertEquals(PackImagePaths.SOLVER_PACK_ID, "solver-media.all")
    }

    @Test
    fun emptyAssetsAreTheSixShippedNames() {
        assertEquals(
            listOf(
                "no-results", "no-saved", "all-done",
                "offline-waiting", "no-dog-yet", "celebration"
            ),
            PackImagePaths.EMPTY_ASSETS
        )
        for (name in PackImagePaths.EMPTY_ASSETS) {
            assertEquals(
                "empty/$name.webp",
                PackImagePaths.emptyImage(name).first()
            )
        }
    }

    @Test
    fun emptyStateCopyMapsToAssets() {
        // Real call-site copy (EmptyState title/body across screens).
        assertEquals(
            "no-results",
            MediaWiring.emptyAssetFor("Nothing matches \"xyz\"", "Shorter word.")
        )
        assertEquals(
            "no-results",
            MediaWiring.emptyAssetFor("Nothing in Solvers", "Try another.")
        )
        assertEquals(
            "no-results",
            MediaWiring.emptyAssetFor("Not found", "This solver isn't in the pack.")
        )
        assertEquals(
            "no-saved",
            MediaWiring.emptyAssetFor("No favourites", "Tap a heart.")
        )
        assertEquals(
            "no-saved",
            MediaWiring.emptyAssetFor("No collections", "With packs.")
        )
        assertEquals(
            "no-saved",
            MediaWiring.emptyAssetFor("No moments", "Add above.")
        )
        assertEquals(
            "no-dog-yet",
            MediaWiring.emptyAssetFor("No dog yet", "7 questions.")
        )
        assertEquals(
            "no-dog-yet",
            MediaWiring.emptyAssetFor("Meet your dog", "7 questions.")
        )
        assertEquals(
            "celebration",
            MediaWiring.emptyAssetFor("Course complete", "Revisit in Train.")
        )
        assertEquals(
            "celebration",
            MediaWiring.emptyAssetFor("Path complete", "Revisit in Train.")
        )
        assertEquals(
            "offline-waiting",
            MediaWiring.emptyAssetFor("No audio", "With pack.")
        )
        assertEquals(
            "offline-waiting",
            MediaWiring.emptyAssetFor("Waiting for Wi-Fi", "Packs arrive on Wi-Fi.")
        )
        assertEquals(
            "all-done",
            MediaWiring.emptyAssetFor("All done", "Nothing due today.")
        )
        // Unmapped copy keeps the Canvas dog, never a wrong asset.
        assertNull(MediaWiring.emptyAssetFor("Hello", "Welcome back."))
        // Every mapped value is a shipped asset name.
        val mapped = listOf(
            "Nothing matches" to "", "No favourites" to "",
            "No dog yet" to "", "Course complete" to "",
            "Offline" to "", "All done" to ""
        ).mapNotNull { (t, b) -> MediaWiring.emptyAssetFor(t, b) }
        assertTrue(mapped.all { it in PackImagePaths.EMPTY_ASSETS })
        assertEquals(6, mapped.toSet().size)
    }

    @Test
    fun solverSearchRowsResolveToSolverImage() {
        for (solver in pack.solvers) {
            val media = MediaWiring.searchMedia("Solver", solver.id)
            assertNotNull(media)
            assertEquals(
                MediaWiring.SearchMediaKind.SOLVER_IMAGE, media!!.kind
            )
            assertEquals(solver.id, media.mediaId)
        }
        assertNull(MediaWiring.searchMedia("Solver", "wz-solver-not-real"))
    }

    @Test
    fun manifestEntryStaysPlaceholderAndNeverQueuesOrBoosts() {
        val entry = manifest.byId("solver-media.all")
        assertNotNull(entry)
        entry!!
        // Built zip, upload pending: placeholder version + blank
        // checksum, real size/count/media so the publish flip is
        // version + sha256 + status only.
        assertTrue(entry.isPlaceholder)
        assertEquals("", entry.sha256)
        assertTrue(entry.version.contains("placeholder"))
        assertEquals("webp", entry.mediaTypes)
        assertEquals(0.35, entry.estSizeMb!!, 0.001)
        assertTrue(entry.itemCount.contains("23 solver"))
        assertTrue(entry.itemCount.contains("6 empty-state"))
        assertTrue(entry.status.contains("upload pending"))
        assertTrue(
            entry.status.contains(
                "a588ccd85094eea4f69a9ec2593a4fbe0deea558d3e5224705f04434e799380a"
            )
        )
        // Ready count unchanged: solver pack is not published.
        val ready = manifest.downloadable().filter { !it.isPlaceholder }
        assertEquals(13, ready.size)
        assertFalse(ready.any { it.id == "solver-media.all" })
        // Never queues, never boosts, not image-front while placeholder.
        assertFalse(AutoDownloadPlanner.isAutoDownloadable(entry))
        assertFalse(AutoDownloadPlanner.isBoostable(entry))
        assertFalse(PackImagePaths.isImageOnlyPack(entry))
        val queue = AutoDownloadPlanner.queue(
            entries = manifest.entries,
            pathProgrammeIds = listOf("gd-prog-essential"),
            installedIds = emptySet(),
            boostPackId = "solver-media.all",
            frontPackIds = AutoDownloadPlanner.imageFrontPackIds(manifest.entries),
            imagePackIds = AutoDownloadPlanner.imagePackIds(manifest.entries)
        ).map { it.id }
        assertFalse("solver-media.all" in queue)
        assertFalse(
            "solver-media.all" in
                AutoDownloadPlanner.imageFrontPackIds(manifest.entries)
        )
    }

    @Test
    fun publishedSolverPackQueuesAfterWoofzMediaBeforeBreed() {
        // As it will publish: 1.0.0, real checksum, 0.35 MB webp.
        val published = manifest.byId("solver-media.all")!!.copy(
            version = "1.0.0",
            sha256 = "a588ccd85094eea4f69a9ec2593a4fbe0deea558d3e5224705f04434e799380a",
            status = "published on Cloudflare R2"
        )
        assertFalse(published.isPlaceholder)
        assertTrue(AutoDownloadPlanner.isBoostable(published))
        assertTrue(PackImagePaths.isImageOnlyPack(published))
        val entries = manifest.entries.map {
            if (it.id == published.id) published else it
        }
        // Image-front tier: health, woofz-media, then solver-media
        // (not smallest-first — solver art waits for command art).
        assertEquals(
            listOf("health-media.all", "woofz-media.all", "solver-media.all"),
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
        // Tiny image packs, then the boost, then breed, then path video:
        // solver-media lands after woofz-media and before breed.
        assertEquals(
            listOf(
                "health-media.all", "woofz-media.all", "solver-media.all",
                "gd-video.games", "breed-media.all",
                "gd-video.essential", "gd-video.basic"
            ),
            queue.take(7)
        )
        assertEquals(queue.size, queue.toSet().size)
    }
}
