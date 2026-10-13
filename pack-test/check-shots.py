#!/usr/bin/env python3
"""Finds the missing texture (magenta: red and blue equal, no green; Beta draws block bits darker, so any brightness)
in the pack test's particle screenshots. Usage: check-shots.py <shots dir> [report.txt]
BuildCraft's obsidian and void pipes are magenta by design: their shots are expected to show some."""
import sys, glob, os, re
from PIL import Image
names = {}
if len(sys.argv) > 2:
    for line in open(sys.argv[2], encoding="utf-8"):
        m = re.match(r"\s+(particles-\d+):(.*)", line)
        if m: names[m.group(1)] = m.group(2).strip()
bad = []
for f in sorted(glob.glob(os.path.join(sys.argv[1], "particles-*.png"))):
    px = Image.open(f).convert("RGB").get_flattened_data() if hasattr(Image.Image, "get_flattened_data") else Image.open(f).convert("RGB").getdata()
    n = sum(1 for r, g, b in px if r >= 40 and b >= 40 and abs(r - b) <= 8 and g * 4 <= r)
    key = os.path.basename(f)[:-4]
    if n > 30: bad.append(f"{key}: {n} magenta pixels: {names.get(key, '?')}")
print("\n".join(bad))
print(f"{len(bad)} of {len(glob.glob(os.path.join(sys.argv[1], 'particles-*.png')))} shots show the missing texture")
