#!/usr/bin/env python3
"""Generated-file consistency: running the texture and model generators must not change anything.

Files under src/main/resources are partly written by tools/textures/generate.py and tools/models/gen_assets.py. A
file edited by hand, or committed from an older generator, is silently replaced the next time someone runs them.
This check runs both generators and lists every file they changed or created. A PNG whose pixels (RGBA) are the
same as before counts as unchanged (only its encoding differs) and is put back as it was.

The comparison is with the files as they were just before the run, so it works on a tree with uncommitted work:
run it after your own generator change and before committing; whatever it lists must be committed too (or the
generator fixed).

Usage: python3 tools/qa/generated_check.py        (exit 1 when a generator changes a file; needs Pillow)
"""
import hashlib
import io
import os
import subprocess
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
WATCH = ROOT / "src/main/resources"
GENERATORS = [["tools/textures/generate.py"], ["tools/models/gen_assets.py"]]


def snapshot():
    files = {}
    for p in WATCH.rglob("*"):
        if p.is_file() and "__pycache__" not in p.parts:
            data = p.read_bytes()
            files[p] = (hashlib.sha1(data).digest(), data if p.suffix == ".png" else None)
    return files


def same_pixels(before, path):
    try:
        a = Image.open(io.BytesIO(before)).convert("RGBA")
        b = Image.open(path).convert("RGBA")
        return a.size == b.size and a.tobytes() == b.tobytes()
    except Exception:
        return False


def main():
    before = snapshot()
    for gen in GENERATORS:
        r = subprocess.run([sys.executable] + gen, cwd=ROOT, capture_output=True, text=True)
        if r.returncode != 0:
            print(f"{' '.join(gen)} failed (exit {r.returncode}):\n{r.stdout[-2000:]}{r.stderr[-2000:]}")
            return 1
    after = snapshot()
    changed, created, removed, png_reencoded = [], [], [], 0
    for p, (h, _) in after.items():
        if p not in before:
            created.append(p)
        elif before[p][0] != h:
            if p.suffix == ".png" and same_pixels(before[p][1], p):
                p.write_bytes(before[p][1])  # only the encoding differs: keep the file as it was
                png_reencoded += 1
            else:
                changed.append(p)
    for p in before:
        if p not in after:
            removed.append(p)
    rel = lambda p: os.path.relpath(p, ROOT)
    print(f"generators ran: {len(changed)} changed, {len(created)} created, {len(removed)} removed "
          f"({png_reencoded} PNGs differed only in encoding, put back)")
    for kind, paths in (("CHANGED", changed), ("CREATED", created), ("REMOVED", removed)):
        for p in sorted(paths):
            print(f"  {kind} {rel(p)}")
    if changed or created or removed:
        print("A generator rewrites these files: edit the generator (tools/textures or tools/models) rather than its "
              "output, or commit what it produces.")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
