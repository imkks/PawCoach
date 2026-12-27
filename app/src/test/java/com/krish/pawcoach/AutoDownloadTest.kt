package com.krish.pawcoach

import com.krish.pawcoach.data.AutoDownloadMode
import com.krish.pawcoach.data.AutoDownloadPlanner
import com.krish.pawcoach.data.AutoNetworkRequirement
import com.krish.pawcoach.data.CurriculumPath
import com.krish.pawcoach.data.LessonVideoStatus
import com.krish.pawcoach.data.PackManifestEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoDownloadTest {

    private fun pack(
        id: String,
        sizeMb: Double = 10.0,
        delivery: String = "cdn-one-time",
        version: String = "1.0.0",
        sha256: String = "a".repeat(64)
    ) = PackManifestEntry(
        id = id, name = id, contentType = "lesson_video",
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
        pack("health-media.all", 0.53),
        pack("lang.de", version = "0.1.0-placeholder", sha256 = ""),
        pack("prog-video.programme-01", version = "0.1.0-placeholder", sha256 = "")
    )

    private fun ids(entries: List<PackManifestEntry>) = entries.map { it.id }

    // ---- eligibility ----------------------------------------------------

    @Test
    fun onlyPublishedPacksQueue() {
        val queue = AutoDownloadPlanner.queue(manifest(), emptyList(), emptySet())
        assertEquals(10, queue.size)
        assertFalse("core" in ids(queue))
        assertFalse("lang.de" in ids(queue))
        assertFalse("prog-video.programme-01" in ids(queue))
    }

    @Test
    fun placeholderWithChecksumStillExcludedByVersion() {
        val entry = pack("x", version = "0.1.0-placeholder")
        assertFalse(AutoDownloadPlanner.isAutoDownloadable(entry))
        assertFalse(AutoDownloadPlanner.isAutoDownloadable(pack("y", sha256 = "")))
        assertTrue(AutoDownloadPlanner.isAutoDownloadable(pack("z")))
    }

    // ---- queue priority ---------------------------------------------------

    @Test
    fun adultPathCoursesFirstInPathOrderThenRest() {
        // Adult targeting Behavior: foundations, target, gap-fill.
        val path = CurriculumPath.queueForAnchor(
            CurriculumPath.BEHAVIOR, CurriculumPath.bandOf("adult")
        )
        val queue = ids(AutoDownloadPlanner.queue(manifest(), path, emptySet()))
        assertEquals(
            listOf(
                "gd-video.essential", "gd-video.basic", "gd-video.behavior",
                "gd-video.behavior-2", "gd-video.socialization", "gd-video.safety",
                "gd-video.games", "gd-video.games-2",
                // not on an adult path: manifest order after path packs
                "gd-video.puppy", "health-media.all"
            ),
            queue
        )
    }

    @Test
    fun puppyPathPutsPuppyPackEarly() {
        val path = CurriculumPath.queueForAnchor(
            CurriculumPath.ESSENTIAL, CurriculumPath.bandOf("puppy")
        )
        val queue = ids(AutoDownloadPlanner.queue(manifest(), path, emptySet()))
        assertEquals("gd-video.essential", queue[0])
        assertEquals("gd-video.puppy", queue[1])
        assertEquals("health-media.all", queue.last())
    }

    @Test
    fun boostPackJumpsQueue() {
        val path = CurriculumPath.queueForAnchor(
            CurriculumPath.BASIC, CurriculumPath.bandOf("adult")
        )
        val queue = ids(
            AutoDownloadPlanner.queue(
                manifest(), path, emptySet(), boostPackId = "gd-video.safety"
            )
        )
        assertEquals("gd-video.safety", queue[0])
        assertEquals("gd-video.essential", queue[1])
        assertEquals(10, queue.size)
        assertEquals(queue.size, queue.toSet().size)
    }

    @Test
    fun installedAndExcludedNeverQueue() {
        val queue = ids(
            AutoDownloadPlanner.queue(
                manifest(), emptyList(),
                installedIds = setOf("gd-video.essential", "health-media.all"),
                excludedIds = setOf("gd-video.basic")
            )
        )
        assertEquals(7, queue.size)
        assertFalse("gd-video.essential" in queue)
        assertFalse("gd-video.basic" in queue)
        assertFalse("health-media.all" in queue)
    }

    @Test
    fun nonPathAnchorStillQueuesEverything() {
        val path = CurriculumPath.queueForAnchor("wz-prog-1", CurriculumPath.bandOf("adult"))
        val queue = ids(AutoDownloadPlanner.queue(manifest(), path, emptySet()))
        assertEquals(10, queue.size)
        assertEquals("gd-video.essential", queue[0]) // manifest order
    }

    @Test
    fun packIdForProgrammeMapping() {
        assertEquals(
            "gd-video.behavior-2",
            AutoDownloadPlanner.packIdForProgramme("gd-prog-behavior-2")
        )
        assertEquals(null, AutoDownloadPlanner.packIdForProgramme("wz-prog-1"))
    }

    // ---- setting gating ---------------------------------------------------

    @Test
    fun modeDefaultsToWifiOnly() {
        assertEquals(AutoDownloadMode.WIFI_ONLY, AutoDownloadMode.parse(null))
        assertEquals(AutoDownloadMode.WIFI_ONLY, AutoDownloadMode.parse("junk"))
        assertEquals(AutoDownloadMode.ANY_NETWORK, AutoDownloadMode.parse("any_network"))
        assertEquals(AutoDownloadMode.OFF, AutoDownloadMode.parse("off"))
    }

    @Test
    fun networkRequirementPerMode() {
        assertEquals(
            AutoNetworkRequirement.UNMETERED,
            AutoDownloadPlanner.networkRequirement(AutoDownloadMode.WIFI_ONLY)
        )
        assertEquals(
            AutoNetworkRequirement.CONNECTED,
            AutoDownloadPlanner.networkRequirement(AutoDownloadMode.ANY_NETWORK)
        )
        assertEquals(
            AutoNetworkRequirement.NONE,
            AutoDownloadPlanner.networkRequirement(AutoDownloadMode.OFF)
        )
    }

    @Test
    fun canRunGatingMatrix() {
        // Wi-Fi only: unmetered connection required.
        assertTrue(AutoDownloadPlanner.canRun(
            AutoDownloadMode.WIFI_ONLY, paused = false, connected = true, unmetered = true))
        assertFalse(AutoDownloadPlanner.canRun(
            AutoDownloadMode.WIFI_ONLY, paused = false, connected = true, unmetered = false))
        assertFalse(AutoDownloadPlanner.canRun(
            AutoDownloadMode.WIFI_ONLY, paused = false, connected = false, unmetered = false))
        // Any network: any connection.
        assertTrue(AutoDownloadPlanner.canRun(
            AutoDownloadMode.ANY_NETWORK, paused = false, connected = true, unmetered = false))
        assertFalse(AutoDownloadPlanner.canRun(
            AutoDownloadMode.ANY_NETWORK, paused = false, connected = false, unmetered = false))
        // Off and paused never run.
        assertFalse(AutoDownloadPlanner.canRun(
            AutoDownloadMode.OFF, paused = false, connected = true, unmetered = true))
        assertFalse(AutoDownloadPlanner.canRun(
            AutoDownloadMode.WIFI_ONLY, paused = true, connected = true, unmetered = true))
        assertFalse(AutoDownloadPlanner.canRun(
            AutoDownloadMode.ANY_NETWORK, paused = true, connected = true, unmetered = true))
    }

    // ---- progress -----------------------------------------------------------

    @Test
    fun progressCountsInstalledAndActivePartial() {
        val entries = manifest()
        val none = AutoDownloadPlanner.progress(entries, emptySet())
        assertEquals(10, none.totalPacks)
        assertEquals(0, none.installedPacks)
        assertEquals(0, none.percent)
        // ~143 MB total
        assertTrue(none.totalBytes in 140L * 1024 * 1024..146L * 1024 * 1024)

        val some = AutoDownloadPlanner.progress(
            entries, setOf("gd-video.essential"),
            activePackId = "gd-video.basic", activePackBytes = 5L * 1024 * 1024
        )
        assertEquals(1, some.installedPacks)
        assertEquals(9, some.remainingPacks)
        assertTrue(some.percent in 1..99)
        assertFalse(some.complete)

        val all = AutoDownloadPlanner.progress(
            entries, ids(AutoDownloadPlanner.autoDownloadable(entries)).toSet()
        )
        assertTrue(all.complete)
        assertEquals(100, all.percent)
    }

    @Test
    fun progressCapsActivePartialAtPackSize() {
        val entries = listOf(pack("a", 10.0), pack("b", 10.0))
        val p = AutoDownloadPlanner.progress(
            entries, emptySet(), activePackId = "a",
            activePackBytes = 999L * 1024 * 1024
        )
        assertEquals(50, p.percent)
    }

    // ---- lesson status --------------------------------------------------------

    private fun status(
        hasPack: Boolean = true,
        hasVideoFile: Boolean = false,
        packInstalled: Boolean = false,
        mode: AutoDownloadMode = AutoDownloadMode.WIFI_ONLY,
        paused: Boolean = false,
        failed: Boolean = false,
        downloadingThisPack: Boolean = false,
        queueActive: Boolean = false,
        connected: Boolean = true,
        unmetered: Boolean = true
    ) = AutoDownloadPlanner.lessonVideoStatus(
        hasPack, hasVideoFile, packInstalled, mode, paused, failed,
        downloadingThisPack, queueActive, connected, unmetered
    )

    @Test
    fun lessonStatusMatrix() {
        assertEquals(LessonVideoStatus.NO_PACK, status(hasPack = false))
        assertEquals(LessonVideoStatus.READY, status(hasVideoFile = true))
        assertEquals(LessonVideoStatus.MISSING_FILE, status(packInstalled = true))
        assertEquals(
            LessonVideoStatus.DOWNLOADING,
            status(downloadingThisPack = true, queueActive = true)
        )
        assertEquals(LessonVideoStatus.FAILED, status(failed = true))
        assertEquals(
            LessonVideoStatus.OFF, status(mode = AutoDownloadMode.OFF, queueActive = false)
        )
        assertEquals(LessonVideoStatus.PAUSED, status(paused = true))
        assertEquals(LessonVideoStatus.QUEUED, status(queueActive = true))
        assertEquals(
            LessonVideoStatus.WAITING_FOR_WIFI,
            status(connected = true, unmetered = false)
        )
        assertEquals(
            LessonVideoStatus.WAITING_FOR_WIFI,
            status(connected = false, unmetered = false)
        )
        // Any-network on mobile data: queued, not waiting.
        assertEquals(
            LessonVideoStatus.QUEUED,
            status(mode = AutoDownloadMode.ANY_NETWORK, connected = true, unmetered = false)
        )
    }
}
