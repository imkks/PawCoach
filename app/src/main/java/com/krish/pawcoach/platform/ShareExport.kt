package com.krish.pawcoach.platform

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.krish.pawcoach.data.DogProfile
import com.krish.pawcoach.data.DogProgress
import com.krish.pawcoach.data.Logic
import com.krish.pawcoach.data.UserState
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Sharing + export/import, all local: generated PNGs and JSON files leave the
 * device only through the Android share sheet / SAF picker the user drives.
 * No server, no account — backup and family sharing are file-based.
 *
 * Files are shared via FileProvider (authority "<package>.fileprovider",
 * declared in AndroidManifest + res/xml/file_paths.xml: cache/shared,
 * files/exports, files/packs).
 */
object ShareExport {

    fun fileProviderAuthority(context: Context): String =
        context.packageName + ".fileprovider"

    // ---- certificate / passport sharing ------------------------------------

    /**
     * Share a programme/exam certificate as a generated PNG (teal/amber,
     * 1200x900) plus a text summary. Returns false if rendering/sharing
     * failed so the UI can fall back to [shareText].
     */
    fun shareCertificate(
        context: Context,
        dogName: String,
        title: String,
        subtitle: String,
        stats: List<Pair<String, String>> = emptyList()
    ): Boolean {
        val text = certificateText(dogName, title, subtitle, stats)
        val png = renderCertificatePng(context, dogName, title, subtitle, stats)
        return if (png != null) shareFile(context, png, "image/png", text, title)
        else shareText(context, text, title)
    }

    /** Share the dog's passport (stamps + headline stats) as PNG + text. */
    fun sharePassport(
        context: Context,
        dog: DogProfile,
        progress: DogProgress,
        stampLabels: List<String>
    ): Boolean {
        val stats = listOf(
            "Points" to progress.points.toString(),
            "Day streak" to progress.streak.toString(),
            "Lessons done" to progress.completedLessons.size.toString(),
            "Stamps" to stampLabels.size.toString()
        )
        val subtitle = listOf(dog.breed, dog.ageGroup).filter { it.isNotBlank() }
            .joinToString(" · ").ifBlank { "PawCoach passport" }
        val text = buildString {
            appendLine("${dog.name}'s PawCoach passport")
            appendLine(subtitle)
            stats.forEach { (k, v) -> appendLine("$k: $v") }
            if (stampLabels.isNotEmpty()) {
                appendLine("Stamps: " + stampLabels.joinToString(", "))
            }
        }.trim()
        val png = renderCertificatePng(
            context, dog.name, "Training Passport", subtitle, stats,
            footerLines = stampLabels.take(6)
        )
        return if (png != null) {
            shareFile(context, png, "image/png", text, "${dog.name}'s passport")
        } else {
            shareText(context, text, "${dog.name}'s passport")
        }
    }

    fun certificateText(
        dogName: String,
        title: String,
        subtitle: String,
        stats: List<Pair<String, String>> = emptyList()
    ): String = buildString {
        appendLine("$dogName — $title")
        if (subtitle.isNotBlank()) appendLine(subtitle)
        stats.forEach { (k, v) -> appendLine("$k: $v") }
        append("Trained with PawCoach")
    }.trim()

    /**
     * Draw the certificate card to cacheDir/shared/ PNG and return the file
     * (null on failure). Exposed so UI can preview/save it without sharing.
     */
    fun renderCertificatePng(
        context: Context,
        dogName: String,
        title: String,
        subtitle: String,
        stats: List<Pair<String, String>> = emptyList(),
        footerLines: List<String> = emptyList()
    ): File? = try {
        val width = 1200
        val height = 900
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val teal = Color.rgb(0x1B, 0x5E, 0x5A)
        val tealDeep = Color.rgb(0x12, 0x3F, 0x3C)
        val amber = Color.rgb(0xF5, 0x9E, 0x0B)
        val cream = Color.rgb(0xFC, 0xF9, 0xF4)
        val ink = Color.rgb(0x1C, 0x24, 0x22)
        val inkSoft = Color.rgb(0x4A, 0x57, 0x54)

        fun paint(color: Int, size: Float, bold: Boolean = false): Paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = size
                typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                textAlign = Paint.Align.CENTER
            }

        canvas.drawColor(cream)
        // Teal header band + amber rule, double border frame.
        canvas.drawRect(0f, 0f, width.toFloat(), 190f, Paint().apply { color = teal })
        canvas.drawRect(0f, 190f, width.toFloat(), 206f, Paint().apply { color = amber })
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = teal; style = Paint.Style.STROKE; strokeWidth = 6f
        }
        canvas.drawRoundRect(RectF(36f, 36f, width - 36f, height - 36f), 36f, 36f, frame)
        frame.strokeWidth = 2f
        canvas.drawRoundRect(RectF(56f, 56f, width - 56f, height - 56f), 28f, 28f, frame)

        canvas.drawText("PAWCOACH", width / 2f, 105f, paint(Color.WHITE, 54f, bold = true))
        canvas.drawText(
            "CERTIFICATE", width / 2f, 158f,
            paint(Color.rgb(0xFD, 0xEB, 0xD2), 34f, bold = true)
        )
        canvas.drawText(dogName.ifBlank { "My dog" }, width / 2f, 330f, paint(tealDeep, 92f, bold = true))
        canvas.drawText(title, width / 2f, 415f, paint(ink, 52f, bold = true))
        if (subtitle.isNotBlank()) {
            canvas.drawText(subtitle, width / 2f, 475f, paint(inkSoft, 36f))
        }
        // Amber paw-print dots as a divider.
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = amber }
        listOf(-70f, -24f, 24f, 70f).forEach { dx ->
            canvas.drawCircle(width / 2f + dx, 530f, 13f, dot)
        }
        canvas.drawCircle(width / 2f, 562f, 22f, dot)

        var y = 650f
        if (stats.isNotEmpty()) {
            val line = stats.joinToString("   ·   ") { (k, v) -> "$k $v" }
            canvas.drawText(line, width / 2f, y, paint(ink, 38f, bold = true))
            y += 58f
        }
        footerLines.take(3).forEach { line ->
            canvas.drawText(line, width / 2f, y, paint(inkSoft, 32f))
            y += 46f
        }
        val date = SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date())
        canvas.drawText(date, width / 2f, height - 92f, paint(inkSoft, 30f))

        val dir = File(context.applicationContext.cacheDir, "shared").apply { mkdirs() }
        val safe = dogName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
            .ifBlank { "dog" }
        val file = File(dir, "pawcoach-certificate-$safe.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        file
    } catch (e: Exception) {
        null
    }

    // ---- generic share helpers ----------------------------------------------

    fun shareText(context: Context, text: String, title: String = "Share"): Boolean = try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, title).withNewTaskIfNeeded(context))
        true
    } catch (e: Exception) {
        false
    }

    /** Share a file via FileProvider with read permission granted to receiver. */
    fun shareFile(
        context: Context,
        file: File,
        mimeType: String,
        text: String = "",
        title: String = "Share"
    ): Boolean = try {
        val uri = FileProvider.getUriForFile(context, fileProviderAuthority(context), file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            if (text.isNotBlank()) putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title).withNewTaskIfNeeded(context))
        true
    } catch (e: Exception) {
        false
    }

    private fun Intent.withNewTaskIfNeeded(context: Context): Intent {
        // startActivity from a non-Activity context needs this flag.
        if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return this
    }

    // ---- backup v2 -----------------------------------------------------------

    /**
     * Backup v2 JSON:
     * {"app":"pawcoach","schemaVersion":2,"contentVersion":"...",
     *  "exportedAtEpochMs":...,"user":{...UserState...}}
     * v1 (Logic.encodeBackup) stays readable via [importBackupJson].
     */
    fun exportBackupJson(user: UserState): String {
        val root = JsonObject().apply {
            addProperty("app", "pawcoach")
            addProperty("schemaVersion", FeatureFlags.BACKUP_SCHEMA_VERSION)
            addProperty("contentVersion", FeatureFlags.CONTENT_VERSION)
            addProperty("exportedAtEpochMs", System.currentTimeMillis())
            add("user", Gson().toJsonTree(user))
        }
        return root.toString()
    }

    /**
     * Validate + parse a backup (v2, or legacy v1). Null for blank/corrupt/
     * foreign/future-schema files. The user object itself is validated and
     * sanitised by Logic.decodeBackup (re-wrapped as v1), so import can
     * never produce a half-null UserState.
     */
    fun importBackupJson(json: String): UserState? {
        if (json.isBlank()) return null
        return try {
            val root = JsonParser.parseString(json)
            if (!root.isJsonObject) return null
            val obj = root.asJsonObject
            if (obj.str("app") != "pawcoach") return null
            val schema = obj.get("schemaVersion")
            if (schema == null) {
                // Legacy v1: {"app","version":1,"user"} — Logic validates fully.
                return Logic.decodeBackup(json)
            }
            if (!schema.isJsonPrimitive || !schema.asJsonPrimitive.isNumber) return null
            val schemaVersion = schema.asDouble
            if (schemaVersion < 1.0 || schemaVersion > FeatureFlags.BACKUP_SCHEMA_VERSION) {
                return null // from a newer app version: refuse rather than mangle
            }
            val userEl = obj.get("user")
            if (userEl == null || !userEl.isJsonObject) return null
            val rewrapped = JsonObject().apply {
                addProperty("app", "pawcoach")
                addProperty("version", 1)
                add("user", userEl)
            }
            Logic.decodeBackup(rewrapped.toString())
        } catch (e: Exception) {
            null
        }
    }

    /** Write backup v2 to filesDir/exports/ and return the file (for SAF/share). */
    fun writeBackupFile(context: Context, user: UserState): File? = try {
        val dir = File(context.applicationContext.filesDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        File(dir, "pawcoach-backup-$stamp.json").apply {
            writeText(exportBackupJson(user), Charsets.UTF_8)
        }
    } catch (e: Exception) {
        null
    }

    /** Share backup v2 as a .json file through the share sheet. */
    fun shareBackupFile(context: Context, user: UserState): Boolean {
        val file = writeBackupFile(context, user) ?: return false
        return shareFile(
            context, file, "application/json",
            text = "PawCoach backup — import it in Settings to restore.",
            title = "PawCoach backup"
        )
    }

    /** Read + validate a backup the user picked with SAF. Null if invalid. */
    fun readBackupFromUri(context: Context, uri: Uri): UserState? = try {
        val json = context.applicationContext.contentResolver
            .openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
        json?.let { importBackupJson(it) }
    } catch (e: Exception) {
        null
    }

    // ---- family share code ---------------------------------------------------

    /** Parsed family-share file: read-only snapshot for a family member. */
    data class FamilyShare(
        val code: String,
        val dog: DogProfile,
        val points: Int,
        val streak: Int,
        val lessonsDone: Int,
        val stamps: List<String>,
        val exportedAtEpochMs: Long
    )

    /**
     * Short human code identifying this dog's share snapshot, e.g.
     * "PAW-7K2Q-9XD4". Deterministic per dog+progress so re-exports of the
     * same state match; it is a label/checksum, NOT a server lookup key
     * (there is no server — the JSON file itself carries the data).
     */
    fun familyShareCode(dog: DogProfile, progress: DogProgress): String {
        val seed = "${dog.id}|${dog.name}|${progress.points}|${progress.streak}|" +
            progress.completedLessons.sorted().joinToString(",")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(seed.toByteArray(Charsets.UTF_8))
        val alphabet = "ABCDEFGHJKMNPQRSTUVWXYZ23456789" // no look-alikes
        val chars = (0 until 8).map { alphabet[(digest[it].toInt() and 0xFF) % alphabet.length] }
        return "PAW-" + chars.subList(0, 4).joinToString("") +
            "-" + chars.subList(4, 8).joinToString("")
    }

    fun exportFamilyShareJson(user: UserState, dogId: String = user.activeDogId): String? {
        val dog = user.dogs.firstOrNull { it.id == dogId } ?: user.activeDog() ?: return null
        val progress = user.progressOf(dog.id)
        val root = JsonObject().apply {
            addProperty("app", "pawcoach")
            addProperty("type", "family-share")
            addProperty("schemaVersion", FeatureFlags.BACKUP_SCHEMA_VERSION)
            addProperty("contentVersion", FeatureFlags.CONTENT_VERSION)
            addProperty("code", familyShareCode(dog, progress))
            addProperty("exportedAtEpochMs", System.currentTimeMillis())
            add("dog", Gson().toJsonTree(dog))
            add("progress", JsonObject().apply {
                addProperty("points", progress.points)
                addProperty("streak", progress.streak)
                addProperty("lessonsDone", progress.completedLessons.size)
                add("stamps", Gson().toJsonTree(progress.stamps.sorted()))
            })
        }
        return root.toString()
    }

    /** Write + share the family-share JSON file (code included in the text). */
    fun shareFamilyCodeFile(
        context: Context,
        user: UserState,
        dogId: String = user.activeDogId
    ): Boolean {
        val json = exportFamilyShareJson(user, dogId) ?: return false
        val dog = user.dogs.firstOrNull { it.id == dogId } ?: user.activeDog() ?: return false
        val code = familyShareCode(dog, user.progressOf(dog.id))
        return try {
            val dir = File(context.applicationContext.filesDir, "exports").apply { mkdirs() }
            val file = File(dir, "pawcoach-family-$code.json").apply {
                writeText(json, Charsets.UTF_8)
            }
            shareFile(
                context, file, "application/json",
                text = "Follow ${dog.name} on PawCoach — family code $code. " +
                    "Open this file in PawCoach to see their progress.",
                title = "Family share code $code"
            )
        } catch (e: Exception) {
            false
        }
    }

    /** Validate + parse a family-share file. Null for anything else. */
    fun parseFamilyShareJson(json: String): FamilyShare? {
        if (json.isBlank()) return null
        return try {
            val obj = JsonParser.parseString(json).asJsonObject
            if (obj.str("app") != "pawcoach" || obj.str("type") != "family-share") return null
            val dogEl = obj.get("dog")
            if (dogEl == null || !dogEl.isJsonObject) return null
            val dog = Gson().fromJson(dogEl, DogProfile::class.java) ?: return null
            if (dog.name.isNullOrBlank()) return null
            val progress = obj.get("progress")?.takeIf { it.isJsonObject }?.asJsonObject
            val stamps = progress?.get("stamps")?.takeIf { it.isJsonArray }
                ?.asJsonArray?.mapNotNull {
                    it.takeIf { el -> el.isJsonPrimitive && el.asJsonPrimitive.isString }
                        ?.asString
                } ?: emptyList()
            FamilyShare(
                code = obj.str("code"),
                dog = dog.copy(
                    name = dog.name,
                    breed = dog.breed ?: "",
                    ageGroup = dog.ageGroup ?: "",
                    size = dog.size ?: "",
                    goals = dog.goals?.filterNotNull() ?: emptyList(),
                    issues = dog.issues?.filterNotNull() ?: emptyList(),
                    programmeId = dog.programmeId ?: ""
                ),
                points = progress?.int("points") ?: 0,
                streak = progress?.int("streak") ?: 0,
                lessonsDone = progress?.int("lessonsDone") ?: 0,
                stamps = stamps,
                exportedAtEpochMs = obj.get("exportedAtEpochMs")
                    ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
                    ?.asLong ?: 0L
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun JsonObject.str(key: String): String =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString ?: ""

    private fun JsonObject.int(key: String): Int =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.asInt ?: 0
}
