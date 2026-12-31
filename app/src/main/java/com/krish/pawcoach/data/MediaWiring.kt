package com.krish.pawcoach.data

/**
 * Which published CDN media a UI slot may show (Lane 3, CDN wiring).
 * Pure Kotlin/JVM so the counts are unit-testable against core-pack.
 *
 * Published (packs-manifest.json, version 1.0.0): the 9 GoDog course
 * packs (`gd-video.*`: 40 lesson covers + videos + 131 step images),
 * `health-media.all` (20 article covers/thumbs + 3 topic icons),
 * `woofz-media.all` (48 command covers+icons, 75 programme/plan
 * covers, 20 certificate covers+thumbs), `breed-media.all` (815
 * breeds, adult + puppy photos) and `woofz-audio.sfx`.
 * `solver-media.all` (23 solver + 6 empty-state illustrations) is
 * published. `scene-media.all` (190 own illustrations: mapped
 * lesson/article/programme covers, the 22 screens-only command
 * covers, category shelves, heroes/spots — see [SceneMedia]) is
 * built but upload-pending: its slots resolve scene-first and show
 * the published-pack/Canvas fallback until it publishes, then
 * light up with no call-site change. `demo-video.all` (93 demo
 * MP4s: 23 solvers + 70 commands) is generating, not uploaded:
 * its placeholder entry never queues/boosts and demo slots keep
 * their cover art until it publishes (see [demoVideoForLesson]).
 */
object MediaWiring {

    /** Care chip label -> health topic icon name, or null ("All"). */
    fun healthTopicForLabel(label: String): String? =
        when (label.trim().lowercase()) {
            "vaccination", "vaccinations" -> "vaccination"
            "ticks & fleas", "ticks and fleas", "ticks", "fleas" -> "ticks"
            "deworming", "worms", "worming" -> "worms"
            else -> null
        }

    /** The 3 topic icons published in health-media.all, in chip order. */
    val healthTopics: List<String> = listOf("vaccination", "ticks", "worms")

    /**
     * First-lesson cover for a programme, or null when no published
     * pack carries one (every Woofz programme). GoDog programmes
     * reuse their first lesson's cover — there is no programme art.
     */
    fun programmeCoverLessonId(
        programmeId: String,
        lessonIds: List<String>
    ): String? =
        if (AutoDownloadPlanner.packIdForProgramme(programmeId) == null) null
        else lessonIds.firstOrNull { it.isNotBlank() }

    /** True when this lesson's cover/video/step media is published. */
    fun hasPublishedLessonMedia(programmeId: String): Boolean =
        AutoDownloadPlanner.packIdForProgramme(programmeId) != null

    /**
     * Orphan bucket programmes: the only wz-prog-* with no cover in
     * woofz-media.all (48 covers for the other 48 wz-prog-*).
     */
    private val coverlessWoofzProgrammeIds = setOf(
        "wz-prog-orphan-training",
        "wz-prog-orphan-plan"
    )

    /**
     * True when this programme/plan has a direct cover in
     * woofz-media.all. Exact for wz-prog-* (all but the 2 orphan
     * buckets). wz-plan-* is prefix-wide: 27 of 29 plans have covers
     * and core-pack carries no field naming the 2 without, so those
     * 2 keep the designed fallback (never a broken slot).
     */
    fun hasPublishedWoofzProgrammeCover(programmeId: String): Boolean =
        (programmeId.startsWith("wz-prog-") &&
            programmeId !in coverlessWoofzProgrammeIds) ||
            programmeId.startsWith("wz-plan-")

    /**
     * The 48 commands with a cover+icon in woofz-media.all. The
     * other 22 core-pack commands are `screens_only` in the source
     * (no image_url/icon_url, hence no file in the pack); naming the
     * exact set stops their slots reserving space for media that
     * cannot arrive. Regenerate from core-pack commands where
     * sourceType != "screens_only" if the pack is rebuilt.
     */
    val publishedCommandIds: Set<String> = setOf(
        "wz-cmd-01c1b1a5-3610-4d02-a153-7b68d76163e1",
        "wz-cmd-08942c86-a31c-4174-9032-984c3455a811",
        "wz-cmd-0c3b965f-43d7-412d-9699-9c5045e63dad",
        "wz-cmd-0cc08de8-1cb9-40fa-83aa-998e0c1ce288",
        "wz-cmd-114cd421-5048-4dfb-9b4c-5d2bbe228238",
        "wz-cmd-130b5fc9-d4eb-4a37-bb05-b37adc624fc5",
        "wz-cmd-179ae040-f072-4c07-b7e9-efaa822c066f",
        "wz-cmd-1f9ac119-9a42-44b5-87f8-9bad00c0ada7",
        "wz-cmd-21a8f54c-318f-4e75-8eb5-5ac9d9fa50cd",
        "wz-cmd-242629a4-6e34-4825-aa90-0d29395a4ad6",
        "wz-cmd-26c1af6a-2b47-4bce-a649-069955ae2c99",
        "wz-cmd-2a8eb233-34e8-482e-b0bb-42f1981ac110",
        "wz-cmd-3156adb1-4104-41d1-bdfd-eac4c6fcabd7",
        "wz-cmd-45b228e3-142b-4439-8ab0-1f8ba156eb43",
        "wz-cmd-46245dbb-c130-41a2-9713-aa4c93ae6a67",
        "wz-cmd-549dce1a-5801-4196-82cc-4cc092a24784",
        "wz-cmd-5893eb85-3e54-4719-99e1-dfbac251ca14",
        "wz-cmd-64c6bf7c-d68a-4198-a3b8-5734ce82462d",
        "wz-cmd-6d2748c2-9684-4a07-bf85-67adf7458838",
        "wz-cmd-78a058c6-cbca-4d59-8576-c9171dbb86ca",
        "wz-cmd-7a554be0-c349-408e-a6b5-c717e691d423",
        "wz-cmd-7d4948b9-7182-40f1-89a9-c1a803128160",
        "wz-cmd-7eceff68-05a0-4ac4-9da6-43e48df0d8c3",
        "wz-cmd-7ee88ff9-55d0-4a17-8cd4-1483a05e7023",
        "wz-cmd-83fbc594-7271-4166-8785-c61f506195df",
        "wz-cmd-9e0d62f9-4778-450b-9741-a14d9000aff4",
        "wz-cmd-a6205a29-5420-495c-bd73-072cf0fddfef",
        "wz-cmd-a83cc3cc-914e-44b8-b84e-b50aff3916bf",
        "wz-cmd-ac2b4136-a0bf-49e6-b541-f4f81148da05",
        "wz-cmd-acab982f-f980-4ebf-9bac-33a358b7a4a3",
        "wz-cmd-aebfce78-0b8c-46aa-95b0-cf8a6367fc7a",
        "wz-cmd-b0a22a76-05e5-4191-ad03-c22d1af318e7",
        "wz-cmd-c08c9576-5ca0-4bd3-9cf5-cbd2a486b010",
        "wz-cmd-c55d6573-e7e7-4688-8645-f0aa8c6ce1de",
        "wz-cmd-d5541571-890b-4fdb-962c-12e2e2e08601",
        "wz-cmd-d847d9f5-52e5-4780-ab09-0ddc67c26809",
        "wz-cmd-e0b4289a-5369-4d88-bb62-3866c39fd169",
        "wz-cmd-e3559327-2913-4336-913e-e9a4caae8ad8",
        "wz-cmd-e62736e8-398a-4513-8a98-8c3a4f19b658",
        "wz-cmd-eac6609f-74eb-4110-8f24-50de1cc864ae",
        "wz-cmd-ecfa5205-41a4-46bd-b2c1-e9462d289c80",
        "wz-cmd-eef34d02-1434-4bb8-8ebd-99ac55fd9ad0",
        "wz-cmd-ef9ae0fd-bda8-4321-864d-d8a4bb607c9c",
        "wz-cmd-f3ab7a92-6461-414e-b31f-44a6cf5758ba",
        "wz-cmd-f3cbf390-8513-4280-a69d-fdef7d12479f",
        "wz-cmd-f49cc4f3-841c-47ac-8e58-838c2c430c3e",
        "wz-cmd-f64101cf-5940-4419-ab8a-f43fa08f3b42",
        "wz-cmd-feae343c-02c6-4964-a6c5-504968221f95"
    )

    /**
     * The 23 solvers with an illustration in solver-media.all
     * (solver/<id>.webp; zip built 2026-12-28, upload pending —
     * slots fall back to Canvas art until it publishes). Exact set,
     * like [publishedCommandIds]: a future solver with no file must
     * not reserve a slot for media that cannot arrive.
     */
    val solverMediaIds: Set<String> = setOf(
        "wz-solver-d7778884-4163-4866-9162-abdd602e75a1",
        "wz-solver-00ddcbb7-12e1-452b-859c-66ca88c2d0f0",
        "wz-solver-92d0c8b3-3c00-4a0d-a611-8ebcf98166af",
        "wz-solver-d90763ee-b1d9-4eb1-95b3-4924f8e8a1b4",
        "wz-solver-e2dc6e0d-131e-435d-bbde-b6f935fc59a4",
        "wz-solver-dc65ed00-b8ee-4e11-9d41-8cba56067487",
        "wz-solver-38de1b61-39e6-424d-b9de-d5fec715dba1",
        "wz-solver-69dbfe21-d016-4c1d-b9cf-3a8641c0afa5",
        "wz-solver-d64d828e-c4df-4c0d-a18b-b33d8ab79c17",
        "wz-solver-9b0678ef-76ec-426b-bcb8-7317a32a8a54",
        "wz-solver-911f7ed7-3c36-4749-997a-df8c030cc24f",
        "wz-solver-f8746504-26e5-4199-9ff3-2cac99f32da3",
        "wz-solver-59ed5636-3ae7-4586-b672-93770197b2ca",
        "wz-solver-889179e2-de4c-4519-93b3-d574fae0bf34",
        "wz-solver-53ab57da-d46e-45d4-8cbc-0a70937197fb",
        "wz-solver-550c9c90-f872-4596-9196-3ae68fa25841",
        "wz-solver-721cd7c0-935f-46ef-8dbb-b8825cc9b658",
        "wz-solver-40d254cb-a578-4285-affc-6277bde12192",
        "wz-solver-7db0abda-94be-44e0-8261-a38b133f18a0",
        "wz-solver-cee3390d-a961-429e-b318-532c21eb5599",
        "solver-biting",
        "solver-toilet",
        "solver-jumping"
    )

    /** True when this solver has an illustration in solver-media.all. */
    fun hasSolverMedia(solverId: String): Boolean =
        solverId in solverMediaIds

    /**
     * Empty-state illustration for the copy a call site already
     * wrote, or null to keep the Canvas dog. One of
     * [PackImagePaths.EMPTY_ASSETS]; order matters — "Course
     * complete" is a celebration, not a miss, and pack-waiting copy
     * ("With pack.") is offline-waiting, not no-results.
     */
    fun emptyAssetFor(title: String, body: String): String? {
        val t = title.lowercase()
        val b = body.lowercase()
        val text = "$t. $b"
        return when {
            listOf("celebrat", "well done", "congrats", "complete")
                .any { it in text } -> "celebration"
            listOf("no dog yet", "meet your dog", "no plan yet")
                .any { it in t } -> "no-dog-yet"
            listOf(
                "favourite", "favorite", "saved", "collection",
                "moments", "tap a heart"
            ).any { it in text } -> "no-saved"
            listOf(
                "offline", "waiting", "wi-fi", "wifi", "downloading",
                "arriving", "with pack", "full pack"
            ).any { it in text } -> "offline-waiting"
            listOf("all done", "caught up", "nothing due", "nothing left")
                .any { it in text } -> "all-done"
            listOf(
                "nothing", "not found", "no results", "try another",
                "shorter word"
            ).any { it in text } ||
                t.startsWith("no ") -> "no-results"
            else -> null
        }
    }

    /** True when this command has a cover/icon in woofz-media.all. */
    fun hasPublishedCommandMedia(commandId: String): Boolean =
        commandId in publishedCommandIds

    /** True when this command has any cover: woofz 48 or scene 22 = 70. */
    fun hasCommandMedia(commandId: String): Boolean =
        hasPublishedCommandMedia(commandId) ||
            SceneMedia.hasCommandCover(commandId)

    /**
     * One demo video in demo-video.all. The published pack ships
     * movement-named files (`demo/<movement>.mp4`, 88 clips), not
     * `demo/<kind>-<id>.mp4`, so [file] is the movement name from
     * the maps below; no repack needed.
     */
    data class DemoVideoRef(
        val kind: String, val id: String, val file: String? = null
    ) {
        /** Pack-relative path, e.g. demo/barking-quiet.mp4. */
        val relativePath: String?
            get() = file?.let { "demo/$it.mp4" }
    }

    /** Solver id -> movement file in demo-video.all (17 of 23). */
    val demoFileForSolverId: Map<String, String> = mapOf(
        "wz-solver-d7778884-4163-4866-9162-abdd602e75a1" to "barking-quiet",
        "wz-solver-00ddcbb7-12e1-452b-859c-66ca88c2d0f0" to "doorbell-calm",
        "wz-solver-e2dc6e0d-131e-435d-bbde-b6f935fc59a4" to "alone-anxiety-settle",
        "wz-solver-69dbfe21-d016-4c1d-b9cf-3a8641c0afa5" to "chewing-redirect",
        "wz-solver-9b0678ef-76ec-426b-bcb8-7317a32a8a54" to "leash-reactivity-calm",
        "wz-solver-cee3390d-a961-429e-b318-532c21eb5599" to "resource-guarding-trade",
        "solver-toilet" to "toilet-puppy-pad",
        "solver-jumping" to "jumping-greeting",
        "wz-solver-92d0c8b3-3c00-4a0d-a611-8ebcf98166af" to "barking-quiet",
        "wz-solver-d90763ee-b1d9-4eb1-95b3-4924f8e8a1b4" to "barking-quiet",
        "wz-solver-d64d828e-c4df-4c0d-a18b-b33d8ab79c17" to "leash-reactivity-calm",
        "wz-solver-911f7ed7-3c36-4749-997a-df8c030cc24f" to "heel-walking",
        "wz-solver-f8746504-26e5-4199-9ff3-2cac99f32da3" to "heel-walking",
        "wz-solver-59ed5636-3ae7-4586-b672-93770197b2ca" to "alone-anxiety-settle",
        "wz-solver-889179e2-de4c-4519-93b3-d574fae0bf34" to "toilet-puppy-pad",
        "wz-solver-53ab57da-d46e-45d4-8cbc-0a70937197fb" to "leash-reactivity-calm",
        "wz-solver-550c9c90-f872-4596-9196-3ae68fa25841" to "leash-reactivity-calm"
    )

    /** Command id -> movement file in demo-video.all (52 of 70; Sit unmapped: sit-pretty is Bunny/beg, not Sit). */
    val demoFileForCommandId: Map<String, String> = mapOf(
        "wz-cmd-549dce1a-5801-4196-82cc-4cc092a24784" to "high-five",
        "wz-cmd-eac6609f-74eb-4110-8f24-50de1cc864ae" to "touch-target-hand",
        "wz-cmd-ecfa5205-41a4-46bd-b2c1-e9462d289c80" to "recall-come",
        "wz-cmd-d5541571-890b-4fdb-962c-12e2e2e08601" to "stay",
        "wz-cmd-f64101cf-5940-4419-ab8a-f43fa08f3b42" to "hide-under-blanket",
        "wz-cmd-45b228e3-142b-4439-8ab0-1f8ba156eb43" to "down",
        "wz-cmd-114cd421-5048-4dfb-9b4c-5d2bbe228238" to "kiss-nose",
        "wz-cmd-78a058c6-cbca-4d59-8576-c9171dbb86ca" to "stand-hind-legs",
        "wz-cmd-26c1af6a-2b47-4bce-a649-069955ae2c99" to "bow-stretch",
        "wz-cmd-d847d9f5-52e5-4780-ab09-0ddc67c26809" to "leave-it",
        "wz-cmd-a6205a29-5420-495c-bd73-072cf0fddfef" to "hug-leg",
        "wz-cmd-0c3b965f-43d7-412d-9699-9c5045e63dad" to "drop-it",
        "wz-cmd-f3cbf390-8513-4280-a69d-fdef7d12479f" to "spin",
        "wz-cmd-7a554be0-c349-408e-a6b5-c717e691d423" to "place-bed",
        "wz-cmd-6d2748c2-9684-4a07-bf85-67adf7458838" to "roll-over",
        "wz-cmd-aebfce78-0b8c-46aa-95b0-cf8a6367fc7a" to "sleep-roll",
        "wz-cmd-1f9ac119-9a42-44b5-87f8-9bad00c0ada7" to "fetch-bring",
        "wz-cmd-c08c9576-5ca0-4bd3-9cf5-cbd2a486b010" to "jump-arms",
        "wz-cmd-f49cc4f3-841c-47ac-8e58-838c2c430c3e" to "jump-through-arms",
        "wz-cmd-9e0d62f9-4778-450b-9741-a14d9000aff4" to "jump-over-leg",
        "wz-cmd-179ae040-f072-4c07-b7e9-efaa822c066f" to "fetch-slippers",
        "wz-cmd-ef9ae0fd-bda8-4321-864d-d8a4bb607c9c" to "heel-walking",
        "wz-cmd-e3559327-2913-4336-913e-e9a4caae8ad8" to "find-hidden-treat-cup",
        "wz-cmd-2a8eb233-34e8-482e-b0bb-42f1981ac110" to "wait-at-door",
        "wz-cmd-feae343c-02c6-4964-a6c5-504968221f95" to "settle-on-mat",
        "wz-cmd-12960366-f6d5-4c9e-b664-146b40f0ca41" to "close-door",
        "wz-cmd-fa39bb19-4416-4010-8a49-f9ddf2104f38" to "crate-training-settle",
        "wz-cmd-46245dbb-c130-41a2-9713-aa4c93ae6a67" to "sit-pretty",
        "wz-cmd-130b5fc9-d4eb-4a37-bb05-b37adc624fc5" to "kiss-cheek",
        "wz-cmd-c55d6573-e7e7-4688-8645-f0aa8c6ce1de" to "weave-legs",
        "wz-cmd-acab982f-f980-4ebf-9bac-33a358b7a4a3" to "touch-target-hand",
        "wz-cmd-eef34d02-1434-4bb8-8ebd-99ac55fd9ad0" to "find-hidden-treat-cup",
        "wz-cmd-3156adb1-4104-41d1-bdfd-eac4c6fcabd7" to "stay",
        "wz-cmd-01c1b1a5-3610-4d02-a153-7b68d76163e1" to "jumping-greeting",
        "wz-cmd-b0a22a76-05e5-4191-ad03-c22d1af318e7" to "heel-walking",
        "wz-cmd-ac2b4136-a0bf-49e6-b541-f4f81148da05" to "stay",
        "wz-cmd-e62736e8-398a-4513-8a98-8c3a4f19b658" to "barking-quiet",
        "wz-cmd-0cc08de8-1cb9-40fa-83aa-998e0c1ce288" to "heel-walking",
        "wz-cmd-364f903c-eea9-41dd-9469-6df7263345ba" to "leave-it",
        "wz-cmd-824fc41f-0f56-48ed-8ad2-d75104ab00df" to "recall-come",
        "wz-cmd-85a8379c-8346-4240-b394-79561db1dc94" to "settle-on-mat",
        "wz-cmd-90f2a237-86ce-4320-94da-fa42090659d2" to "recall-come",
        "wz-cmd-a1ab3b49-b0e1-4e38-a760-18da00ed3933" to "alone-anxiety-settle",
        "wz-cmd-a6256eee-313f-49bb-9b6e-a5b93e1e0c5f" to "find-hidden-treat-cup",
        "wz-cmd-a6f35d97-674c-48ea-bb3b-0b7f94f841e3" to "drop-it",
        "wz-cmd-b0208f36-5eb1-475a-b6d9-98e514850e4b" to "chewing-redirect",
        "wz-cmd-c0400d58-e88a-40ac-b50a-30cc87f98db7" to "settle-on-mat",
        "wz-cmd-c8148ed5-ceca-403e-bbaf-69706bea658f" to "find-hidden-treat-cup",
        "wz-cmd-cb2a7c1f-595e-4dad-b78f-b22fb8dd5e0c" to "orbit-heel",
        "wz-cmd-eee07efc-ae54-48fd-b937-182cb903df3b" to "toilet-puppy-pad",
        "wz-cmd-ef00de2c-e85b-4f9f-b2b6-e5e7853b271e" to "recall-come",
        "wz-cmd-83fbc594-7271-4166-8785-c61f506195df" to "leash-reactivity-calm"
    )


    /** Every clip in demo-video.all (88), movement-named. */
    val allDemoClips: List<String> = listOf("alone-anxiety-settle", "army-crawl-tunnel", "back-up", "balance-treat-on-nose", "balance-treat-paw", "barking-quiet", "bow-stretch", "carry-basket", "carry-leash", "chewing-redirect", "close-door", "close-drawer", "cover-face-shame", "crate-training-settle", "crawl", "crawl-backward", "cross-paws", "dance-spin", "dig-sandbox", "doorbell-calm", "down", "drop-it", "fetch-ball", "fetch-bring", "fetch-keys", "fetch-newspaper", "fetch-phone", "fetch-slippers", "fetch-towel", "figure-eight", "find-hidden-treat-cup", "grooming-brush-calm", "heel-walking", "hide-under-blanket", "high-five", "hug-leg", "hug-object", "jump-arms", "jump-hoop", "jump-over-leg", "jump-rope", "jump-through-arms", "jumping-greeting", "kiss-cheek", "kiss-nose", "leash-reactivity-calm", "leave-it", "limp-paw", "muzzle-training", "nail-trim-paw-handling", "open-door-with-paw", "open-fridge-rope", "orbit-heel", "paw-shake", "peekaboo", "place-bed", "play-bow", "press-light-switch", "push-ball-nose", "push-cart", "put-head-down-beagle", "recall-come", "resource-guarding-trade", "ring-bell", "roll-blanket", "roll-over", "roll-side", "settle-on-mat", "shake-body", "shake-hands-both-paws", "sit-pretty", "skateboard", "sleep-roll", "sneeze-trick", "speak", "spin", "stand-hind-legs", "stay", "tidy-toys", "toilet-puppy-pad", "touch-target-hand", "tug-rope", "turn-circle", "vet-handling-ear-check", "wait-at-door", "wave-both-paws", "wave-paw", "weave-legs")

    /** Clips with no solver/command slot: the Tricks shelf (49). */
    val trickClips: List<String> get() = allDemoClips.filter {
        it !in demoFileForSolverId.values && it !in demoFileForCommandId.values
    }

    fun demoTitle(file: String): String =
        file.split('-').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }

    /** Pack path for any demo slot; trick id is the movement name. */
    fun demoRelativePath(kind: String, id: String): String? = when (kind) {
        "solver" -> demoFileForSolverId[id]?.let { "demo/$it.mp4" }
        "command" -> demoFileForCommandId[id]?.let { "demo/$it.mp4" }
        "trick" -> id.takeIf { it in allDemoClips }?.let { "demo/$it.mp4" }
        else -> null
    }

    /** GoDog lesson id -> own demo clip (honest movement match). */
    val demoFileForLessonId: Map<String, String> = mapOf(
        "gd-lesson-lesson_targeting" to "touch-target-hand",
        "gd-lesson-lesson_down_new" to "down",
        "gd-lesson-lesson_down_2" to "down",
        "gd-lesson-lesson_stay" to "stay",
        "gd-lesson-lesson_sit_advanced" to "stay",
        "gd-lesson-lesson_paw_new" to "paw-shake",
        "gd-lesson-lesson_toilet_advanced" to "toilet-puppy-pad",
        "gd-lesson-lesson_come_start" to "recall-come",
        "gd-lesson-lesson_come" to "recall-come",
        "gd-lesson-lesson_heel" to "heel-walking",
        "gd-lesson-lesson_dont_jump" to "jumping-greeting",
        "gd-lesson-lesson_stop_barking" to "barking-quiet",
        "gd-lesson-lesson_stop_chewing" to "chewing-redirect",
        "gd-lesson-lesson_stop_eating_from_ground" to "leave-it",
        "gd-lesson-lesson_muzzle" to "muzzle-training",
        "gd-lesson-lesson_learn_to_be_alone" to "alone-anxiety-settle",
        "gd-lesson-lesson_grooming" to "grooming-brush-calm",
        // Trust = calm handling / gentle touch all over: own calm-
        // handling clip, so the old GoDog video row stays hidden.
        "gd-lesson-lesson_trust" to "grooming-brush-calm",
        "gd-lesson-lesson_pulls_the_leash" to "heel-walking",
        "gd-lesson-lesson_fetch" to "fetch-bring",
        "gd-lesson-lesson_take_drop" to "drop-it",
        "gd-lesson-lesson_bring" to "fetch-bring",
        "gd-lesson-lesson_jump" to "jump-hoop",
        "gd-lesson-lesson_sit_pretty" to "sit-pretty",
        "gd-lesson-lesson_tug" to "tug-rope",
        "gd-lesson-lesson_shame" to "cover-face-shame",
        "gd-lesson-lesson_hold_on_nose" to "balance-treat-on-nose",
        "gd-lesson-lesson_no" to "leave-it",
        "gd-lesson-lesson_self_control" to "wait-at-door",
        "gd-lesson-lesson_social_meeting" to "leash-reactivity-calm",
        "gd-lesson-lesson_road_crossing" to "wait-at-door",
        "gd-lesson-lesson_walk_without_leach" to "heel-walking"
    )

    /** Own scene key for a command card; never the old black icon. */
    fun commandSceneKey(commandId: String, name: String): String? {
        if (SceneMedia.hasCommandCover(commandId)) return null
        val n = name.lowercase()
        return when {
            "sit" in n && "pretty" in n -> "tricks-sit-pretty"
            "sit" in n -> "obedience-sit"
            "down" in n -> "obedience-down"
            "stay" in n -> "obedience-stay"
            "place" in n -> "obedience-place"
            "leave" in n -> "obedience-leave-it"
            "drop" in n || "take" in n -> "obedience-drop-it"
            "paw" in n || "high five" in n || "touch" in n -> "obedience-paw"
            "come" in n || "recall" in n || "call-to-front" in n -> "recall-come"
            "heel" in n || "leash" in n || "walking" in n || "u-turn" in n || "arc" in n -> "leash-heel"
            "fetch" in n || "slipper" in n || "frisbee" in n -> "tricks-fetch"
            "jump" in n || "bunny" in n -> "tricks-jump"
            "nose" in n || "kiss" in n || "secret" in n -> "tricks-nose"
            "hide" in n || "shame" in n || "bow" in n -> "tricks-paw-face"
            "name" in n -> "foundations-name"
            "focus" in n || "lat" in n || "find" in n -> "foundations-targeting"
            "door" in n || "greet" in n || "floor" in n -> "manners-door-dashing"
            "calm" in n || "settle" in n -> "manners-calm-settle"
            "spin" in n || "roll" in n || "snake" in n || "hug" in n -> "tricks-tug"
            else -> listOf("tricks-fetch","tricks-jump","tricks-nose","tricks-paw-face","tricks-sit-pretty","obedience-sit","obedience-place","recall-come")[(commandId.hashCode() and Int.MAX_VALUE) % 8]
        }
    }

    /**
     * Demo for a solver, or null when no honest clip maps to it
     * (slot keeps cover art; never a wrong/guessed video). The
     * other 52 pack clips are trick/care movements with no
     * solver/command slot in core-pack.
     */
    fun demoVideoForSolver(solverId: String): DemoVideoRef? =
        demoFileForSolverId[solverId]?.let {
            DemoVideoRef("solver", solverId, it)
        }

    /** Demo for a command, or null when unmapped (see above). */
    fun demoVideoForCommand(commandId: String): DemoVideoRef? =
        demoFileForCommandId[commandId]?.let {
            DemoVideoRef("command", commandId, it)
        }

    /**
     * Demo for a session intro, or null to skip the slot honestly
     * (no placeholder, no guessed video). A lesson maps only when
     * the pack itself links it: a solver protocol day built from
     * this lesson (ProtocolDay.lessonId, 78 lessons; first solver
     * in pack order wins the 2 lessons two solvers share), else a
     * command whose name is exactly the lesson title (12 lessons,
     * unambiguous names only — "Touch (The Hand Target)" etc. ship
     * twice and never map by name). The other ~1,019 lessons have
     * no demo and show their cover/step art as before.
     */
    fun demoVideoForLesson(lesson: Lesson, content: ContentPack): DemoVideoRef? {
        demoFileForLessonId[lesson.id]?.let {
            return DemoVideoRef("trick", it, it)
        }
        content.solvers.firstOrNull { solver ->
            solver.protocol.any { it.lessonId == lesson.id }
        }?.let { solver ->
            demoVideoForSolver(solver.id)?.let { return it }
        }
        val title = lesson.title.trim()
        if (title.isBlank()) return null
        val matches = content.commands.filter {
            it.name.trim().equals(title, ignoreCase = true)
        }
        return matches.singleOrNull()?.let { demoVideoForCommand(it.id) }
    }

    /** True when this article's cover/thumb is published (health or certificate). */
    fun hasPublishedArticleMedia(articleId: String): Boolean =
        PackImagePaths.packIdForArticle(articleId) != null

    /**
     * Show the Session video row only when a video can exist: a
     * published course pack, or a local file already on the phone.
     * Woofz lessons get no row at all — never "Watch video" leading
     * to an "Arriving" player with no file behind it.
     */
    fun showLessonVideoRow(programmeId: String, hasLocalVideo: Boolean): Boolean =
        hasPublishedLessonMedia(programmeId) || hasLocalVideo

    /** Puppy photo for this age group? Onboarding: Puppy = under 6 months. */
    fun breedPhotoPuppy(ageGroup: String?): Boolean =
        ageGroup?.trim().equals("Puppy", ignoreCase = true)

    /**
     * Breed id for a dog's stored breed *name* (DogProfile has no
     * breedId yet), or null for Mixed/Other/custom/unknown — those
     * keep the Canvas avatar, never a wrong breed's photo.
     */
    fun breedIdForName(breedName: String?, breeds: List<Breed>): String? {
        val name = breedName?.trim().orEmpty()
        if (name.isBlank() ||
            name.equals("Mixed breed", ignoreCase = true) ||
            name.equals("Mixed", ignoreCase = true) ||
            name.equals("Other", ignoreCase = true)
        ) return null
        return breeds.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id
    }

    enum class SearchMediaKind {
        LESSON_COVER, ARTICLE_THUMB, PROGRAMME_COVER, COMMAND_ICON,
        BREED_PHOTO, SOLVER_IMAGE,
        /** Mapped scene cover (scene-media.all, upload pending). */
        SCENE_COVER
    }

    /** True when this id is a breed the breed-media.all pack carries. */
    fun hasBreedMedia(breedId: String): Boolean =
        breedId.startsWith("wz-breed-") || breedId.startsWith("gd-breed-")

    /** Thumbnail a search row may show; [mediaId] is the image's own id. */
    data class SearchMedia(
        val kind: SearchMediaKind,
        val mediaId: String,
        /** Owning programme for lesson/programme covers (pack lookup). */
        val programmeId: String? = null
    )

    /**
     * Cover a lesson slot may show: its mapped scene cover (all
     * 1,107 lessons, orphan buckets included; the image wrapper
     * falls back to the published GoDog/programme cover, then
     * Canvas, until scene-media.all publishes), else the published
     * rule for an unmapped id. One rule for Today hero, Session
     * intro/next, solver linked lessons, urgent cells and search.
     */
    fun coverForLesson(lessonId: String, programmeId: String?): SearchMedia? = when {
        SceneMedia.lessonCoverKey(lessonId) != null ->
            SearchMedia(SearchMediaKind.SCENE_COVER, lessonId, programmeId)
        programmeId.isNullOrBlank() -> null
        hasPublishedLessonMedia(programmeId) ->
            SearchMedia(SearchMediaKind.LESSON_COVER, lessonId, programmeId)
        hasPublishedWoofzProgrammeCover(programmeId) ->
            SearchMedia(SearchMediaKind.PROGRAMME_COVER, programmeId, programmeId)
        else -> null
    }

    /**
     * Media for one search result, or null for the quiet fallback.
     * Lesson/article/programme/command rows resolve to their mapped
     * scene cover first (Canvas/published fallback until
     * scene-media.all publishes). [programmeId] is the lesson's
     * programme; [coverLessonId] is a programme's first lesson.
     */
    fun searchMedia(
        kind: String,
        id: String,
        programmeId: String? = null,
        coverLessonId: String? = null
    ): SearchMedia? = when (kind.trim().lowercase()) {
        "lesson" -> coverForLesson(id, programmeId)
        "article" ->
            if (SceneMedia.articleCoverKey(id) != null ||
                hasPublishedArticleMedia(id)
            ) {
                SearchMedia(SearchMediaKind.ARTICLE_THUMB, id)
            } else null
        "programme" -> when {
            SceneMedia.programmeCoverKey(id) != null ->
                SearchMedia(SearchMediaKind.PROGRAMME_COVER, id, id)
            hasPublishedLessonMedia(id) -> {
                val cover = coverLessonId?.takeIf { it.isNotBlank() }
                    ?: programmeCoverLessonId(id, listOfNotNull(coverLessonId))
                if (cover != null) SearchMedia(SearchMediaKind.PROGRAMME_COVER, cover, id) else null
            }
            hasPublishedWoofzProgrammeCover(id) -> {
                SearchMedia(SearchMediaKind.PROGRAMME_COVER, id, id)
            }
            else -> null
        }
        "command" ->
            if (hasCommandMedia(id)) {
                SearchMedia(SearchMediaKind.COMMAND_ICON, id)
            } else null
        "breed" ->
            if (hasBreedMedia(id)) {
                SearchMedia(SearchMediaKind.BREED_PHOTO, id)
            } else null
        "solver" ->
            if (hasSolverMedia(id)) {
                SearchMedia(SearchMediaKind.SOLVER_IMAGE, id)
            } else null
        else -> null
    }
}
