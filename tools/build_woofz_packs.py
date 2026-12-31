#!/usr/bin/env python3
"""
Build Cloudflare R2 CDN packs from curated Woofz Flutter assets
(assets/flutter_assets/asset/) matching app/src/main/assets/core-pack.json.

Packs produced:
  - woofz-media.all (1.0.0.zip):
      images/commands/wz-cmd-<uuid>.webp           (48 command covers)
      images/commands/wz-cmd-<uuid>_icon.webp      (48 command icons)
      images/programmes/wz-prog-<uuid>.webp        (48 programme covers)
      images/programmes/wz-plan-<uuid>.webp        (27 training plan covers)
      images/articles/wz-cert-<uuid>.webp          (20 certificate covers)
      images/articles/wz-cert-<uuid>_thumb.webp    (20 certificate thumbs)
  - woofz-audio.sfx (1.0.0.zip):
      audio/click.mp3
      audio/clicker_v1.mp3
      audio/clicker_v2.mp3
      audio/common_completion.mp3
      audio/complete_with_dog.mp3
      audio/plan_unlock.mp3
      audio/correct_answer.mp3
      audio/wrong_answer.mp3
      audio/exam_start.mp3

Updates app/src/main/assets/packs-manifest.json and
cloudflare-packs/packs/packs-manifest.json with exact sizes and SHA-256.
"""
import hashlib
import json
import os
import shutil
import subprocess
import tempfile
import urllib.parse
import zipfile

from PIL import Image, ImageChops

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_ROOT = os.path.join(REPO_ROOT, "assets", "flutter_assets", "asset")
CONTENT_ROOT = os.path.join(ASSETS_ROOT, "content")
CORE_PACK_PATH = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "core-pack.json")
OUT_PACKS = os.path.join(REPO_ROOT, "cloudflare-packs", "packs")
APP_MANIFEST = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "packs-manifest.json")
R2_MANIFEST = os.path.join(OUT_PACKS, "packs-manifest.json")

PACK_VERSION = "1.0.0"
WOOFZ_MEDIA_ID = "woofz-media.all"
WOOFZ_AUDIO_ID = "woofz-audio.sfx"


def url_basename(u: str):
    if not u:
        return None
    return urllib.parse.unquote(u.split("/")[-1].split("?")[0])


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def render_svgs_with_qlmanage(svg_paths: list[str], out_dir: str, size: int = 512) -> dict[str, str]:
    """Batch-render SVGs via macOS qlmanage to PNGs inside out_dir."""
    rendered = {}
    unique = sorted(set(svg_paths))
    # qlmanage handles batches cleanly and fast
    batch_size = 40
    for i in range(0, len(unique), batch_size):
        batch = unique[i : i + batch_size]
        subprocess.run(
            ["qlmanage", "-t", "-s", str(size), "-o", out_dir] + batch,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            check=False,
        )
        for src in batch:
            expected = os.path.join(out_dir, os.path.basename(src) + ".png")
            if os.path.isfile(expected):
                rendered[src] = expected
    return rendered


def save_cropped_webp(src_img_path: str, dst_webp: str, quality: int = 82, max_dim: int = 512, trim: bool = True) -> bool:
    os.makedirs(os.path.dirname(dst_webp), exist_ok=True)
    with Image.open(src_img_path) as im:
        if im.mode not in ("RGBA", "RGB"):
            im = im.convert("RGBA")
        if trim:
            rgb = im.convert("RGB")
            bg = Image.new("RGB", rgb.size, (255, 255, 255))
            diff = ImageChops.difference(rgb, bg)
            diff_gray = diff.convert("L").point(lambda p: 255 if p > 8 else 0)
            bbox = diff_gray.getbbox()
            if bbox:
                im = rgb.crop(bbox)
            else:
                im = rgb
        w, h = im.size
        if max(w, h) > max_dim:
            scale = max_dim / float(max(w, h))
            im = im.resize((max(1, int(w * scale)), max(1, int(h * scale))), Image.LANCZOS)
        with tempfile.NamedTemporaryFile(suffix=".png", delete=False) as tf:
            tmp_png = tf.name
        try:
            im.save(tmp_png, format="PNG")
            res = subprocess.run(
                ["cwebp", "-quiet", "-q", str(quality), tmp_png, "-o", dst_webp],
                check=False,
            )
            return res.returncode == 0 and os.path.isfile(dst_webp)
        finally:
            if os.path.exists(tmp_png):
                os.unlink(tmp_png)


def collect_media_jobs(core: dict) -> list[tuple[str, str, int, bool]]:
    """Return list of (src_path, rel_dest_in_zip, max_dim, trim_alpha)."""
    jobs = []

    def add_if_exists(src_dir: str, url: str, rel_dst: str, max_dim: int = 512):
        bn = url_basename(url)
        if not bn:
            return False
        full = os.path.join(src_dir, bn)
        if os.path.isfile(full):
            trim = full.lower().endswith(".svg")
            jobs.append((full, rel_dst, max_dim, trim))
            return True
        return False

    # 1. Commands (wz-cmd-*)
    cmd_ids = {x["id"].replace("wz-cmd-", "") for x in core["commands"] if x["id"].startswith("wz-cmd-")}
    cmd_cfg = json.load(open(os.path.join(CONTENT_ROOT, "command", "config", "en.json")))["tricks"]
    cmd_img_dir = os.path.join(CONTENT_ROOT, "command", "image")
    for it in cmd_cfg:
        iid = str(it.get("id", ""))
        if iid not in cmd_ids:
            continue
        add_if_exists(cmd_img_dir, it.get("image_url"), f"images/commands/wz-cmd-{iid}.webp", 512)
        add_if_exists(cmd_img_dir, it.get("icon_url"), f"images/commands/wz-cmd-{iid}_icon.webp", 256)

    # 2. Programmes (wz-prog-*)
    prog_ids = {x["id"].replace("wz-prog-", "") for x in core["programmes"] if x["id"].startswith("wz-prog-")}
    prog_cfg = json.load(open(os.path.join(CONTENT_ROOT, "program", "config", "en.json")))["trainings"]
    prog_img_dir = os.path.join(CONTENT_ROOT, "program", "image")
    for it in prog_cfg:
        iid = str(it.get("id", ""))
        if iid not in prog_ids:
            continue
        add_if_exists(prog_img_dir, it.get("image_url"), f"images/programmes/wz-prog-{iid}.webp", 512)

    # 3. Training Plans (wz-plan-*)
    plan_ids = {x["id"].replace("wz-plan-", "") for x in core["programmes"] if x["id"].startswith("wz-plan-")}
    plan_cfg = json.load(open(os.path.join(CONTENT_ROOT, "plan_step", "config", "en.json")))["plan_steps"]
    plan_img_dir = os.path.join(CONTENT_ROOT, "plan_step", "image")
    for it in plan_cfg:
        iid = str(it.get("id", ""))
        if iid not in plan_ids:
            continue
        add_if_exists(plan_img_dir, it.get("image_url"), f"images/programmes/wz-plan-{iid}.webp", 512)

    # 4. Certificates (wz-cert-*)
    cert_ids = {x["id"].replace("wz-cert-", "") for x in core["articles"] if x["id"].startswith("wz-cert-")}
    cert_cfg = json.load(open(os.path.join(CONTENT_ROOT, "certificate", "config", "en.json")))["certificates"]
    cert_img_dir = os.path.join(CONTENT_ROOT, "certificate", "image")
    for it in cert_cfg:
        iid = str(it.get("id", ""))
        if iid not in cert_ids:
            continue
        add_if_exists(cert_img_dir, it.get("image_url"), f"images/articles/wz-cert-{iid}.webp", 512)
        add_if_exists(cert_img_dir, it.get("image_url"), f"images/articles/wz-cert-{iid}_thumb.webp", 256)

    return jobs


def build_zip(stage_dir: str, out_zip: str) -> tuple[int, str]:
    os.makedirs(os.path.dirname(out_zip), exist_ok=True)
    with zipfile.ZipFile(out_zip, "w", compression=zipfile.ZIP_STORED) as zf:
        for root, _, files in os.walk(stage_dir):
            for fn in sorted(files):
                full = os.path.join(root, fn)
                arc = os.path.relpath(full, stage_dir)
                zf.write(full, arc)
    return os.path.getsize(out_zip), sha256_file(out_zip)


def upsert_manifest(manifest_path: str, new_entries: list[dict]):
    m = json.load(open(manifest_path))
    by_id = {p["id"]: i for i, p in enumerate(m["packs"])}
    for entry in new_entries:
        eid = entry["id"]
        if eid in by_id:
            m["packs"][by_id[eid]] = entry
        else:
            m["packs"].append(entry)
    with open(manifest_path, "w") as f:
        json.dump(m, f, indent=1)
        f.write("\n")


def main():
    core = json.load(open(CORE_PACK_PATH))
    jobs = collect_media_jobs(core)
    print(f"Collected {len(jobs)} media conversion jobs.")

    svg_sources = [src for src, _, _, _ in jobs if src.lower().endswith(".svg")]
    with tempfile.TemporaryDirectory() as tmp_png_dir, tempfile.TemporaryDirectory() as stage_media:
        print(f"Rendering {len(set(svg_sources))} unique SVGs via qlmanage...")
        rendered = render_svgs_with_qlmanage(svg_sources, tmp_png_dir, size=512)
        print(f"Rendered {len(rendered)} / {len(set(svg_sources))} SVGs.")

        ok = 0
        counts = {"commands": 0, "programmes": 0, "articles": 0}
        for src, rel_dst, max_dim, trim in jobs:
            raster_src = rendered.get(src, src) if src.lower().endswith(".svg") else src
            if not os.path.isfile(raster_src):
                print(f"  WARN missing raster for {src}")
                continue
            dst_full = os.path.join(stage_media, rel_dst)
            if save_cropped_webp(raster_src, dst_full, quality=82, max_dim=max_dim, trim=trim):
                ok += 1
                if rel_dst.startswith("images/commands/"):
                    counts["commands"] += 1
                elif rel_dst.startswith("images/programmes/"):
                    counts["programmes"] += 1
                elif rel_dst.startswith("images/articles/"):
                    counts["articles"] += 1
            else:
                print(f"  WARN failed webp for {rel_dst}")

        media_zip = os.path.join(OUT_PACKS, WOOFZ_MEDIA_ID, f"{PACK_VERSION}.zip")
        media_size, media_sha = build_zip(stage_media, media_zip)
        print(f"Built {media_zip}: {ok} files, {media_size/1024:.1f} KB, sha256={media_sha[:16]}...")
        print(f"  breakdown: {counts}")

    # Build woofz-audio.sfx
    audio_map = {
        "click.mp3": "audio/click.mp3",
        "clicker_v1.mp3": "audio/clicker_v1.mp3",
        "clicker_v2.mp3": "audio/clicker_v2.mp3",
        "common_completion.mp3": "audio/common_completion.mp3",
        "complete_with_dog.mp3": "audio/complete_with_dog.mp3",
        "plan/plan_unlock.mp3": "audio/plan_unlock.mp3",
        "question/correct_answer.mp3": "audio/correct_answer.mp3",
        "question/wrong_answer.mp3": "audio/wrong_answer.mp3",
        "exam/start.mp3": "audio/exam_start.mp3",
    }
    with tempfile.TemporaryDirectory() as stage_audio:
        audio_ok = 0
        for rel_src, rel_dst in audio_map.items():
            full_src = os.path.join(ASSETS_ROOT, "audio", rel_src)
            if os.path.isfile(full_src):
                full_dst = os.path.join(stage_audio, rel_dst)
                os.makedirs(os.path.dirname(full_dst), exist_ok=True)
                shutil.copy2(full_src, full_dst)
                audio_ok += 1
        audio_zip = os.path.join(OUT_PACKS, WOOFZ_AUDIO_ID, f"{PACK_VERSION}.zip")
        audio_size, audio_sha = build_zip(stage_audio, audio_zip)
        print(f"Built {audio_zip}: {audio_ok} files, {audio_size/1024:.1f} KB, sha256={audio_sha[:16]}...")

    new_entries = [
        {
            "id": WOOFZ_MEDIA_ID,
            "name": "Woofz Commands, Programmes & Certificates",
            "contentType": "illustration",
            "source": "woofz",
            "itemCount": "48 command covers + 48 icons; 75 programme/plan covers; 20 certificate covers + thumbs (WebP)",
            "locales": "en",
            "mediaTypes": "webp",
            "estSizeMb": round(media_size / (1024 * 1024), 2),
            "delivery": "cdn-one-time",
            "freeOrPremium": "free",
            "priority": "P0",
            "status": "published on Cloudflare R2",
            "version": PACK_VERSION,
            "sha256": media_sha,
        },
        {
            "id": WOOFZ_AUDIO_ID,
            "name": "Training Sound Effects & Clicker Audio",
            "contentType": "audio",
            "source": "woofz",
            "itemCount": f"{audio_ok} MP3 SFX (clicker variants, completion, quiz feedback, unlock, exam start)",
            "locales": "all",
            "mediaTypes": "mp3",
            "estSizeMb": round(audio_size / (1024 * 1024), 2),
            "delivery": "cdn-one-time",
            "freeOrPremium": "free",
            "priority": "P1",
            "status": "published on Cloudflare R2",
            "version": PACK_VERSION,
            "sha256": audio_sha,
        },
    ]

    for mp in (APP_MANIFEST, R2_MANIFEST):
        if os.path.isfile(mp):
            upsert_manifest(mp, new_entries)
            print(f"Updated manifest: {mp}")


if __name__ == "__main__":
    main()
