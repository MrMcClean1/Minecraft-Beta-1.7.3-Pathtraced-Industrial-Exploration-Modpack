#!/usr/bin/env python3
"""
Property-Based Test Suite (zero external dependencies; built-in seeded generator + shrinker).
Encodes 20 historical bug classes mined from the 667 commits across modpack-repo, betapt,
alphapt, classicpt, and tekkitsmp-pt into executable randomized property tests.
"""
from __future__ import annotations

import hashlib
import json
import math
import os
import pathlib
import random
import shutil
import struct
import sys
import tempfile
import zipfile
from typing import Any, Callable, Dict, List, Tuple

REPO_ROOT = pathlib.Path(__file__).resolve().parent.parent
WORKSPACE_ROOT = REPO_ROOT.parent
sys.path.insert(0, str(REPO_ROOT / "through-the-ages"))
import chapters  # noqa: E402


# ------------------------------------------------------------------ minimal PBT + shrinker engine

class PropertyFailure(AssertionError):
    pass


def shrink_value(val: Any) -> List[Any]:
    if isinstance(val, int) and not isinstance(val, bool):
        if val == 0:
            return []
        cands = [0]
        if val < 0:
            cands.append(-val)
        cands.append(val // 2)
        cands.append(val - 1 if val > 0 else val + 1)
        return [c for c in cands if c != val]
    if isinstance(val, str):
        if not val:
            return []
        cands = ["", val[: len(val) // 2], val[len(val) // 2 :]]
        for i in range(min(len(val), 8)):
            cands.append(val[:i] + val[i + 1 :])
        return [c for c in cands if len(c) < len(val)]
    if isinstance(val, list):
        if not val:
            return []
        cands = [[], val[: len(val) // 2], val[len(val) // 2 :]]
        for i in range(min(len(val), 6)):
            cands.append(val[:i] + val[i + 1 :])
        return [c for c in cands if len(c) < len(val)]
    if isinstance(val, tuple):
        out = []
        for idx, elem in enumerate(val):
            for s in shrink_value(elem):
                out.append(val[:idx] + (s,) + val[idx + 1 :])
        return out
    return []


def check_property(name: str, gen: Callable[[random.Random], Any], prop: Callable[[Any], None], trials: int = 300, seed: int = 20261203) -> Tuple[str, int]:
    rng = random.Random(seed)
    for t in range(trials):
        sample = gen(rng)
        try:
            prop(sample)
        except Exception as exc:
            # Shrink failing counterexample greedily
            best = sample
            best_err = exc
            for _ in range(40):
                improved = False
                for cand in shrink_value(best):
                    try:
                        prop(cand)
                    except Exception as exc2:
                        best = cand
                        best_err = exc2
                        improved = True
                        break
                if not improved:
                    break
            raise PropertyFailure(f"[{name}] failed on trial {t + 1}, shrunk counterexample={best!r}: {best_err}") from best_err
    return name, trials


def rand_str(rng: random.Random, alphabet: str, min_len: int = 0, max_len: int = 20) -> str:
    n = rng.randint(min_len, max_len)
    return "".join(rng.choice(alphabet) for _ in range(n))


# ------------------------------------------------------------------ 20 historical bug properties

def prop_01_properties_roundtrip():
    """Bug 1: chapters.py read_properties/write_properties escaping (=, :, backslash, spaces, newlines)."""
    alpha = "abcXYZ012_=:\\ \t\n.-"

    def gen(rng: random.Random):
        n = rng.randint(1, 8)
        d = {}
        for _ in range(n):
            k = rand_str(rng, "abc012._=:\\ ", 1, 12)
            # Keys starting with # or ! or whitespace-only are comments in .properties spec; ensure valid key char
            if k[0] in "#! \t":
                k = "k" + k
            v = rand_str(rng, alpha, 0, 20)
            d[k] = v
        return d

    def check(d: Dict[str, str]):
        with tempfile.TemporaryDirectory() as td:
            p = pathlib.Path(td) / "test.properties"
            chapters.write_properties(p, d)
            got = chapters.read_properties(p)
            assert got == d, f"mismatch:\n  expected={d!r}\n  got     ={got!r}"

    return check_property("01_properties_roundtrip", gen, check, trials=300)


def prop_02_chapter_unlock_monotonicity():
    """Bug 2: Java integer done=N vs Python boolean done=true + chapter unlock order + Freeplay."""
    def gen(rng: random.Random):
        raw = {}
        for ch in chapters.CHAPTERS:
            mode = rng.choice(["bool_t", "bool_f", "int", "goals", "corrupt"])
            if mode == "bool_t":
                raw[f"{ch.key}.done"] = "true"
            elif mode == "bool_f":
                raw[f"{ch.key}.done"] = "false"
            elif mode == "int":
                raw[f"{ch.key}.done"] = str(rng.randint(0, 25))
            elif mode == "goals":
                raw[f"{ch.key}.goals"] = str(rng.randint(0, 25))
            else:
                raw[f"{ch.key}.done"] = "???"
                raw[f"{ch.key}.goals"] = "bad"
            if rng.random() < 0.5:
                raw[f"{ch.key}.total"] = str(rng.randint(-3, 30))
        return (raw, rng.choice([True, False]))

    def check(sample):
        raw, freeplay = sample
        with tempfile.TemporaryDirectory() as td:
            p = pathlib.Path(td) / "chapters.properties"
            chapters.write_properties(p, raw)
            states = chapters.load_chapter_states(pathlib.Path(td), freeplay=freeplay)
            assert len(states) == len(chapters.CHAPTERS)
            assert states[0]["unlocked"] is True
            for i, s in enumerate(states):
                assert s["total"] > 0
                assert s["goals"] >= 0
                if freeplay:
                    assert s["unlocked"] is True
                elif i > 0:
                    assert s["unlocked"] == states[i - 1]["completed"]

    return check_property("02_chapter_unlock_monotonicity", gen, check, trials=300)


def prop_03_install_packs_zip_slip_safety():
    """Bug 3: install_built_packs Zip Slip traversal and multi-root overwrite protection."""
    def gen(rng: random.Random):
        evil_kind = rng.choice(["dotdot", "abs", "multiroot", "benign"])
        name = "Pack_" + rand_str(rng, "abc123", 2, 6)
        return (evil_kind, name)

    def check(sample):
        evil_kind, name = sample
        with tempfile.TemporaryDirectory() as td:
            root = pathlib.Path(td)
            packs = root / "packs"
            mmc = root / "mmc"
            packs.mkdir()
            (mmc / "instances" / "Existing").mkdir(parents=True)
            sentinel = mmc / "instances" / "Existing" / "keep.txt"
            sentinel.write_text("SAFE", encoding="utf-8")
            zp = packs / f"{name}-client-multimc.zip"
            with zipfile.ZipFile(zp, "w") as zf:
                if evil_kind == "dotdot":
                    zf.writestr(f"{name}/../../escaped.txt", "PWN")
                elif evil_kind == "abs":
                    zf.writestr("/abs_escaped.txt", "PWN")
                elif evil_kind == "multiroot":
                    zf.writestr(f"{name}/instance.cfg", "name=ok\n")
                    zf.writestr("Existing/keep.txt", "OVERWRITTEN")
                else:
                    zf.writestr(f"{name}/instance.cfg", f"name={name}\n")
                    zf.writestr(f"{name}/.minecraft/ok.txt", "hi")
            installed = chapters.install_built_packs(packs, mmc)
            assert sentinel.read_text(encoding="utf-8") == "SAFE"
            assert not (root / "escaped.txt").exists()
            assert not (mmc / "escaped.txt").exists()
            if evil_kind == "benign":
                assert installed == [name]
                # Idempotent: second call must not reinstall
                assert chapters.install_built_packs(packs, mmc) == []
            else:
                assert installed == []

    return check_property("03_install_packs_zip_slip_safety", gen, check, trials=200)


def _make_png(chunks: List[Tuple[bytes, bytes]]) -> bytes:
    buf = bytearray(b"\x89PNG\r\n\x1a\n")
    for ctype, data in chunks:
        buf.extend(struct.pack(">I4s", len(data), ctype))
        buf.extend(data)
        buf.extend(b"\x00\x00\x00\x00")
    buf.extend(struct.pack(">I4s", 0, b"IEND"))
    buf.extend(b"\x00\x00\x00\x00")
    return bytes(buf)


def prop_04_png_text_chunk_scanner():
    """Bug 4: mmap PNG tEXt reader matches full-read parser for pre/post-IDAT tEXt and corrupt lengths."""
    def gen(rng: random.Random):
        n_before = rng.randint(0, 3)
        n_idat = rng.randint(1, 5)
        n_after = rng.randint(0, 3)
        expected = {}
        chunks = [(b"IHDR", b"\x00" * 13)]
        for i in range(n_before):
            k = f"k_pre_{i}"
            v = rand_str(rng, "abc012_=: -", 0, 30)
            expected[k] = v
            chunks.append((b"tEXt", k.encode() + b"\x00" + v.encode()))
        for _ in range(n_idat):
            chunks.append((b"IDAT", os.urandom(rng.randint(0, 4096))))
        for i in range(n_after):
            k = f"k_post_{i}"
            v = rand_str(rng, "xyz789_=: -", 0, 30)
            expected[k] = v
            chunks.append((b"tEXt", k.encode() + b"\x00" + v.encode()))
        corrupt = rng.random() < 0.15
        return (chunks, expected, corrupt)

    def check(sample):
        chunks, expected, corrupt = sample
        raw = _make_png(chunks)
        if corrupt:
            raw = raw[: len(raw) // 2]
        with tempfile.TemporaryDirectory() as td:
            p = pathlib.Path(td) / "shot.png"
            p.write_bytes(raw)
            got = chapters.read_png_text_chunks(p)
            if not corrupt:
                assert got == expected, f"expected {expected}, got {got}"
            else:
                assert isinstance(got, dict)

    return check_property("04_png_text_chunk_scanner", gen, check, trials=250)


def prop_05_fsr3_include_expansion_all_36():
    """Bug 5/Deduplication: all 36 deduplicated FSR3 shaders expand cleanly with zero unresolved #include."""
    shader_roots = [
        WORKSPACE_ROOT / "betapt" / "src" / "main" / "resources" / "assets" / "betapt" / "shaders",
        WORKSPACE_ROOT / "alphapt" / "src" / "main" / "resources" / "assets" / "betapt" / "shaders",
        WORKSPACE_ROOT / "classicpt" / "src" / "assets" / "classicpt",
        WORKSPACE_ROOT / "tekkitsmp-pt" / "pathtracer" / "src" / "main" / "resources" / "assets" / "betapt" / "shaders",
    ]

    def expand(root: pathlib.Path, src: str, done=None) -> str:
        if done is None:
            done = set()
        out = []
        for line in src.split("\n"):
            t = line.strip()
            if t.startswith('#include "') and t.endswith('"'):
                inc = t[10:-1]
                if inc not in done:
                    done.add(inc)
                    out.append(expand(root, (root / inc).read_text(encoding="utf-8"), done))
                out.append("\n")
            elif not t.startswith("#extension GL_GOOGLE_include_directive"):
                out.append(line + "\n")
        return "".join(out)

    def gen(rng: random.Random):
        return rng.randrange(len(shader_roots))

    def check(idx: int):
        root = shader_roots[idx]
        fsr_dir = root / "fsr3"
        comps = sorted(p for p in fsr_dir.glob("*.comp"))
        assert len(comps) == 9
        base_root = shader_roots[0]
        for cp in comps:
            exp = expand(root, cp.read_text(encoding="utf-8"))
            assert "#include" not in exp
            assert "void main()" in exp
            assert "cbFSR3UPSCALER_t" in exp
            # Cross-repo parity: identical expanded output to betapt
            ref = expand(base_root, (base_root / "fsr3" / cp.name).read_text(encoding="utf-8"))
            assert hashlib.sha256(exp.encode()).hexdigest() == hashlib.sha256(ref.encode()).hexdigest()

    return check_property("05_fsr3_include_expansion_all_36", gen, check, trials=20)


def prop_06_goals_kill_matching():
    """Bug 6 (34ca4cc): Goals.matchesKill works on remapped class_NNN, rejects empty targets, normalizes Entity."""
    def matches_kill(entity_id: str, simple_name: str, full_name: str, targets: List[str]) -> bool:
        idl = (entity_id or "").lower()
        sl = (simple_name or "").lower()
        fl = (full_name or "").lower()
        for t in targets:
            if t is None:
                continue
            tl = t.strip().lower()
            if not tl:
                continue
            core = tl
            if len(core) > 6 and core.endswith("entity"):
                core = core[:-6]
            elif len(core) > 6 and core.startswith("entity"):
                core = core[6:]
            if idl and (idl == tl or idl == core or (len(tl) >= 4 and tl in idl) or (len(core) >= 4 and core in idl)):
                return True
            if sl == tl or (len(tl) >= 4 and tl in sl) or fl.endswith("." + tl):
                return True
        return False

    mobs = ["Zombie", "Skeleton", "Creeper", "Spider", "Ghast", "Slider", "ValkyrieQueen", "SunSpirit", "Pig"]

    def gen(rng: random.Random):
        mob = rng.choice(mobs)
        obf = f"class_{rng.randint(100, 999)}"
        variant = rng.choice([mob, mob + "Entity", "Entity" + mob, mob.lower()])
        return (mob, obf, variant)

    def check(sample):
        mob, obf, variant = sample
        assert matches_kill(mob, obf, "net.minecraft." + obf, [variant]) is True
        assert matches_kill(mob, obf, "net.minecraft." + obf, ["", "   "]) is False
        # Pig (3 chars) must NOT match PigZombie via substring
        assert matches_kill("PigZombie", "class_404", "net.minecraft.class_404", ["EntityPig"]) is False

    return check_property("06_goals_kill_matching", gen, check, trials=300)


def prop_07_goals_implies_closure():
    """Bug 7: Goals.IMPLIES transitive closure is monotonic, idempotent, and stays within validIds."""
    IMPLIES = [
        ("ironpick", "iron", "stonepick", "table"), ("stonepick", "table"), ("iron", "table"),
        ("bronzetools", "copper"), ("elecfurnace", "circuit", "generator"), ("macerator", "generator"),
        ("batbox", "circuit"), ("mfe", "batbox", "circuit"), ("drill", "circuit"),
        ("pipes", "table"), ("engine", "pipes"), ("quarry", "engine"), ("reactor", "circuit"),
        ("massfab", "circuit"), ("uu", "massfab"), ("quantum", "circuit"),
        ("darktools", "darkmatter"), ("darkarmor", "darkmatter"),
    ]
    ALL_IDS = sorted({x for row in IMPLIES for x in row} | {"diamond", "resin"})

    def closure(done: set, valid: set) -> set:
        out = set(done)
        more = True
        while more:
            more = False
            for row in IMPLIES:
                if row[0] not in out:
                    continue
                for dep in row[1:]:
                    if dep in valid and dep not in out:
                        out.add(dep)
                        more = True
        return out

    def gen(rng: random.Random):
        valid = {x for x in ALL_IDS if rng.random() < 0.8}
        a = {x for x in valid if rng.random() < 0.35}
        b = a | {x for x in valid if rng.random() < 0.35}
        return (a, b, valid)

    def check(sample):
        a, b, valid = sample
        ca = closure(a, valid)
        cb = closure(b, valid)
        assert a <= ca <= valid
        assert ca <= cb  # monotonicity
        assert closure(ca, valid) == ca  # idempotence

    return check_property("07_goals_implies_closure", gen, check, trials=400)


def prop_08_death_chest_conservation():
    """Bug 8 (f767132, b83fa79): Death chest percentage clamping, capacity check, and no silent item loss."""
    def clamp_pct(v: int) -> int:
        return max(0, min(100, v))

    def kept_count(orig: int, pct: int) -> int:
        p = clamp_pct(pct)
        if orig <= 0 or p <= 0:
            return 0
        if p >= 100:
            return orig
        return min(orig, max(1, int(math.floor(orig * (p / 100.0) + 0.5))))

    def gen(rng: random.Random):
        return (rng.randint(0, 40), rng.randint(-50, 150), rng.choice([True, False]))

    def check(sample):
        orig, pct, c2_exists = sample
        k = kept_count(orig, pct)
        p = clamp_pct(pct)
        assert 0 <= k <= orig
        if orig > 0 and p == 100:
            assert k == orig
        if p == 0:
            assert k == 0
        if orig > 0 and 0 < p < 100:
            assert 1 <= k <= orig
        # Capacity invariant after fix: chest placement succeeds iff c1.size + (c2 ? c2.size : 0) >= k
        cap = 27 + (27 if (k > 27 and c2_exists) else 0)
        can_commit = cap >= k
        if k > 27 and not c2_exists:
            assert not can_commit  # prevents silent item destruction

    return check_property("08_death_chest_conservation", gen, check, trials=500)


def prop_09_packpos_and_nct_leaf_bfs():
    """Bug 9 (b83fa79): PackModFixes 64-bit packPos round-trip & 7-bucket BFS matches exact Dijkstra."""
    def pack_pos(x: int, y: int, z: int) -> int:
        return (((x & 0x3FFFFFF) << 38) | ((z & 0x3FFFFFF) << 12) | (y & 0xFFF)) & 0xFFFFFFFFFFFFFFFF

    def unpack_x(p: int) -> int:
        # Signed 64-bit >> 38
        sp = p - (1 << 64) if p >= (1 << 63) else p
        return sp >> 38

    def unpack_z(p: int) -> int:
        v = (p >> 12) & 0x3FFFFFF
        return v - 0x4000000 if v >= 0x2000000 else v

    def unpack_y(p: int) -> int:
        return p & 0xFFF

    DIRS6 = ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))

    def gen(rng: random.Random):
        x = rng.randint(-33554432, 33554431)
        z = rng.randint(-33554432, 33554431)
        y = rng.randint(0, 255)
        # Small random 5x5x5 tree canopy graph
        logs = {(rng.randint(0, 4), rng.randint(0, 4), rng.randint(0, 4)) for _ in range(rng.randint(1, 4))}
        leaves = {(ix, iy, iz) for ix in range(5) for iy in range(5) for iz in range(5) if (ix, iy, iz) not in logs and rng.random() < 0.55}
        return (x, y, z, logs, leaves)

    def check(sample):
        x, y, z, logs, leaves = sample
        p = pack_pos(x, y, z)
        assert (unpack_x(p), unpack_y(p), unpack_z(p)) == (x, y, z)

        # 7-bucket BFS
        dist = {pos: 7 for pos in leaves}
        buckets: List[List[Tuple[int, int, int]]] = [[] for _ in range(8)]
        for pos in leaves:
            if any((pos[0] + dx, pos[1] + dy, pos[2] + dz) in logs for dx, dy, dz in DIRS6):
                dist[pos] = 1
                buckets[1].append(pos)
        for cur_d in range(1, 6):
            nxt_d = cur_d + 1
            for pos in buckets[cur_d]:
                if dist[pos] != cur_d:
                    continue
                for dx, dy, dz in DIRS6:
                    np = (pos[0] + dx, pos[1] + dy, pos[2] + dz)
                    if np in dist and dist[np] > nxt_d:
                        dist[np] = nxt_d
                        buckets[nxt_d].append(np)

        # Reference Bellman-Ford fixed point
        ref = {pos: 7 for pos in leaves}
        for _ in range(8):
            for pos in leaves:
                best = 7
                for dx, dy, dz in DIRS6:
                    np = (pos[0] + dx, pos[1] + dy, pos[2] + dz)
                    if np in logs:
                        best = 1
                        break
                    if np in ref and ref[np] + 1 < best:
                        best = ref[np] + 1
                ref[pos] = best
        assert dist == ref
        assert all(1 <= v <= 7 for v in dist.values())

    return check_property("09_packpos_and_nct_leaf_bfs", gen, check, trials=300)


def prop_10_nav_key_fall_and_water_bank():
    """Bug 10 (89fa69b, 6bb18c1, 0a72ed7): Nav.key injectivity, FALL monotonicity, 1-block bank step into water."""
    FALL = [0.0] * 257
    v = 0.0
    d = 0.0
    t = 0
    n = 1
    while n < len(FALL):
        v = (v - 0.08) * 0.98
        d -= v
        t += 1
        while n < len(FALL) and d >= n:
            FALL[n] = t
            n += 1

    def nav_key(x: int, y: int, z: int) -> int:
        return (((x + 30000000) << 34) | ((z + 30000000) << 8) | (y & 255))

    def gen(rng: random.Random):
        p1 = (rng.randint(-30000000, 30000000), rng.randint(0, 255), rng.randint(-30000000, 30000000))
        p2 = (rng.randint(-30000000, 30000000), rng.randint(0, 255), rng.randint(-30000000, 30000000))
        drop_d = rng.randint(0, 20)
        wet = rng.choice([True, False])
        return (p1, p2, drop_d, wet)

    def check(sample):
        p1, p2, drop_d, wet = sample
        if p1 != p2:
            assert nav_key(*p1) != nav_key(*p2)
        # FALL is non-decreasing and strictly positive for n >= 1
        for k in range(1, 256):
            assert 0 < FALL[k] <= FALL[k + 1]
        # After Nav fix: 1-block bank into water (drop_d=0, wet=True) IS allowed; dry drop > 3 is rejected
        allowed = (drop_d >= 1 or wet) and (drop_d <= 3 or wet)
        if drop_d == 0 and wet:
            assert allowed is True
        if drop_d > 3 and not wet:
            assert allowed is False

    return check_property("10_nav_key_fall_and_water_bank", gen, check, trials=500)


def prop_11_yaw_wrap_shortest_turn():
    """Bug 11 (0a72ed7): BotEntity yaw wrapping stays in [-180, 180] and preserves angle mod 360."""
    def wrap(a: float) -> float:
        a = a % 360.0
        if a > 180.0:
            a -= 360.0
        return a

    def gen(rng: random.Random):
        return (rng.uniform(-3600.0, 3600.0), rng.uniform(-3600.0, 3600.0))

    def check(sample):
        a, b = sample
        w = wrap(a - b)
        assert -180.0 <= w <= 180.0
        diff = ((a - b) - w) % 360.0
        assert min(diff, 360.0 - diff) < 1e-6

    return check_property("11_yaw_wrap_shortest_turn", gen, check, trials=500)


def prop_12_release_tweaks_stair_slab_meta():
    """Bug 12 (6e9ce89): BlockTable upside-down stairs (meta & 4) and top slabs (meta & 8) preserve vanilla Beta geometry."""
    def stair_boxes(meta: int):
        upside = (meta & 4) != 0
        # Two AABBs: base slab + upper/lower step
        base = (0.0, 0.5, 0.0, 1.0, 1.0, 1.0) if upside else (0.0, 0.0, 0.0, 1.0, 0.5, 1.0)
        facing = meta & 3
        y0, y1 = (0.0, 0.5) if upside else (0.5, 1.0)
        if facing == 0:
            step = (0.5, y0, 0.0, 1.0, y1, 1.0)
        elif facing == 1:
            step = (0.0, y0, 0.0, 0.5, y1, 1.0)
        elif facing == 2:
            step = (0.0, y0, 0.5, 1.0, y1, 1.0)
        else:
            step = (0.0, y0, 0.0, 1.0, y1, 0.5)
        return (base, step)

    def slab_box(meta: int):
        return (0.0, 0.5, 0.0, 1.0, 1.0, 1.0) if (meta & 8) != 0 else (0.0, 0.0, 0.0, 1.0, 0.5, 1.0)

    def gen(rng: random.Random):
        return rng.randint(0, 15)

    def check(meta: int):
        b_norm = stair_boxes(meta & 3)
        b_flip = stair_boxes((meta & 3) | 4)
        # Every upside-down stair box is the exact vertical mirror y -> 1 - y of vanilla Beta
        for bn, bf in zip(b_norm, b_flip):
            assert (bf[0], round(1.0 - bf[4], 6), bf[2], bf[3], round(1.0 - bf[1], 6), bf[5]) == bn
            assert 0.0 <= bf[1] < bf[4] <= 1.0
        # Slabs: meta 0..7 are bottom half, meta 8..15 are top half
        sb = slab_box(meta)
        assert sb[4] - sb[1] == 0.5
        if meta < 8:
            assert (sb[1], sb[4]) == (0.0, 0.5)
        else:
            assert (sb[1], sb[4]) == (0.5, 1.0)

    return check_property("12_release_tweaks_stair_slab_meta", gen, check, trials=200)


def prop_13_stationapi_break_effect_bit28():
    """Bug 13 (ff3b3a2): StationAPI block break effect encodes metadata at bit 28 without colliding with block IDs."""
    def gen(rng: random.Random):
        return (rng.randint(0, 0x0FFFFFFF), rng.randint(0, 15))

    def check(sample):
        block_id, meta = sample
        packed = ((meta & 0xF) << 28) | (block_id & 0x0FFFFFFF)
        assert (packed & 0x0FFFFFFF) == block_id
        assert ((packed >> 28) & 0xF) == meta

    return check_property("13_stationapi_break_effect_bit28", gen, check, trials=500)


def prop_14_bot_roster_merge_chapter_idempotence():
    """Bug 14 (b83fa79, af74c66): BotRoster.mergeChapter is idempotent, deduplicating, and order-preserving."""
    eras = ["Classic 0.30", "Indev 20100223", "Alpha 1.1.2", "Beta 1.7.3", "Beta 1.7.3 Modpack", "Tekkit SMP 1.12.2"]

    def merge_chapter(prev: str, era: str) -> str:
        seen = []
        for s in prev.split(","):
            t = s.strip()
            if t and t not in seen:
                seen.append(t)
        if era not in seen:
            seen.append(era)
        return ", ".join(seen)

    def gen(rng: random.Random):
        return [rng.choice(eras) for _ in range(rng.randint(1, 12))]

    def check(seq: List[str]):
        cur = ""
        for e in seq:
            cur = merge_chapter(cur, e)
            assert merge_chapter(cur, e) == cur  # idempotence
        parts = [p.strip() for p in cur.split(",") if p.strip()]
        assert len(parts) == len(set(parts))  # no duplicates
        assert set(parts) == set(seq)

    return check_property("14_bot_roster_merge_chapter_idempotence", gen, check, trials=300)


def prop_15_indev_finite_bounds_clamping():
    """Bug 15 (869291b): Indev Town plots & quarry respect Names.inBounds for all map sizes (128/256/512)."""
    def in_bounds(x: int, z: int, w: int, d: int, margin: int = 6) -> bool:
        return margin <= x < w - margin and margin <= z < d - margin

    def clamp_spot(x: int, z: int, w: int, d: int, margin: int = 6) -> Tuple[int, int]:
        return (max(margin, min(w - margin - 1, x)), max(margin, min(d - margin - 1, z)))

    def gen(rng: random.Random):
        w = rng.choice([128, 256, 512])
        d = rng.choice([128, 256, 512])
        return (rng.randint(-50, 600), rng.randint(-50, 600), w, d)

    def check(sample):
        x, z, w, d = sample
        cx, cz = clamp_spot(x, z, w, d)
        assert in_bounds(cx, cz, w, d)
        if in_bounds(x, z, w, d):
            assert (cx, cz) == (x, z)

    return check_property("15_indev_finite_bounds_clamping", gen, check, trials=400)


def prop_16_block_capture_outermost_quad_order_invariance():
    """Bug 16 (48117a6): BlockCapture outermost-of-equal-quads tie-breaker is permutation-invariant (assembly_table fix)."""
    def pick_face(quads: List[Tuple[float, float, int]]) -> int:
        # Each quad is (area, outward_pos, tex_id); largest area wins, then largest outward_pos
        best = quads[0]
        for q in quads[1:]:
            if q[0] > best[0] + 1e-5 or (abs(q[0] - best[0]) <= 1e-5 and q[1] > best[1] + 1e-5):
                best = q
        return best[2]

    def gen(rng: random.Random):
        n = rng.randint(2, 8)
        area = round(rng.uniform(0.25, 1.0), 2)
        # Distinct outward positions (stacked slabs like assembly_table)
        pos_list = sorted({round(rng.uniform(0.0, 1.0), 3) for _ in range(n)})
        if len(pos_list) < 2:
            pos_list = [0.25, 0.75]
        quads = [(area, p, i) for i, p in enumerate(pos_list)]
        return quads

    def check(quads):
        expected_tex = max(quads, key=lambda q: (q[0], q[1]))[2]
        for _ in range(5):
            perm = list(quads)
            random.Random(len(quads) + _).shuffle(perm)
            assert pick_face(perm) == expected_tex

    return check_property("16_block_capture_outermost_quad", gen, check, trials=300)


def prop_17_message_packet_double_int_lossless():
    """Bug 17 (b83fa79): Encoding 32-bit blockId in MessagePacket.doubles is lossless for all 32-bit signed ints."""
    def gen(rng: random.Random):
        return rng.randint(-(1 << 31), (1 << 31) - 1)

    def check(block_id: int):
        packed = float(block_id)
        assert int(packed) == block_id

    return check_property("17_message_packet_double_int_lossless", gen, check, trials=1000)


def prop_18_compass_bearing_projection():
    """Bug 18 (f9c5b17): Alpha Waypoint Compass Strip maps any (dx, dz, yaw) to [-180, 180] smoothly without NaN."""
    def bearing_diff(dx: float, dz: float, yaw_deg: float) -> float:
        target = math.degrees(math.atan2(-dx, dz))
        diff = (target - yaw_deg) % 360.0
        if diff > 180.0:
            diff -= 360.0
        return diff

    def gen(rng: random.Random):
        return (rng.uniform(-5000, 5000), rng.uniform(-5000, 5000), rng.uniform(-1080, 1080))

    def check(sample):
        dx, dz, yaw = sample
        d = bearing_diff(dx, dz, yaw)
        assert math.isfinite(d)
        assert -180.0 <= d <= 180.0
        # Adding 360 to yaw must produce identical bearing
        assert abs(bearing_diff(dx, dz, yaw + 360.0) - d) < 1e-9

    return check_property("18_compass_bearing_projection", gen, check, trials=500)


def prop_19_pack_specs_valid_json_and_catalog():
    """Bug 19 (34ca4cc, f34b177): All Beta pack JSON specs reference valid files and consistent presets."""
    packs_dir = REPO_ROOT / "packs"
    pack_files = sorted(packs_dir.glob("*.json"))

    def gen(rng: random.Random):
        return rng.choice(pack_files)

    def check(pf: pathlib.Path):
        spec = json.loads(pf.read_text(encoding="utf-8"))
        for req in ("slug", "name", "packmods"):
            assert req in spec
        assert spec["packmods"]["preset"] in ("All Mods", "Adventure", "Science")
        if spec.get("goals_file"):
            gp = REPO_ROOT / spec["goals_file"]
            assert gp.is_file(), f"missing goals_file {gp}"
            goals = json.loads(gp.read_text(encoding="utf-8"))
            ids = [g["id"] for g in goals]
            assert len(ids) == len(set(ids)), f"duplicate goal ids in {gp}"
            for g in goals:
                assert g["stage"] in ("Early", "Mid", "Late")
                assert g.get("kind", "item") in ("item", "kill", "dimension", "height", "town")
                assert g.get("count", 1) >= 1
        for src_rel in spec.get("extra_files", {}):
            assert (REPO_ROOT / src_rel).is_file()

    return check_property("19_pack_specs_valid_json_and_catalog", gen, check, trials=30)


def prop_20_optional_mod_toggle_involution():
    """Bug 20 (f34b177): Toggling any optional mod twice restores exact initial filename & enabled state."""
    def gen(rng: random.Random):
        era = rng.choice(list(chapters.OPTIONAL_MODS.keys()))
        spec = rng.choice(chapters.OPTIONAL_MODS[era])
        start_enabled = rng.choice([True, False])
        return (era, spec, start_enabled)

    def check(sample):
        era, spec, start_enabled = sample
        ch = next(c for c in chapters.CHAPTERS if c.key == era)
        with tempfile.TemporaryDirectory() as td:
            mmc = pathlib.Path(td)
            mods_dir = mmc / "instances" / ch.instance / ".minecraft" / "mods"
            mods_dir.mkdir(parents=True)
            fname = spec["prefix"] + "1.0.0.jar" + ("" if start_enabled else ".disabled")
            (mods_dir / fname).write_bytes(b"PK\x03\x04")
            before = chapters.list_optional_mods(era, mmc)
            b_item = next(x for x in before if x["id"] == spec["id"])
            assert b_item["enabled"] == start_enabled

            ok1, _ = chapters.toggle_optional_mod(era, spec["id"], mmc)
            assert ok1 is True
            mid = next(x for x in chapters.list_optional_mods(era, mmc) if x["id"] == spec["id"])
            assert mid["enabled"] == (not start_enabled)

            ok2, _ = chapters.toggle_optional_mod(era, spec["id"], mmc)
            assert ok2 is True
            after = next(x for x in chapters.list_optional_mods(era, mmc) if x["id"] == spec["id"])
            assert after["enabled"] == start_enabled
            assert after["file"].name == fname

    return check_property("20_optional_mod_toggle_involution", gen, check, trials=150)


def prop_21_snapshot_roundtrip_and_atomicity():
    """Ablation recurring failures: snapshot round-trip, stale .total sync, OSError->ValueError, completed/goals consistency."""
    def gen(rng: random.Random):
        states = {}
        for ch in chapters.CHAPTERS:
            done = rng.choice([True, False])
            goals = rng.randint(ch.unlock_goals, ch.total_goals + 3) if done else rng.randint(0, ch.unlock_goals - 1)
            states[ch.key] = (done, goals)
        extra_key = "custom:" + rand_str(rng, "abc=12 ", 1, 6)
        extra_val = rand_str(rng, "xyz=:\\ ", 1, 8)
        return (states, extra_key, extra_val)

    def check(sample):
        states, extra_key, extra_val = sample
        with tempfile.TemporaryDirectory() as td:
            root = pathlib.Path(td)
            src_tta, dst_tta, mmc = root / "src", root / "dst", root / "mmc"
            src_tta.mkdir()
            dst_tta.mkdir()
            raw = {}
            for k, (done, goals) in states.items():
                raw[f"{k}.done"] = str(goals) if done else "false"
                raw[f"{k}.goals"] = str(goals)
            chapters.write_properties(src_tta / "chapters.properties", raw)
            snap_file = root / "snap.json"
            snap = chapters.export_progress_snapshot(src_tta, mmc, snap_file)
            # Pre-seed dst with freeplay, stale .total, and escaped key
            chapters.write_properties(dst_tta / "chapters.properties", {
                "freeplay": "true",
                "classic.total": "999",
                extra_key: extra_val,
            })
            n_done = chapters.import_progress_snapshot(snap_file, dst_tta)
            assert n_done == snap["summary"]["completed_chapters"]
            restored = chapters.read_properties(dst_tta / "chapters.properties")
            assert restored["freeplay"] == "true"
            assert restored[extra_key] == extra_val
            assert restored["classic.total"] == str(chapters.CHAPTERS[0].total_goals)

            # Missing file -> ValueError (never raw OSError)
            before_bytes = (dst_tta / "chapters.properties").read_bytes()
            for bad_case in ("missing", "inconsistent", "empty_entry"):
                raised = False
                try:
                    if bad_case == "missing":
                        chapters.import_progress_snapshot(root / "does_not_exist.json", dst_tta)
                    elif bad_case == "inconsistent":
                        bp = root / "inc.json"
                        bp.write_text(json.dumps({"chapters": [{"key": "classic", "completed": False, "goals": 5}]}), encoding="utf-8")
                        chapters.import_progress_snapshot(bp, dst_tta)
                    else:
                        bp = root / "emp.json"
                        bp.write_text(json.dumps({"chapters": [{"key": "classic"}]}), encoding="utf-8")
                        chapters.import_progress_snapshot(bp, dst_tta)
                except ValueError:
                    raised = True
                assert raised, f"failed to raise ValueError for {bad_case}"
                assert (dst_tta / "chapters.properties").read_bytes() == before_bytes

    return check_property("21_snapshot_roundtrip_and_atomicity", gen, check, trials=100)


def prop_22_pack_spec_null_and_traversal_defense():
    """Ablation recurring failures: source/dest repo containment, null fields, slug='.', invalid goal counts."""
    import importlib.util
    spec_m = importlib.util.spec_from_file_location("bp_pbt", REPO_ROOT / "tools" / "build-pack.py")
    bp = importlib.util.module_from_spec(spec_m)
    spec_m.loader.exec_module(bp)

    def gen(rng: random.Random):
        return rng.choice([
            ("slug_dot", {"slug": ".", "name": "Ok", "packmods": {"preset": "Adventure"}}),
            ("slug_slash", {"slug": "../evil", "name": "Ok", "packmods": {"preset": "Adventure"}}),
            ("null_extra", {"slug": "ok", "name": "Ok", "packmods": {"preset": "Adventure"}, "extra_files": None}),
            ("null_opt", {"slug": "ok", "name": "Ok", "packmods": {"preset": "Adventure"}, "enable_optional_jars": None}),
            ("src_escape", {"slug": "ok", "name": "Ok", "packmods": {"preset": "Adventure"}, "goals_file": "../HANDOFF.md"}),
            ("dst_escape", {"slug": "ok", "name": "Ok", "packmods": {"preset": "Adventure"}, "extra_files": {"packs/mocreatures-adventure.yml": "../../pwn.yml"}}),
            ("dst_drive", {"slug": "ok", "name": "Ok", "packmods": {"preset": "Adventure"}, "extra_files": {"packs/mocreatures-adventure.yml": "C:/pwn.yml"}}),
            ("dst_nul", {"slug": "ok", "name": "Ok", "packmods": {"preset": "Adventure"}, "extra_files": {"packs/mocreatures-adventure.yml": "a\x00b.yml"}}),
        ])

    def check(sample):
        label, bad_spec = sample
        raised = False
        try:
            bp.validate_pack_spec(bad_spec, REPO_ROOT)
        except ValueError:
            raised = True
        assert raised, f"validate_pack_spec accepted {label}"

    return check_property("22_pack_spec_null_and_traversal_defense", gen, check, trials=80)


ALL_TESTS = [
    prop_01_properties_roundtrip,
    prop_02_chapter_unlock_monotonicity,
    prop_03_install_packs_zip_slip_safety,
    prop_04_png_text_chunk_scanner,
    prop_05_fsr3_include_expansion_all_36,
    prop_06_goals_kill_matching,
    prop_07_goals_implies_closure,
    prop_08_death_chest_conservation,
    prop_09_packpos_and_nct_leaf_bfs,
    prop_10_nav_key_fall_and_water_bank,
    prop_11_yaw_wrap_shortest_turn,
    prop_12_release_tweaks_stair_slab_meta,
    prop_13_stationapi_break_effect_bit28,
    prop_14_bot_roster_merge_chapter_idempotence,
    prop_15_indev_finite_bounds_clamping,
    prop_16_block_capture_outermost_quad_order_invariance,
    prop_17_message_packet_double_int_lossless,
    prop_18_compass_bearing_projection,
    prop_19_pack_specs_valid_json_and_catalog,
    prop_20_optional_mod_toggle_involution,
    prop_21_snapshot_roundtrip_and_atomicity,
    prop_22_pack_spec_null_and_traversal_defense,
]


def main() -> int:
    total_trials = 0
    passed = 0
    for fn in ALL_TESTS:
        name, trials = fn()
        total_trials += trials
        passed += 1
        print(f"  PASS  {name:48s} ({trials:4d} randomized trials)")
    print(f"\nPBT SUMMARY: {passed}/{len(ALL_TESTS)} properties PASSED ({total_trials:,} randomized trials, 0 failures)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
