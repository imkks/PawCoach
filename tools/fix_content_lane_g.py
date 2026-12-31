#!/usr/bin/env python3
"""Lane G — GoDog faithful source text fixes for core-pack.json (idempotent).

Krish: "take the decompiled apk and copy its content". This script only
touches gd-* description-type fields where real GoDog source text exists:

1. gd-article-0..30 (31 bundled theory articles): body paragraphs are
   re-extracted from the decompiled article classes in source *display*
   order. The original converter (tools/convert_content.py) took R.string
   refs in first-occurrence order, which pulls each chapter heading into
   the chapter-nav cluster at the front of the article (headings appear
   consecutively, then the sections follow headless), and its clean_text()
   stripped a leading '#' from 10 numbered headings ("#1: Type of food"
   became "1: Type of food"). Here nav-chip refs are excluded (the heading
   is kept at its in-body occurrence), table/bullet switch lambdas keep
   only the case that actually executes for that call (case k for the k-th
   lambda, `default:` = last case), and '#' is restored. Paragraph count
   and text set are asserted unchanged (modulo the '#' restoration), so
   this is a re-ordering to source order, never new copy.
   Sole special case: gd-article-17's last chapter heading
   "Important note!" exists only as a nav label (its section is an
   attention box with no repeated heading), so it is kept and placed
   before the final paragraph (the note text), matching chapter order.
   The "Designed by experts" byline string is not body copy and stays out,
   as in the converter.

2. gd-prog-* outcomes: completed to ALL lesson titles in source lesson
   order. The converter truncated outcomes to the first 5 lesson titles,
   silently dropping e.g. Paw / Stop Barking / Tug from the list an owner
   reads as "what your dog will learn". GoDog sections have no outcomes
   field (Section entity: id/sku/product_id/order/name/articlesIds only),
   so lesson names are the only source text available for this field.

Deliberately NOT touched (see FAITHFUL-GODOG.md):
- gd-prog-* description: GoDog Section has no description field anywhere
  (decompiled entity, strings.xml, server-export shape in
  enrich_from_godog.py). The pack text ("Video-guided course (N lessons)
  — step-by-step practice offline, optional HD video pack via CDN.") is
  converter-invented, marked ADDED, and left for Lane D's owner subtitles
  (data/CourseGuide.kt) which override it in the UI. No fake source text
  is substituted.
- gd-lesson-* steps/tips, gd-health-* body/takeaways, breeds: audited in
  the report; their source is the server export, which is not in this
  repo, so there is no on-disk source text to restore from.

Concurrency: Lane E may edit core-pack.json (Woofz fields) at the same
time. This script only modifies gd-article-* body and gd-prog-* outcomes,
re-reads the file immediately before writing, writes atomically
(temp file + os.replace), and if the file changed under it, re-reads and
re-applies (up to 3 attempts).

Usage:
  python3 tools/fix_content_lane_g.py [--core PATH] [--godog DIR] [--check]
  --check: report what would change, write nothing.
Defaults: core = app/src/main/assets/core-pack.json relative to repo root;
godog = ~/workspace/apk-decompile/godog-1.4.18 (decompiled 1.4.18).
"""
import argparse
import hashlib
import json
import os
import re
import sys
import tempfile
import xml.etree.ElementTree as ET

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
REPO_ROOT = os.path.dirname(SCRIPT_DIR)
DEFAULT_CORE = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "core-pack.json")
DEFAULT_GODOG = os.path.expanduser("~/workspace/apk-decompile/godog-1.4.18")


def clean(s):
    """Android string rendering only: unescape \\' \\" \\n, collapse spaces.

    Unlike convert_content.clean_text this does NOT strip leading '#'
    (numbered headings like "#1: Type of food" are source text), markdown
    or HTML (none occur in the 621 article strings; verified Lane G).
    """
    s = s.replace("\\'", "'").replace('\\"', '"').replace("\\n", "\n")
    s = re.sub(r"[ \t]+", " ", s)
    s = re.sub(r"\n{3,}", "\n\n", s)
    return s.strip()


def load_strings(godog_dir):
    path = os.path.join(godog_dir, "decompiled", "jadx", "resources",
                        "res", "values", "strings.xml")
    strings = {}
    for el in ET.parse(path).getroot().iter("string"):
        if el.get("name"):
            strings[el.get("name")] = "".join(el.itertext())
    return strings


def faithful_body_refs(src):
    """R.string refs of one article class in source display order.

    Excludes: chapter-nav chip refs (variable fed into new C1625u40(...);
    the heading itself is kept at its in-body occurrence) and the
    designed_by_experts byline. Table/bullet builder lambdas contain a
    switch whose cases are duplicated in every lambda; the k-th lambda
    executes case k (`default:` is the last case), so other cases' refs
    are dropped. Remaining refs keep textual (builder-call) order,
    de-duplicated by ref name.
    """
    var_ref = {}
    for m in re.finditer(r"String (\w+) = [^;]*?getString\(R\.string\.([A-Za-z0-9_]+)\)", src):
        var_ref.setdefault(m.group(1), []).append((m.start(), m.group(2)))
    nav_assign_positions = set()
    for m in re.finditer(r"new C1625u40\([^,]+,\s*(\w+)\)", src):
        cands = [(pos, ref) for pos, ref in var_ref.get(m.group(1), []) if pos < m.start()]
        if cands:
            nav_assign_positions.add(max(cands)[0])

    switches = []
    for m in re.finditer(r"switch\s*\([^)]*\)\s*\{", src):
        depth, i = 0, m.end() - 1
        while i < len(src):
            if src[i] == "{":
                depth += 1
            elif src[i] == "}":
                depth -= 1
                if depth == 0:
                    break
            i += 1
        switches.append((m.start(), i))

    def case_of(pos):
        for si, (s, e) in enumerate(switches):
            if s < pos < e:
                raw = [(cm.group(1), cm.start())
                       for cm in re.finditer(r"(?:case (\d+)|default):", src[s:e])]
                mx = max([int(n) for n, _ in raw if n is not None], default=-1)
                cur = None
                for n, off in raw:
                    if s + off < pos:
                        cur = int(n) if n is not None else mx + 1
                return si, cur
        return None

    assign_pos_by_refpos = {}
    for m in re.finditer(r"String (\w+) = [^;]*?getString\(R\.string\.([A-Za-z0-9_]+)\)", src):
        rp = src.find("R.string." + m.group(2), m.start(), m.end())
        assign_pos_by_refpos[rp] = m.start()

    out, seen = [], set()
    for m in re.finditer(r"R\.string\.([A-Za-z0-9_]+)", src):
        ref, pos = m.group(1), m.start()
        if ref == "designed_by_experts":
            continue
        if assign_pos_by_refpos.get(pos) in nav_assign_positions:
            continue
        c = case_of(pos)
        if c is not None:
            si, case = c
            if case is None or case != si:
                continue
        if ref in seen:
            continue
        seen.add(ref)
        out.append((pos, ref))
    out.sort()
    return [r for _, r in out]


def extract_theory_bodies(godog_dir, pack_articles):
    """Return {article_id: [paragraphs]} re-extracted from decompiled APK."""
    strings = load_strings(godog_dir)
    defpkg = os.path.join(godog_dir, "jadx-by-dex", "classes2", "sources", "defpackage")
    registry = open(os.path.join(defpkg, "AbstractC0404f40.java"), encoding="utf-8").read()
    pairs = re.findall(r"new Pair\((\d+)L,\s*([A-Za-z0-9_]+)\.a\)", registry)
    if len(pairs) != 31:
        raise ValueError(f"expected 31 theory articles in registry, found {len(pairs)}")
    bodies = {}
    for art_id, factory in sorted(pairs, key=lambda p: int(p[0])):
        fsrc = open(os.path.join(defpkg, factory + ".java"), encoding="utf-8").read()
        cls = re.search(r"return new ([A-Za-z0-9_]+)\(p0, p1\)", fsrc).group(1)
        src = open(os.path.join(defpkg, cls + ".java"), encoding="utf-8").read()
        title = pack_articles[f"gd-article-{art_id}"]["title"]
        body = [clean(strings[r]) for r in faithful_body_refs(src)
                if r in strings and clean(strings[r]) != title]
        if art_id == "17" and "Important note!" not in body:
            # Nav-only chapter heading; its section (note text) is the
            # final paragraph. Keep the source string, in chapter order.
            body.insert(len(body) - 1, clean(strings["dangerous_foods_for_dogs_note_title"]))
        bodies[f"gd-article-{art_id}"] = body
    return bodies


def apply_fixes(core, theory_bodies):
    """Mutate core in place; return stats dict. Only gd-* fields touched."""
    stats = {"theory_reordered": 0, "theory_unchanged": 0, "hash_restored": 0,
             "outcomes_completed": 0, "outcomes_titles_added": 0}
    for a in core["articles"]:
        if a["id"] in theory_bodies:
            new_body = theory_bodies[a["id"]]
            old_body = a["body"]
            if len(new_body) != len(old_body):
                raise ValueError(f"{a['id']}: paragraph count {len(old_body)} -> "
                                 f"{len(new_body)}; refusing to change content volume")
            # Same text set, modulo '#' the old converter stripped.
            if sorted(x.lstrip("#") for x in new_body) != sorted(old_body) and \
               sorted(new_body) != sorted(old_body):
                raise ValueError(f"{a['id']}: re-extracted text set differs from pack; "
                                 "refusing to overwrite")
            stats["hash_restored"] += sum(
                1 for x in new_body if x.startswith("#") and x not in old_body)
            if new_body != old_body:
                a["body"] = new_body
                stats["theory_reordered"] += 1
            else:
                stats["theory_unchanged"] += 1
    lessons = {l["id"]: l for l in core["lessons"]}
    for p in core["programmes"]:
        if p["id"].startswith("gd-prog-"):
            full = [lessons[lid]["title"] for lid in p["lessonIds"]]
            if p["outcomes"] != full:
                stats["outcomes_titles_added"] += len(full) - len(p["outcomes"])
                p["outcomes"] = full
                stats["outcomes_completed"] += 1
    return stats


def counts(core):
    return {
        "programmes": len(core["programmes"]),
        "lessons": len(core["lessons"]),
        "articles": len(core["articles"]),
        "breeds": len(core["breeds"]),
        "solvers": len(core["solvers"]),
        "gd_programmes": sum(1 for p in core["programmes"] if p["id"].startswith("gd-prog-")),
        "gd_lessons": sum(1 for l in core["lessons"] if l["id"].startswith("gd-lesson-")),
        "gd_health": sum(1 for a in core["articles"] if a["id"].startswith("gd-health-")),
        "gd_theory": sum(1 for a in core["articles"] if re.fullmatch(r"gd-article-\d+", a["id"])),
        "enriched_breeds": sum(1 for b in core["breeds"] if "Scores:" in b.get("care", "")),
        "puppy_title": next((p["title"] for p in core["programmes"]
                             if p["id"] == "gd-prog-puppy"), None),
    }


def main():
    ap = argparse.ArgumentParser(description="Lane G GoDog faithful-text fixes")
    ap.add_argument("--core", default=DEFAULT_CORE)
    ap.add_argument("--godog", default=DEFAULT_GODOG)
    ap.add_argument("--check", action="store_true", help="report only, write nothing")
    args = ap.parse_args()

    for attempt in range(1, 4):
        with open(args.core, "rb") as f:
            raw_before = f.read()
        digest_before = hashlib.sha256(raw_before).hexdigest()
        core = json.loads(raw_before.decode("utf-8"))
        before = counts(core)
        pack_articles = {a["id"]: a for a in core["articles"]}
        theory_bodies = extract_theory_bodies(args.godog, pack_articles)
        stats = apply_fixes(core, theory_bodies)
        after = counts(core)
        if before != after:
            raise ValueError(f"counts changed {before} -> {after}; refusing to write")
        print(f"counts (unchanged): {after}")
        print(f"theory bodies reordered to source display order: {stats['theory_reordered']}"
              f" (already in order: {stats['theory_unchanged']});"
              f" '#' headings restored: {stats['hash_restored']}")
        print(f"gd outcomes completed to all lesson titles: {stats['outcomes_completed']}"
              f" programmes (+{stats['outcomes_titles_added']} titles)")
        if args.check:
            print("--check: nothing written")
            return
        if stats["theory_reordered"] == 0 and stats["outcomes_completed"] == 0:
            print("already faithful; nothing to write (idempotent no-op)")
            return
        # Re-read right before writing: if Lane E (or anyone) changed the
        # file while we worked, start over on the fresh copy.
        with open(args.core, "rb") as f:
            if hashlib.sha256(f.read()).hexdigest() != digest_before:
                print(f"core-pack.json changed under us (attempt {attempt}); re-reading")
                continue
        payload = json.dumps(core, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        fd, tmp = tempfile.mkstemp(dir=os.path.dirname(os.path.abspath(args.core)),
                                   prefix=".core-pack-lane-g-", suffix=".tmp")
        try:
            with os.fdopen(fd, "wb") as f:
                f.write(payload)
            # Final guard immediately before the atomic replace.
            with open(args.core, "rb") as f:
                if hashlib.sha256(f.read()).hexdigest() != digest_before:
                    os.unlink(tmp)
                    print(f"core-pack.json changed under us (attempt {attempt}); re-reading")
                    continue
            os.replace(tmp, args.core)
        except BaseException:
            if os.path.exists(tmp):
                os.unlink(tmp)
            raise
        # Verify what landed parses and counts hold.
        with open(args.core, encoding="utf-8") as f:
            landed = json.load(f)
        assert counts(landed) == before, "landed counts differ"
        print(f"wrote {args.core} ({len(raw_before)} -> {len(payload)} bytes), verified")
        return
    print("ERROR: core-pack.json kept changing; not written", file=sys.stderr)
    sys.exit(1)


if __name__ == "__main__":
    main()
