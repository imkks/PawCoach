package com.krish.pawcoach.data

/**
 * PawCoach v2 catalogue search, collections and favourites (Lane B).
 * Pure Kotlin/JVM, no Android imports. Covers V2-PRODUCT-PLAN.md features
 * #3 (full-catalogue search + filters), #5 (breed-aware recommendations)
 * and #7 (favourites / collections).
 *
 * Designed for the real catalogue scale (~7,000 items): a linear scan with
 * pre-tokenised fields per call is fine on-device; swap in the pack's SQLite
 * FTS index later without changing this API. Ranking is deterministic —
 * same pack + query + filters always returns the same order.
 */

enum class SearchItemType { PROGRAMME, LESSON, COMMAND, ARTICLE, BREED, SOLVER }

/**
 * @param types empty = all types.
 * @param categories case-insensitive category names; empty = all.
 * @param levels case-insensitive level names (e.g. "Beginner"); empty = all.
 *   Items with no level (articles, breeds, solvers) are excluded when set.
 * @param premiumOnly / [freeOnly] mutually exclusive; premiumOnly wins if both set.
 * @param favouriteIds when non-empty with [favouritesOnly], restricts to favourites.
 */
data class SearchFilters(
    val types: Set<SearchItemType> = emptySet(),
    val categories: Set<String> = emptySet(),
    val levels: Set<String> = emptySet(),
    val premiumOnly: Boolean = false,
    val freeOnly: Boolean = false,
    val favouritesOnly: Boolean = false,
    val favouriteIds: Set<String> = emptySet()
)

data class SearchResult(
    val type: SearchItemType,
    val id: String,
    val title: String,
    val subtitle: String = "",
    val category: String = "",
    val level: String = "",
    val premium: Boolean = false,
    val score: Int = 0,
    val matchedTerms: List<String> = emptyList(),
    /** Placeholder / not-ready content: findable, honestly labelled, demoted. */
    val placeholder: Boolean = false,
    /** PawCoach-added label (e.g. "16 of 18 lessons not ready yet"); "" if none. */
    val note: String = "",
    /** Owning programme for lesson rows (cover pack lookup); "" otherwise. */
    val programmeId: String = "",
    /** First lesson id for programme rows (cover reuse); "" otherwise. */
    val coverLessonId: String = ""
)

data class BreedRecommendation(
    val result: SearchResult,
    val reason: String
)

/** Curated placeholder collection; resolves against whatever pack is loaded. */
data class CollectionDef(
    val id: String,
    val title: String,
    val description: String,
    val categories: List<String> = emptyList(),
    val types: Set<SearchItemType> = emptySet(),
    val keywords: List<String> = emptyList()
)

object SearchV2 {

    /**
     * Synonym aliases: owner wording → catalogue wording. Placeholder map —
     * Krish/content team extend this (V2 plan §2C "synonym/search alias map").
     * Keys and values are normalised (lowercase, singular-ish) at lookup.
     */
    val synonymAliases: Map<String, List<String>> = mapOf(
        "bark" to listOf("barking", "quiet"),
        "barking" to listOf("bark", "quiet"),
        "pull" to listOf("pulling", "lead", "leash", "heel"),
        "pulling" to listOf("lead", "leash", "heel", "loose"),
        "leash" to listOf("lead", "heel", "walk"),
        "potty" to listOf("toilet", "house", "soiling"),
        "toilet" to listOf("house", "soiling", "potty"),
        "pee" to listOf("toilet", "house", "soiling"),
        "poo" to listOf("toilet", "house", "soiling"),
        "recall" to listOf("come", "whistle"),
        "come" to listOf("recall"),
        "jump" to listOf("jumping", "greeting", "manners"),
        "jumping" to listOf("jump", "greeting", "manners"),
        "chew" to listOf("chewing", "leave", "drop"),
        "bite" to listOf("biting", "mouthing", "chewing"),
        "biting" to listOf("mouthing", "chewing"),
        "alone" to listOf("separation", "anxiety", "settle"),
        "anxiety" to listOf("separation", "calm", "settle"),
        "scared" to listOf("fear", "confidence", "socialisation"),
        "fearful" to listOf("fear", "confidence", "socialisation"),
        "socialise" to listOf("socialisation", "socialization"),
        "socialize" to listOf("socialisation", "socialization"),
        "trick" to listOf("tricks", "bonding", "games"),
        "tricks" to listOf("trick", "bonding", "games"),
        "puppy" to listOf("foundations", "basics"),
        "senior" to listOf("gentle", "calm", "old"),
        "guard" to listOf("resource", "guarding", "drop", "trade"),
        "guarding" to listOf("resource", "drop", "trade"),
        "reactive" to listOf("calm", "passing", "distractions"),
        "walk" to listOf("walks", "lead", "heel"),
        "health" to listOf("care", "wellness", "vet"),
        "groom" to listOf("grooming", "coat", "brush"),
        "food" to listOf("feeding", "nutrition", "diet"),
        "sleep" to listOf("settling", "settle", "crate"),
        "crate" to listOf("settling", "sleep", "settle")
    )

    // -------------------------------------------------------------- search

    /**
     * Precomputed full-catalogue index. Build once per pack (the search UI
     * remembers it) and query per keystroke; scoring uses pre-tokenised
     * fields, so a query never re-scans lesson bodies or pack lookups.
     *
     * Index membership (P0-2): every lesson including the 764 bucket lessons,
     * every command, every real reading article (certificate/exam templates
     * excluded), every breed and every solver. Empty programmes and the two
     * orphan-lesson bucket programmes are NOT indexed as programmes — they
     * were dead ends — but their lessons are. Placeholder lessons stay
     * findable, labelled [SearchResult.placeholder] and demoted in ranking.
     */
    class CatalogueIndex internal constructor(
        val items: List<SearchResult>,
        private val titleTokens: List<Set<String>>,
        private val idTokens: List<Set<String>>,
        private val categoryTokens: List<Set<String>>,
        private val bodyTokens: List<Set<String>>
    ) {
        fun countsByType(): Map<SearchItemType, Int> =
            items.groupingBy { it.type }.eachCount()

        /**
         * Ranked search over the whole index. Blank query = browse mode
         * (everything passing [filters], grouped by type, real content
         * before placeholder content, then title). There is no catalogue
         * cap: [limit] only bounds how many ranked rows the caller asks
         * for, and the search UI asks for all of them.
         */
        fun search(
            query: String,
            filters: SearchFilters = SearchFilters(),
            limit: Int = Int.MAX_VALUE
        ): List<SearchResult> {
            val terms = tokensOf(query)
            val phrase = normV2(query)
            val out = mutableListOf<SearchResult>()
            for (i in items.indices) {
                val item = items[i]
                if (!passesFilters(item, filters)) continue
                if (terms.isEmpty()) {
                    out += item
                } else {
                    val scored = scoreItem(
                        item, titleTokens[i], idTokens[i], categoryTokens[i],
                        bodyTokens[i], terms, phrase
                    )
                    if (scored.score > 0) out += scored
                }
            }
            val sorted = if (terms.isEmpty()) {
                out.sortedWith(
                    compareBy<SearchResult> { it.type.ordinal }
                        .thenBy { it.placeholder }
                        .thenBy { it.title.lowercase() }
                        .thenBy { it.id }
                )
            } else {
                out.sortedWith(
                    compareByDescending<SearchResult> { it.score }
                        .thenBy { it.placeholder }
                        .thenBy { it.type.ordinal }
                        .thenBy { it.title.lowercase() }
                        .thenBy { it.id }
                )
            }
            return sorted.take(limit.coerceAtLeast(0))
        }
    }

    /** Build the full-catalogue index for [pack] (see [CatalogueIndex]). */
    fun index(pack: ContentPack): CatalogueIndex {
        val programmes = safeListV2(pack.programmes)
        val lessons = safeListV2(pack.lessons)
        val lessonById = lessons.associateBy { it.id }
        val programmeById = programmes.associateBy { it.id }

        val items = mutableListOf<SearchResult>()
        val bodies = mutableListOf<String>()

        programmes.forEach { programme ->
            val programmeLessons = safeListV2(programme.lessonIds)
                .mapNotNull { lessonById[it] }
            // Empty programmes and orphan buckets are not search results.
            if (programmeLessons.isEmpty() ||
                PlaceholderLessons.isBucketProgramme(programme) ||
                PlaceholderLessons.realLessons(programmeLessons).isEmpty()
            ) return@forEach
            val note = PlaceholderLessons.programmeNote(programmeLessons)
            // CourseGuide owner title/subtitle first; original title is
            // kept in the subtitle and indexed in the body so both owner
            // language and source titles are findable.
            val guide = CourseGuide.programme(programme.id)
            items += SearchResult(
                SearchItemType.PROGRAMME, programme.id,
                guide?.ownerTitle?.ifBlank { null }
                    ?: programme.title.ifBlank { programme.id },
                subtitle = guide?.let {
                    listOf(it.subtitle, "Original: ${it.originalTitle}")
                        .filter { text -> text.isNotBlank() }.joinToString(" \u2022 ")
                } ?: programme.description,
                category = programme.category, level = programme.level,
                premium = programme.premium,
                placeholder = PlaceholderLessons.isMostlyPlaceholder(programmeLessons),
                note = note,
                coverLessonId = programmeLessons.firstOrNull()?.id ?: ""
            )
            bodies += listOfNotNull(
                programme.title, programme.description,
                safeListV2(programme.outcomes).joinToString(" "),
                programme.level, programme.category,
                guide?.ownerTitle, guide?.originalTitle, guide?.subtitle,
                guide?.whoFor, guide?.outcome, guide?.contentNote
            ).joinToString(" ")
        }
        lessons.forEach { lesson ->
            val placeholder = PlaceholderLessons.isPlaceholder(lesson)
            val parent = programmeById[lesson.programmeId]
            val parentTitle = parent?.title?.takeIf {
                it.isNotBlank() && !PlaceholderLessons.isBucketProgramme(parent)
            }
            val guide = CourseGuide.lesson(lesson.id)
            items += SearchResult(
                SearchItemType.LESSON, lesson.id,
                guide?.plainTitle?.ifBlank { null }
                    ?: lesson.title.ifBlank { lesson.id },
                subtitle = when {
                    placeholder -> listOfNotNull(
                        PlaceholderLessons.NOT_READY_LABEL, parentTitle
                    ).joinToString("  \u2022  ")
                    guide != null -> listOf(
                        guide.subtitle, "Original: ${guide.originalTitle}"
                    ).filter { it.isNotBlank() }.joinToString(" \u2022 ")
                    parentTitle != null -> parentTitle
                    else -> lesson.category
                },
                category = lesson.category, premium = lesson.premium,
                placeholder = placeholder,
                note = if (placeholder) PlaceholderLessons.NOT_READY_LABEL else "",
                programmeId = lesson.programmeId
            )
            // Placeholder converter text (incl. the false CDN-pack promise)
            // is never searchable body copy; the source outline titles are.
            // Guide copy (owner language) is indexed either way.
            val guideBody = listOfNotNull(
                lesson.title, guide?.plainTitle, guide?.originalTitle,
                guide?.subtitle, guide?.outcome, guide?.note
            ).joinToString(" ")
            bodies += if (placeholder) {
                lesson.category + " " + (parentTitle ?: "") + " " + guideBody
            } else {
                PlaceholderLessons.renderableSteps(lesson)
                    .joinToString(" ") { "${it.title} ${it.instruction} ${it.tip}" } +
                    " " + safeListV2(lesson.tips).joinToString(" ") +
                    " " + (parentTitle ?: "") + " " + guideBody
            }
        }
        safeListV2(pack.commands).forEach { command ->
            items += SearchResult(
                SearchItemType.COMMAND, command.id, command.name.ifBlank { command.id },
                subtitle = command.how, category = "Commands",
                level = command.level, premium = command.premium
            )
            bodies += command.level + " " + command.how
        }
        safeListV2(pack.articles).filter { it.isReadingArticle() }.forEach { article ->
            items += SearchResult(
                SearchItemType.ARTICLE, article.id, article.title.ifBlank { article.id },
                subtitle = safeListV2(article.takeaways).firstOrNull() ?: "",
                category = article.category, premium = article.premium
            )
            bodies += safeListV2(article.takeaways).joinToString(" ") +
                " " + safeListV2(article.body).joinToString(" ")
        }
        safeListV2(pack.breeds).forEach { breed ->
            val enriched = breed.hasEnrichedTraits
            items += SearchResult(
                SearchItemType.BREED, breed.id, breed.name.ifBlank { breed.id },
                subtitle = listOf(
                    breed.temperament,
                    breed.size,
                    if (enriched) "" else "Full guide not ready yet"
                ).filter { it.isNotBlank() }.joinToString("  •  "),
                category = "Breeds", premium = false,
                placeholder = !enriched,
                note = if (enriched) "" else "Full guide not ready yet"
            )
            // Unenriched breeds carry placeholder care text and fake trait
            // defaults; neither is searchable or shown as real data.
            bodies += if (enriched) {
                "${breed.size} ${breed.weight} ${breed.temperament} ${breed.care}"
            } else {
                breed.size
            }
        }
        safeListV2(pack.solvers).forEach { solver ->
            items += SearchResult(
                SearchItemType.SOLVER, solver.id, solver.title.ifBlank { solver.id },
                subtitle = solver.safety, category = "Behaviour",
                premium = solver.premium
            )
            bodies += safeListV2(solver.protocol)
                .joinToString(" ") { "${it.title} ${it.task}" }
        }

        return CatalogueIndex(
            items = items,
            titleTokens = items.map { tokensOf(it.title).toSet() },
            idTokens = items.map { tokensOf(it.id.replace('-', ' ')).toSet() },
            categoryTokens = items.map { tokensOf(it.category).toSet() },
            bodyTokens = items.mapIndexed { i, item ->
                tokensOf(item.subtitle + " " + bodies[i]).toSet()
            }
        )
    }

    /**
     * Ranked search across programmes, lessons, commands, articles, breeds
     * and solvers. Scoring: exact title phrase > title token > id token >
     * category token > body token; synonym matches score half of direct
     * matches; matching every query term earns a bonus; solvers/commands get
     * a small door-first bonus on problem wording; placeholder content is
     * demoted below real content with the same match.
     */
    fun searchCatalogue(
        pack: ContentPack,
        query: String,
        filters: SearchFilters = SearchFilters(),
        limit: Int = 50
    ): List<SearchResult> = index(pack).search(query, filters, limit)

    /** Flatten the pack into searchable rows (also useful for a browse/all screen). */
    fun catalogueItems(pack: ContentPack): List<SearchResult> = index(pack).items

    private fun passesFilters(item: SearchResult, filters: SearchFilters): Boolean {
        if (filters.types.isNotEmpty() && item.type !in filters.types) return false
        if (filters.categories.isNotEmpty() &&
            filters.categories.none { normV2(it) == normV2(item.category) }) return false
        if (filters.levels.isNotEmpty() &&
            filters.levels.none { normV2(it) == normV2(item.level) }) return false
        if (filters.premiumOnly && !item.premium) return false
        if (filters.freeOnly && !filters.premiumOnly && item.premium) return false
        if (filters.favouritesOnly && item.id !in filters.favouriteIds) return false
        return true
    }

    private fun scoreItem(
        item: SearchResult,
        titleTokens: Set<String>,
        idTokens: Set<String>,
        categoryTokens: Set<String>,
        bodyTokens: Set<String>,
        terms: List<String>,
        phrase: String
    ): SearchResult {
        var score = 0
        val matched = mutableListOf<String>()
        if (phrase.length > 2 && normV2(item.title).contains(phrase)) score += 60
        for (term in terms) {
            val direct = fieldScore(term, titleTokens, idTokens, categoryTokens, bodyTokens)
            val synonymBest = synonymAliases[term].orEmpty()
                .maxOfOrNull { alias ->
                    fieldScore(stem(alias), titleTokens, idTokens, categoryTokens, bodyTokens)
                } ?: 0
            val best = maxOf(direct, synonymBest / 2)
            if (best > 0) {
                score += best
                matched += term
            }
        }
        if (score == 0) return item.copy(score = 0, matchedTerms = matched)
        if (terms.size > 1 && matched.size == terms.size) score += 25 // all terms matched
        // One door per problem: the solver/command door leads its duplicate
        // programme/lesson doors for the same wording.
        score += when (item.type) {
            SearchItemType.SOLVER -> 6
            SearchItemType.COMMAND -> 3
            else -> 0
        }
        if (item.placeholder) score -= 15
        return item.copy(score = score.coerceAtLeast(1), matchedTerms = matched)
    }

    private fun fieldScore(
        term: String, title: Set<String>, id: Set<String>,
        category: Set<String>, body: Set<String>
    ): Int = when {
        term in title -> 40
        term in id -> 30
        term in category -> 20
        term in body -> 8
        else -> 0
    }

    // -------------------------------------------------------------- breed-aware

    /**
     * Recommendations tuned to the dog's breed traits, age, issues and goals
     * (feature #5). The dog's own breed guide leads; then programmes, solvers,
     * commands and articles scored against trait-driven keywords, each with a
     * plain-language reason. Falls back to issue/goal keywords when the breed
     * is not in the pack.
     */
    fun breedAwareRecommendations(dog: DogProfile, pack: ContentPack, limit: Int = 10): List<BreedRecommendation> {
        val name = dog.name.trim().ifBlank { "your dog" }
        val breed = PlanV2.findBreed(dog.breed, pack)
        val out = mutableListOf<BreedRecommendation>()

        breed?.let { b ->
            out += BreedRecommendation(
                SearchResult(SearchItemType.BREED, b.id, b.name.ifBlank { b.id },
                    subtitle = b.temperament, category = "Breeds", score = 100),
                "The ${b.name} guide — energy ${b.energy}/5, trainability ${b.trainability}/5, grooming ${b.grooming}/5."
            )
        }

        // Trait/issue/goal keyword signals with their reasons.
        val signals = mutableListOf<Pair<String, String>>() // keyword → reason
        breed?.let { b ->
            if (b.energy >= 4) signals += "walk" to "High energy (${b.energy}/5) — burn it off before training $name."
            if (b.energy >= 4) signals += "recall" to "Energetic ${b.name}s range far — a reliable recall keeps $name safe."
            if (b.barking >= 4) signals += "barking" to "${b.name}s are vocal (${b.barking}/5) — reward quiet early."
            if (b.trainability in 1..2) signals += "foundations" to "Independent thinkers — short, high-value sessions win with $name."
            if (b.grooming >= 4) signals += "grooming" to "A ${b.grooming}/5 coat — make grooming a trained, treat-paired routine."
            if (normV2(b.size).contains("large")) signals += "manners" to "A large dog with manners is welcome everywhere — greetings matter for $name."
        }
        dog.issues.filter { it.isNotBlank() }.forEach { signals += it to "Because you flagged ${it.lowercase()} for $name." }
        dog.goals.filter { it.isNotBlank() }.forEach { signals += it to "Matches your goal: ${it.trim()}." }
        val band = ageBandOf(QuizAnswers(ageGroup = dog.ageGroup))
        if (band == AgeBandV2.PUPPY) signals += "puppy" to "Puppy stage — foundations and socialisation first for $name."
        if (band == AgeBandV2.SENIOR) signals += "calm" to "Senior-friendly, gentle work for $name."

        val seen = out.map { it.result.id }.toMutableSet()
        val scored = mutableListOf<BreedRecommendation>()
        for ((keyword, reason) in signals) {
            for (hit in searchCatalogue(pack, keyword, limit = 6)) {
                if (hit.type == SearchItemType.BREED || hit.id in seen) continue
                seen += hit.id
                scored += BreedRecommendation(hit, reason)
            }
        }
        // Breed's linked programme always surfaces, even if keywords missed it.
        breed?.programmeId?.takeIf { it.isNotBlank() }?.let { programmeId ->
            if (programmeId !in seen) {
                pack.programme(programmeId)
                    ?.takeIf {
                        safeListV2(it.lessonIds).isNotEmpty() &&
                            !PlaceholderLessons.isBucketProgramme(it)
                    }
                    ?.let { p ->
                    scored += BreedRecommendation(
                        SearchResult(
                            SearchItemType.PROGRAMME, p.id,
                            CourseGuide.programme(p.id)?.ownerTitle?.ifBlank { null }
                                ?: p.title.ifBlank { p.id },
                            subtitle = CourseGuide.programme(p.id)?.subtitle ?: p.description,
                            category = p.category, level = p.level,
                            premium = p.premium, score = 50,
                            coverLessonId = safeListV2(p.lessonIds)
                                .firstOrNull() ?: ""
                        ),
                        "The programme matched to ${breed.name}s."
                    )
                }
            }
        }
        out += scored.sortedWith(
            compareByDescending<BreedRecommendation> { it.result.score }
                .thenBy { it.result.type.ordinal }
                .thenBy { it.result.title.lowercase() }
        )
        return out.take(limit.coerceAtLeast(0))
    }

    // -------------------------------------------------------------- collections

    /** Curated placeholder collections (content team finalises membership later). */
    fun collections(): List<CollectionDef> = listOf(
        CollectionDef("puppy-first-weeks", "Puppy's first weeks",
            "Foundations, settling and socialisation for the first month home.",
            categories = listOf("Foundations", "Puppy"),
            keywords = listOf("puppy", "foundations", "socialisation", "settling")),
        CollectionDef("calm-walks-collection", "Calm walks",
            "Loose lead, passing distractions and checking in — walks you'll both enjoy.",
            categories = listOf("Walks"),
            keywords = listOf("walk", "lead", "heel", "calm")),
        CollectionDef("recall-and-safety", "Recall & safety",
            "Come when called, leave it, drop it — the safety essentials.",
            categories = listOf("Recall", "Safety"),
            keywords = listOf("recall", "come", "leave", "drop", "whistle")),
        CollectionDef("brain-games-and-tricks", "Brain games & tricks",
            "Bonding tricks and enrichment for rainy days and clever dogs.",
            categories = listOf("Tricks", "Enrichment"),
            keywords = listOf("tricks", "bonding", "games", "enrichment")),
        CollectionDef("behaviour-sos", "Behaviour SOS",
            "Short daily protocols for barking, pulling, jumping and more.",
            categories = listOf("Behaviour"),
            types = setOf(SearchItemType.SOLVER),
            keywords = listOf("barking", "pulling", "jumping", "chewing", "separation")),
        CollectionDef("health-and-care", "Health & care",
            "Wellness, grooming and everyday care guides.",
            categories = listOf("Health", "Care"),
            keywords = listOf("health", "care", "grooming", "wellness")),
        CollectionDef("senior-gentle", "Gentle senior",
            "Low-impact training and care for grey muzzles.",
            keywords = listOf("senior", "gentle", "calm")),
        CollectionDef("esa-foundations", "Emotional-support foundations",
            "Calm public manners and settle skills. Training record only — not a legal certificate.",
            keywords = listOf("calm", "settle", "manners", "public"))
    )

    fun collection(id: String): CollectionDef? = collections().firstOrNull { it.id == id }

    /**
     * Resolve a collection against the loaded pack: category members first
     * (in catalogue order), then keyword search hits, de-duplicated.
     */
    fun resolveCollection(pack: ContentPack, collection: CollectionDef, limit: Int = 30): List<SearchResult> {
        val out = mutableListOf<SearchResult>()
        val seen = mutableSetOf<String>()
        if (collection.categories.isNotEmpty()) {
            val filters = SearchFilters(types = collection.types, categories = collection.categories.toSet())
            for (item in searchCatalogue(pack, "", filters, limit = Int.MAX_VALUE)) {
                if (seen.add(item.id)) out += item
            }
        }
        for (keyword in collection.keywords) {
            val filters = SearchFilters(types = collection.types)
            for (hit in searchCatalogue(pack, keyword, filters, limit = 20)) {
                if (seen.add(hit.id)) out += hit
            }
        }
        return out.take(limit.coerceAtLeast(0))
    }

    // -------------------------------------------------------------- favourites

    /** Legacy cap constant; unlock-all means favourites are uncapped. */
    const val FREE_FAVOURITE_CAP = 20

    fun isFavourite(favourites: Set<String>, id: String): Boolean = id in favourites

    fun toggleFavourite(favourites: Set<String>, id: String): Set<String> =
        if (id in favourites) favourites - id else favourites + id

    /** Unlock-all: always true (kept for call-site compatibility). */
    fun canAddFavourite(favourites: Set<String>, id: String, premium: Boolean): Boolean = true

    /** Favourite rows in catalogue order, grouped programme → solver. Unknown ids dropped. */
    fun favouriteResults(pack: ContentPack, favourites: Set<String>): List<SearchResult> =
        catalogueItems(pack)
            .filter { it.id in favourites }
            .sortedWith(compareBy<SearchResult> { it.type.ordinal }
                .thenBy { it.title.lowercase() }.thenBy { it.id })

    fun favouritesByType(pack: ContentPack, favourites: Set<String>): Map<SearchItemType, List<SearchResult>> =
        favouriteResults(pack, favourites).groupBy { it.type }

    /** Drop favourite ids no longer in the pack (pack updates / removed content). */
    fun pruneFavourites(pack: ContentPack, favourites: Set<String>): Set<String> {
        val known = catalogueItems(pack).map { it.id }.toSet()
        return favourites.filter { it in known }.toSet()
    }

    // -------------------------------------------------------------- helpers

    private fun stem(token: String): String =
        if (token.length > 3 && token.endsWith('s')) token.dropLast(1) else token

    private fun tokensOf(text: String): List<String> =
        normV2(text).split(' ').filter { it.length > 2 }.map { stem(it) }.distinct()
}
