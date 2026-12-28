package com.krish.pawcoach

import com.krish.pawcoach.data.PackConfig
import com.krish.pawcoach.data.PackInstallState
import com.krish.pawcoach.data.PackManifestEntry
import com.krish.pawcoach.data.PackRegistry
import com.krish.pawcoach.data.PackState
import com.krish.pawcoach.data.compareVersions
import com.krish.pawcoach.data.formatBytes
import com.krish.pawcoach.data.isUpdateAvailable
import com.krish.pawcoach.data.migrateAllPackStates
import com.krish.pawcoach.data.migratePackState
import com.krish.pawcoach.data.packSizeBytes
import com.krish.pawcoach.data.placeholderItems
import com.krish.pawcoach.data.remainingDownloadBytes
import com.krish.pawcoach.data.sha256Hex
import com.krish.pawcoach.data.totalInstalledBytes
import com.krish.pawcoach.data.verifyChecksum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PackTest {

    // ---- manifest / registry ----
    @Test
    fun builtInRegistry_hasAll71Packs() {
        val registry = PackRegistry.builtIn()
        assertEquals(71, registry.size)
        assertEquals(71, registry.entries.map { it.id }.toSet().size)
        assertEquals(1, registry.bundled().size)
        assertEquals(70, registry.downloadable().size)
        assertEquals(PackConfig.CORE_PACK_ID, registry.bundled()[0].id)
    }

    @Test
    fun registry_lookupByIdAndType() {
        val registry = PackRegistry.builtIn()
        assertNotNull(registry.byId("core"))
        assertNotNull(registry.byId("prog-video.programme-48"))
        assertNotNull(registry.byId("lang.ru"))
        assertNotNull(registry.byId("godog-video.tbd"))
        assertNull(registry.byId("no-such-pack"))
        assertEquals(48, registry.byContentType("programme_video").size)
        assertEquals(11, registry.byContentType("language").size)
        assertEquals(3, registry.byContentType("command_video").size)
    }

    @Test
    fun parseManifest_roundTripsConverterShape() {
        val json = """
            {"manifestVersion":1,"contentVersion":"2.0.0-core1",
             "cdnBaseUrl":"https://cdn.example.invalid/pawcoach/",
             "packs":[
               {"id":"core","name":"Core content (bundled)",
                "contentType":"catalogue_text_illustration","source":"woofz+godog",
                "itemCount":"48 programmes","locales":"en","mediaTypes":"text",
                "estSizeMb":null,"delivery":"bundled","freeOrPremium":"free",
                "priority":"P0","status":"placeholder",
                "version":"0.1.0-placeholder","sha256":""},
               {"id":"lang.de","name":"Language pack de","contentType":"language",
                "source":"woofz","itemCount":"coverage TBD","locales":"de",
                "mediaTypes":"text","estSizeMb":12.5,"delivery":"cdn-one-time",
                "freeOrPremium":"free","priority":"P1/P2","status":"placeholder",
                "version":"1.2.0","sha256":"abc123"}
             ]}
        """.trimIndent()
        val registry = PackRegistry.parseManifest(json)
        assertEquals(2, registry.size)
        val core = registry.byId("core")!!
        assertTrue(core.isBundled)
        assertFalse(core.isPremium)
        assertNull(core.estSizeMb)
        val de = registry.byId("lang.de")!!
        assertEquals(12.5, de.estSizeMb!!, 0.001)
        assertFalse(de.isPlaceholder)
        assertEquals(
            "https://cdn.example.invalid/pawcoach/lang.de/1.2.0.zip",
            de.downloadUrl()
        )
    }

    // ---- placeholder generator ----
    @Test
    fun placeholderItems_areLabelledAndDeterministic() {
        val entry = PackRegistry.builtIn().byId("breed-media.all")!!
        val items = placeholderItems(entry, 3)
        assertEquals(3, items.size)
        assertTrue(items.all { it.title.startsWith("PLACEHOLDER") })
        assertTrue(items.all { it.subtitle.contains("PLACEHOLDER") })
        assertEquals("breed-media.all/placeholder-1", items[0].id)
        assertEquals(items, placeholderItems(entry, 3))
        assertEquals(0, placeholderItems(entry, 0).size)
    }

    // ---- checksum ----
    @Test
    fun checksum_knownVectorAndVerification() {
        // SHA-256("abc") — FIPS 180-4 example vector.
        val expected =
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        assertEquals(expected, sha256Hex("abc"))
        assertEquals(expected, sha256Hex("abc".toByteArray(Charsets.UTF_8)))
        assertTrue(verifyChecksum("abc".toByteArray(), expected))
        assertTrue(verifyChecksum("abc".toByteArray(), expected.uppercase()))
        assertFalse(verifyChecksum("abd".toByteArray(), expected))
        // Placeholder packs (no checksum published) never verify.
        assertFalse(verifyChecksum("abc".toByteArray(), ""))
    }

    // ---- version compare / migration ----
    @Test
    fun versionCompare_numericWithSuffix() {
        assertTrue(compareVersions("1.2.0", "1.10.0") < 0)
        assertTrue(compareVersions("2.0.0-core1", "1.9.9") > 0)
        assertEquals(0, compareVersions("1.0", "1.0.0"))
        assertTrue(isUpdateAvailable("1.0.0", "1.0.1"))
        assertFalse(isUpdateAvailable("1.0.1", "1.0.1"))
        assertFalse(isUpdateAvailable("", "1.0.1"))
    }

    @Test
    fun migration_bundledPlaceholderInstalledUpdate() {
        val registry = PackRegistry.builtIn()
        val core = registry.byId("core")!!
        assertEquals(
            PackState.Installed,
            migratePackState(null, core).state
        )

        val placeholderPack = registry.byId("lang.de")!!
        assertEquals(
            PackState.Placeholder,
            migratePackState(null, placeholderPack).state
        )

        val published = PackManifestEntry(
            id = "lang.de", name = "Language pack de",
            contentType = "language", delivery = "cdn-one-time",
            freeOrPremium = "free", version = "1.1.0", sha256 = "abc123"
        )
        assertEquals(
            PackState.NotDownloaded,
            migratePackState(null, published).state
        )
        val installedOld = PackInstallState(
            packId = "lang.de", state = PackState.Installed,
            installedVersion = "1.0.0", totalBytes = 1000L
        )
        assertEquals(
            PackState.UpdateAvailable,
            migratePackState(installedOld, published).state
        )
        val installedCurrent = installedOld.copy(installedVersion = "1.1.0")
        assertEquals(
            PackState.Installed,
            migratePackState(installedCurrent, published).state
        )
        val downloading = installedOld.copy(state = PackState.Downloading)
        assertEquals(
            PackState.Downloading,
            migratePackState(downloading, published).state
        )
    }

    @Test
    fun migration_allPacksCovered() {
        val states = migrateAllPackStates(emptyMap(), PackRegistry.builtIn())
        assertEquals(71, states.size)
        assertEquals(PackState.Installed, states["core"]!!.state)
        assertEquals(70, states.values.count { it.state == PackState.Placeholder })
    }

    // ---- storage accounting ----
    @Test
    fun storageAccounting_sizesAndFormatting() {
        val entry = PackManifestEntry(
            id = "x", name = "X", contentType = "video", estSizeMb = 10.0
        )
        assertEquals(10L * 1024L * 1024L, packSizeBytes(entry))
        assertEquals(0L, packSizeBytes(entry.copy(estSizeMb = null)))

        val states = listOf(
            PackInstallState("a", PackState.Installed, totalBytes = 100L),
            PackInstallState("b", PackState.UpdateAvailable, totalBytes = 50L),
            PackInstallState("c", PackState.NotDownloaded, totalBytes = 999L)
        )
        assertEquals(150L, totalInstalledBytes(states))
        assertEquals(
            40L,
            remainingDownloadBytes(
                PackInstallState(
                    "a", PackState.Downloading,
                    downloadedBytes = 60L, totalBytes = 100L
                )
            )
        )
        assertEquals("512 B", formatBytes(512L))
        assertEquals("1.0 KB", formatBytes(1024L))
        assertEquals("10 MB", formatBytes(10L * 1024L * 1024L))
    }

    @Test
    fun cloudflareManifest_parsesRealPacksWithChecksumsAndUrls() {
        val manifestFile = java.io.File("src/main/assets/packs-manifest.json")
        assertTrue("packs-manifest.json must exist", manifestFile.isFile)
        val registry = PackRegistry.parseManifest(manifestFile.readText(Charsets.UTF_8))
        val ready = registry.downloadable().filter { !it.isPlaceholder }
        // 9 GoDog video + health-media + woofz-media + woofz-audio + breed-media + solver-media + scene-media.
        assertEquals(15, ready.size)
        assertNotNull(registry.byId("woofz-media.all"))
        assertNotNull(registry.byId("woofz-audio.sfx"))
        assertNotNull(registry.byId("breed-media.all"))
        assertNotNull(registry.byId("solver-media.all"))
        assertTrue(ready.any { it.id == "solver-media.all" })
        assertNotNull(registry.byId("scene-media.all"))
        assertTrue(ready.any { it.id == "scene-media.all" })
        assertTrue(ready.all { it.sha256.length == 64 })
        assertTrue(ready.all { (it.estSizeMb ?: 0.0) > 0.0 })
        val basic = registry.byId("gd-video.basic")!!
        assertEquals(
            "https://pub-9795bd2cdfde40f59e838bdbbfb4f603.r2.dev/packs/gd-video.basic/1.0.0.zip",
            basic.downloadUrl(com.krish.pawcoach.platform.FeatureFlags.CDN_BASE_URL)
        )
        assertTrue(com.krish.pawcoach.platform.FeatureFlags.isCdnConfigured())
    }
}
