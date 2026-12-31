#!/usr/bin/env python3
"""Lane E: faithful Woofz content copy for core-pack.json (idempotent).

Compares the pack's Woofz-derived items (wz-*) against the bundled Woofz
3.21.0 EN snapshot in the decompiled APK
(flutter_assets/asset/content/*/config/en.json) and, where the converter
invented text but source text exists, replaces it with source text verbatim
(light clean_text only: markdown/HTML markers stripped, as convert_content.py
did). Where the source has no description, the description is composed only
from source facts (lesson titles verbatim, counts, level, exam/command
titles) -- still added text, listed as such in FAITHFUL-WOOFZ.md.

Additive metadata fields (sourceOrder, sourceType, sourceCategories,
sourceParentId, ...) preserve source ordering/grouping in the data. Gson
ignores unknown fields (data/Content.kt uses a default Gson), and
ContentLoader.sanitize() copies only known fields, so these are inert at
runtime today and available to a future model update.

Never touches: gd-* items, solvers (Lane C), puppySchedule/remindersSeed,
meta, premium flags, ids, lessonIds membership. The PLACEHOLDER marker is
deliberately kept in video/parent lesson steps and unenriched breed care:
PlanV2.placeholderRatio() and Train.kt's breed filter key off it.

Usage: python3 tools/fix_content_lane_e.py [--woofz DIR] [--pack PATH]
Default snapshot path resolves to ~/workspace/apk-decompile/woofz-3.21.0/...
relative to this script; pass --woofz if the snapshot lives elsewhere.
Prints a JSON summary of every change class (used for FAITHFUL-WOOFZ.md).
"""
import argparse
import copy
import json
import os
import pathlib
import re
import sys
from collections import Counter, defaultdict

ROOT = pathlib.Path(__file__).resolve().parent.parent          # app/
DEFAULT_PACK = ROOT / "app/src/main/assets/core-pack.json"
DEFAULT_WOOFZ = (ROOT / "../../../apk-decompile/woofz-3.21.0/jadx/resources"
                 "/woofz.dog.training.app.apk/assets/flutter_assets/asset/content")

# Source summaries that exist but are not descriptions of the programme:
# "Potty Training Made Easy" summary is a stray list item; "Bye-Bye,
# Attention Barking" summary just repeats the title. Both are preserved in
# the additive sourceSummary field; the visible description is composed
# from lesson titles instead.
UNUSABLE_SUMMARY = {"6. Using a retractable leash for walking"}


def clean(s):
    """Same light cleanup as convert_content.clean_text."""
    if not s:
        return ""
    s = str(s).replace("\\'", "'").replace('\\"', '"').replace("\\n", "\n")
    s = re.sub(r"!\[[^\]]*\]\([^)]*\)", "", s)
    s = re.sub(r"\[([^\]]+)\]\([^)]*\)", r"\1", s)
    s = re.sub(r"<[^>]+>", "", s)
    s = s.replace("**", "").replace("__", "")
    s = re.sub(r"(?m)^#{1,6}\s*", "", s)
    s = re.sub(r"[ \t]+", " ", s)
    s = re.sub(r"\n{3,}", "\n\n", s)
    return s.strip()


def one_line(s):
    return re.sub(r"\s+", " ", clean(s)).strip()


def load(base, entity, key):
    with open(os.path.join(base, entity, "config", "en.json"),
              encoding="utf-8") as f:
        return json.load(f)[key]


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--woofz", default=str(DEFAULT_WOOFZ))
    ap.add_argument("--pack", default=str(DEFAULT_PACK))
    args = ap.parse_args()
    base = os.path.normpath(args.woofz)
    if not os.path.isdir(base):
        print(f"Woofz snapshot not found: {base}\n"
              "Pass --woofz <.../flutter_assets/asset/content>", file=sys.stderr)
        return 1

    src_prog = load(base, "program", "trainings")
    src_plan = load(base, "plan_step", "plan_steps")
    src_lesson = load(base, "lesson", "lessons")
    src_screens = load(base, "content_page", "screens")
    src_cmd = load(base, "command", "tricks")
    src_exam = load(base, "exam", "exams")
    src_question = load(base, "question", "questions")
    src_breed = load(base, "dog_breed", "breeds")
    src_cert = load(base, "certificate", "certificates")
    src_cat = load(base, "explore_category", "categories")
    src_expert = load(base, "expert", "experts")
    src_insight = load(base, "daily_insight", "insights")
    src_game = load(base, "game", "games")
    src_groom = load(base, "grooming", "grooming")
    src_relax = load(base, "relaxation_technique", "techniques")

    pack_path = pathlib.Path(args.pack)
    pack = json.loads(pack_path.read_text(encoding="utf-8"))
    before = copy.deepcopy(pack)
    stats = Counter()
    examples = defaultdict(list)

    def note(kind, example):
        stats[kind] += 1
        if len(examples[kind]) < 4:
            examples[kind].append(example)

    prog_by_id = {p["id"]: p for p in src_prog}
    plan_by_id = {p["id"]: p for p in src_plan}
    lesson_by_id = {l["id"]: l for l in src_lesson}
    cmd_by_id = {c["id"]: c for c in src_cmd}
    exam_by_id = {e["id"]: e for e in src_exam}
    cert_by_id = {c["id"]: c for c in src_cert}
    expert_by_id = {e["id"]: e for e in src_expert}
    children = defaultdict(list)
    for l in src_lesson:
        if l.get("parent_id"):
            children[l["parent_id"]].append(l)
    for v in children.values():
        v.sort(key=lambda x: x.get("order", 0))

    # Explore-category memberships: (entity_type, entity_id) ->
    # [(category title, section title)] in source category order.
    membership = defaultdict(list)
    for cat in sorted(src_cat, key=lambda c: c.get("order", 0)):
        for section in cat.get("sections", []):
            for item in section.get("items", []):
                membership[(item["entity_type"], item["entity_id"])].append(
                    (one_line(cat.get("title", "")),
                     one_line(section.get("title", ""))))

    pack_lesson = {l["id"]: l for l in pack["lessons"]}

    def lesson_titles(p):
        return [one_line(pack_lesson[lid]["title"])
                for lid in p["lessonIds"] if lid in pack_lesson]

    def composed_description(p, prefix=""):
        titles = lesson_titles(p)
        n = len(titles)
        head = f"{prefix}{n} lesson{'s' if n != 1 else ''}"
        if not titles:
            return head + "."
        shown = ", ".join(titles[:3])
        return f"{head}: {shown}{'...' if n > 3 else '.'}"

    # ---------------------------------------------------------- programmes
    for p in pack["programmes"]:
        pid = p["id"]
        if pid.startswith("wz-prog-") and pid[8:] in prog_by_id:
            s = prog_by_id[pid[8:]]
            old_desc, old_out = p["description"], list(p["outcomes"])
            p["title"] = one_line(s["title"])
            summary = clean(s.get("summary", ""))
            if summary:
                p["sourceSummary"] = summary
            if summary and summary not in UNUSABLE_SUMMARY \
                    and one_line(summary) != p["title"]:
                p["description"] = summary
                if old_desc != summary:
                    note("prog_description_from_summary", p["title"])
            else:
                p["description"] = composed_description(p)
                if re.fullmatch(r"\d+ lessons", old_desc or ""):
                    note("prog_description_N_lessons_replaced",
                         f"{p['title']}: {old_desc!r} -> {p['description']!r}")
                elif old_desc != p["description"]:
                    note("prog_description_unusable_summary_replaced",
                         f"{p['title']}: {old_desc!r} -> {p['description']!r}")
            outcomes = []
            cert = cert_by_id.get(s.get("certificate_id", ""))
            if cert:
                outcomes.append("Certificate: " + one_line(cert["title"]))
            if s.get("skills_amount"):
                n = s["skills_amount"]
                outcomes.append(f"{n} skill{'s' if n != 1 else ''}")
            if s.get("estimated_time"):
                outcomes.append(f"About {s['estimated_time']} minutes")
            names = [expert_by_id[e]["name"] for e in s.get("experts") or []
                     if e in expert_by_id]
            if names:
                outcomes.append("With " + " and ".join(names))
            p["outcomes"] = outcomes
            if outcomes != old_out:
                note("prog_outcomes_rebuilt", f"{p['title']}: {outcomes}")
            cats = membership.get(("program", s["id"]), [])
            p["sourceOrder"] = s.get("order")
            p["sourceType"] = s.get("type", "")
            p["sourceCategories"] = [c for c, _ in cats]
            p["sourceSections"] = [sec for _, sec in cats]
            # category: keep the converter's primary (first explore
            # category, or the source type label for the 4 programmes in
            # no explore category); all memberships preserved above.
        elif pid.startswith("wz-plan-") and pid[8:] in plan_by_id:
            s = plan_by_id[pid[8:]]
            old_desc = p["description"]
            p["title"] = one_line(s["title"])
            level = s.get("map_level")
            if s.get("command_id") and s["command_id"] in cmd_by_id:
                c = cmd_by_id[s["command_id"]]
                tip = clean(c.get("important_tip_subtitle", ""))
                if tip and one_line(tip).lower() != "treats":
                    p["description"] = tip.split("\n\n")[0]
                    note("plan_command_description_from_tip", p["title"])
                else:
                    rep = clean(c.get("repetition", ""))
                    p["description"] = (
                        f"Command practice: {one_line(c['title'])}."
                        + (f" {rep}." if rep else ""))
                    note("plan_command_description_composed",
                         f"{p['title']}: {p['description']!r}")
                outcomes = [f"Command: {one_line(c['title'])}"]
                if c.get("equipment"):
                    outcomes.append("Equipment: " + ", ".join(c["equipment"]))
                if c.get("repetition"):
                    outcomes.append(clean(c["repetition"]))
                p["outcomes"] = outcomes
                p["sourceCommandId"] = "wz-cmd-" + c["id"]
            else:
                p["description"] = composed_description(
                    p, prefix=f"Level {level} · " if level else "")
                if re.fullmatch(r"\d+ lessons", old_desc or ""):
                    note("plan_description_N_lessons_replaced",
                         f"{p['title']}: {old_desc!r} -> {p['description']!r}")
                outcomes = []
                exam = exam_by_id.get(s.get("exam_id", ""))
                if exam:
                    outcomes.append("Exam: " + one_line(exam["title"]))
                    p["sourceExamTitle"] = one_line(exam["title"])
                names = [expert_by_id[e]["name"]
                         for e in s.get("experts") or [] if e in expert_by_id]
                if names:
                    outcomes.append("With " + " and ".join(names))
                p["outcomes"] = outcomes
            if p["outcomes"]:
                note("plan_outcomes_added", f"{p['title']}: {p['outcomes']}")
            p["sourceOrder"] = s.get("order")
            p["sourceType"] = s.get("type", "")
            if level:
                p["sourceLevel"] = level
        elif pid == "wz-prog-orphan-training":
            orphans = [l for l in src_lesson
                       if l["entity_type"] == "training"
                       and l["entity_id"] not in prog_by_id]
            in_explore = [l for l in orphans
                          if ("program", l["entity_id"]) in membership]
            cats = Counter(membership[("program", l["entity_id"])][0][0]
                           for l in in_explore)
            top = ", ".join(c for c, _ in cats.most_common(3))
            p["description"] = (
                f"{len(p['lessonIds'])} more training lessons from the full "
                f"catalogue, grouped here while their programmes are "
                f"restored. {len(in_explore)} belong to catalogue "
                f"programmes listed under {top} and more.")
            p["sourceType"] = "orphan_collection"
            note("orphan_bucket_description_rewritten", p["description"])
        elif pid == "wz-prog-orphan-plan":
            p["description"] = (
                f"{len(p['lessonIds'])} personal-plan lessons from other "
                "plan levels and ages, grouped here while their plan "
                "steps are restored.")
            p["sourceType"] = "orphan_collection"
            note("orphan_bucket_description_rewritten", p["description"])

    # ------------------------------------------------------------- lessons
    for l in pack["lessons"]:
        if not l["id"].startswith("wz-lesson-"):
            continue
        rid = l["id"][10:]
        s = lesson_by_id.get(rid)
        if s is None:
            # Synthetic lesson built from screens whose lesson row is not
            # in the snapshot; step text is already source verbatim.
            l["sourceType"] = "screens_only"
            stats["lesson_synthetic_screens_only"] += 1
            if l["title"] == "Training lesson":
                stats["lesson_synthetic_generic_title_kept"] += 1
            continue
        l["title"] = one_line(s["title"]) if "\n" in (s["title"] or "") \
            else clean(s["title"])
        if s.get("estimated_time") and l["minutes"] != s["estimated_time"]:
            note("lesson_minutes_from_estimated_time",
                 f"{l['title']}: {l['minutes']} -> {s['estimated_time']}")
            l["minutes"] = s["estimated_time"]
        l["sourceOrder"] = s.get("order")
        l["sourceType"] = s.get("type", "")
        l["sourceParentId"] = s.get("entity_id", "")
        l["sourceParentType"] = s.get("entity_type", "")
        if s.get("parent_id"):
            l["sourceParentLessonId"] = "wz-lesson-" + s["parent_id"]
        # Orphan training lessons whose missing parent programme is listed
        # in explore categories: category is provable from source even
        # though the programme shell itself is absent.
        if s["entity_type"] == "training" and s["entity_id"] not in prog_by_id:
            cats = membership.get(("program", s["entity_id"]), [])
            if cats:
                l["sourceCategories"] = [c for c, _ in cats]
                if l["category"] != cats[0][0]:
                    note("orphan_lesson_category_from_explore",
                         f"{l['title']}: {l['category']} -> {cats[0][0]}")
                    l["category"] = cats[0][0]
        # Placeholder steps (video / parent lessons with no text screens):
        # keep the PLACEHOLDER marker PlanV2 keys off, add source facts.
        for step in l["steps"]:
            if "PLACEHOLDER" not in step["instruction"]:
                continue
            if s.get("type") == "parent" and children.get(rid):
                titles = [one_line(c["title"]) for c in children[rid]]
                step["instruction"] = (
                    "PLACEHOLDER — this lesson introduces: "
                    + "; ".join(titles) + ".")
                note("parent_lesson_placeholder_lists_children",
                     f"{l['title']}: {titles}")
            elif s.get("type") == "video":
                mins = s.get("estimated_time")
                step["instruction"] = (
                    "PLACEHOLDER — video lesson"
                    + (f" (about {mins} minutes)" if mins else "")
                    + "; the video ships in its CDN pack (see "
                      "packs-manifest.json).")
                stats["video_lesson_placeholder_source_facts"] += 1

    # ------------------------------------------------------------ commands
    for c in pack["commands"]:
        if not c["id"].startswith("wz-cmd-"):
            continue
        rid = c["id"][7:]
        s = cmd_by_id.get(rid)
        if s is None:
            c["sourceType"] = "screens_only"
            stats["command_synthetic_screens_only"] += 1
            cats = membership.get(("command", rid), [])
            if cats:
                c["sourceCategories"] = [x for x, _ in cats]
            continue
        c["name"] = one_line(s["title"])
        c["sourceOrder"] = s.get("order")
        c["sourceType"] = s.get("type", "")
        c["sourceComplexity"] = s.get("complexity")
        cats = membership.get(("command", rid), [])
        if cats:
            c["sourceCategories"] = [x for x, _ in cats]
        # Repetition / equipment were dropped by the converter; append
        # verbatim (labels added). Append-if-absent keeps this idempotent.
        additions = []
        if s.get("equipment"):
            line = "Equipment: " + ", ".join(s["equipment"])
            if line not in c["how"]:
                additions.append(line)
        if s.get("repetition"):
            rep = clean(s["repetition"])
            if rep not in c["how"]:
                additions.append(rep + ".")
        if additions:
            c["how"] = c["how"].rstrip() + "\n\n" + "\n".join(additions)
            note("command_how_equipment_repetition_appended",
                 f"{c['name']}: {additions}")

    # ------------------------------------------------------------ articles
    article_src = {}
    for rows, kind in [(src_game, "game"), (src_groom, "grooming"),
                       (src_relax, "relaxation_technique"),
                       (src_exam, "exam"), (src_cert, "certificate")]:
        for r in rows:
            article_src[r["id"]] = (kind, r)
    for a in pack["articles"]:
        if not a["id"].startswith("wz-"):
            continue
        rid = a["id"].split("-", 2)[-1]
        hit = article_src.get(rid)
        if not hit:
            a["sourceType"] = "screens_only"
            stats["article_screens_only"] += 1
            continue
        kind, s = hit
        a["sourceType"] = kind
        if s.get("order") is not None:
            a["sourceOrder"] = s["order"]
        src_title = one_line(s.get("title", ""))
        if src_title and a["title"] != src_title:
            note("article_title_from_source_entity",
                 f"{a['category']}: {a['title']!r} -> {src_title!r}")
            a["title"] = src_title

    # -------------------------------------------------------------- breeds
    breed_by_name = {one_line(b["name"]): b for b in src_breed}
    size_map = {"small_breed": "Small", "medium_breed": "Medium",
                "large_breed": "Large"}
    for b in pack["breeds"]:
        if not b["id"].startswith("wz-breed-"):
            continue
        s = breed_by_name.get(one_line(b["name"]))
        if not s:
            stats["breed_not_in_source"] += 1
            continue
        b["sourceOrder"] = s.get("order")
        b["sourcePopular"] = bool(s.get("is_popular"))
        if s.get("dog_size"):
            b["sourceSize"] = s["dog_size"]
            # Fill only empty size (enriched breeds keep their GoDog size).
            # Care PLACEHOLDER is left alone: Train.kt hides unenriched
            # breeds by it, and source has no care text to replace it with.
            if not b["size"] and s["dog_size"] in size_map:
                b["size"] = size_map[s["dog_size"]]
                note("breed_size_from_dog_size",
                     f"{b['name']}: {s['dog_size']} -> {b['size']}")

    # -------------------------------------------------------- exam questions
    # Pack order already follows source question order (converter sorted by
    # it); verify against source and stamp grouping metadata additively.
    # Match by (question text, options) occurrence, since texts repeat.
    src_sorted = sorted(src_question, key=lambda q: q.get("order", 0))
    assert len(src_sorted) == len(pack["examQuestions"]), \
        "exam question count differs from source"
    for pq, sq in zip(pack["examQuestions"], src_sorted):
        assert pq["q"] == clean(sq["title"]), \
            f"exam question order/text mismatch: {pq['q']!r}"
        pq["sourceOrder"] = sq.get("order")
        pq["sourceExamId"] = sq.get("entity_id", "")
        exam = exam_by_id.get(sq.get("entity_id", ""))
        if exam:
            pq["sourceExamTitle"] = one_line(exam["title"])
    stats["exam_questions_verified_verbatim"] = len(src_sorted)

    # -------------------------------------------------------------- insights
    exp_insights = [clean(i["insight_text"]) for i in
                    sorted(src_insight, key=lambda x: x["insight_id"])
                    if clean(i["insight_text"])]
    assert pack["insights"] == exp_insights, "insights differ from source"
    stats["insights_verified_verbatim"] = len(exp_insights)

    # ------------------------------------------------------------ invariants
    for key in before:
        if isinstance(before[key], list):
            assert len(pack[key]) == len(before[key]), f"count changed: {key}"
    assert pack["solvers"] == before["solvers"], "solvers must be untouched"
    assert len(pack["solvers"]) == 23
    assert all("PLACEHOLDER" not in json.dumps(s) for s in pack["solvers"])
    for key in ("programmes", "lessons", "articles", "breeds"):
        gd_before = [x for x in before[key] if x["id"].startswith("gd-")]
        gd_after = [x for x in pack[key] if x["id"].startswith("gd-")]
        assert gd_before == gd_after, f"gd items changed in {key}"
    assert pack["meta"] == before["meta"]
    assert pack["puppySchedule"] == before["puppySchedule"]
    assert pack["remindersSeed"] == before["remindersSeed"]
    enriched = sum("Scores:" in b["care"] for b in pack["breeds"])
    assert enriched == 229, f"enriched breeds {enriched} != 229"
    assert any(p["title"] == "Puppy Course" for p in pack["programmes"])
    # lessonIds membership / programmeId wiring unchanged
    assert [p["lessonIds"] for p in pack["programmes"]] == \
           [p["lessonIds"] for p in before["programmes"]]
    assert [l["programmeId"] for l in pack["lessons"]] == \
           [l["programmeId"] for l in before["lessons"]]

    pack_path.write_text(
        json.dumps(pack, ensure_ascii=False, separators=(",", ":")),
        encoding="utf-8")
    json.loads(pack_path.read_text(encoding="utf-8"))  # re-parse proof

    print(json.dumps({
        "counts": {k: len(v) for k, v in pack.items()
                   if isinstance(v, list)},
        "stats": dict(sorted(stats.items())),
        "examples": {k: v for k, v in sorted(examples.items())},
    }, ensure_ascii=False, indent=1))
    return 0


if __name__ == "__main__":
    sys.exit(main())
