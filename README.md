# PawCoach — native Android (Kotlin + Jetpack Compose)

Offline best-of-both dog-training app (Woofz curriculum/journey + GoDog daily
utilities), built native Kotlin per Krish's direction, UI/UX as the USP.
Placeholder brand **PawCoach**, sample dog **Milo**. Seed content is original
placeholder text pending Krish's Woofz/GoDog content exports.

## Install the APK

`pawcoach-debug.apk` (debug build, ~11.7 MB, package `com.krish.pawcoach`,
minSdk 26 / Android 8+, targetSdk 35).

- Transfer the APK to the phone and tap it (allow "install unknown apps" for
  your file manager/browser when Android asks), or
- `adb install -r pawcoach-debug.apk` with USB debugging on.

First launch: take the quiz (builds a real local plan) or tap
**Explore with Milo** for the demo dog with seed progress.

## Build from source

Requirements: JDK 17, Android SDK platform 35 + build-tools 35.0.0.

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # 25 unit tests (plan rules, streak, exam, backup…)
```

Note: `settings.gradle.kts` lists a local pre-fetched Maven repo first
(`a local pre-fetched Maven repo (build sandbox only)`, used because the build sandbox's
Java has no egress), then `google()` / `mavenCentral()` /
`gradlePluginPortal()`. On a normal machine the remote repos serve everything;
the local entry can be deleted. `local.properties` must point `sdk.dir` at
your SDK (Android Studio writes it automatically).

Verified in the sandbox: `assembleDebug` **BUILD SUCCESSFUL**; unit tests
25/25 pass (run via JUnitCore directly because the sandbox breaks Gradle's
test-worker socket; `testDebugUnitTest` itself compiles). No emulator/device
verification was available — first on-device check is Krish's install.

## Architecture

Single module, no navigation library (custom route stack), no Room.

```
app/src/main/java/com/krish/pawcoach/
  MainActivity.kt     app shell, animated route transitions, floating bottom bar
  PawViewModel.kt     single StateFlow<AppUiState>, all mutations + persistence
  ui/Nav.kt           Tab + Route
  ui/theme/           brand tokens, light+dark Material3, type scale
  ui/components/      design-system components (spring press, rings, cards…)
  ui/art/             Canvas dog illustration, 35 custom icons, celebration burst
  ui/screens/         Onboarding, Today, Train, Session, Detail (solver/article/
                      breed/exam), Dog, Care, Tools+Walk, Paywall, Settings
  data/               Models, ContentLoader (asset JSON), Logic (pure, tested),
                      Store (DataStore + Gson)
  platform/           Audio (generated click/whistle/soothing), WalkService
                      (foreground GPS), Notifications (WorkManager), Billing
  widget/             home-screen widget (streak + next lesson)
app/src/main/assets/seed-content.json   content pack (replace with real exports)
```

- **Offline proof:** the merged manifest has **no `INTERNET` permission**
  (library-merged INTERNET/ACCESS_NETWORK_STATE are explicitly stripped in
  `AndroidManifest.xml`; verified with `aapt dump permissions`). No login, no
  analytics, no network calls in code.
- **Persistence:** DataStore preferences holding one Gson JSON `UserState`;
  backup export/import is the same JSON via Storage Access Framework.
- **Content pack:** `seed-content.json` matches the design doc's schema
  direction (programmes/lessons/steps/commands/solvers/articles/breeds/exam/
  insights). Real Woofz/GoDog exports drop in by replacing the asset (and
  growing `ContentPack` fields as needed).

## What's stubbed / placeholder

- Seed content (4 programmes, 12 lessons, 7 solvers, 4 articles, 5 breeds,
  10 exam questions) — original placeholder text, **not** Woofz/GoDog catalogue.
- Paywall prices are layout placeholders (INR); Play Billing library is wired
  (products `pawcoach_annual/monthly/lifetime`) with a graceful
  "products not configured" state; a clearly-labelled prototype unlock
  toggles premium locally for testing.
- Illustrations are Canvas-drawn (no photo/video assets yet); video packs are
  a later packaging step per the build plan.
- UI language English only (selector present; other locales arrive with
  content packs). Wellness score is an engagement heuristic, not veterinary.
- Walk distance is real GPS when permission is granted, simulated (labelled)
  otherwise. Whistle 14–20 kHz audibility depends on phone speaker + dog.
- Brand name, package id, pricing, free/premium split: Krish's decisions.

## Next steps

1. Install on device, run quiz → session → clicker → walk; note UX friction.
2. Decisions: brand/name, pricing + free/premium split, launch languages.
3. Send content exports (Woofz catalogue + plan rules, GoDog Firestore
   lessons/sections/breeds/health, media manifests) to replace the seed pack.
4. Play Console: create billing products, release signing, store listing.

## v2 — features-complete, placeholder content (2026-12-25)

Krish reviews features first; final content list comes later and drops in
one-time. Full checklist + placeholder map: `FEATURES-V2.md`.

- Real catalogue bundled: `app/src/main/assets/core-pack.json` (2.58 MB,
  converted from extracted Woofz snapshot + GoDog articles by
  `tools/convert_content.py`): 79 programmes, 1,067 lessons, 70 commands,
  102 articles, 786 breeds, 1,290 exam questions, 300 insights.
- 70-pack registry (`data/Packs.kt`, `assets/packs-manifest.json`), pack
  manager UI, WorkManager download engine (resumable, SHA-256, zip-slip
  safe), SAF file import, placeholder pack install for offline review.
- Video lesson player, full-catalogue search/collections, plan-rules v2,
  adaptive difficulty, puppy calendar, behaviour diary, games, breed-ID
  quiz, trainer audio engine, trend charts, family share, certificate
  share PNG. Dummy content is labelled PLACEHOLDER in UI.
- **Paywall OFF for review:** `platform/FeatureFlags.kt`
  `PAYWALL_ENABLED = false` unlocks everything; flip to re-enable.
  `CDN_BASE_URL` is a placeholder — set real CDN there (one line).
- INTERNET permission: download-only (explicit tap → static pack → offline
  forever). No account/polling/analytics. Justification in manifest.
- Tests: 57 unit tests (Logic + LogicV2 + Pack). Gradle test executor is
  broken in the build sandbox; run via JUnitCore (see FEATURES-V2.md QA).
- Repo note: `gradlew` lost its exec bit through the GitHub snapshot push —
  CI runs `chmod +x gradlew` first; locally `chmod +x gradlew` once.
