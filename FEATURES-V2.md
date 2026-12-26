# PawCoach v2 — features-complete checklist (for Krish's satisfaction review)

Krish's direction: *"I will give you the list later, first complete the code
work placeholders. I want it to be one-time effort once I am satisfied on
app features."*

So: every feature below works end-to-end in code now. Content that is real
is marked REAL; dummy content is labelled PLACEHOLDER in the UI and in this
list. When Krish's final content list arrives, integration is a drop-in
(see "One-time steps" at the bottom) — no feature code changes.

**Paywall: OFF for review.** `FeatureFlags.PAYWALL_ENABLED = false` — all
content unlocked, Premium badges are labels only. One-line re-enable.

## Real catalogue now in the app (core-pack.json, 2.58 MB bundled)

Converted from the extracted Woofz snapshot + GoDog articles by
`tools/convert_content.py` (re-runnable):

- 79 programmes (48 Woofz trainings + 29 plan_steps + 2 orphan collections)
- 1,067 lessons / 5,472 steps (all 6,173 Woofz screens accounted for)
- 70 commands (48 real + 22 synthetic), 20 solvers (assessment PLACEHOLDER)
- 102 articles (31 GoDog real EN + 71 Woofz), 786 breeds (name real, traits PLACEHOLDER)
- 1,290 exam questions, 300 daily insights
- Known gap: 653 lessons belong to programmes absent from the bundle →
  grouped into "More Training Lessons" / "Personal Plan Lessons" until export.

## Feature checklist

### Content packs (code complete, placeholder packs)
- [x] 70-pack registry from content-manifest.csv (`data/Packs.kt`, packs-manifest.json asset)
- [x] Pack manager UI: filters, state chips, storage hero, delete confirm, error/retry, empty states (Train → Content packs, Settings → pack manager)
- [x] Download engine: WorkManager, resumable (Range + .part), SHA-256 verify, zip-slip-safe unzip, progress, cancel (`platform/PackDownload.kt`)
- [x] File import (SAF) with same verify/install — testable with no server
- [x] Placeholder pack install: local dummy pack labelled PLACEHOLDER installs/verifies/deletes like a real one (CDN URL is placeholder `cdn.pawcoach.example.com`)
- [x] Content versioning + migration helpers, storage accounting
- [ ] Real pack files/sizes/checksums — Krish's list + CDN (drop-in)

### Training core
- [x] Real programmes/lessons/commands/exams/insights/breeds/articles in Train/Today/Session/Detail
- [x] Video lesson player: VideoView, chapters from steps, seek, speed, captions toggle (placeholder caption bar), completion, error/retry, download-pack empty state (Session → Watch lesson video). Real video files arrive in programme packs; player resolves `video/<lessonId>.mp4` from installed packs
- [x] Plan-rules v2 (`data/PlanV2.kt`): explainable "because you said…" reasons, week plan, edit/swap, adaptive difficulty from feedback, streak freeze, richer Today card builder (logic + tests; Today UI variance wiring is partial — cards logic ready)
- [x] Full-catalogue search + filters + synonyms (Train → Search all), collections + favourites (Train → Collections)
- [x] Problem solvers (20, protocol from real content; assessment/safety PLACEHOLDER)
- [x] Puppy calendar weeks 8–52 (placeholder generator, vet review pending)
- [x] Behaviour diary + pattern insights, moments journal (photo picker PLACEHOLDER)
- [x] Games: Name Game, Find It, Calm Down — playable with scoring
- [x] Breed-ID-lite quiz over real breed names (clues PLACEHOLDER)
- [x] Trainer-tips/soothing audio: real MediaEngine (play/pause/seek/speed/sleep timer), tracks PLACEHOLDER generated tones until audio pack
- [x] Certificates/passport share: PNG + text share sheet (`platform/ShareExport.kt`)
- [x] Family share code + export/import snapshot (no server)

### Care / tools
- [x] Wellness + weight trend charts (Canvas), reminder intelligence logic (smart reschedule/snooze/priority in `data/InsightsV2.kt`)
- [x] Walk tracker, clicker, whistle, health diary, reminders/notifications (v1, unchanged)
- [ ] Walk route sketch UI — route points recorded in engine; sketch screen is placeholder-level

### Settings / platform
- [x] Pack manager + storage, content version + paywall flag shown, language selector (placeholder locales), backup export/import (v2 schema in ShareExport; Settings still uses v1 path — both accepted on import), dark mode, reset
- [x] INTERNET permission added, download-only justification in manifest: explicit tap → static CDN pack → offline forever. No account, no polling, no analytics. Remove permission + CDN if Krish prefers file-import-only.
- [x] Header double-padding fixed; design system held (teal/amber/cream, amber = action only, no emoji icons)

## Placeholder map (what Krish's list replaces, file by file)

| Placeholder | Location | Replaced by |
|---|---|---|
| Pack sizes/versions/checksums | assets/packs-manifest.json, data/Packs.kt table | Final manifest from export inventory |
| CDN base URL | platform/FeatureFlags.kt `CDN_BASE_URL` | Real CDN (one line) |
| Video files | programme packs `video/<lessonId>.mp4` | Woofz/GoDog media export |
| Solver assessments/safety | core-pack.json solvers | Trainer-reviewed protocols |
| Breed traits | core-pack.json breeds | Trait enrichment + GoDog energyType |
| Orphan lesson grouping | core-pack.json programmes | Real programme structure from export |
| Plan rules weights | data/PlanV2.kt scoring | Woofz plan-rules / example pairs |
| Puppy calendar copy | data/InsightsV2.kt + V2Screens | Vet-reviewed sequencing |
| Trainer audio tracks | audio pack `audio/<trackId>.*` | Recorded/TTS tips + sounds |
| Prices/paywall | FeatureFlags.PAYWALL_ENABLED=false | Pricing decision, flip flag |
| Search synonyms/collections | data/SearchV2.kt | Content-team alias/collection list |
| Language packs | lang.* packs in manifest | Locale exports (11 Woofz + RU) |

## One-time steps when Krish's list arrives

1. Drop export files per SERVER-EXPORT-REQUEST.md; re-run `tools/convert_content.py` (or point it at export) → new core-pack.json.
2. Run `python3 tools/enrich_from_godog.py` + `python3 tools/build_cloudflare_packs.py` to build versioned packs + SHA-256 checksums into `cloudflare-packs/packs/` and `assets/packs-manifest.json`.
3. **(Final step — deferred to last)** Upload `cloudflare-packs/packs/` (10 packs, 143.4 MB) to Cloudflare R2 per `cloudflare-packs/UPLOAD-CLOUDFLARE-R2.md` and set `FeatureFlags.CDN_BASE_URL` (one line) or enter it in Settings.
4. Designate free programme(s), set prices, flip `PAYWALL_ENABLED=true`.
5. Rebuild, verify pack download→verify→offline playback on device, ship.

## Known limitations (honest)

- Not device-verified (no emulator here): video playback, pack download on
  real network, notifications timing, GPS, audio audibility need S23 pass.
- Today variance cards + reminder intelligence are logic-complete with tests;
  full UI surfacing is the main remaining wiring polish.
- Train list now renders the real catalogue (79 programmes, 786 breeds) —
  check scroll performance on device; search screen caps at 400 browse items.
