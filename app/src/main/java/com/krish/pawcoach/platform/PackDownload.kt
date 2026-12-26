package com.krish.pawcoach.platform

import android.content.Context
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
 * One-time content-pack downloads — the ONLY network use in PawCoach v2.
 *
 * Cost model (Krish): packs are static zips on a CDN, fetched once on an
 * explicit user tap, then used offline forever. No API server, no account,
 * no background polling or sync. Downloads are resumable (HTTP Range +
 * `.part` file), SHA-256 verified when an expected checksum is supplied, and
 * unzipped with a zip-slip guard into `filesDir/packs/<packId>/`.
 *
 * Pack zip layout (root of zip):
 *   meta.json       {"id","title","version","contentVersion","placeholder"}
 *   content.json    lessons/programmes payload (coordinator-defined)
 *   video/<lessonId>.mp4, audio/<trackId>.mp3|wav, images/...  (optional)
 *
 * Until the real CDN exists ([FeatureFlags.isCdnConfigured] == false) the
 * whole flow is testable offline: [PackManager.generatePlaceholderPack] +
 * [PackManager.installPlaceholderPack], or [PackManager.importPackFromUri]
 * with any zip picked via the Storage Access Framework.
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
     * Enqueue a one-time download of [packId] from the CDN. Explicit user
     * action only — call this from a tap, never on app start.
     * [expectedSha256] (hex, case-insensitive) is verified before install;
     * pass "" to skip (placeholder/testing only). Unique per pack: a second
     * tap while one is running is ignored (KEEP). Returns the work id so the
     * UI can observe progress via WorkManager.getWorkInfoByIdLiveData/Flow.
     */
    fun enqueueDownload(
        context: Context,
        packId: String,
        expectedSha256: String = "",
        title: String = packId,
        url: String = packUrl(packId)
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
                    .setRequiredNetworkType(NetworkType.CONNECTED)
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
        return !dir.exists() || dir.deleteRecursively()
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

/**
 * Downloads one pack zip (resumable), verifies SHA-256 when expected, and
 * installs it. Progress via setProgressAsync with PackManager.KEY_* keys.
 * Transient network errors retry with backoff (max 3 attempts); checksum
 * mismatch and HTTP 4xx fail permanently and drop the partial file.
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
            downloadResumable(packId, url, part)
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

    private class PermanentDownloadException(message: String) : Exception(message)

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

    /** GET [url] into [part], resuming with a Range header when possible. */
    private fun downloadResumable(packId: String, url: String, part: File) {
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
                    while (!isStopped) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        downloaded += read
                        val percent =
                            if (total > 0) ((downloaded * 100) / total).toInt() else -1
                        if (percent != lastPercent) {
                            lastPercent = percent
                            progress(packId, percent, downloaded, total, "downloading")
                        }
                    }
                }
            }
            if (isStopped) throw IOException("Download cancelled")
            if (total > 0 && downloaded < total) {
                throw IOException("Connection dropped at $downloaded of $total bytes")
            }
        } finally {
            connection.disconnect()
        }
    }
}
