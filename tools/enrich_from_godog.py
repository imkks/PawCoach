#!/usr/bin/env python3
"""
Enrich PawCoach's bundled core-pack.json using GoDog server-resources JSON
(text-only, ~200 KB delta) while keeping heavy media (videos/images) out of
the APK so they can be hosted on Cloudflare R2 and fetched on demand.

Idempotent: safe to re-run whenever dogresources/ updates. Removes any
previous gd-prog-* / gd-lesson-* / gd-health-* / gd-breed-* entries before
re-inserting, and re-applies GoDog breed trait enrichment + article category
refinements on top of the Woofz + GoDog base pack.

Usage:
  python3 tools/enrich_from_godog.py [--godog-data dogresources/server-resources/data/normalized]
                                     [--core app/src/main/assets/core-pack.json]
"""
import argparse
import html
import json
import os
import re
import sys
import unicodedata

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
REPO_ROOT = os.path.dirname(SCRIPT_DIR)
DEFAULT_GODOG_DATA = os.path.join(
    REPO_ROOT, "dogresources", "server-resources", "data", "normalized"
)
DEFAULT_CORE = os.path.join(
    REPO_ROOT, "app", "src", "main", "assets", "core-pack.json"
)

# Exact Models.kt keys so we never drift from Kotlin ContentPack schema.
SCHEMA = {
    "meta": {"note", "version"},
    "programmes": {
        "id", "title", "category", "level", "days", "description",
        "colour", "premium", "lessonIds", "outcomes",
    },
    "lessons": {
        "id", "programmeId", "title", "category", "day", "minutes",
        "points", "premium", "steps", "tips",
    },
    "commands": {"id", "name", "level", "minutes", "premium", "how"},
    "solvers": {"id", "title", "premium", "assessment", "protocol", "safety"},
    "articles": {
        "id", "title", "category", "minutes", "premium", "takeaways", "body",
    },
    "breeds": {
        "id", "name", "size", "weight", "lifespan", "temperament",
        "energy", "trainability", "grooming", "barking", "care", "programmeId",
    },
    "examQuestions": {"q", "options", "answerIndex", "explanation"},
    "insights": None,
    "puppySchedule": {"ageBand", "items"},
    "remindersSeed": {"title", "type", "dueInDays"},
}
STEP_KEYS = {"title", "instruction", "reps", "tip"}

# Section presentation metadata for the 9 GoDog lesson courses.
SECTION_META = {
    "essential": ("Foundations", "Beginner", "#1B5E5A", False),
    "basic": ("Basic Obedience", "Beginner", "#24726D", False),
    "puppy": ("Puppy Course", "Beginner", "#2E7D6B", False),
    "behavior": ("Behaviour", "Intermediate", "#3A6B7C", True),
    "behavior.2": ("Behaviour", "Intermediate", "#2E5A6B", True),
    "socialization": ("Socialization", "Intermediate", "#4E6E58", True),
    "safety": ("Safety", "Intermediate", "#8C5A3C", True),
    "games": ("Tricks & Games", "Intermediate", "#7A5491", True),
    "games.2": ("Tricks & Games", "Advanced", "#65437A", True),
}

# Explicit alias table for GoDog breed names -> Woofz breed names.
BREED_ALIASES = {
    "anatolianshepherddog": "anatolianshepherd",
    "centralasianshepherddog": "centralasiashepherddog",
    "chinesecrested": "chinesecresteddog",
    "finnishlapphund": "finnishlapponiandog",
    "germanshepherddog": "germanshepherd",
    "mutt": "mixedbreed",
    "norwegianelkhound": "norwegianelkhoundgrey",
    "saintbernard": "stbernard",
    "shibainu": "shiba",
    "softcoatedwheatenterrier": "irishsoftcoatedwheatenterrier",
    "xoloitzcuintli": "xoloitzcuintle",
}

# Skip obsolete server duplicate lessons (newer versions exist: lesson_paw_new, lesson_toilet_advanced).
SKIP_LESSONS = {"lesson_paw", "lesson_toilet"}

SIZE_LABELS = {1: "Toy", 2: "Small", 3: "Medium", 4: "Large", 5: "Giant"}
SIZE_WEIGHT_HINT = {
    1: "Under 5 kg",
    2: "5–12 kg",
    3: "12–25 kg",
    4: "25–40 kg",
    5: "40+ kg",
}


def norm_name(s: str) -> str:
    s = unicodedata.normalize("NFKD", s).encode("ascii", "ignore").decode("ascii")
    return re.sub(r"[^a-z0-9]+", "", s.lower())


def slug(s: str) -> str:
    s = unicodedata.normalize("NFKD", s).encode("ascii", "ignore").decode("ascii")
    return re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")


def sanitize_text(s: str) -> str:
    if not s:
        return ""
    s = html.unescape(str(s))
    s = s.replace("\u00a0", " ")
    # Replace iOS Objective-C / Swift format placeholders from GoDog server text.
    s = s.replace("%@", "your dog")
    s = re.sub(r"[ \t]+", " ", s)
    s = re.sub(r"\n{3,}", "\n\n", s)
    return s.strip()


def html_to_paragraphs(raw_html: str, fallback_plain: str = "") -> tuple[list[str], list[str]]:
    """Parse GoDog health article HTML into clean paragraphs + bullet takeaways."""
    if not raw_html:
        plain = sanitize_text(fallback_plain)
        return ([plain] if plain else []), []

    text = raw_html
    # Mark list items before stripping tags so bullets stay readable.
    text = re.sub(r"(?is)<li[^>]*>\s*(?:<p[^>]*>)?", "\n• ", text)
    text = re.sub(r"(?is)(?:</p>\s*)?</li>", "\n", text)
    text = re.sub(r"(?is)<br\s*/?>", "\n", text)
    text = re.sub(r"(?is)</(?:p|div|h[1-6]|ul|ol)>", "\n\n", text)
    text = re.sub(r"(?is)<[^>]+>", "", text)
    text = sanitize_text(text)

    paragraphs = []
    bullets = []
    for chunk in re.split(r"\n+", text):
        line = chunk.strip()
        if not line:
            continue
        if line.startswith("•"):
            clean_b = line.lstrip("•").strip()
            if clean_b:
                paragraphs.append(f"• {clean_b}")
                bullets.append(clean_b)
        else:
            paragraphs.append(line)

    takeaways = []
    for b in bullets[:3]:
        # Take concise first sentence/clause for takeaway chips.
        short = re.split(r"(?<=[.!?])\s+", b)[0]
        if len(short) > 140:
            short = short[:137].rstrip(" ,;:") + "…"
        takeaways.append(short)
    if not takeaways and paragraphs:
        for p in paragraphs[:2]:
            short = re.split(r"(?<=[.!?])\s+", p)[0]
            if len(short) > 140:
                short = short[:137].rstrip(" ,;:") + "…"
            takeaways.append(short)

    return paragraphs, takeaways


def clamp_rating(v, default=3) -> int:
    try:
        return max(1, min(5, int(v)))
    except (TypeError, ValueError):
        return default


def build_breed_fields(gb: dict) -> dict:
    """Map GoDog 12-trait breed record into PawCoach Breed fields."""
    size_num = clamp_rating(gb.get("size"), 3)
    energy = clamp_rating(gb.get("energyType"), 3)
    trainability = clamp_rating(gb.get("easyToTrain"), 3)
    easy_groom = clamp_rating(gb.get("easyToGroom"), 3)
    low_bark = clamp_rating(gb.get("lowBarking"), 3)
    low_shed = clamp_rating(gb.get("lowShedding"), 3)
    good_health = clamp_rating(gb.get("goodHealth"), 3)
    kid_friendly = clamp_rating(gb.get("kidFriendly"), 3)
    dog_friendly = clamp_rating(gb.get("dogFriendly"), 3)
    cold = clamp_rating(gb.get("toleratesCold"), 3)
    hot = clamp_rating(gb.get("toleratesHot"), 3)
    intel = clamp_rating(gb.get("intelligence"), 3)

    # PawCoach TraitBar shows "Grooming needs" (5 = high) and "Barking tendency" (5 = vocal).
    grooming_needs = 6 - easy_groom
    barking_tendency = 6 - low_bark

    # Build authentic temperament summary from measured traits.
    traits = []
    if energy >= 4:
        traits.append("Energetic")
    elif energy <= 2:
        traits.append("Calm")
    else:
        traits.append("Balanced energy")

    if intel >= 4:
        traits.append("Clever")
    if trainability >= 4:
        traits.append("Eager to learn")
    elif trainability <= 2:
        traits.append("Independent")
    if kid_friendly >= 4:
        traits.append("Kid-friendly")
    if dog_friendly >= 4:
        traits.append("Social with dogs")
    elif dog_friendly <= 2:
        traits.append("Selective with dogs")
    if barking_tendency >= 4:
        traits.append("Vocal")
    elif barking_tendency <= 2:
        traits.append("Quiet")
    temperament = ", ".join(traits[:5])

    # Build concise practical care notes from shedding, grooming, climate, health, social fit.
    care_parts = []
    if grooming_needs >= 4:
        care_parts.append("Needs frequent brushing and regular coat maintenance.")
    elif grooming_needs <= 2:
        care_parts.append("Low-maintenance coat — quick weekly brushing is usually enough.")
    else:
        care_parts.append("Moderate grooming needs with regular weekly brushing.")

    if low_shed <= 2:
        care_parts.append("Heavy shedder, especially during seasonal coat changes.")
    elif low_shed >= 4:
        care_parts.append("Light shedder.")

    if cold >= 4 and hot <= 2:
        care_parts.append("Handles cold weather well; avoid strenuous exercise in heat.")
    elif hot >= 4 and cold <= 2:
        care_parts.append("Handles warm weather well; needs a coat in cold climates.")
    elif cold <= 2 and hot <= 2:
        care_parts.append("Sensitive to temperature extremes — keep walks mild in peak heat or cold.")
    elif cold >= 4 and hot >= 4:
        care_parts.append("Adapts well across both cool and warm climates.")

    if energy >= 4:
        care_parts.append("Thrives on daily active walks plus structured mental games.")
    elif energy <= 2:
        care_parts.append("Happy with gentle daily walks and indoor enrichment.")

    if good_health <= 2:
        care_parts.append("Prioritise regular vet check-ups and weight management.")

    care_parts.append(
        f"Scores: intelligence {intel}/5 · kid-friendly {kid_friendly}/5 · "
        f"dog-friendly {dog_friendly}/5 · health resilience {good_health}/5."
    )

    # Link to an appropriate GoDog guided programme.
    if energy >= 4 and trainability >= 4:
        prog_id = "gd-prog-games"
    elif barking_tendency >= 4 or trainability <= 2:
        prog_id = "gd-prog-behavior"
    elif dog_friendly <= 2:
        prog_id = "gd-prog-socialization"
    else:
        prog_id = "gd-prog-basic"

    return {
        "size": SIZE_LABELS.get(size_num, "Medium"),
        "weight": SIZE_WEIGHT_HINT.get(size_num, ""),
        "lifespan": "",
        "temperament": temperament,
        "energy": energy,
        "trainability": trainability,
        "grooming": grooming_needs,
        "barking": barking_tendency,
        "care": " ".join(care_parts),
        "programmeId": prog_id,
    }


def enrich_breeds(core: dict, gd_breeds: list[dict]) -> dict:
    # Remove previously added gd-breed-* entries for idempotency.
    existing = [b for b in core["breeds"] if not b["id"].startswith("gd-breed-")]
    by_norm = {norm_name(b["name"]): b for b in existing}

    matched = 0
    added = 0
    for gb in sorted(gd_breeds, key=lambda x: x.get("name", {}).get("en", "")):
        en_name = sanitize_text(gb.get("name", {}).get("en", ""))
        if not en_name:
            continue
        key = norm_name(en_name)
        target_key = BREED_ALIASES.get(key, key)
        enriched_fields = build_breed_fields(gb)

        if target_key in by_norm:
            b = by_norm[target_key]
            b.update(enriched_fields)
            matched += 1
        else:
            new_breed = {
                "id": f"gd-breed-{slug(gb.get('_id') or en_name)}",
                "name": en_name,
                **enriched_fields,
            }
            existing.append(new_breed)
            by_norm[key] = new_breed
            added += 1

    # Put enriched breeds first (sorted alphabetically), followed by unenriched breeds.
    enriched_list = sorted(
        [b for b in existing if b.get("size")], key=lambda b: b["name"].lower()
    )
    rest_list = sorted(
        [b for b in existing if not b.get("size")], key=lambda b: b["name"].lower()
    )
    core["breeds"] = enriched_list + rest_list
    return {"matched": matched, "added": added, "total_enriched": len(enriched_list), "total": len(core["breeds"])}


def add_godog_courses(core: dict, gd_sections: list[dict], gd_lessons: list[dict]) -> dict:
    # Remove any prior gd-prog-* / gd-lesson-* entries for idempotency.
    core["programmes"] = [p for p in core["programmes"] if not p["id"].startswith("gd-prog-")]
    core["lessons"] = [l for l in core["lessons"] if not l["id"].startswith("gd-lesson-")]

    # Group lessons by section_id.
    lessons_by_section: dict[str, list[dict]] = {}
    for raw in gd_lessons:
        lid = raw.get("id", "").strip()
        if not lid or lid in SKIP_LESSONS:
            continue
        sec_id = raw.get("section_id", "").strip()
        if sec_id not in SECTION_META:
            continue
        lessons_by_section.setdefault(sec_id, []).append(raw)

    new_programmes = []
    new_lessons = []
    total_steps = 0

    for sec in sorted(gd_sections, key=lambda s: s.get("order", 9999)):
        sec_id = sec.get("id", "").strip()
        if sec_id not in SECTION_META:
            continue
        sec_lessons = sorted(
            lessons_by_section.get(sec_id, []),
            key=lambda l: (l.get("order", 9999), l.get("id", "")),
        )
        if not sec_lessons:
            continue

        category, level, colour_hex, default_premium = SECTION_META[sec_id]
        prog_id = f"gd-prog-{slug(sec_id)}"
        sec_title = sanitize_text(sec.get("name", {}).get("en", sec_id.title()))
        lesson_ids = []
        outcomes = []

        for idx, raw_l in enumerate(sec_lessons, start=1):
            raw_id = raw_l["id"].strip()
            lesson_id = f"gd-lesson-{raw_id}"
            title = sanitize_text(raw_l.get("name", {}).get("en", raw_id))
            desc = sanitize_text(raw_l.get("lessonDescription", {}).get("en", ""))
            reps_num = raw_l.get("repetitionsCount") or 25
            reps_str = f"{reps_num} reps"
            raw_tips = [
                sanitize_text(t.get("en", ""))
                for t in (raw_l.get("tips") or [])
                if isinstance(t, dict) and sanitize_text(t.get("en", ""))
            ]
            if desc:
                raw_tips = [desc] + raw_tips

            steps = []
            for s in sorted(raw_l.get("steps") or [], key=lambda x: x.get("order", 0)):
                instr = sanitize_text(s.get("stepDescription", {}).get("en", ""))
                if not instr:
                    continue
                order_n = s.get("order") or (len(steps) + 1)
                steps.append({
                    "title": f"Step {order_n}",
                    "instruction": instr,
                    "reps": reps_str if order_n == 1 else "",
                    "tip": raw_tips[1] if (order_n == 1 and len(raw_tips) > 1) else "",
                })
            total_steps += len(steps)

            # Estimate minutes cleanly from step count + reps.
            minutes = max(3, min(12, len(steps) + 2))
            pts = raw_l.get("activityPoints") or 0
            points = max(20, pts * 10) if pts > 0 else 20
            is_free = bool(raw_l.get("isFree", True)) and not default_premium

            new_lessons.append({
                "id": lesson_id,
                "programmeId": prog_id,
                "title": title,
                "category": category,
                "day": idx,
                "minutes": minutes,
                "points": points,
                "premium": not is_free,
                "steps": steps,
                "tips": raw_tips,
            })
            lesson_ids.append(lesson_id)
            if len(outcomes) < 5:
                outcomes.append(title)

        prog_desc = (
            f"Video-guided course ({len(lesson_ids)} lessons) — "
            f"step-by-step practice offline, optional HD video pack via CDN."
        )
        new_programmes.append({
            "id": prog_id,
            "title": f"{sec_title} Course",
            "category": category,
            "level": level,
            "days": len(lesson_ids),
            "description": prog_desc,
            "colour": colour_hex,
            "premium": default_premium,
            "lessonIds": lesson_ids,
            "outcomes": outcomes,
        })

    # Place GoDog guided video courses at the front so users immediately see rich, video-backed courses.
    core["programmes"] = new_programmes + core["programmes"]
    core["lessons"] = new_lessons + core["lessons"]
    return {
        "programmes": len(new_programmes),
        "lessons": len(new_lessons),
        "steps": total_steps,
    }


def add_health_articles_and_recategorize(
    core: dict,
    gd_sections: list[dict],
    gd_health_topics: list[dict],
    gd_health_articles: list[dict],
) -> dict:
    # Remove prior gd-health-* articles for idempotency.
    core["articles"] = [a for a in core["articles"] if not a["id"].startswith("gd-health-")]

    # Map GoDog theory article indices (0..30) to their real section category.
    article_cat_by_idx = {}
    for sec in gd_sections:
        sec_name = sanitize_text(sec.get("name", {}).get("en", ""))
        for aid in sec.get("articlesIds") or []:
            article_cat_by_idx[int(aid)] = sec_name

    recategorized = 0
    for a in core["articles"]:
        m = re.fullmatch(r"gd-article-(\d+)", a.get("id", ""))
        if m:
            idx = int(m.group(1))
            if idx in article_cat_by_idx:
                a["category"] = article_cat_by_idx[idx]
                recategorized += 1

    topic_map = {t["_id"]: t for t in gd_health_topics}
    topic_label_map = {
        "vaccination": "Health · Vaccination",
        "ticks": "Health · Ticks & Fleas",
        "worms": "Health · Deworming",
    }

    health_entries = []
    # Sort by topic order then article order.
    def sort_key(art):
        topic = topic_map.get(art.get("_topicId", ""), {})
        return (topic.get("order", 999), art.get("order", 999))

    for art in sorted(gd_health_articles, key=sort_key):
        aid = art["_id"]
        topic = topic_map.get(art.get("_topicId", ""), {})
        ttype = topic.get("type", "health")
        category = topic_label_map.get(ttype, "Health")
        title = sanitize_text(art.get("name", {}).get("en", ""))
        raw_html = (art.get("descriptionHTML") or {}).get("en", "")
        raw_plain = (art.get("description") or {}).get("en", "")
        body, takeaways = html_to_paragraphs(raw_html, raw_plain)
        words = sum(len(p.split()) for p in body)
        minutes = max(2, min(10, round(words / 180) or 2))

        health_entries.append({
            "id": f"gd-health-{aid}",
            "title": title,
            "category": category,
            "minutes": minutes,
            "premium": False,  # Health essentials free for every dog owner.
            "takeaways": takeaways,
            "body": body,
        })

    # Place health articles first so Care tab & Health search find them right away.
    core["articles"] = health_entries + core["articles"]
    return {"health_articles": len(health_entries), "recategorized_theory": recategorized}


def validate_schema(core: dict):
    for key, expected_fields in SCHEMA.items():
        if key not in core:
            raise ValueError(f"Missing top-level key: {key}")
        if expected_fields is None:
            continue
        val = core[key]
        if isinstance(val, dict):
            if set(val.keys()) != expected_fields:
                raise ValueError(f"Key mismatch in {key}: {set(val.keys())} vs {expected_fields}")
        elif isinstance(val, list):
            for i, item in enumerate(val):
                if set(item.keys()) != expected_fields:
                    raise ValueError(
                        f"Key mismatch in {key}[{i}] ({item.get('id', '')}): "
                        f"{set(item.keys())} vs {expected_fields}"
                    )
                if key == "lessons":
                    for j, st in enumerate(item["steps"]):
                        if set(st.keys()) != STEP_KEYS:
                            raise ValueError(f"Step key mismatch in {item['id']}[{j}]")


def main():
    ap = argparse.ArgumentParser(description="Enrich PawCoach core-pack.json with GoDog text data")
    ap.add_argument("--godog-data", default=DEFAULT_GODOG_DATA)
    ap.add_argument("--core", default=DEFAULT_CORE)
    args = ap.parse_args()

    before_bytes = os.path.getsize(args.core)
    with open(args.core, encoding="utf-8") as f:
        core = json.load(f)

    def load_gd(name):
        p = os.path.join(args.godog_data, name)
        with open(p, encoding="utf-8") as f:
            return json.load(f)

    gd_breeds = load_gd("breeds.json")
    gd_sections = load_gd("sections.json")
    gd_lessons = load_gd("lessons.json")
    gd_health = load_gd("health.json")
    gd_health_articles = load_gd("health-articles.json")

    breed_stats = enrich_breeds(core, gd_breeds)
    course_stats = add_godog_courses(core, gd_sections, gd_lessons)
    article_stats = add_health_articles_and_recategorize(
        core, gd_sections, gd_health, gd_health_articles
    )

    core["meta"] = {
        "version": "2.1.0-godog1",
        "note": (
            "PawCoach core pack: Woofz EN catalogue + GoDog guided video courses "
            "(9 courses, 40 lessons), 20 GoDog Health Diary articles, 31 GoDog "
            "theory articles, and 230 breeds enriched with real 12-trait ratings. "
            "Lesson videos and illustrations live in on-demand Cloudflare R2 CDN packs."
        ),
    }

    validate_schema(core)

    with open(args.core, "w", encoding="utf-8") as f:
        json.dump(core, f, ensure_ascii=False, separators=(",", ":"))

    after_bytes = os.path.getsize(args.core)
    delta_kb = (after_bytes - before_bytes) / 1024.0
    print(f"Enriched {args.core}")
    print(f"  Size: {before_bytes/1024:.1f} KB -> {after_bytes/1024:.1f} KB ({delta_kb:+.1f} KB)")
    print(f"  Breeds: {breed_stats}")
    print(f"  GoDog courses: {course_stats}")
    print(f"  Articles: {article_stats}")
    print(
        f"  Totals: programmes={len(core['programmes'])}, lessons={len(core['lessons'])}, "
        f"articles={len(core['articles'])}, breeds={len(core['breeds'])}"
    )


if __name__ == "__main__":
    main()
