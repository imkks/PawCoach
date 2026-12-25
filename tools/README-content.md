# PawCoach v2 content packs — Lane A

Code-complete with placeholders; Krish's content list / server exports
drop in one-time later without schema changes.

## Files

| File | What |
|---|---|
| `tools/convert_content.py` | Converter: Woofz EN snapshot + GoDog articles + `content-manifest.csv` → assets below. Re-runnable, counts everything in/out, validates schema keys against `data/Models.kt`, fails loudly on mismatch. |
| `app/src/main/assets/core-pack.json` | Generated bundled core pack (2,579,062 bytes), exact `ContentPack` schema. |
| `app/src/main/assets/packs-manifest.json` | Generated 70-pack manifest (37,984 bytes) for `PackRegistry.parseManifest()`. |
| `app/src/main/assets/seed-content.json` | Kept untouched (v1 placeholder; puppy/reminder seeds carried over from it). |
| `app/src/main/java/com/krish/pawcoach/data/Packs.kt` | `PackManifestEntry`, `PackRegistry` (70 embedded + manifest parser), `PackState`/`PackInstallState`, placeholder item generator, SHA-256 verify, version compare + migration, CDN base placeholder, storage accounting. Pure Kotlin, no Android deps. |
| `app/src/test/java/com/krish/pawcoach/PackTest.kt` | Manifest count = 70, registry lookup, manifest parse, placeholder generator, checksum vector, version/migration, storage. |

Run: `python3 tools/convert_content.py` (paths default relative to the
script; `--woofz/--godog/--manifest/--seed/--out/--packs-out` override).

## Integration (coordinator)

1. **Loader asset swap (only required change):** in
   `data/Content.kt`, `ASSET = "seed-content.json"` →
   `"core-pack.json"` (or `PackConfig.CORE_PACK_ASSET`). Schema is
   identical, Gson + `sanitize()` work unchanged.
2. Pack manager UI: `PackRegistry.builtIn()` works immediately (70 packs,
   core = Installed, 69 = Placeholder via `migrateAllPackStates`).
   To use the asset instead: read `assets/packs-manifest.json` and call
   `PackRegistry.parseManifest(json)`.
3. Download engine (not in this lane): `entry.downloadUrl()` is
   `https://cdn.example.invalid/pawcoach/<id>/<version>.zip`
   (**placeholder host** — set `PackConfig.CDN_BASE_URL` to Krish's CDN),
   verify with `verifyChecksum(bytes, entry.sha256)` before install
   (blank checksum = placeholder pack, never verifies), persist
   `PackInstallState`, reconcile on launch with `migratePackState`.
4. Placeholder rows in UI: `placeholderItems(entry, count)`.

## What got integrated (converter run, 2026-12-25)

Inputs: Woofz 48 programmes, 29 plan_steps, 956 lessons, 6,173 screens,
48 commands, 145 exams, 1,290 questions, 786 breeds, 48 certificates,
300 insights, 16 explore categories; GoDog 31 articles.

`core-pack.json` output (2.58 MB, no truncation — well under the ~8 MB cap):

- **programmes 79** = 48 Woofz trainings + 29 plan_steps (as programmes,
  category "Personal plan", so their lessons are reachable) + 2 labelled
  orphan collections (see below). 6 free / 73 premium.
- **lessons 1,067** = 956 snapshot lessons + 111 synthetic lessons built
  from screens whose lesson row is not in the snapshot.
  **steps 5,472** = all 5,363 lesson screens + 109 labelled PLACEHOLDER
  steps for video/parent lessons with no bundled text.
- **commands 70** = 48 Woofz (lock_type: 7 free / 41 premium) + 22
  synthetic from unmatched command screens; command screens folded into
  `how` (551 screens).
- **solvers 20** from Woofz troubleshooting programmes; protocol = their
  lessons (task = first step excerpt, 400 chars; full text in the
  lesson), assessment/safety are labelled PLACEHOLDERs.
- **articles 102** = 31 GoDog theory articles (real extraction, below)
  + 71 Woofz (games 16, grooming 22, relaxation 9, exams 4, unlinked
  certificates 20). Remaining 259 screens accounted here.
  Screen accounting: 5,363 + 551 + 259 = 6,173 — nothing dropped.
- **breeds 786** (name only in snapshot; traits/care PLACEHOLDER).
- **examQuestions 1,290** (answerIndex from `correct_answer`, all
  matched; exam title in `explanation`).
- **insights 300**. **certificates 48** = 28 linked into programme
  outcomes + 20 unlinked as articles.
- **puppySchedule 4 / remindersSeed 5** carried over from seed
  (placeholder, no real source yet).

IDs are stable and prefixed: `wz-prog-`, `wz-plan-`, `wz-lesson-`,
`wz-cmd-`, `wz-solver-`, `wz-article-`, `wz-cert-`, `wz-breed-<slug>`,
`gd-article-<0..30>`. User progress keyed by these ids survives pack
updates and the future server-export re-grouping.

## Snapshot reality / placeholders (explicit, not silent)

- **Orphan lessons:** 653/956 Woofz lessons point at programmes/
  plan_steps absent from the bundled snapshot (234 missing parents —
  server catalogue is larger). They are grouped into "More Training
  Lessons" (201) and "Personal Plan Lessons" (452), described as such
  in-app, pending Krish's export / plan rules.
- **Premium flags:** `lock_type` where present (commands, plan_steps);
  programmes have none, so first programme free / rest premium
  (placeholder gating — Krish designates the real free programme;
  currently "National Dog Day Challenge" by snapshot order, plus 5 free
  plan_steps). GoDog articles: first free, rest premium. Woofz
  articles/synthetic commands: premium.
- **GoDog articles are real, not placeholders:** registry class →
  factory → article class → ordered `R.string.*` refs resolved from EN
  `strings.xml`; 31/31 extracted, 0 unresolved, ~69k chars body.
  RU text exists in the bundle but is not in the core pack (lang.ru pack).
- **Media:** no video/images/audio in the core pack (URLs only in the
  snapshot); media ships in the 69 CDN packs. Breed photos, programme
  covers etc. are pack content, not core.
- **Pack sizes/versions/checksums:** TBD placeholders
  (`0.1.0-placeholder`, `sha256: ""`, `estSizeMb: null`) until packs are
  built and published; manifest refuses nothing yet — pipeline must
  refuse to publish nulls to stable (per V2 plan).
- Lesson `minutes` estimated from step text length; `points` flat 20;
  programme `days` = lesson count; `description` = snapshot summary or
  "N lessons". All replaceable by export data without code changes.
