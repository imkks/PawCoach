package com.krish.pawcoach

import com.google.gson.Gson
import com.krish.pawcoach.data.AutoDownloadPlanner
import com.krish.pawcoach.data.ContentLoader
import com.krish.pawcoach.data.ContentPack
import com.krish.pawcoach.data.InsightsV2
import com.krish.pawcoach.data.PackRegistry
import com.krish.pawcoach.data.SearchV2
import com.krish.pawcoach.data.SolverSafety
import com.krish.pawcoach.platform.FeatureFlags
import com.krish.pawcoach.ui.NavStack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Unlock-all (Krish, 2026-12-28): everything free, zero locks.
 * Asserts the whole chain: the one code-only switch is off, every pack
 * (manifest asset + built-in table) is free and auto-downloads, the
 * loaded content carries no premium flag on any course/lesson/command/
 * solver/article, no solver protocol is locked, favourites and puppy
 * weeks are uncapped/free, and there is no paywall route to reach
 * (a legacy saved "paywall" entry is dropped on restore).
 */
class UnlockAllTest {

    private fun asset(name: String): File {
        val candidates = listOf(
            File("src/main/assets/$name"),
            File("app/src/main/assets/$name")
        )
        val file = candidates.firstOrNull { it.exists() }
        assertNotNull("$name not found from ${File(".").absolutePath}", file)
        return file!!
    }

    private val pack: ContentPack by lazy {
        ContentLoader.sanitize(
            Gson().fromJson(asset("core-pack.json").readText(), ContentPack::class.java)
        )
    }

    @Test
    fun paywallSwitchOffAndEveryoneUnlocked() {
        assertFalse(FeatureFlags.PAYWALL_ENABLED)
        assertTrue(FeatureFlags.isPremiumUnlocked(userPremium = false))
        assertTrue(FeatureFlags.isPremiumUnlocked(userPremium = true))
    }

    @Test
    fun everyPackFreeInManifestAndBuiltInTable() {
        val manifest = PackRegistry.parseManifest(asset("packs-manifest.json").readText())
        assertTrue(manifest.entries.isNotEmpty())
        assertTrue(
            "manifest premium packs: ${manifest.premium().map { it.id }}",
            manifest.premium().isEmpty()
        )
        assertTrue(manifest.entries.all { it.freeOrPremium == "free" && !it.isPremium })
        assertEquals(manifest.size, manifest.free().size)

        val builtIn = PackRegistry.builtIn()
        assertTrue(
            "built-in premium packs: ${builtIn.premium().map { it.id }}",
            builtIn.premium().isEmpty()
        )
        assertTrue(builtIn.entries.all { !it.isPremium })
    }

    @Test
    fun autoDownloadIncludesFormerlyPremiumPacks() {
        val manifest = PackRegistry.parseManifest(asset("packs-manifest.json").readText())
        val queue = AutoDownloadPlanner.queue(
            manifest.entries, emptyList(), emptySet()
        ).map { it.id }
        // Published packs that used to be premium must queue like the rest.
        for (id in listOf(
            "gd-video.behavior", "gd-video.behavior-2", "gd-video.socialization",
            "gd-video.safety", "gd-video.games", "gd-video.games-2"
        )) {
            assertTrue("$id must auto-download", id in queue)
        }
        // Every published (non-placeholder, non-bundled) pack queues.
        val published = manifest.entries
            .filter { AutoDownloadPlanner.isAutoDownloadable(it) }
            .map { it.id }
        assertEquals(published.toSet(), queue.toSet())
    }

    @Test
    fun loadedContentHasZeroPremiumFlags() {
        assertTrue(pack.programmes.isNotEmpty())
        assertTrue(pack.lessons.isNotEmpty())
        assertTrue(pack.commands.isNotEmpty())
        assertTrue(pack.solvers.isNotEmpty())
        assertTrue(pack.articles.isNotEmpty())
        assertTrue("programmes", pack.programmes.none { it.premium })
        assertTrue("lessons", pack.lessons.none { it.premium })
        assertTrue("commands", pack.commands.none { it.premium })
        assertTrue("solvers", pack.solvers.none { it.premium })
        assertTrue("articles", pack.articles.none { it.premium })
    }

    @Test
    fun noSolverProtocolLockedAndSafetyVisible() {
        val unlocked = FeatureFlags.isPremiumUnlocked(userPremium = false)
        for (solver in pack.solvers) {
            assertFalse(
                "${solver.id} protocol must not lock",
                SolverSafety.isProtocolLocked(solver, unlocked)
            )
            assertTrue(SolverSafety.isSafetyVisible(solver, unlocked))
            assertTrue(SolverSafety.isAssessmentVisible(solver, unlocked))
        }
    }

    @Test
    fun favouritesUncappedAndPuppyWeeksFree() {
        val many = (1..200).map { "fav-$it" }.toSet()
        assertTrue(SearchV2.canAddFavourite(many, "one-more", premium = false))
        assertTrue(InsightsV2.puppyCalendar().all { it.free })
    }

    @Test
    fun paywallUnreachable() {
        // No Route.Paywall exists to navigate to (compile-time), and a
        // stack saved by an older build restores without it.
        assertEquals(emptyList<Any>(), NavStack.decode(listOf("paywall")))
        val restored = NavStack.decode(listOf("main|Train", "paywall", "settings"))
        assertEquals(2, restored.size)
        assertTrue(NavStack.encode(restored).none { it.contains("paywall") })
    }
}
