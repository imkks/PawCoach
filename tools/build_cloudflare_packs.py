#!/usr/bin/env python3
"""
Build Cloudflare R2 CDN media packs from dogresources/server-resources/data/media/
and update app/src/main/assets/packs-manifest.json with real sizes + SHA-256 checksums.

Why this exists:
  - Keeps the Android APK tiny (no videos or large PNGs bundled in the app).
  - Skips iOS-only Apple SceneKit .7z 3D models (saves ~170 MB).
  - Skips RU videos by default (saves ~151 MB; pass --include-ru to build them).
  - Converts .heic (not supported on Android 8 / API 26) and .png illustrations
    to compact WebP (~75-85% smaller!).
  - Outputs immutable versioned zips at:
      cloudflare-packs/packs/<packId>/<version>.zip
      cloudflare-packs/packs/packs-manifest.json
    matching PawCoach's PackManifestEntry.downloadUrl() convention 1:1.

Usage:
  python3 tools/build_cloudflare_packs.py [--cdn-base https://pub-xxx.r2.dev/packs/]
                                          [--out cloudflare-packs/packs]
                                          [--include-ru]
"""
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import tempfile
import unicodedata
import zipfile

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
REPO_ROOT = os.path.dirname(SCRIPT_DIR)
DEFAULT_GODOG_ROOT = os.path.join(REPO_ROOT, "dogresources", "server-resources", "data")
DEFAULT_OUT = os.path.join(REPO_ROOT, "cloudflare-packs", "packs")
DEFAULT_MANIFEST = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "packs-manifest.json")

PACK_VERSION = "1.0.0"
CONTENT_VERSION = "2.1.0-godog1"
SKIP_LESSONS = {"lesson_paw", "lesson_toilet"}

SECTION_INFO = {
    "essential": ("Essential Course Videos", "free", "P0"),
    "basic": ("Basic Obedience Course Videos", "free", "P0"),
    "puppy": ("Puppy Course Videos", "free", "P0"),
    "behavior": ("Behavior Course Videos", "premium", "P0"),
    "behavior.2": ("Behavior 2 Course Videos", "premium", "P1"),
    "socialization": ("Socialization Course Videos", "premium", "P1"),
    "safety": ("Safety Course Videos", "premium", "P1"),
    "games": ("Circus & Games Videos", "premium", "P1"),
    "games.2": ("Circus 2 Videos", "premium", "P1"),
}


def slug(s: str) -> str:
    s = unicodedata.normalize("NFKD", s).encode("ascii", "ignore").decode("ascii")
    return re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def convert_to_webp(src: str, dst: str, quality: int = 80, max_dim: int = 1080) -> bool:
    """Convert .png, .jpg, or .heic into Android-8-safe .webp."""
    if not os.path.isfile(src):
        return False
    ext = os.path.splitext(src)[1].lower()
    cwebp = shutil.which("cwebp")
    ffmpeg = shutil.which("ffmpeg")
    sips = shutil.which("sips")

    with tempfile.TemporaryDirectory() as tmp:
        input_img = src
        if ext == ".heic":
            tmp_png = os.path.join(tmp, "conv.png")
            decoded = False
            if ffmpeg:
                res = subprocess.run(
                    [ffmpeg, "-y", "-loglevel", "error", "-i", src, "-frames:v", "1", tmp_png],
                    stdout=subprocess.DEVNULL,
                    stderr=subprocess.DEVNULL,
                )
                decoded = res.returncode == 0 and os.path.isfile(tmp_png)
            if not decoded and sips:
                res = subprocess.run(
                    [sips, "-s", "format", "png", src, "--out", tmp_png],
                    stdout=subprocess.DEVNULL,
                    stderr=subprocess.DEVNULL,
                )
                decoded = res.returncode == 0 and os.path.isfile(tmp_png)
            if not decoded:
                return False
            input_img = tmp_png

        if cwebp:
            cmd = [cwebp, "-quiet", "-q", str(quality)]
            try:
                from PIL import Image
                with Image.open(input_img) as im:
                    w, h = im.size
                    if max(w, h) > max_dim:
                        if w >= h:
                            cmd += ["-resize", str(max_dim), "0"]
                        else:
                            cmd += ["-resize", "0", str(max_dim)]
            except Exception:
                pass
            res = subprocess.run(
                cmd + [input_img, "-o", dst],
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )
            return res.returncode == 0 and os.path.isfile(dst)
        else:
            try:
                from PIL import Image
                with Image.open(input_img) as im:
                    im.thumbnail((max_dim, max_dim))
                    im.save(dst, "WEBP", quality=quality)
                return True
            except Exception:
                return False


def write_pack_zip(
    out_root: str,
    pack_id: str,
    title: str,
    version: str,
    files_to_add: list[tuple[str, str]],
    extra_meta: dict | None = None,
) -> tuple[str, float, str]:
    """Create <out_root>/<pack_id>/<version>.zip and return (path, size_mb, sha256)."""
    pack_dir = os.path.join(out_root, pack_id)
    os.makedirs(pack_dir, exist_ok=True)
    zip_path = os.path.join(pack_dir, f"{version}.zip")

    meta = {
        "id": pack_id,
        "title": title,
        "version": version,
        "contentVersion": CONTENT_VERSION,
        "placeholder": False,
        **(extra_meta or {}),
    }

    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as zf:
        zf.writestr("meta.json", json.dumps(meta, indent=2))
        for arcname, disk_path in sorted(files_to_add):
            # MP4 and WebP are already compressed; store them without wasting CPU/re-deflating.
            compress = (
                zipfile.ZIP_STORED
                if arcname.lower().endswith((".mp4", ".webp", ".jpg", ".jpeg"))
                else zipfile.ZIP_DEFLATED
            )
            zf.write(disk_path, arcname, compress_type=compress)

    size_mb = round(os.path.getsize(zip_path) / (1024 * 1024), 2)
    digest = sha256_file(zip_path)
    return zip_path, size_mb, digest


def build_godog_video_packs(data_root: str, out_root: str, lang: str = "en") -> list[dict]:
    norm_dir = os.path.join(data_root, "normalized")
    media_dir = os.path.join(data_root, "media")

    with open(os.path.join(norm_dir, "lessons.json"), encoding="utf-8") as f:
        lessons = json.load(f)

    by_section: dict[str, list[dict]] = {}
    for l in lessons:
        lid = l.get("id", "").strip()
        sec = l.get("section_id", "").strip()
        if lid in SKIP_LESSONS or sec not in SECTION_INFO:
            continue
        by_section.setdefault(sec, []).append(l)

    entries = []
    suffix = "" if lang == "en" else f".{lang}"

    for sec_id, (title, free_prem, priority) in SECTION_INFO.items():
        sec_lessons = sorted(by_section.get(sec_id, []), key=lambda x: x.get("order", 0))
        if not sec_lessons:
            continue
        pack_id = f"gd-video.{slug(sec_id)}{suffix}"
        pack_title = title if lang == "en" else f"{title} ({lang.upper()})"
        files_to_add = []
        lesson_ids_included = []

        with tempfile.TemporaryDirectory() as tmp:
            for l in sec_lessons:
                raw_id = l["id"].strip()
                lesson_id = f"gd-lesson-{raw_id}"
                video_src = os.path.join(media_dir, "videos", lang, f"{raw_id}.mp4")
                if os.path.isfile(video_src):
                    files_to_add.append((f"video/{lesson_id}.mp4", video_src))
                    lesson_ids_included.append(lesson_id)

                # Lesson cover thumbnail (.heic or .jpg -> .webp)
                l_dir = os.path.join(media_dir, "lessons", raw_id)
                for cand in ("thumbnail.heic", "thumbnail.jpg", "thumbnail.png"):
                    thumb_src = os.path.join(l_dir, cand)
                    if os.path.isfile(thumb_src):
                        out_webp = os.path.join(tmp, f"{lesson_id}.webp")
                        if convert_to_webp(thumb_src, out_webp, quality=80, max_dim=720):
                            files_to_add.append((f"images/lessons/{lesson_id}.webp", out_webp))
                        break

                # Step thumbnails (ordered 1..N)
                steps_dir = os.path.join(l_dir, "steps")
                if os.path.isdir(steps_dir):
                    for s in sorted(l.get("steps") or [], key=lambda x: x.get("order", 0)):
                        sid = s.get("id", "")
                        order_n = s.get("order", 1)
                        step_src = os.path.join(steps_dir, f"{sid}_{lang}.heic")
                        if not os.path.isfile(step_src):
                            step_src = os.path.join(steps_dir, f"{sid}_en.heic")
                        if os.path.isfile(step_src):
                            out_webp = os.path.join(tmp, f"{lesson_id}_step_{order_n}.webp")
                            if convert_to_webp(step_src, out_webp, quality=80, max_dim=720):
                                files_to_add.append(
                                    (f"images/steps/{lesson_id}_{order_n}.webp", out_webp)
                                )

            zip_path, size_mb, digest = write_pack_zip(
                out_root,
                pack_id,
                pack_title,
                PACK_VERSION,
                files_to_add,
                extra_meta={
                    "programmeId": f"gd-prog-{slug(sec_id)}",
                    "lessons": lesson_ids_included,
                    "locale": lang,
                },
            )
            print(f"  Built {pack_id}: {size_mb:.2f} MB ({len(files_to_add)} files) sha256={digest[:12]}…")

        entries.append({
            "id": pack_id,
            "name": pack_title,
            "contentType": "lesson_video",
            "source": "godog",
            "itemCount": f"{len(lesson_ids_included)} HD videos + step illustrations",
            "locales": lang,
            "mediaTypes": "mp4+webp",
            "estSizeMb": size_mb,
            "delivery": "cdn-one-time",
            "freeOrPremium": free_prem,
            "priority": priority,
            "status": "ready for Cloudflare R2 upload",
            "version": PACK_VERSION,
            "sha256": digest,
        })

    return entries


def build_health_media_pack(data_root: str, out_root: str) -> dict:
    norm_dir = os.path.join(data_root, "normalized")
    media_dir = os.path.join(data_root, "media", "health")

    with open(os.path.join(norm_dir, "health.json"), encoding="utf-8") as f:
        topics = json.load(f)
    with open(os.path.join(norm_dir, "health-articles.json"), encoding="utf-8") as f:
        articles = json.load(f)

    files_to_add = []
    with tempfile.TemporaryDirectory() as tmp:
        for t in topics:
            tid = t["_id"]
            ttype = t.get("type", tid)
            src = os.path.join(media_dir, "topics", tid, "thumbnail.png")
            if os.path.isfile(src):
                dst = os.path.join(tmp, f"topic_{ttype}.webp")
                if convert_to_webp(src, dst, quality=82, max_dim=512):
                    files_to_add.append((f"images/health/topic_{ttype}.webp", dst))

        for a in articles:
            aid = a["_id"]
            article_id = f"gd-health-{aid}"
            large_src = os.path.join(media_dir, "articles", aid, "large.png")
            small_src = os.path.join(media_dir, "articles", aid, "small.png")
            if os.path.isfile(large_src):
                dst = os.path.join(tmp, f"{article_id}.webp")
                if convert_to_webp(large_src, dst, quality=80, max_dim=960):
                    files_to_add.append((f"images/health/{article_id}.webp", dst))
            if os.path.isfile(small_src):
                dst = os.path.join(tmp, f"{article_id}_thumb.webp")
                if convert_to_webp(small_src, dst, quality=80, max_dim=400):
                    files_to_add.append((f"images/health/{article_id}_thumb.webp", dst))

        zip_path, size_mb, digest = write_pack_zip(
            out_root,
            "health-media.all",
            "Health Library Illustrations",
            PACK_VERSION,
            files_to_add,
            extra_meta={"topics": len(topics), "articles": len(articles)},
        )
        print(f"  Built health-media.all: {size_mb:.2f} MB ({len(files_to_add)} WebP files) sha256={digest[:12]}…")

    return {
        "id": "health-media.all",
        "name": "Health Library Illustrations",
        "contentType": "health_media",
        "source": "godog",
        "itemCount": f"{len(articles)} article covers + {len(topics)} topic icons (WebP)",
        "locales": "shared",
        "mediaTypes": "webp",
        "estSizeMb": size_mb,
        "delivery": "cdn-one-time",
        "freeOrPremium": "free",
        "priority": "P0",
        "status": "ready for Cloudflare R2 upload",
        "version": PACK_VERSION,
        "sha256": digest,
    }


def write_upload_guide(out_root: str, built_entries: list[dict], cdn_base: str):
    total_mb = sum(e["estSizeMb"] for e in built_entries)
    lines = [
        "# Cloudflare R2 Upload Guide — PawCoach Media Packs",
        "",
        f"Total upload size: **{total_mb:.1f} MB** ({len(built_entries)} packs — skipped 170 MB iOS-only SceneKit `.7z` files and compressed 22.4 MB health PNGs to WebP!).",
        "",
        "## 1. Create a public Cloudflare R2 bucket",
        "1. In Cloudflare Dashboard -> **R2 Object Storage** -> **Create bucket** (e.g. `pawcoach-media`).",
        "2. Under bucket **Settings** -> **Public access**: enable `r2.dev` subdomain OR attach a custom domain (e.g. `https://media.pawcoach.app`).",
        "3. (Optional) Add Cache Rule on custom domain: `Cache-Control: public, max-age=31536000, immutable` (pack zips are versioned).",
        "",
        "## 2. Upload all built packs",
        "### Option A: Using `rclone` (fastest for batch upload)",
        "```bash",
        f"rclone copy {os.path.relpath(out_root, REPO_ROOT)} r2:pawcoach-media/packs --progress",
        "```",
        "",
        "### Option B: Using Cloudflare `wrangler`",
        "```bash",
        "BUCKET=pawcoach-media",
        f"wrangler r2 object put \"$BUCKET/packs/packs-manifest.json\" --file \"{os.path.relpath(os.path.join(out_root, 'packs-manifest.json'), REPO_ROOT)}\" --content-type application/json",
    ]
    for e in built_entries:
        rel = os.path.relpath(os.path.join(out_root, e["id"], f"{e['version']}.zip"), REPO_ROOT)
        lines.append(
            f"wrangler r2 object put \"$BUCKET/packs/{e['id']}/{e['version']}.zip\" "
            f"--file \"{rel}\" --content-type application/zip"
        )
    lines += [
        "```",
        "",
        "## 3. Point PawCoach to your Cloudflare R2 URL (one line)",
        "In `app/src/main/java/com/krish/pawcoach/platform/FeatureFlags.kt`, set:",
        "```kotlin",
        'const val CDN_BASE_URL: String = "https://pub-<your-id>.r2.dev/packs/"',
        "```",
        "Or paste the URL directly into **Settings -> Content packs -> Custom CDN URL** to test on-device without rebuilding!",
        "",
        "## Pack inventory",
        "| Pack ID | Size (MB) | SHA-256 (prefix) | Contents |",
        "|---|---:|---|---|",
    ]
    for e in built_entries:
        lines.append(f"| `{e['id']}` | {e['estSizeMb']:.2f} | `{e['sha256'][:16]}…` | {e['itemCount']} |")

    guide_path = os.path.join(os.path.dirname(out_root), "UPLOAD-CLOUDFLARE-R2.md")
    with open(guide_path, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print(f"Wrote {guide_path}")


def update_manifest(manifest_path: str, out_root: str, built_entries: list[dict], cdn_base: str):
    with open(manifest_path, encoding="utf-8") as f:
        manifest = json.load(f)

    built_by_id = {e["id"]: e for e in built_entries}
    existing = manifest.get("packs", [])

    # Keep bundled core first (updated description), then real Cloudflare-ready packs, then remaining planned packs.
    new_packs = []
    seen = set()

    for p in existing:
        if p["id"] == "core":
            p = dict(p)
            p["itemCount"] = (
                "88 programmes (9 GoDog video courses + 79 Woofz); 1,107 lessons; "
                "70 commands; 122 articles (20 health + 31 GoDog + 71 Woofz); "
                "815 breeds (230 enriched with 12 traits); 1,290 exam Qs; 300 insights"
            )
            p["estSizeMb"] = 2.8
            p["status"] = "bundled in APK"
            p["version"] = CONTENT_VERSION
            new_packs.append(p)
            seen.add("core")
            break

    for e in built_entries:
        new_packs.append(e)
        seen.add(e["id"])

    for p in existing:
        pid = p["id"]
        if pid in seen or pid == "godog-video.tbd":
            continue
        new_packs.append(p)
        seen.add(pid)

    manifest["contentVersion"] = CONTENT_VERSION
    manifest["cdnBaseUrl"] = cdn_base
    manifest["packs"] = new_packs

    with open(manifest_path, "w", encoding="utf-8") as f:
        json.dump(manifest, f, indent=1, ensure_ascii=False)
        f.write("\n")

    # Also copy manifest into cloudflare-packs/packs/ for optional remote manifest updates.
    remote_manifest = os.path.join(out_root, "packs-manifest.json")
    with open(remote_manifest, "w", encoding="utf-8") as f:
        json.dump(manifest, f, indent=1, ensure_ascii=False)
        f.write("\n")

    print(f"Updated {manifest_path} ({len(new_packs)} total entries, {len(built_entries)} ready for Cloudflare R2)")


def main():
    ap = argparse.ArgumentParser(description="Build Cloudflare R2 media packs for PawCoach")
    ap.add_argument("--data", default=DEFAULT_GODOG_ROOT)
    ap.add_argument("--out", default=DEFAULT_OUT)
    ap.add_argument("--manifest", default=DEFAULT_MANIFEST)
    ap.add_argument("--cdn-base", default="https://pub-9795bd2cdfde40f59e838bdbbfb4f603.r2.dev/packs/")
    ap.add_argument("--include-ru", action="store_true", help="Also package Russian video packs (~151 MB)")
    args = ap.parse_args()

    os.makedirs(args.out, exist_ok=True)
    print("Building Cloudflare R2 media packs (skipping 170 MB iOS SceneKit .7z models)...")
    built = build_godog_video_packs(args.data, args.out, lang="en")
    if args.include_ru:
        built.extend(build_godog_video_packs(args.data, args.out, lang="ru"))
    built.append(build_health_media_pack(args.data, args.out))

    update_manifest(args.manifest, args.out, built, args.cdn_base)
    write_upload_guide(args.out, built, args.cdn_base)

    total_mb = sum(e["estSizeMb"] for e in built)
    print(f"\nDone! Built {len(built)} Cloudflare R2 packs totaling {total_mb:.2f} MB in {args.out}")


if __name__ == "__main__":
    main()
