package com.krish.pawcoach.data

import android.content.Context
import com.google.gson.Gson
import com.krish.pawcoach.platform.FeatureFlags

/**
 * Loads the bundled seed content pack (assets/seed-content.json) via Gson.
 * Placeholder content today; Krish's Woofz/GoDog exports replace the asset later
 * without code changes, as long as the JSON shape matches Models.kt.
 *
 * Safe fallback: any failure (missing/corrupt asset) returns an empty [ContentPack]
 * instead of crashing; screens render their empty states. A successful parse is
 * cached for the process; a failed one is not, so a later call can retry.
 */
object ContentLoader {

    private const val ASSET = "core-pack.json"

    @Volatile
    private var cached: ContentPack? = null

    fun load(context: Context): ContentPack {
        cached?.let { return it }
        val parsed = try {
            val json = context.assets.open(ASSET)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            Gson().fromJson(json, ContentPack::class.java)
        } catch (e: Exception) {
            null
        } ?: return ContentPack()
        val pack = sanitize(parsed)
        cached = pack
        return pack
    }

    /**
     * Gson instantiates Kotlin data classes without running constructors, so any field
     * missing from the JSON arrives as null despite its non-null type. Normalise every
     * collection/string so the rest of the app can trust Models.kt types. This matters
     * when the seed asset is swapped for a real export with optional fields omitted.
     */
    internal fun sanitize(pack: ContentPack): ContentPack = pack.copy(
        meta = (pack.meta ?: ContentMeta()).let {
            it.copy(note = safeStr(it.note), version = safeStr(it.version))
        },
        // Unlock-all (Krish): source-pack premium flags are ignored while
        // FeatureFlags.PAYWALL_ENABLED is false, so no course, lesson,
        // command, solver or article can render a lock or badge. Flipping
        // that one switch restores the pack's own flags.
        programmes = safeList(pack.programmes).filterNotNull().map { p ->
            p.copy(
                premium = p.premium && FeatureFlags.PAYWALL_ENABLED,
                id = safeStr(p.id), title = safeStr(p.title), category = safeStr(p.category),
                level = safeStr(p.level), description = safeStr(p.description),
                colour = safeStr(p.colour).ifBlank { "#1B5E5A" },
                lessonIds = safeList(p.lessonIds).filterNotNull(),
                outcomes = safeList(p.outcomes).filterNotNull(),
                sourceType = safeStr(p.sourceType),
                sourceExamTitle = safeStr(p.sourceExamTitle)
            )
        },
        lessons = safeList(pack.lessons).filterNotNull().map { l ->
            l.copy(
                premium = l.premium && FeatureFlags.PAYWALL_ENABLED,
                id = safeStr(l.id), programmeId = safeStr(l.programmeId),
                title = safeStr(l.title), category = safeStr(l.category),
                // Rendered copy only: dead Woofz "Talk to a Coach" escalation is
                // replaced with vet/behaviourist guidance (SolverSafety). The
                // source lesson body in core-pack.json is preserved verbatim.
                steps = safeList(l.steps).filterNotNull().map { s ->
                    s.copy(
                        title = safeStr(s.title),
                        instruction = SolverSafety.renderedText(safeStr(s.instruction)),
                        reps = safeStr(s.reps),
                        tip = SolverSafety.renderedText(safeStr(s.tip))
                    )
                },
                tips = safeList(l.tips).filterNotNull().map { SolverSafety.renderedText(it) }
            )
        },
        commands = safeList(pack.commands).filterNotNull().map { c ->
            c.copy(
                premium = c.premium && FeatureFlags.PAYWALL_ENABLED,
                id = safeStr(c.id), name = safeStr(c.name),
                level = safeStr(c.level), how = safeStr(c.how)
            )
        },
        // SolverSafety.enrichSolver adds red-flag branching, reconciled
        // biting/jumping/toilet protocols, safety addenda and forces
        // safetyPaywallExempt=true (Gson leaves a missing boolean false).
        solvers = safeList(pack.solvers).filterNotNull().map { s ->
            SolverSafety.enrichSolver(
                s.copy(
                    premium = s.premium && FeatureFlags.PAYWALL_ENABLED,
                    id = safeStr(s.id), title = safeStr(s.title), safety = safeStr(s.safety),
                    safetyProvenance = safeStr(s.safetyProvenance),
                    assessment = safeList(s.assessment).filterNotNull().map { q ->
                        q.copy(
                            q = safeStr(q.q), options = safeList(q.options).filterNotNull(),
                            redFlagOptions = safeList(q.redFlagOptions).filterNotNull(),
                            cautionOptions = safeList(q.cautionOptions).filterNotNull(),
                            referral = safeStr(q.referral).ifBlank { "management" }
                        )
                    },
                    protocol = safeList(s.protocol).filterNotNull().map { d ->
                        d.copy(title = safeStr(d.title), task = safeStr(d.task), lessonId = safeStr(d.lessonId))
                    }
                )
            )
        },
        articles = safeList(pack.articles).filterNotNull().map { a ->
            a.copy(
                premium = a.premium && FeatureFlags.PAYWALL_ENABLED,
                id = safeStr(a.id), title = safeStr(a.title), category = safeStr(a.category),
                takeaways = safeList(a.takeaways).filterNotNull(),
                body = safeList(a.body).filterNotNull()
            )
        },
        breeds = safeList(pack.breeds).filterNotNull().map { b ->
            b.copy(
                id = safeStr(b.id), name = safeStr(b.name), size = safeStr(b.size),
                weight = safeStr(b.weight), lifespan = safeStr(b.lifespan),
                temperament = safeStr(b.temperament), care = safeStr(b.care),
                programmeId = safeStr(b.programmeId)
            )
        },
        examQuestions = safeList(pack.examQuestions).filterNotNull().map { q ->
            q.copy(
                q = safeStr(q.q),
                options = safeList(q.options).filterNotNull(),
                explanation = safeStr(q.explanation),
                sourceExamId = safeStr(q.sourceExamId),
                sourceExamTitle = safeStr(q.sourceExamTitle),
                sourceType = safeStr(q.sourceType),
                imageUrl = safeStr(q.imageUrl)
            )
        },
        insights = safeList(pack.insights).filterNotNull(),
        puppySchedule = safeList(pack.puppySchedule).filterNotNull().map { band ->
            band.copy(ageBand = safeStr(band.ageBand), items = safeList(band.items).filterNotNull())
        },
        remindersSeed = safeList(pack.remindersSeed).filterNotNull().map { r ->
            r.copy(title = safeStr(r.title), type = safeStr(r.type).ifBlank { "care" })
        }
    )

    private fun <T> safeList(v: List<T>?): List<T> = v ?: emptyList()
    private fun safeStr(v: String?): String = v ?: ""
}
