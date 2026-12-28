package com.krish.pawcoach.platform

import android.content.Context

/**
 * Single switchboard for PawCoach v2 platform behaviour.
 *
 * Cost model:
 *  - unlock-all (Krish, 2026-12-28): everything is free — no paywall
 *    screen, badges, locks or premium packs anywhere user-facing;
 *  - content packs live on Cloudflare R2 (static object storage, zero egress
 *    fees) and auto-download once in the background, Wi-Fi only by default
 *    (no API server, no accounts, no uploads, no polling);
 *  - everything downloaded then works 100% offline forever.
 */
object FeatureFlags {

    /**
     * THE re-enable switch (code only, nothing user-facing).
     * `false` = everything free: ContentLoader drops source-pack premium
     * flags, every pack in the manifest is "free", auto-download queues
     * all published packs, and there is no paywall route/screen/badge.
     *
     * RE-ENABLE = flip this one line to `true`, restore premium tiers in
     * packs-manifest.json / Packs.kt table, and re-add a paywall screen.
     */
    const val PAYWALL_ENABLED: Boolean = false

    /**
     * Core pack now bundles real GoDog guided courses, 20 GoDog Health Diary
     * articles, 31 GoDog theory articles, 229 trait-enriched breeds, plus the
     * Woofz EN catalogue. Heavy media (HD videos + WebP illustrations) lives
     * in Cloudflare R2 packs.
     */
    const val PLACEHOLDER_MODE: Boolean = false

    /**
     * Static Cloudflare R2 CDN base for auto-downloaded content packs.
     * Replace with your public R2 bucket URL or custom domain, e.g.:
     *   "https://pub-<your-r2-id>.r2.dev/packs/"
     *   "https://media.pawcoach.app/packs/"
     *
     * Pack URL convention (matches tools/build_cloudflare_packs.py):
     *   `<CDN_BASE_URL>/<packId>/<version>.zip`
     *   e.g. `.../packs/gd-video.basic/1.0.0.zip`
     *
     * You can also override this at runtime in Settings -> Content packs
     * to test a live Cloudflare R2 URL without rebuilding the APK.
     */
    const val CDN_BASE_URL: String = "https://pub-9795bd2cdfde40f59e838bdbbfb4f603.r2.dev/packs/"

    /** Content-pack format/content version this build expects. Bump per drop. */
    const val CONTENT_VERSION: String = "2.1.0-godog1"

    /** Backup file schema written by ShareExport (v1 = Logic.encodeBackup). */
    const val BACKUP_SCHEMA_VERSION: Int = 2

    private const val PREFS_CDN = "paw_cdn"
    private const val KEY_CUSTOM_CDN = "custom_cdn_base_url"

    /**
     * The one entitlement check UI should use.
     * Paywall off -> everyone is premium. Paywall on -> only real purchasers.
     */
    fun isPremiumUnlocked(userPremium: Boolean): Boolean =
        !PAYWALL_ENABLED || userPremium

    /** True when the compile-time CDN_BASE_URL points at a real host. */
    fun isCdnConfigured(): Boolean = isRealCdnUrl(CDN_BASE_URL)

    /** Runtime-resolved Cloudflare R2 base URL (Settings override > compile-time constant). */
    fun cdnBaseUrl(context: Context): String {
        val custom = customCdnBaseUrl(context)
        val raw = custom.ifBlank { CDN_BASE_URL }.trim()
        return if (raw.endsWith("/")) raw else "$raw/"
    }

    /** Optional user-entered Cloudflare R2 URL stored locally in SharedPreferences. */
    fun customCdnBaseUrl(context: Context): String =
        context.applicationContext
            .getSharedPreferences(PREFS_CDN, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_CDN, "")
            ?.trim()
            .orEmpty()

    /** Save (or clear if blank) a custom Cloudflare R2 base URL for live testing. */
    fun setCustomCdnBaseUrl(context: Context, url: String) {
        val cleaned = url.trim().let {
            if (it.isNotEmpty() && !it.endsWith("/")) "$it/" else it
        }
        context.applicationContext
            .getSharedPreferences(PREFS_CDN, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_CDN, cleaned)
            .apply()
    }

    /** True when either a custom R2 URL or compile-time CDN_BASE_URL is configured. */
    fun isCdnConfigured(context: Context): Boolean = isRealCdnUrl(cdnBaseUrl(context))

    fun isRealCdnUrl(url: String): Boolean {
        val u = url.trim().lowercase()
        return (u.startsWith("https://") || u.startsWith("http://")) &&
            !u.contains("example.com") &&
            !u.contains("example.invalid")
    }
}
