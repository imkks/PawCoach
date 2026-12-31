#!/usr/bin/env python3
"""
breed-media.all 1.0.0 — breed photos for all 815 breeds (adult + puppy).

STATUS (2026-12-28): zip BUILT and verified, upload BLOCKED (no
Cloudflare connector / wrangler / rclone / aws credentials on the build
host). The app is fully wired for it — PackImagePaths.breedImage /
breedPuppyImage, BreedPackImage (detail, onboarding picker, Train
cards, Dog favourites, search rows), image-tier auto-download after
the tiny packs and ahead of course video — but the manifest entry
stays a PLACEHOLDER until the zip is live. Do NOT flip it early:
auto-download would chase a 404, fail permanently at that version,
and exclude the pack.

Pack facts (verified 2026-12-28):
  file        breed-pack.zip (built outside the repo; regenerate from
              the breed-asset sheets if lost — layout below is the
              contract, ids are core-pack breed ids verbatim)
  layout      breed/<breedId>-adult.webp
              breed/<breedId>-puppy.webp     (815 ids x 2 = 1,630)
              manifest.json
  size        21,316,854 bytes (20.33 MiB)
  sha256      f4ff2769f9e72cb2c7b9766b41bfab06b7f908d8cf75aad53653f759ca62eca4
  target key  packs/breed-media.all/1.0.0.zip
  public URL  https://pub-9795bd2cdfde40f59e838bdbbfb4f603.r2.dev/packs/breed-media.all/1.0.0.zip
              (404 until uploaded; cdnBaseUrl in packs-manifest.json
              already ends in /packs/, downloadUrl() appends
              <id>/<version>.zip)

Upload (any one, with Krish's Cloudflare account):
  wrangler r2 object put <bucket>/packs/breed-media.all/1.0.0.zip \
      --file breed-pack.zip --content-type application/zip
  # or the Cloudflare dashboard: R2 -> bucket -> upload to that key.

Then verify the URL returns 200 and the downloaded bytes hash to the
sha256 above, and flip the manifest entry in
app/src/main/assets/packs-manifest.json (breed-media.all) to:
  "itemCount": "815 breeds puppy+adult",   (already set)
  "mediaTypes": "webp",
  "estSizeMb": 20.33,
  "status": "published on Cloudflare R2",
  "version": "1.0.0",
  "sha256": "f4ff2769f9e72cb2c7b9766b41bfab06b7f908d8cf75aad53653f759ca62eca4"
PackTest's ready-pack count then goes 12 -> 13. Nothing else changes:
the pack joins auto-download in the image tier automatically.

Usage:
  python3 tools/build_breed_pack.py --verify path/to/breed-pack.zip
Checks size, sha256, layout, and that every core-pack breed id has
both an adult and a puppy image. Exit 0 = safe to upload + flip.
"""
import argparse
import hashlib
import json
import os
import sys
import zipfile

EXPECTED_SIZE = 21_316_854
EXPECTED_SHA256 = (
    "f4ff2769f9e72cb2c7b9766b41bfab06b7f908d8cf75aad53653f759ca62eca4"
)
TARGET_KEY = "packs/breed-media.all/1.0.0.zip"
REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def verify(path: str) -> int:
    data = open(path, "rb").read()
    problems = []
    if len(data) != EXPECTED_SIZE:
        problems.append(f"size {len(data)} != {EXPECTED_SIZE}")
    digest = hashlib.sha256(data).hexdigest()
    if digest != EXPECTED_SHA256:
        problems.append(f"sha256 {digest} != {EXPECTED_SHA256}")

    names = zipfile.ZipFile(path).namelist()
    images = [n for n in names if n.startswith("breed/")]
    core = json.load(
        open(os.path.join(REPO_ROOT, "app/src/main/assets/core-pack.json"))
    )
    breed_ids = [b["id"] for b in core["breeds"]]
    expected = {
        f"breed/{breed_id}-{age}.webp"
        for breed_id in breed_ids
        for age in ("adult", "puppy")
    }
    if set(images) != expected:
        problems.append(
            f"layout mismatch: {len(images)} images, "
            f"missing {sorted(expected - set(images))[:5]}, "
            f"extra {sorted(set(images) - expected)[:5]}"
        )

    if problems:
        print("NOT SAFE TO PUBLISH:")
        for problem in problems:
            print(" -", problem)
        return 1
    print(
        f"OK: {len(breed_ids)} breeds x adult+puppy, "
        f"{len(data)} bytes, sha256 matches."
    )
    print(f"Upload to R2 key: {TARGET_KEY}, then flip the manifest "
          "(see module docstring).")
    return 0


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--verify", metavar="ZIP", required=True)
    sys.exit(verify(parser.parse_args().verify))
