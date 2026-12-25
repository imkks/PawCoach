#!/usr/bin/env python3
"""
PawCoach v2 content converter (Lane A).

Builds app/src/main/assets/core-pack.json in the EXACT ContentPack schema
(data/Models.kt) from local, already-extracted snapshots, so the existing
Gson loader works by filename swap (seed-content.json -> core-pack.json):

  * Woofz 3.21.0 bundled EN snapshot (flutter_assets/asset/content/*/config/en.json)
    programmes, plan_steps, lessons, content_page screens -> steps,
    commands (+ their screens), exams/questions, breeds, daily insights,
    certificates, explore categories (for programme category labels).
  * GoDog 1.4.18 bundled theory articles (ids 0-30): registry class ->
    factory class -> article class -> ordered R.string.* references,
    resolved against res/values/strings.xml (EN).
  * puppySchedule / remindersSeed carried over from seed-content.json
    (no real source yet; labelled in meta.note).

Also emits app/src/main/assets/packs-manifest.json from content-manifest.csv
(70 placeholder packs) for data/Packs.kt PackRegistry.parseManifest().

Nothing is silently truncated: every input entity is counted in/out and
any skip is reported. Known snapshot reality (verified 2026-12-25): many
Woofz lesson entity_ids point at programmes/plan_steps that are NOT in the
bundled snapshot (653/956 lessons, 234 missing parents), and 355 lesson
screens point at lessons not in the snapshot. Orphan lessons are grouped
into two clearly-labelled collection programmes and unmatched screens
become synthetic lessons/articles, so no body copy is dropped. Replace
with Krish's server export when it lands; ids stay stable (wz-/gd-).

Usage:
  python3 tools/convert_content.py [--woofz DIR] [--godog DIR]
      [--manifest content-manifest.csv] [--out core-pack.json]
      [--packs-out packs-manifest.json] [--seed seed-content.json]
Defaults resolve relative to this script (android-app/tools/).
"""
import argparse
import csv
import json
import os
import re
import sys
import xml.etree.ElementTree as ET
from collections import Counter, defaultdict

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
APP_DIR = os.path.dirname(SCRIPT_DIR)                      # android-app/
GODOG_DIR = os.path.dirname(APP_DIR)                       # godog-1.4.18/
APK_DIR = os.path.dirname(GODOG_DIR)                       # apk-decompile/

DEFAULT_WOOFZ = os.path.join(
    APK_DIR, "woofz-3.21.0", "jadx", "resources",
    "woofz.dog.training.app.apk", "assets", "flutter_assets", "asset", "content")
DEFAULT_ASSETS = os.path.join(APP_DIR, "app", "src", "main", "assets")

# Exact Models.kt field sets — converter output must match these keys.
SCHEMA = {
    "meta": {"note", "version"},
    "programmes": {"id", "title", "category", "level", "days", "description",
                   "colour", "premium", "lessonIds", "outcomes"},
    "lessons": {"id", "programmeId", "title", "category", "day", "minutes",
                "points", "premium", "steps", "tips"},
    "commands": {"id", "name", "level", "minutes", "premium", "how"},
    "solvers": {"id", "title", "premium", "assessment", "protocol", "safety"},
    "articles": {"id", "title", "category", "minutes", "premium",
                 "takeaways", "body"},
    "breeds": {"id", "name", "size", "weight", "lifespan", "temperament",
               "energy", "trainability", "grooming", "barking", "care",
               "programmeId"},
    "examQuestions": {"q", "options", "answerIndex", "explanation"},
    "insights": None,  # list[str]
    "puppySchedule": {"ageBand", "items"},
    "remindersSeed": {"title", "type", "dueInDays"},
}
STEP_KEYS = {"title", "instruction", "reps", "tip"}


def clean_text(s):
    """Light markdown/HTML cleanup; keeps paragraph breaks, drops media refs."""
    if not s:
        return ""
    s = str(s)
    s = s.replace("\\'", "'").replace('\\"', '"').replace("\\n", "\n")
    s = re.sub(r"!\[[^\]]*\]\([^)]*\)", "", s)            # images
    s = re.sub(r"\[([^\]]+)\]\([^)]*\)", r"\1", s)        # links -> text
    s = re.sub(r"<[^>]+>", "", s)                          # html tags
    s = s.replace("**", "").replace("__", "")
    s = re.sub(r"(?m)^#{1,6}\s*", "", s)                   # headings
    s = re.sub(r"[ \t]+", " ", s)
    s = re.sub(r"\n{3,}", "\n\n", s)
    return s.strip()


def colour(raw, default="#1B5E5A"):
    if raw and re.fullmatch(r"#[0-9A-Fa-f]{8}", raw):
        return "#" + raw[3:].upper()       # #AARRGGBB -> #RRGGBB
    if raw and re.fullmatch(r"#[0-9A-Fa-f]{6}", raw):
        return raw.upper()
    return default


def slug_id(prefix, raw):
    return f"{prefix}-{raw}"


def load_entity(base, entity, key):
    path = os.path.join(base, entity, "config", "en.json")
    with open(path, encoding="utf-8") as f:
        return json.load(f)[key]


# ---------------------------------------------------------------- Woofz ----
def convert_woofz(base, report):
    programmes_raw = load_entity(base, "program", "trainings")
    plan_steps = load_entity(base, "plan_step", "plan_steps")
    lessons_raw = load_entity(base, "lesson", "lessons")
    screens = load_entity(base, "content_page", "screens")
    commands_raw = load_entity(base, "command", "tricks")
    exams = load_entity(base, "exam", "exams")
    questions = load_entity(base, "question", "questions")
    breeds_raw = load_entity(base, "dog_breed", "breeds")
    certs = load_entity(base, "certificate", "certificates")
    categories = load_entity(base, "explore_category", "categories")
    with open(os.path.join(base, "daily_insight", "config", "en.json"),
              encoding="utf-8") as f:
        insights_raw = json.load(f)["insights"]
    report["in"].update({
        "wz_programmes": len(programmes_raw), "wz_plan_steps": len(plan_steps),
        "wz_lessons": len(lessons_raw), "wz_screens": len(screens),
        "wz_commands": len(commands_raw), "wz_exams": len(exams),
        "wz_questions": len(questions), "wz_breeds": len(breeds_raw),
        "wz_certificates": len(certs), "wz_insights": len(insights_raw),
        "wz_explore_categories": len(categories),
    })

    # Screens grouped by (entity_type, entity_id), ordered.
    screens_by = defaultdict(list)
    for s in screens:
        screens_by[(s.get("entity_type", ""), s.get("entity_id", ""))].append(s)
    for v in screens_by.values():
        v.sort(key=lambda s: s.get("order", 0))

    def steps_for(entity_type, entity_id):
        steps, skipped = [], 0
        for s in screens_by.get((entity_type, entity_id), []):
            title = clean_text(s.get("title", ""))
            body = clean_text(s.get("description", ""))
            if not title and not body:
                skipped += 1
                continue
            steps.append({"title": title, "instruction": body,
                          "reps": "", "tip": ""})
        return steps, skipped

    # Programme category from explore categories (first match wins).
    cat_of_programme = {}
    for cat in sorted(categories, key=lambda c: c.get("order", 0)):
        for section in cat.get("sections", []):
            for item in section.get("items", []):
                if item.get("entity_type") == "program":
                    cat_of_programme.setdefault(item["entity_id"],
                                                clean_text(cat.get("title", "")))

    cert_by_id = {c["id"]: c for c in certs}
    linked_cert_ids = set()

    # --- programme shells: 48 trainings + 29 plan_steps (as programmes so
    # their lessons are reachable) + 2 orphan collections (added below).
    # Premium: lock_type if present (plan_steps), else first programme
    # free, rest premium (placeholder gating, Krish to finalise).
    shells = {}   # raw id -> programme dict
    ordered_programmes = sorted(programmes_raw, key=lambda p: p.get("order", 0))
    for i, p in enumerate(ordered_programmes):
        outcomes = []
        cert = cert_by_id.get(p.get("certificate_id", ""))
        if cert:
            linked_cert_ids.add(cert["id"])
            outcomes.append("Certificate: " + clean_text(cert.get("title", "")))
        if p.get("skills_amount"):
            outcomes.append(f"{p['skills_amount']} skills")
        shells[p["id"]] = {
            "id": slug_id("wz-prog", p["id"]),
            "title": clean_text(p.get("title", "")),
            "category": cat_of_programme.get(
                p["id"],
                "Troubleshooting" if p.get("type") == "troubleshooting"
                else "Programmes"),
            "level": "",
            "days": 0,  # filled from lesson count below
            "description": clean_text(p.get("summary", "")),
            "colour": colour(p.get("background_color")),
            "premium": i != 0,
            "lessonIds": [],
            "outcomes": outcomes,
            "_type": p.get("type", "common"),
        }
    for p in sorted(plan_steps, key=lambda x: x.get("order", 0)):
        shells[p["id"]] = {
            "id": slug_id("wz-plan", p["id"]),
            "title": clean_text(p.get("title", "")),
            "category": "Personal plan",
            "level": f"Level {p['map_level']}" if p.get("map_level") else "",
            "days": 0,
            "description": "",
            "colour": colour(p.get("background_color")),
            "premium": p.get("lock_type") != "free",
            "lessonIds": [],
            "outcomes": [],
            "_type": "plan_step",
        }

    ORPHANS = {
        "training": {
            "id": "wz-prog-orphan-training",
            "title": "More Training Lessons",
            "category": "Programmes", "level": "", "days": 0,
            "description": "Lessons from the bundled Woofz snapshot whose "
                           "parent programme is not in the snapshot; "
                           "re-grouped when Krish's server export lands.",
            "colour": "#1B5E5A", "premium": True, "lessonIds": [],
            "outcomes": [], "_type": "orphan",
        },
        "plan_step": {
            "id": "wz-prog-orphan-plan",
            "title": "Personal Plan Lessons",
            "category": "Personal plan", "level": "", "days": 0,
            "description": "Personal-plan lessons from the bundled Woofz "
                           "snapshot whose plan step is not in the "
                           "snapshot; re-grouped when the plan rules / "
                           "server export land.",
            "colour": "#1B5E5A", "premium": True, "lessonIds": [],
            "outcomes": [], "_type": "orphan",
        },
    }

    # --- lessons (+ steps from screens) ---
    lessons = []
    skipped_empty_screens = 0
    orphan_counts = Counter()
    placeholder_steps = 0
    lessons_by_parent = defaultdict(list)
    for l in sorted(lessons_raw, key=lambda x: x.get("order", 0)):
        lessons_by_parent[l.get("entity_id", "")].append(l)

    def make_lesson(raw_id, title, parent_shell, category, steps):
        chars = sum(len(s["instruction"]) for s in steps)
        minutes = max(2, min(15, round(chars / 450) or 3))
        return {
            "id": slug_id("wz-lesson", raw_id),
            "programmeId": parent_shell["id"],
            "title": clean_text(title) or "Lesson",
            "category": category,
            "day": 0,  # set when attached to parent, in order
            "minutes": minutes,
            "points": 20,
            "premium": parent_shell["premium"],
            "steps": steps,
            "tips": [],
        }

    for l in lessons_raw:
        parent = shells.get(l.get("entity_id", ""))
        if parent is None:
            parent = ORPHANS.get(l.get("entity_type", "training"),
                                 ORPHANS["training"])
            orphan_counts[l.get("entity_type", "?")] += 1
        steps, skipped = steps_for("lesson", l["id"])
        skipped_empty_screens += skipped
        if not steps:
            # Video/parent lessons have no bundled text screens; keep the
            # lesson playable with an explicitly labelled placeholder step.
            steps = [{"title": clean_text(l.get("title", "")),
                      "instruction": "PLACEHOLDER — this lesson's video/text "
                                     "ships in its CDN pack (see "
                                     "packs-manifest.json) or with Krish's "
                                     "server export.",
                      "reps": "", "tip": ""}]
            placeholder_steps += 1
        lesson = make_lesson(l["id"], l.get("title", ""), parent,
                             parent["category"], steps)
        lessons.append(lesson)
        parent["lessonIds"].append(lesson["id"])

    # Unmatched lesson screens (lesson row not in snapshot) -> synthetic
    # lessons in the training orphan collection, so body copy survives.
    known_lesson_ids = {l["id"] for l in lessons_raw}
    synthetic = 0
    for (etype, eid), group in sorted(screens_by.items()):
        if etype != "lesson" or eid in known_lesson_ids:
            continue
        steps, skipped = steps_for("lesson", eid)
        skipped_empty_screens += skipped
        if not steps:
            continue
        title = next((s["title"] for s in steps if s["title"]),
                     "Training lesson")
        lesson = make_lesson(eid, title, ORPHANS["training"],
                             "Programmes", steps)
        lessons.append(lesson)
        ORPHANS["training"]["lessonIds"].append(lesson["id"])
        synthetic += 1
    report["notes"].append(
        f"lessons with PLACEHOLDER step (no bundled text screens): "
        f"{placeholder_steps}")
    report["notes"].append(
        f"orphan lessons grouped: {dict(orphan_counts)}; synthetic lessons "
        f"from unmatched screens: {synthetic}; empty screens skipped: "
        f"{skipped_empty_screens}")

    # Attach order/day + days + description fallbacks.
    lesson_by_id = {l["id"]: l for l in lessons}
    programmes = []
    for shell in list(shells.values()) + list(ORPHANS.values()):
        # stable order: by source lesson order already appended; dedupe
        seen, ids = set(), []
        for lid in shell["lessonIds"]:
            if lid not in seen:
                seen.add(lid)
                ids.append(lid)
        shell["lessonIds"] = ids
        for idx, lid in enumerate(ids, start=1):
            lesson_by_id[lid]["day"] = idx
        shell["days"] = len(ids)
        if not shell["description"]:
            shell["description"] = f"{len(ids)} lessons"
        shell.pop("_type", None)
        programmes.append(shell)
    # Keep troubleshooting marker for solver build before popping: rebuild map
    troubleshooting = [p for p in ordered_programmes
                       if p.get("type") == "troubleshooting"]

    # --- solvers from troubleshooting programmes ---
    solvers = []
    for i, p in enumerate(troubleshooting):
        shell = next(s for s in programmes
                     if s["id"] == slug_id("wz-prog", p["id"]))
        protocol = []
        for idx, lid in enumerate(shell["lessonIds"], start=1):
            lesson = lesson_by_id[lid]
            task = lesson["steps"][0]["instruction"] if lesson["steps"] else ""
            protocol.append({"day": idx, "title": lesson["title"],
                             "task": task[:400]})
        solvers.append({
            "id": slug_id("wz-solver", p["id"]),
            "title": shell["title"],
            "premium": i != 0,
            "assessment": [{
                "q": "PLACEHOLDER — assessment pending content "
                     "finalisation. How severe is this today?",
                "options": ["Mild", "Moderate", "Severe"],
            }],
            "protocol": protocol,
            "safety": "PLACEHOLDER safety note pending trainer review. "
                      "If behaviour is dangerous, work with a qualified "
                      "behaviourist.",
        })

    # --- commands (+ screens folded into `how`) ---
    commands = []
    for c in sorted(commands_raw, key=lambda x: x.get("order", 0)):
        steps, skipped = steps_for("command", c["id"])
        skipped_empty_screens += skipped
        parts = []
        if c.get("important_tip_subtitle"):
            parts.append(clean_text(c["important_tip_subtitle"]))
        for s in steps:
            parts.append((s["title"] + "\n" + s["instruction"]).strip())
        complexity = c.get("complexity") or 1
        level = {1: "Beginner", 2: "Intermediate"}.get(complexity, "Advanced")
        commands.append({
            "id": slug_id("wz-cmd", c["id"]),
            "name": clean_text(c.get("title", "")),
            "level": level,
            "minutes": int(c.get("session_duration") or 3),
            "premium": c.get("lock_type") != "free",
            "how": "\n\n".join(p for p in parts if p),
        })
    # Unmatched command screens -> synthetic commands (labelled by title).
    known_cmd_ids = {c["id"] for c in commands_raw}
    synth_cmds = 0
    for (etype, eid), group in sorted(screens_by.items()):
        if etype != "command" or eid in known_cmd_ids:
            continue
        steps, skipped = steps_for("command", eid)
        skipped_empty_screens += skipped
        if not steps:
            continue
        title = next((s["title"] for s in steps if s["title"]), "Command")
        commands.append({
            "id": slug_id("wz-cmd", eid), "name": title,
            "level": "Intermediate", "minutes": 3, "premium": True,
            "how": "\n\n".join((s["title"] + "\n" + s["instruction"]).strip()
                               for s in steps),
        })
        synth_cmds += 1
    report["notes"].append(f"synthetic commands from unmatched screens: "
                           f"{synth_cmds}")

    # --- articles from remaining screen groups (game/grooming/
    # relaxation_technique/exam) + unlinked certificates ---
    articles = []
    for etype, category in [("game", "Games"), ("grooming", "Grooming"),
                            ("relaxation_technique", "Relaxation"),
                            ("exam", "Exams")]:
        for (t, eid), group in sorted(screens_by.items()):
            if t != etype:
                continue
            steps, skipped = steps_for(etype, eid)
            skipped_empty_screens += skipped
            if not steps:
                continue
            title = next((s["title"] for s in steps if s["title"]),
                         category[:-1] if category.endswith("s") else category)
            body = [(s["title"] + "\n" + s["instruction"]).strip()
                    if s["title"] and s["instruction"] else
                    (s["instruction"] or s["title"]) for s in steps]
            chars = sum(len(b) for b in body)
            articles.append({
                "id": slug_id("wz-article", eid), "title": title,
                "category": category,
                "minutes": max(1, min(20, round(chars / 900) or 2)),
                "premium": True, "takeaways": [], "body": body,
            })
    unlinked_certs = 0
    for cert in certs:
        if cert["id"] in linked_cert_ids:
            continue
        unlinked_certs += 1
        desc = clean_text(cert.get("description", "")).replace("%1$s",
                                                               "your dog")
        articles.append({
            "id": slug_id("wz-cert", cert["id"]),
            "title": clean_text(cert.get("title", "")),
            "category": "Certificates", "minutes": 1, "premium": True,
            "takeaways": [], "body": [desc] if desc else [],
        })
    report["notes"].append(
        f"certificates: {len(linked_cert_ids)} linked into programme "
        f"outcomes, {unlinked_certs} unlinked as articles; total empty "
        f"screens skipped: {skipped_empty_screens}")

    # --- exam questions (flat; exam title in explanation) ---
    exam_title = {e["id"]: clean_text(e.get("title", "")) for e in exams}
    exam_questions = []
    bad_answer = 0
    for q in sorted(questions, key=lambda x: x.get("order", 0)):
        options = [clean_text(a) for a in (q.get("answers") or [])]
        correct = clean_text(q.get("correct_answer", ""))
        if correct in options:
            answer_index = options.index(correct)
        else:
            answer_index, bad_answer = 0, bad_answer + 1
        title = exam_title.get(q.get("entity_id", ""), "")
        exam_questions.append({
            "q": clean_text(q.get("title", "")),
            "options": options,
            "answerIndex": answer_index,
            "explanation": f"From exam: {title}" if title else "",
        })
    if bad_answer:
        report["notes"].append(
            f"questions whose correct_answer was not in answers "
            f"(answerIndex=0 fallback): {bad_answer}")

    # --- breeds (name only in snapshot; traits are placeholders) ---
    breeds = []
    for b in sorted(breeds_raw, key=lambda x: x.get("order", 0)):
        name = clean_text(b.get("name", ""))
        breeds.append({
            "id": slug_id("wz-breed", re.sub(r"[^a-z0-9]+", "-",
                                             name.lower()).strip("-")),
            "name": name, "size": "", "weight": "", "lifespan": "",
            "temperament": "", "energy": 3, "trainability": 3,
            "grooming": 3, "barking": 3,
            "care": "PLACEHOLDER breed guide pending enrichment "
                    "(traits/care TBD).",
            "programmeId": "",
        })

    insights = [clean_text(i.get("insight_text", ""))
                for i in sorted(insights_raw,
                                key=lambda x: x.get("insight_id", 0))]
    insights = [i for i in insights if i]

    return {
        "programmes": programmes, "lessons": lessons,
        "commands": commands, "solvers": solvers, "articles": articles,
        "breeds": breeds, "examQuestions": exam_questions,
        "insights": insights,
    }


# ---------------------------------------------------------------- GoDog ----
def convert_godog(godog_dir, report):
    """31 bundled theory articles: registry -> factory -> article class ->
    ordered R.string refs resolved from EN strings.xml."""
    defpkg = os.path.join(godog_dir, "jadx-by-dex", "classes2", "sources",
                          "defpackage")
    strings_path = os.path.join(godog_dir, "decompiled", "jadx", "resources",
                                "res", "values", "strings.xml")
    registry_path = os.path.join(defpkg, "AbstractC0404f40.java")
    if not (os.path.isdir(defpkg) and os.path.exists(strings_path)
            and os.path.exists(registry_path)):
        report["notes"].append(
            "GoDog article sources not found on disk; emitting 31 "
            "PLACEHOLDER articles instead.")
        return [{
            "id": f"gd-article-{i}", "title": f"PLACEHOLDER article {i + 1}",
            "category": "Theory", "minutes": 4, "premium": i != 0,
            "takeaways": [],
            "body": ["PLACEHOLDER — GoDog article text pending extraction."],
        } for i in range(31)]

    strings = {}
    for el in ET.parse(strings_path).getroot().iter("string"):
        name = el.get("name")
        if name:
            strings[name] = clean_text("".join(el.itertext()))

    registry = open(registry_path, encoding="utf-8").read()
    pairs = re.findall(r"new Pair\((\d+)L,\s*([A-Za-z0-9_]+)\.a\)", registry)
    articles, unresolved = [], 0
    for art_id, factory in sorted(pairs, key=lambda p: int(p[0])):
        factory_src = open(os.path.join(defpkg, factory + ".java"),
                           encoding="utf-8").read()
        m = re.search(r"return new ([A-Za-z0-9_]+)\(p0, p1\)", factory_src)
        if not m:
            unresolved += 1
            continue
        src = open(os.path.join(defpkg, m.group(1) + ".java"),
                   encoding="utf-8").read()
        # Title: string fetched just before super(<id>L, ...)
        title = f"Article {int(art_id) + 1}"
        tm = re.search(r"getString\(R\.string\.([A-Za-z0-9_]+)\)[^;]*;"
                       r"(?:(?!\.getString\().)*?super\(" + art_id + r"L,",
                       src, re.S)
        if tm and tm.group(1) in strings:
            title = strings[tm.group(1)]
        refs = re.findall(r"R\.string\.([A-Za-z0-9_]+)", src)
        body, seen = [], set()
        for ref in refs:
            text = strings.get(ref)
            if not text or text == title or ref in seen:
                if text is None:
                    unresolved += 1
                continue
            seen.add(ref)
            if ref == "designed_by_experts":
                continue
            body.append(text)
        chars = sum(len(b) for b in body)
        articles.append({
            "id": f"gd-article-{art_id}", "title": title,
            "category": "Theory",
            "minutes": max(1, min(30, round(chars / 900) or 2)),
            "premium": int(art_id) != 0,
            "takeaways": [], "body": body,
        })
    report["in"]["gd_articles"] = len(pairs)
    report["notes"].append(
        f"GoDog articles extracted: {len(articles)}/{len(pairs)} "
        f"(unresolved refs/classes: {unresolved})")
    return articles


# ------------------------------------------------------------- manifest ----
def convert_manifest(csv_path):
    packs = []
    with open(csv_path, newline="", encoding="utf-8") as f:
        for row in csv.DictReader(f):
            est = row.get("est_size_mb_TBD", "").strip()
            packs.append({
                "id": row["pack_id"].strip(),
                "name": row["pack_name"].strip(),
                "contentType": row["content_type"].strip(),
                "source": row["source"].strip(),
                "itemCount": row["item_count_known_or_TBD"].strip(),
                "locales": row["locales"].strip(),
                "mediaTypes": row["media_types"].strip(),
                "estSizeMb": float(est) if re.fullmatch(r"[0-9.]+", est)
                             else None,
                "delivery": row["delivery"].strip(),
                "freeOrPremium": row["free_or_premium"].strip(),
                "priority": row["priority"].strip(),
                "status": row["status_placeholder"].strip(),
                "version": "0.1.0-placeholder",
                "sha256": "",
            })
    return {"manifestVersion": 1, "contentVersion": "2.0.0-core1",
            "cdnBaseUrl": "https://cdn.example.invalid/pawcoach/",
            "packs": packs}


def validate(pack):
    errors = []
    if set(pack.keys()) != set(SCHEMA.keys()):
        errors.append(f"top-level keys {sorted(pack.keys())}")
    for key, fields in SCHEMA.items():
        if fields is None or key == "meta":
            continue
        for i, item in enumerate(pack[key]):
            if set(item.keys()) != fields:
                errors.append(f"{key}[{i}] keys {sorted(item.keys())}")
                break
    for i, lesson in enumerate(pack["lessons"]):
        for step in lesson["steps"]:
            if set(step.keys()) != STEP_KEYS:
                errors.append(f"lessons[{i}] step keys {sorted(step.keys())}")
                break
    ids = [p["id"] for p in pack["programmes"]]
    if len(ids) != len(set(ids)):
        errors.append("duplicate programme ids")
    lesson_ids = {l["id"] for l in pack["lessons"]}
    if len(lesson_ids) != len(pack["lessons"]):
        errors.append("duplicate lesson ids")
    for p in pack["programmes"]:
        missing = [lid for lid in p["lessonIds"] if lid not in lesson_ids]
        if missing:
            errors.append(f"programme {p['id']} dangling lessonIds {missing[:3]}")
    return errors


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--woofz", default=DEFAULT_WOOFZ)
    ap.add_argument("--godog", default=GODOG_DIR)
    ap.add_argument("--manifest", default=os.path.join(GODOG_DIR,
                                                       "content-manifest.csv"))
    ap.add_argument("--seed", default=os.path.join(DEFAULT_ASSETS,
                                                   "seed-content.json"))
    ap.add_argument("--out", default=os.path.join(DEFAULT_ASSETS,
                                                  "core-pack.json"))
    ap.add_argument("--packs-out", default=os.path.join(DEFAULT_ASSETS,
                                                        "packs-manifest.json"))
    args = ap.parse_args()

    report = {"in": {}, "notes": []}
    wz = convert_woofz(args.woofz, report)
    gd_articles = convert_godog(args.godog, report)

    puppy, reminders = [], []
    if os.path.exists(args.seed):
        seed = json.load(open(args.seed, encoding="utf-8"))
        puppy = seed.get("puppySchedule", [])
        reminders = seed.get("remindersSeed", [])
        report["notes"].append(
            "puppySchedule/remindersSeed carried over from seed-content.json "
            "(placeholder, no real source yet)")

    pack = {
        "meta": {
            "note": "PawCoach v2 core pack: Woofz 3.21.0 bundled EN "
                    "snapshot + GoDog 1.4.18 bundled articles, converted "
                    "by tools/convert_content.py. Premium flags, breed "
                    "traits, solver assessments and puppy/reminder seeds "
                    "are placeholders pending Krish's content list / "
                    "server exports. Media (video/images/audio) ships in "
                    "CDN packs, see packs-manifest.json.",
            "version": "2.0.0-core1",
        },
        "programmes": wz["programmes"],
        "lessons": wz["lessons"],
        "commands": wz["commands"],
        "solvers": wz["solvers"],
        "articles": gd_articles + wz["articles"],
        "breeds": wz["breeds"],
        "examQuestions": wz["examQuestions"],
        "insights": wz["insights"],
        "puppySchedule": puppy,
        "remindersSeed": reminders,
    }

    errors = validate(pack)
    if errors:
        print("SCHEMA VALIDATION FAILED:", *errors, sep="\n  ")
        return 1

    with open(args.out, "w", encoding="utf-8") as f:
        json.dump(pack, f, ensure_ascii=False, separators=(",", ":"))
    manifest = convert_manifest(args.manifest)
    with open(args.packs_out, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=1)

    # Re-parse outputs to prove they load.
    json.load(open(args.out, encoding="utf-8"))
    json.load(open(args.packs_out, encoding="utf-8"))

    steps = sum(len(l["steps"]) for l in pack["lessons"])
    print("== input counts ==")
    for k, v in report["in"].items():
        print(f"  {k}: {v}")
    print("== output counts (core-pack.json) ==")
    for k in SCHEMA:
        v = pack[k]
        print(f"  {k}: {len(v) if isinstance(v, list) else v}")
    print(f"  lesson steps total: {steps}")
    print(f"  programmes free/premium: "
          f"{sum(not p['premium'] for p in pack['programmes'])}/"
          f"{sum(p['premium'] for p in pack['programmes'])}")
    print(f"  commands free/premium: "
          f"{sum(not c['premium'] for c in pack['commands'])}/"
          f"{sum(c['premium'] for c in pack['commands'])}")
    print(f"  articles gd/wz: {len(gd_articles)}/{len(wz['articles'])}")
    print(f"  packs in manifest: {len(manifest['packs'])}")
    print("== notes ==")
    for n in report["notes"]:
        print("  -", n)
    print(f"core-pack.json: {os.path.getsize(args.out):,} bytes -> {args.out}")
    print(f"packs-manifest.json: {os.path.getsize(args.packs_out):,} bytes "
          f"-> {args.packs_out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
