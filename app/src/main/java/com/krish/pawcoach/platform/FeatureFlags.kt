package com.krish.pawcoach.platform

/**
 * Single switchboard for PawCoach v2 platform behaviour.
 *
 * Krish's direction (2026-12-25): code complete with placeholders now, one
 * real content drop later, and server cost kept near zero. So:
 *  - the paywall is OFF while he reviews every feature unlocked;
 *  - content packs come from a static CDN as one-time, user-initiated
 *    downloads only (no API server, no accounts, no polling);
 *  - everything downloaded then works fully offline.
 */
object FeatureFlags {

    /**
     * Master paywall switch. `false` = ALL content unlocked (premium
     * programmes, solvers, exam, certificates) regardless of purchase state,
     * so Krish can review the complete feature set.
     *
     * RE-ENABLE = flip this one line to `true`. Billing (BillingManager) and
     * the paywall UI stay wired the whole time; nothing else needs changing.
     * UI code must gate on [isPremiumUnlocked], never on `user.premium`
     * directly, or this switch will not cover it.
     */
    const val PAYWALL_ENABLED: Boolean = false

    /**
     * PLACEHOLDER content mode: seed/placeholder packs stand in for Krish's
     * real Woofz/GoDog content drop. While true, placeholder packs are
     * labelled "PLACEHOLDER" in their meta.json and generated media is
     * synthetic. Set false when the real content pack ships.
     */
    const val PLACEHOLDER_MODE: Boolean = true

    /**
     * Static CDN base for one-time content-pack downloads.
     * PLACEHOLDER — replace with the real bucket/CDN URL at content-drop time
     * (e.g. "https://cdn.example.com/pawcoach/packs/"). Pack URL convention:
     * `CDN_BASE_URL + packId + ".zip"`, e.g. ".../packs/puppy-foundations.zip".
     * Any static file host works; there is no PawCoach server behind this.
     */
    const val CDN_BASE_URL: String = "https://cdn.pawcoach.example.com/packs/"

    /** Content-pack format/content version this build expects. Bump per drop. */
    const val CONTENT_VERSION: String = "2.0.0-placeholder"

    /** Backup file schema written by ShareExport (v1 = Logic.encodeBackup). */
    const val BACKUP_SCHEMA_VERSION: Int = 2

    /**
     * The one entitlement check UI should use.
     * Paywall off -> everyone is premium. Paywall on -> only real purchasers.
     */
    fun isPremiumUnlocked(userPremium: Boolean): Boolean =
        !PAYWALL_ENABLED || userPremium

    /** True when [packId] may be downloaded right now (real CDN configured). */
    fun isCdnConfigured(): Boolean =
        CDN_BASE_URL.isNotBlank() && !CDN_BASE_URL.contains("example.com")
}
