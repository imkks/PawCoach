package com.krish.pawcoach.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.krish.pawcoach.data.AutoDownloadMode
import com.krish.pawcoach.data.AutoDownloadPlanner
import com.krish.pawcoach.data.AutoNetworkRequirement
import com.krish.pawcoach.data.PackConfig
import com.krish.pawcoach.data.PackManifestEntry
import com.krish.pawcoach.data.PackRegistry
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

/**
 * Content-pack downloads — the ONLY network use in PawCoach.
 *
 * Cost model (Krish): offline means the user never manually downloads.
 * After onboarding / first launch, [AutoDownloads] queues every published
 * pack (today 10 packs, ~143 MB) to download itself in the background —
 * unmetered Wi-Fi by default, any-network or off in Settings, pausable —
 * user's path courses first. Packs are static zips on a CDN, fetched
 * once, SHA-256 verified, then used offline forever. No API server, no
 * account, no analytics, no uploads, no background polling/sync: the
 * only requests ever made are GETs of pack zips (plus a Range header
 * when resuming). Downloads are resumable (HTTP Range + `.part` file)
 * and unzipped with a zip-slip guard into `filesDir/packs/<packId>/`.
 *
 * Pack zip layout (root of zip, verified against the live CDN packs):
 *   meta.json       {"id","title","version","contentVersion","placeholder"}
 *   video/<lessonId>.mp4
 *   images/lessons/<lessonId>.webp, images/steps/<lessonId>_<n>.webp
 *   images/health/<articleId>.webp (+ _thumb, topic_<topic>.webp)
 *   Canonical paths live in data/PackImagePaths; [PackReady] tells the
 *   UI the moment a pack lands so image slots swap in live.
 *
 * The manual per-pack path ([PackManager.enqueuePack] /
 * [PackDownloadWorker]) remains only for the legacy pack-manager screen;
 * the training flow never asks the user to download anything.
 * [PackManager.generatePlaceholderPack] + SAF import remain the offline
 * testing routes.
 */

/** A pack present on disk under filesDir/packs/<id>/ (from its meta.json). */
data class InstalledPack(
    val id: String,
    val title: String,
    val version: String,
    val contentVersion: String,
    val placeholder: Boolean,
    val dir: File,
    val sizeBytes: Long,
    val installedAtEpochMs: Long
)

/**
 * Observable "which packs are on the phone" (v5 Lane 2).
 *
 * Until v5 nothing told the UI a pack had landed: image slots resolved
 * once inside remember{} and cached the null, so a step/article image
 * that arrived mid-session never appeared until the owner left and
 * re-entered the screen. Image composables now collect [version] (and
 * [installedIds]) and re-resolve when it changes, swapping the designed
 * fallback for the real image live.
 *
 * Cheap by construction: a refresh lists directory names only — no
 * meta.json reads, no recursive size walk over ~143 MB of packs (the
 * old resolve path did both, on the main thread, per image).
 */
object PackReady {

    private val _installedIds =
        kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())

    /** Pack ids currently installed. Empty until first [refresh]. */
    val installedIds: kotlinx.coroutines.flow.StateFlow<Set<String>> =
        _installedIds

    private val _version = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** Bumps on every install/delete/refresh change. Collect + re-resolve. */
    val version: kotlinx.coroutines.flow.StateFlow<Int> = _version

    @Volatile
    private var refreshedOnce = false

    /** Re-scan pack directory names (disk I/O — call off the main thread). */
    fun refresh(context: Context): Set<String> {
        val ids = PackManager.installedPackIds(context)
        refreshedOnce = true
        publish(ids)
        return ids
    }

    /** Refresh only if never scanned this process (first image slot). */
    fun ensureRefreshed(context: Context) {
        if (!refreshedOnce) refresh(context)
    }

    internal fun markInstalled(packId: String) {
        publish(_installedIds.value + packId)
    }

    internal fun markRemoved(packId: String) {
        publish(_installedIds.value - packId)
    }

    private fun publish(ids: Set<String>) {
        if (ids != _installedIds.value) {
            _installedIds.value = ids
            _version.value += 1
        }
    }
}

object PackManager {

    // Worker input keys
    const val KEY_PACK_ID = "pack_id"
    const val KEY_URL = "url"
    const val KEY_SHA256 = "sha256"
    const val KEY_TITLE = "title"
    // Worker progress / output keys (observe via WorkManager WorkInfo)
    const val KEY_PROGRESS = "progress"          // Int 0..100, -1 = unknown total
    const val KEY_BYTES = "bytes_downloaded"     // Long
    const val KEY_TOTAL = "total_bytes"          // Long, -1 = unknown
    const val KEY_STAGE = "stage"                // downloading|verifying|installing|done
    const val KEY_ERROR = "error"                // String, on failure output
    const val KEY_PACK_PROGRESS = "pack_progress" // Int 0..100 for KEY_PACK_ID's pack
    const val KEY_FAILED_COUNT = "failed_count"  // Int, on auto-download failure output

    private const val MAX_ENTRIES = 2_000
    private const val MAX_UNZIPPED_BYTES = 500L * 1024 * 1024
    private val ID_SAFE = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")

    fun isValidPackId(packId: String): Boolean =
        ID_SAFE.matches(packId) && !packId.contains("..")

    fun packsRoot(context: Context): File =
        File(context.applicationContext.filesDir, "packs").apply { mkdirs() }

    fun packDir(context: Context, packId: String): File =
        File(packsRoot(context), packId)

    private fun downloadDir(context: Context): File =
        File(context.applicationContext.filesDir, "packs-downloads").apply { mkdirs() }

    /**
     * CDN URL for [packId] matching Cloudflare R2 layout (`<cdn>/<packId>/<version>.zip`)
     * when [version] is supplied, or `<cdn>/<packId>.zip` otherwise.
     */
    fun packUrl(
        packId: String,
        version: String = "",
        cdnBaseUrl: String = FeatureFlags.CDN_BASE_URL
    ): String {
        val base = cdnBaseUrl.trimEnd('/')
        return if (version.isNotBlank()) "$base/$packId/$version.zip" else "$base/$packId.zip"
    }

    /** Load the pack registry from bundled assets/packs-manifest.json (fallback: builtIn). */
    fun loadManifest(context: Context): PackRegistry = try {
        val json = context.applicationContext.assets
            .open(PackConfig.MANIFEST_ASSET)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        PackRegistry.parseManifest(json)
    } catch (_: Exception) {
        PackRegistry.builtIn()
    }

    /** Map a GoDog programmeId (e.g. `gd-prog-basic`) to its Cloudflare video pack (`gd-video.basic`). */
    fun packIdForProgramme(programmeId: String): String? =
        if (programmeId.startsWith("gd-prog-")) {
            "gd-video." + programmeId.removePrefix("gd-prog-")
        } else {
            null
        }

    fun uniqueWorkName(packId: String): String = "pack-download-$packId"

    /**
     * Enqueue a one-time manual download of [packId] from the CDN. Legacy
     * pack-manager path only — normal flow is [AutoDownloads.ensure].
     * [expectedSha256] (hex, case-insensitive) is verified before install;
     * pass "" to skip (placeholder/testing only). Unique per pack.
     * Returns the work id so the UI can observe progress.
     */
    fun enqueueDownload(
        context: Context,
        packId: String,
        expectedSha256: String = "",
        title: String = packId,
        url: String = packUrl(packId),
        networkType: NetworkType = NetworkType.CONNECTED
    ): UUID {
        require(isValidPackId(packId)) { "Invalid pack id: $packId" }
        val request = OneTimeWorkRequestBuilder<PackDownloadWorker>()
            .setInputData(
                workDataOf(
                    KEY_PACK_ID to packId,
                    KEY_URL to url,
                    KEY_SHA256 to expectedSha256.trim().lowercase(),
                    KEY_TITLE to title
                )
            )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(networkType)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag("pack-download")
            .addTag("pack-$packId")
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(uniqueWorkName(packId), ExistingWorkPolicy.REPLACE, request)
        return request.id
    }

    /** Convenience helper: enqueue a manifest entry using the active Cloudflare R2 CDN base. */
    fun enqueuePack(context: Context, entry: PackManifestEntry): UUID {
        val cdnBase = FeatureFlags.cdnBaseUrl(context)
        return enqueueDownload(
            context = context,
            packId = entry.id,
            expectedSha256 = entry.sha256,
            title = entry.name,
            url = entry.downloadUrl(cdnBase)
        )
    }

    /** Cancel a running/queued download. The `.part` file is kept for resume. */
    fun cancel(context: Context, packId: String) {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(uniqueWorkName(packId))
    }

    /** Delete an installed pack and any partial download for it. */
    fun deletePack(context: Context, packId: String): Boolean {
        if (!isValidPackId(packId)) return false
        cancel(context, packId)
        File(downloadDir(context), "$packId.zip.part").delete()
        val dir = packDir(context, packId)
        val deleted = !dir.exists() || dir.deleteRecursively()
        if (deleted) PackReady.markRemoved(packId)
        return deleted
    }

    /**
     * Scan filesDir/packs and read each meta.json. Cheap, but does disk I/O —
     * call off the main thread. Dirs without meta.json still list (title=id).
     */
    fun installedPacks(context: Context): List<InstalledPack> {
        val root = packsRoot(context)
        return (root.listFiles()?.filter { it.isDirectory } ?: emptyList())
            .filter { isValidPackId(it.name) && !it.name.startsWith(".") }
            .map { dir -> readMeta(dir) }
            .sortedBy { it.title.lowercase() }
    }

    fun installedPack(context: Context, packId: String): InstalledPack? =
        if (!isValidPackId(packId)) null
        else packDir(context, packId).takeIf { it.isDirectory }?.let { readMeta(it) }

    fun isInstalled(context: Context, packId: String): Boolean =
        isValidPackId(packId) && packDir(context, packId).isDirectory

    /**
     * Installed pack ids by directory name only — no meta.json parse, no
     * recursive size walk. This is the hot path for image resolution;
     * [installedPacks] (with sizes) is for the Settings/storage UI only.
     */
    fun installedPackIds(context: Context): Set<String> =
        (packsRoot(context).listFiles()?.filter { it.isDirectory } ?: emptyList())
            .map { it.name }
            .filter { isValidPackId(it) && !it.startsWith(".") }
            .toSet()

    /** Installed pack directories, cheap (see [installedPackIds]). */
    fun installedPackDirs(context: Context): List<File> =
        installedPackIds(context).sorted().map { packDir(context, it) }

    /** Total bytes used by installed packs + partial downloads. Off-main. */
    fun storageUsedBytes(context: Context): Long =
        dirSize(packsRoot(context)) + dirSize(downloadDir(context))

    /**
     * Import a pack zip the user picked with SAF (OpenDocument). Same
     * checksum (when [expectedSha256] given) + safe-unzip install path as a
     * CDN download — this is the offline-testing / sideload route.
     * Returns the installed pack, or null on any validation failure.
     */
    suspend fun importPackFromUri(
        context: Context,
        uri: Uri,
        packIdHint: String = "",
        expectedSha256: String = ""
    ): InstalledPack? = withContext(Dispatchers.IO) {
        try {
            val tmp = File(downloadDir(context), "import-${System.currentTimeMillis()}.zip")
            val input = context.applicationContext.contentResolver.openInputStream(uri)
                ?: return@withContext null
            input.use { src -> FileOutputStream(tmp).use { src.copyTo(it) } }
            try {
                if (expectedSha256.isNotBlank() &&
                    !sha256Hex(tmp).equals(expectedSha256.trim(), ignoreCase = true)
                ) return@withContext null
                val packId = packIdHint.ifBlank { readMetaFromZip(tmp)?.get("id") ?: "" }
                if (!isValidPackId(packId)) return@withContext null
                installZip(context, tmp, packId, titleFallback = packId)
            } finally {
                tmp.delete()
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Build a local PLACEHOLDER pack zip (meta.json + content.json + a real
     * playable tone WAV + notes) so download/install/media flows are testable
     * with no server at all. Returns the zip file in cacheDir; feed it to
     * [installPlaceholderPack] or share it to another device for SAF import.
     */
    fun generatePlaceholderPack(context: Context, packId: String): File {
        require(isValidPackId(packId)) { "Invalid pack id: $packId" }
        val outDir = File(context.applicationContext.cacheDir, "placeholder-packs")
            .apply { mkdirs() }
        val zipFile = File(outDir, "$packId.zip")
        val meta = JsonObject().apply {
            addProperty("id", packId)
            addProperty("title", "PLACEHOLDER — $packId")
            addProperty("version", "0.0.1-placeholder")
            addProperty("contentVersion", FeatureFlags.CONTENT_VERSION)
            addProperty("placeholder", true)
        }
        val content = JsonObject().apply {
            addProperty("placeholder", true)
            addProperty(
                "note",
                "PLACEHOLDER content for '$packId'. Real Woofz/GoDog content " +
                    "arrives in Krish's one-time content drop; shape may change."
            )
            add("lessons", Gson().toJsonTree(listOf(
                mapOf(
                    "id" to "$packId-lesson-1", "title" to "PLACEHOLDER lesson",
                    "minutes" to 5, "video" to "video/$packId-lesson-1.mp4",
                    "audio" to "audio/trainer-tip.wav"
                )
            )))
        }
        ZipOutputStream(FileOutputStream(zipFile)).use { zip ->
            fun entry(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry()
            }
            entry("meta.json", meta.toString().toByteArray(Charsets.UTF_8))
            entry("content.json", content.toString().toByteArray(Charsets.UTF_8))
            entry(
                "README.txt",
                ("PLACEHOLDER PawCoach pack '$packId'.\nGenerated on-device for " +
                    "flow testing. No real training content, video or audio.\n")
                    .toByteArray(Charsets.UTF_8)
            )
            entry("audio/trainer-tip.wav", placeholderWavBytes(freqHz = 440, seconds = 3))
            entry(
                "video/$packId-lesson-1.txt",
                "PLACEHOLDER: real lesson video (.mp4) lands here in the content drop.\n"
                    .toByteArray(Charsets.UTF_8)
            )
        }
        return zipFile
    }

    /** Generate + install a placeholder pack in one call (settings/dev flow). */
    suspend fun installPlaceholderPack(context: Context, packId: String): InstalledPack? =
        withContext(Dispatchers.IO) {
            try {
                val zip = generatePlaceholderPack(context, packId)
                installZip(context, zip, packId, titleFallback = "PLACEHOLDER — $packId")
            } catch (e: Exception) {
                null
            }
        }

    // ---- shared install path (worker + import + placeholder) --------------

    /**
     * Safely unzip [zipFile] into filesDir/packs/<packId>/ via a staging dir
     * (a failed unzip never leaves a half-installed pack). Zip-slip guarded,
     * entry-count and uncompressed-size capped. Writes meta.json if the zip
     * lacked one. Throws IOException on any problem.
     */
    internal fun installZip(
        context: Context,
        zipFile: File,
        packId: String,
        titleFallback: String
    ): InstalledPack {
        require(isValidPackId(packId)) { "Invalid pack id: $packId" }
        val root = packsRoot(context)
        val staging = File(root, ".staging-$packId-${System.currentTimeMillis()}")
        staging.mkdirs()
        try {
            unzipSafely(zipFile, staging)
            val metaFile = File(staging, "meta.json")
            if (!metaFile.isFile) {
                val meta = JsonObject().apply {
                    addProperty("id", packId)
                    addProperty("title", titleFallback)
                    addProperty("version", "")
                    addProperty("contentVersion", FeatureFlags.CONTENT_VERSION)
                    addProperty("placeholder", FeatureFlags.PLACEHOLDER_MODE)
                }
                metaFile.writeText(meta.toString(), Charsets.UTF_8)
            }
            val target = File(root, packId)
            if (target.exists()) target.deleteRecursively()
            if (!staging.renameTo(target)) {
                staging.copyRecursively(target, overwrite = true)
                staging.deleteRecursively()
            }
            // Tell every image slot on screen: re-resolve now, swap the
            // fallback for the real image without leaving the screen.
            PackReady.markInstalled(packId)
            return readMeta(target)
        } catch (e: Exception) {
            staging.deleteRecursively()
            throw if (e is IOException) e else IOException("Pack install failed: ${e.message}", e)
        }
    }

    internal fun partFile(context: Context, packId: String): File =
        File(downloadDir(context), "$packId.zip.part")

    internal fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun unzipSafely(zipFile: File, destDir: File) {
        val destCanonical = destDir.canonicalPath
        var entries = 0
        var totalBytes = 0L
        ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (++entries > MAX_ENTRIES) throw IOException("Pack has too many files")
                val outFile = File(destDir, entry.name)
                // Zip-slip guard: resolved path must stay inside destDir.
                if (!outFile.canonicalPath.startsWith(destCanonical + File.separator)) {
                    throw IOException("Unsafe path in pack: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = zip.read(buffer)
                            if (read < 0) break
                            totalBytes += read
                            if (totalBytes > MAX_UNZIPPED_BYTES) {
                                throw IOException("Pack too large when unzipped")
                            }
                            out.write(buffer, 0, read)
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        if (entries == 0) throw IOException("Pack zip is empty or not a zip")
    }

    private fun readMeta(dir: File): InstalledPack {
        var title = dir.name
        var version = ""
        var contentVersion = ""
        var placeholder = false
        try {
            val metaFile = File(dir, "meta.json")
            if (metaFile.isFile) {
                val obj = JsonParser.parseString(metaFile.readText(Charsets.UTF_8)).asJsonObject
                title = obj.str("title").ifBlank { title }
                version = obj.str("version")
                contentVersion = obj.str("contentVersion")
                placeholder = obj.get("placeholder")?.takeIf { it.isJsonPrimitive }
                    ?.asBoolean ?: false
            }
        } catch (e: Exception) {
            // Corrupt meta.json: still list the pack under its folder name.
        }
        return InstalledPack(
            id = dir.name, title = title, version = version,
            contentVersion = contentVersion, placeholder = placeholder,
            dir = dir, sizeBytes = dirSize(dir), installedAtEpochMs = dir.lastModified()
        )
    }

    private fun readMetaFromZip(zipFile: File): Map<String, String>? = try {
        ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
            var entry = zip.nextEntry
            var found: Map<String, String>? = null
            while (entry != null && found == null) {
                if (entry.name == "meta.json") {
                    val obj = JsonParser.parseString(
                        zip.readBytes().toString(Charsets.UTF_8)
                    ).asJsonObject
                    found = mapOf("id" to obj.str("id"), "title" to obj.str("title"))
                }
                entry = zip.nextEntry
            }
            found
        }
    } catch (e: Exception) {
        null
    }

    private fun JsonObject.str(key: String): String =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString ?: ""

    private fun dirSize(dir: File): Long =
        if (!dir.exists()) 0L
        else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /** Tiny 16-bit mono WAV sine tone — real playable placeholder audio. */
    internal fun placeholderWavBytes(freqHz: Int, seconds: Int, sampleRate: Int = 22_050): ByteArray {
        val frames = sampleRate * seconds
        val dataBytes = frames * 2
        val out = ByteArray(44 + dataBytes)
        fun putStr(offset: Int, s: String) =
            s.toByteArray(Charsets.US_ASCII).copyInto(out, offset)
        fun putInt(offset: Int, v: Int) {
            for (i in 0..3) out[offset + i] = (v shr (8 * i)).toByte()
        }
        fun putShort(offset: Int, v: Int) {
            out[offset] = v.toByte(); out[offset + 1] = (v shr 8).toByte()
        }
        putStr(0, "RIFF"); putInt(4, 36 + dataBytes); putStr(8, "WAVE")
        putStr(12, "fmt "); putInt(16, 16); putShort(20, 1); putShort(22, 1)
        putInt(24, sampleRate); putInt(28, sampleRate * 2)
        putShort(32, 2); putShort(34, 16)
        putStr(36, "data"); putInt(40, dataBytes)
        for (i in 0 until frames) {
            val t = i.toDouble() / sampleRate
            val fade = minOf(1.0, i / (sampleRate * 0.05), (frames - i) / (sampleRate * 0.05))
            val sample = (sin(2.0 * PI * freqHz * t) * fade * Short.MAX_VALUE * 0.4).toInt()
            putShort(44 + i * 2, sample)
        }
        return out
    }
}

/** HTTP 4xx / checksum-class failure: retrying the same file cannot help. */
internal class PermanentDownloadException(message: String) : Exception(message)

/**
 * GET [url] into [part], resuming with a Range header when a partial file
 * exists. The only network request PawCoach ever makes: a plain GET of a
 * static pack zip, no body, nothing uploaded. [onProgress] fires when the
 * whole-percent changes (bytes so far, total or -1). Throws
 * [PermanentDownloadException] on HTTP 4xx, [IOException] on transient
 * network trouble (the `.part` file is kept for resume).
 */
internal fun downloadResumable(
    url: String,
    part: File,
    isStopped: () -> Boolean,
    onProgress: (bytes: Long, total: Long) -> Unit
) {
    part.parentFile?.mkdirs()
    var existing = if (part.isFile) part.length() else 0L
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20_000
        readTimeout = 30_000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "PawCoach/${FeatureFlags.CONTENT_VERSION}")
        if (existing > 0) setRequestProperty("Range", "bytes=$existing-")
    }
    try {
        when (val code = connection.responseCode) {
            HttpURLConnection.HTTP_OK -> existing = 0L // server ignored Range: restart
            HttpURLConnection.HTTP_PARTIAL -> Unit       // resuming from `existing`
            416 -> return // range beyond EOF: .part already holds the whole file
            in 400..499 -> throw PermanentDownloadException("Server returned HTTP $code")
            else -> throw IOException("Server returned HTTP $code")
        }
        val remaining = connection.contentLengthLong // -1 when unknown
        val total = if (remaining >= 0) existing + remaining else -1L
        var downloaded = existing
        var lastPercent = -2
        connection.inputStream.buffered().use { input ->
            FileOutputStream(part, existing > 0).use { out ->
                val buffer = ByteArray(64 * 1024)
                while (!isStopped()) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    downloaded += read
                    val percent =
                        if (total > 0) ((downloaded * 100) / total).toInt() else -1
                    if (percent != lastPercent) {
                        lastPercent = percent
                        onProgress(downloaded, total)
                    }
                }
            }
        }
        if (isStopped()) throw IOException("Download cancelled")
        if (total > 0 && downloaded < total) {
            throw IOException("Connection dropped at $downloaded of $total bytes")
        }
    } finally {
        connection.disconnect()
    }
}

/**
 * Downloads one pack zip (resumable), verifies SHA-256 when expected, and
 * installs it. Progress via setProgressAsync with PackManager.KEY_* keys.
 * Transient network errors retry with backoff (max 3 attempts); checksum
 * mismatch and HTTP 4xx fail permanently and drop the partial file.
 * Manual legacy path (pack manager); auto-download is [AutoDownloadWorker].
 */
class PackDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val packId = inputData.getString(PackManager.KEY_PACK_ID) ?: ""
        val url = inputData.getString(PackManager.KEY_URL) ?: ""
        val expectedSha = inputData.getString(PackManager.KEY_SHA256) ?: ""
        val title = inputData.getString(PackManager.KEY_TITLE) ?: packId
        if (!PackManager.isValidPackId(packId) || url.isBlank()) {
            return failure(packId, "Invalid pack download request")
        }
        val part = PackManager.partFile(applicationContext, packId)
        return try {
            downloadResumable(url, part, { isStopped }) { bytes, total ->
                progress(
                    packId,
                    if (total > 0) ((bytes * 100) / total).toInt() else -1,
                    bytes, total, "downloading"
                )
            }
            if (isStopped) return Result.failure()
            progress(packId, 100, part.length(), part.length(), "verifying")
            if (expectedSha.isNotBlank() &&
                !PackManager.sha256Hex(part).equals(expectedSha, ignoreCase = true)
            ) {
                part.delete() // corrupt/wrong file: resuming it can never help
                return failure(packId, "Checksum mismatch — download discarded, please retry")
            }
            progress(packId, 100, part.length(), part.length(), "installing")
            PackManager.installZip(applicationContext, part, packId, title)
            part.delete()
            progress(packId, 100, part.length(), part.length(), "done")
            Result.success(workDataOf(PackManager.KEY_PACK_ID to packId))
        } catch (e: PermanentDownloadException) {
            part.delete()
            failure(packId, e.message ?: "Download failed")
        } catch (e: IOException) {
            // Keep .part: the retry (or next manual tap) resumes from it.
            if (runAttemptCount < 3 && !isStopped) Result.retry()
            else failure(packId, "Network error: ${e.message ?: "download interrupted"}")
        } catch (e: Exception) {
            failure(packId, "Install failed: ${e.message ?: "unknown error"}")
        }
    }

    private fun failure(packId: String, message: String): Result =
        Result.failure(
            workDataOf(
                PackManager.KEY_PACK_ID to packId,
                PackManager.KEY_ERROR to message
            )
        )

    private fun progress(packId: String, percent: Int, bytes: Long, total: Long, stage: String) {
        setProgressAsync(
            workDataOf(
                PackManager.KEY_PACK_ID to packId,
                PackManager.KEY_PROGRESS to percent,
                PackManager.KEY_BYTES to bytes,
                PackManager.KEY_TOTAL to total,
                PackManager.KEY_STAGE to stage
            )
        )
    }
}

/**
 * Auto-download (v4): every published pack downloads itself after
 * onboarding / first launch. Wi-Fi only by default; any-network or off
 * in Settings; pause/resume in Settings. Queue order is the user's path
 * courses first ([AutoDownloadPlanner.queue]). One sequential worker, so
 * priority is real and the phone never pulls 10 packs at once.
 *
 * Setting + pause + permanently-failed packs persist in SharedPreferences
 * (device only, never leaves the phone). A pack that fails permanently
 * (checksum mismatch / HTTP 4xx) is excluded from the auto queue at that
 * version so launches don't loop on it; Settings offers one Retry.
 * Transient failures keep their `.part` and resume.
 *
 * All methods do disk / WorkManager IPC: call off the main thread.
 */
object AutoDownloads {

    const val UNIQUE_WORK_NAME = "pack-auto-download"
    const val TAG = "pack-auto-download"
    private const val KEY_QUEUE_IDS = "queue_pack_ids"

    private const val PREFS = "paw_downloads"
    private const val KEY_MODE = "auto_mode"
    private const val KEY_PAUSED = "auto_paused"
    private const val KEY_FAILED = "auto_failed"       // set of "packId@version"
    private const val KEY_SIGNATURE = "auto_signature" // mode + queued ids
    private const val KEY_PATH = "auto_path"           // last path programme ids

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun mode(context: Context): AutoDownloadMode =
        AutoDownloadMode.parse(prefs(context).getString(KEY_MODE, null))

    fun isPaused(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PAUSED, false)

    /** Pack ids that failed permanently at their current manifest version. */
    fun failedPackIds(context: Context): Set<String> {
        val failed = prefs(context).getStringSet(KEY_FAILED, emptySet()).orEmpty()
        if (failed.isEmpty()) return emptySet()
        val registry = PackManager.loadManifest(context)
        return failed.mapNotNull { entry ->
            val id = entry.substringBefore('@')
            val version = entry.substringAfter('@', "")
            id.takeIf { registry.byId(it)?.version == version }
        }.toSet()
    }

    internal fun recordFailed(context: Context, packId: String, version: String) {
        val prefs = prefs(context)
        val failed = prefs.getStringSet(KEY_FAILED, emptySet()).orEmpty().toMutableSet()
        failed.removeAll { it.substringBefore('@') == packId }
        failed.add("$packId@$version")
        prefs.edit().putStringSet(KEY_FAILED, failed).apply()
    }

    /** (connected, unmetered) for the active network. */
    fun networkState(context: Context): Pair<Boolean, Boolean> = try {
        val cm = context.applicationContext
            .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val unmetered =
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
        connected to unmetered
    } catch (_: Exception) {
        false to false
    }

    /**
     * Queue every missing published pack, path courses first. Safe to call
     * on every launch / path change: an unchanged queue already waiting or
     * running is left alone; a changed queue (new path, boost, mode)
     * replaces it, resuming partial files. Off / paused cancels instead.
     * Returns the queued pack ids in download order.
     */
    fun ensure(
        context: Context,
        pathProgrammeIds: List<String>,
        boostPackId: String? = null
    ): List<String> {
        val appContext = context.applicationContext
        prefs(appContext).edit()
            .putString(KEY_PATH, pathProgrammeIds.joinToString(","))
            .apply()
        val mode = mode(appContext)
        if (mode == AutoDownloadMode.OFF || isPaused(appContext)) {
            cancel(appContext)
            return emptyList()
        }
        val registry = PackManager.loadManifest(appContext)
        val installedIds = PackManager.installedPacks(appContext).map { it.id }.toSet()
        val queue = AutoDownloadPlanner.queue(
            entries = registry.entries,
            pathProgrammeIds = pathProgrammeIds,
            installedIds = installedIds,
            excludedIds = failedPackIds(appContext),
            boostPackId = boostPackId,
            // Tiny image-only packs (health covers, 0.53 MB) land in
            // seconds instead of after ~143 MB of course video; path
            // courses still come before everything else.
            frontPackIds = AutoDownloadPlanner.imageFrontPackIds(registry.entries),
            // breed-media.all (20.3 MB of breed photos) after the tiny
            // packs + boost, ahead of course video; empty while the
            // breed pack is still a placeholder.
            imagePackIds = AutoDownloadPlanner.imagePackIds(registry.entries)
        )
        if (queue.isEmpty()) {
            cancel(appContext)
            return emptyList()
        }
        val ids = queue.map { it.id }
        val signature = mode.storageValue + "|" + ids.joinToString(",")
        val workManager = WorkManager.getInstance(appContext)
        val active = try {
            workManager.getWorkInfosForUniqueWork(UNIQUE_WORK_NAME).get()
                .any { !it.state.isFinished }
        } catch (_: Exception) {
            false
        }
        if (active && prefs(appContext).getString(KEY_SIGNATURE, null) == signature) {
            return ids // same queue already waiting/running: don't restart it
        }
        val networkType = when (AutoDownloadPlanner.networkRequirement(mode)) {
            AutoNetworkRequirement.UNMETERED -> NetworkType.UNMETERED
            AutoNetworkRequirement.CONNECTED -> NetworkType.CONNECTED
            AutoNetworkRequirement.NONE -> return emptyList() // OFF handled above
        }
        val request = OneTimeWorkRequestBuilder<AutoDownloadWorker>()
            .setInputData(workDataOf(KEY_QUEUE_IDS to ids.toTypedArray()))
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(networkType).build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(TAG)
            .addTag("pack-download")
            .apply { ids.forEach { addTag("pack-$it") } }
            .build()
        workManager.enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        prefs(appContext).edit().putString(KEY_SIGNATURE, signature).apply()
        return ids
    }

    /**
     * The owner just opened a lesson whose pack hasn't arrived: move that
     * pack to the front of the queue (rest keeps path order). No-op when
     * already installed, downloading, paused, off, or permanently failed.
     */
    fun boost(context: Context, packId: String) {
        val appContext = context.applicationContext
        // Placeholder/unpublished packs never queue: a breed slot
        // boosting breed-media.all before its upload must not rebuild
        // the queue chasing a file that is not on the CDN yet.
        if (!AutoDownloadPlanner.isBoostable(
                PackManager.loadManifest(appContext).byId(packId)
            )
        ) return
        if (mode(appContext) == AutoDownloadMode.OFF || isPaused(appContext)) return
        if (PackManager.isInstalled(appContext, packId)) return
        if (packId in failedPackIds(appContext)) return
        val runningThisPack = try {
            WorkManager.getInstance(appContext)
                .getWorkInfosForUniqueWork(UNIQUE_WORK_NAME).get()
                .any {
                    it.state == androidx.work.WorkInfo.State.RUNNING &&
                        it.progress.getString(PackManager.KEY_PACK_ID) == packId
                }
        } catch (_: Exception) {
            false
        }
        if (runningThisPack) return
        // Already at the front of the queued order: every image slot on
        // a list screen boosts the same pack — only the first may
        // replace the work, the rest are no-ops (no queue thrash).
        val signature = prefs(appContext).getString(KEY_SIGNATURE, null)
        val queuedFirst = signature?.substringAfter('|', "")
            ?.substringBefore(',')?.takeIf { it.isNotBlank() }
        if (queuedFirst == packId) {
            val active = try {
                WorkManager.getInstance(appContext)
                    .getWorkInfosForUniqueWork(UNIQUE_WORK_NAME).get()
                    .any { !it.state.isFinished }
            } catch (_: Exception) {
                false
            }
            if (active) return
        }
        val path = prefs(appContext).getString(KEY_PATH, null)
            ?.split(',')?.filter { it.isNotBlank() }.orEmpty()
        ensure(appContext, path, boostPackId = packId)
    }

    /** Change the setting. Off cancels now; other modes re-queue at once. */
    fun setMode(context: Context, mode: AutoDownloadMode, pathProgrammeIds: List<String>) {
        prefs(context).edit().putString(KEY_MODE, mode.storageValue).apply()
        if (mode == AutoDownloadMode.OFF) cancel(context)
        else ensure(context, pathProgrammeIds)
    }

    /** Pause: stop the queue now, keep partial files. Resume re-queues. */
    fun pause(context: Context) {
        prefs(context).edit().putBoolean(KEY_PAUSED, true).apply()
        cancel(context)
    }

    fun resume(context: Context, pathProgrammeIds: List<String>) {
        prefs(context).edit().putBoolean(KEY_PAUSED, false).apply()
        ensure(context, pathProgrammeIds)
    }

    /** Settings Retry after a permanent failure: forget failures, re-queue. */
    fun retryFailed(context: Context, pathProgrammeIds: List<String>) {
        prefs(context).edit().remove(KEY_FAILED).apply()
        ensure(context, pathProgrammeIds)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(UNIQUE_WORK_NAME)
        prefs(context).edit().remove(KEY_SIGNATURE).apply()
    }

    internal fun queueIdsFrom(input: androidx.work.Data): List<String> =
        input.getStringArray(KEY_QUEUE_IDS)?.toList().orEmpty()
}

/**
 * Sequential auto-download queue. Per pack: resumable GET, SHA-256 verify
 * (mandatory — eligible packs always carry a checksum), safe install.
 * One pack failing never blocks the rest: permanent failures are recorded
 * and skipped next time; transient failures retry the queue with backoff
 * (max 3 attempts, then the next launch re-queues). Progress is overall:
 * KEY_PROGRESS = percent of all packs, KEY_PACK_ID = current pack,
 * KEY_PACK_PROGRESS = current pack percent, KEY_BYTES/KEY_TOTAL overall.
 */
class AutoDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        // Setting changed after enqueue: honour it, do nothing.
        if (AutoDownloads.mode(context) == AutoDownloadMode.OFF ||
            AutoDownloads.isPaused(context)
        ) {
            return Result.success()
        }
        val registry = PackManager.loadManifest(context)
        val installedIds = PackManager.installedPacks(context).map { it.id }.toMutableSet()
        val queue = AutoDownloads.queueIdsFrom(inputData)
            .mapNotNull { registry.byId(it) }
            .filter { AutoDownloadPlanner.isAutoDownloadable(it) && it.id !in installedIds }
        if (queue.isEmpty()) return Result.success()

        val cdnBase = FeatureFlags.cdnBaseUrl(context)
        var transientFailures = 0
        var permanentFailures = 0

        for (entry in queue) {
            if (isStopped) return Result.failure()
            // Network dropped / became metered mid-queue: let WorkManager
            // retry us when the constraint holds again.
            val (connected, unmetered) = AutoDownloads.networkState(context)
            if (!AutoDownloadPlanner.canRun(
                    AutoDownloads.mode(context), AutoDownloads.isPaused(context),
                    connected, unmetered
                )
            ) {
                return if (runAttemptCount < 3) Result.retry() else Result.failure(
                    workDataOf(
                        PackManager.KEY_ERROR to "Waiting for an allowed network",
                        PackManager.KEY_FAILED_COUNT to (transientFailures + permanentFailures)
                    )
                )
            }
            val part = PackManager.partFile(context, entry.id)
            try {
                progress(registry.entries, installedIds, entry.id, part.length(), -1, "downloading")
                downloadResumable(entry.downloadUrl(cdnBase), part, { isStopped }) { bytes, total ->
                    progress(
                        registry.entries, installedIds, entry.id, bytes,
                        if (total > 0) ((bytes * 100) / total).toInt() else -1,
                        "downloading"
                    )
                }
                if (isStopped) return Result.failure()
                progress(registry.entries, installedIds, entry.id, part.length(), 100, "verifying")
                // SHA-256 is mandatory here: eligibility required a checksum.
                if (!PackManager.sha256Hex(part).equals(entry.sha256, ignoreCase = true)) {
                    part.delete()
                    AutoDownloads.recordFailed(context, entry.id, entry.version)
                    permanentFailures++
                    continue
                }
                progress(registry.entries, installedIds, entry.id, part.length(), 100, "installing")
                PackManager.installZip(context, part, entry.id, entry.name)
                part.delete()
                installedIds.add(entry.id)
                progress(registry.entries, installedIds, entry.id, 0L, 100, "done")
            } catch (e: PermanentDownloadException) {
                part.delete()
                AutoDownloads.recordFailed(context, entry.id, entry.version)
                permanentFailures++
            } catch (e: IOException) {
                if (isStopped) return Result.failure()
                transientFailures++ // .part kept; retry resumes it
            } catch (e: Exception) {
                // Install/unzip failure on a verified file: permanent for
                // this version, don't loop on it every launch.
                part.delete()
                AutoDownloads.recordFailed(context, entry.id, entry.version)
                permanentFailures++
            }
        }

        return when {
            transientFailures > 0 && runAttemptCount < 3 -> Result.retry()
            transientFailures > 0 || permanentFailures > 0 -> Result.failure(
                workDataOf(
                    PackManager.KEY_ERROR to
                        "${transientFailures + permanentFailures} pack(s) didn't download",
                    PackManager.KEY_FAILED_COUNT to (transientFailures + permanentFailures)
                )
            )
            else -> Result.success()
        }
    }

    private fun progress(
        entries: List<PackManifestEntry>,
        installedIds: Set<String>,
        packId: String,
        packBytes: Long,
        packPercent: Int,
        stage: String
    ) {
        val overall = AutoDownloadPlanner.progress(entries, installedIds, packId, packBytes)
        setProgressAsync(
            workDataOf(
                PackManager.KEY_PACK_ID to packId,
                PackManager.KEY_PROGRESS to overall.percent,
                PackManager.KEY_PACK_PROGRESS to packPercent,
                PackManager.KEY_BYTES to overall.doneBytes,
                PackManager.KEY_TOTAL to overall.totalBytes,
                PackManager.KEY_STAGE to stage
            )
        )
    }
}
