#!/usr/bin/env python3
"""Resets the Beta PT modpack server's world, keeping the players' progress. Run on the server (reset-pi-world.ps1
copies it there and runs it).

  python3 reset_world.py --dir ~/minecraft-beta-modded/betapt-server --service mcs-modpack --upload /tmp/reset

1. Stops the server and backs up the whole world folder (it is moved, never deleted), mods, config and
   server.properties into backup-reset-<date>/.
2. Installs the pack's EE Balance jar from the upload and adds any server mod the folder lacks (other jars are left
   as they are), turns the death chest on, spawn-monsters=true (Easy: Beta servers have no other difficulty than
   Easy or Peaceful) and turns every Mo' Creatures mob off (vanilla cows, pigs, sheep, chickens, squid stay).
3. Starts the server to make a new world, stops it, and puts back each player's file (moved to the new spawn, on the
   ground), their Aether accessories and goal progress; other world data is listed, and stays in the backup.
4. Starts it again and reports: mod blocks found in the new chunks, entities, errors.
If the server doesn't start, everything is put back as it was.

--local "<java command>" runs the server directly instead of systemctl (for testing).
"""
import argparse, gzip, io, os, re, shutil, struct, subprocess, sys, threading, time, zlib
from pathlib import Path

VANILLA_KEYS = {"sheepfreq", "cowfreq", "pigfreq", "chickenfreq", "squidfreq"}  # Mo' handles these vanilla mobs too
MOC_MOBS = ["werewolffreq", "ogrefreq", "fogrefreq", "cogrefreq", "wraithfreq", "fwraithfreq", "wwolffreq", "ratfreq",
            "hellratfreq", "mummyfreq", "scorpionfreq", "lionfreq", "bearfreq", "pbearfreq", "boarfreq", "foxfreq",
            "crocodilefreq", "hippofreq", "horsefreq", "birdfreq", "bunnyfreq", "duckfreq", "deerfreq", "kittyfreq",
            "micefreq", "elephantfreq", "zebrafreq", "giraffefreq", "camelfreq", "turtlefreq", "colliefreq", "sharkfreq",
            "dolphinfreq", "fishfreq", "rayfreq", "spawnpiranha"]
WORLD_ONLY_DATA = ("eebalance-worldgen", "nyalib_networks", "eebalance-chunkloaders", "map_", "idcounts", "villages")


def say(*a):
    print(*a, flush=True)


# ------------------------------------------------------------------ NBT (Beta's, plus StationAPI's long arrays)

def read_payload(f, t):
    if t == 1: return struct.unpack(">b", f.read(1))[0]
    if t == 2: return struct.unpack(">h", f.read(2))[0]
    if t == 3: return struct.unpack(">i", f.read(4))[0]
    if t == 4: return struct.unpack(">q", f.read(8))[0]
    if t == 5: return struct.unpack(">f", f.read(4))[0]
    if t == 6: return struct.unpack(">d", f.read(8))[0]
    if t == 7: return f.read(struct.unpack(">i", f.read(4))[0])
    if t == 8: return f.read(struct.unpack(">H", f.read(2))[0]).decode("utf-8", "surrogateescape")
    if t == 9:
        et, n = f.read(1)[0], struct.unpack(">i", f.read(4))[0]
        return ("list", et, [read_payload(f, et) for _ in range(n)])
    if t == 10:
        out = {}
        while True:
            et = f.read(1)[0]
            if et == 0: return out
            name = f.read(struct.unpack(">H", f.read(2))[0]).decode("utf-8", "surrogateescape")
            out[name] = (et, read_payload(f, et))
    if t == 11: n = struct.unpack(">i", f.read(4))[0]; return list(struct.unpack(">%di" % n, f.read(4 * n)))
    if t == 12: n = struct.unpack(">i", f.read(4))[0]; return list(struct.unpack(">%dq" % n, f.read(8 * n)))
    raise ValueError("NBT tag %d" % t)


def write_payload(f, t, v):
    if t == 1: f.write(struct.pack(">b", v))
    elif t == 2: f.write(struct.pack(">h", v))
    elif t == 3: f.write(struct.pack(">i", v))
    elif t == 4: f.write(struct.pack(">q", v))
    elif t == 5: f.write(struct.pack(">f", v))
    elif t == 6: f.write(struct.pack(">d", v))
    elif t == 7: f.write(struct.pack(">i", len(v))); f.write(v)
    elif t == 8: b = v.encode("utf-8", "surrogateescape"); f.write(struct.pack(">H", len(b))); f.write(b)
    elif t == 9:
        _, et, items = v; f.write(bytes([et])); f.write(struct.pack(">i", len(items)))
        for x in items: write_payload(f, et, x)
    elif t == 10:
        for name, (et, x) in v.items():
            b = name.encode("utf-8", "surrogateescape"); f.write(bytes([et])); f.write(struct.pack(">H", len(b))); f.write(b)
            write_payload(f, et, x)
        f.write(b"\0")
    elif t == 11: f.write(struct.pack(">i%di" % len(v), len(v), *v))
    elif t == 12: f.write(struct.pack(">i%dq" % len(v), len(v), *v))


def parse(raw):
    f = io.BytesIO(raw)
    t = f.read(1)[0]
    name = f.read(struct.unpack(">H", f.read(2))[0]).decode()
    return t, name, read_payload(f, t)


def load_gz(path):
    return parse(gzip.decompress(Path(path).read_bytes()))


def save_gz(path, root):
    t, name, value = root
    f = io.BytesIO()
    b = name.encode(); f.write(bytes([t])); f.write(struct.pack(">H", len(b))); f.write(b)
    write_payload(f, t, value)
    Path(path).write_bytes(gzip.compress(f.getvalue()))


def chunks(region_dir):
    for r in sorted(Path(region_dir).glob("*.mcr")):
        data = r.read_bytes()
        for i in range(1024):
            off = int.from_bytes(data[4 * i:4 * i + 3], "big") * 4096
            if not off or off + 5 > len(data): continue
            n = int.from_bytes(data[off:off + 4], "big")
            raw = data[off + 5:off + 4 + n]
            try:
                raw = zlib.decompress(raw) if data[off + 4] == 2 else gzip.decompress(raw)
                yield parse(raw)[2]["Level"][1]
            except Exception:
                continue


def block_at(level, x, y, z):
    """The block name at chunk-local x, world y, chunk-local z, or None."""
    sections = level.get("stationapi:sections")
    if not sections: return None
    for s in sections[1][2]:
        if s["y"][1] != y >> 4: continue
        bs = s["block_states"][1]
        palette = [p["Name"][1] for p in bs["palette"][1][2]]
        if len(palette) == 1 or "data" not in bs: return palette[0]
        bits = max(4, (len(palette) - 1).bit_length())
        per = 64 // bits
        idx = ((y & 15) << 8) | (z << 4) | x
        word = bs["data"][1][idx // per] & 0xFFFFFFFFFFFFFFFF
        return palette[(word >> ((idx % per) * bits)) & ((1 << bits) - 1)]
    return "minecraft:air"


def safe_spot(world, sx, sz):
    """(x, y, z) on solid ground at or near the spawn, open to the sky (not in a tree, water or lava). Read from the
    blocks themselves: the saved height maps can predate the trees and grass."""
    levels = {(c["xPos"][1], c["zPos"][1]): c for c in chunks(Path(world) / "region")}
    clear = ("air", "short_grass", "tall_grass", "grass", "fern", "dead_bush", "dandelion", "poppy", "rose",
             "brown_mushroom", "red_mushroom", "snow", "sugar_cane")  # walked through ("grass" is the plant; ground is grass_block)
    bad = ("water", "lava", "leaves", "log", "cactus", "fire")
    for r in range(0, 48):
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                if max(abs(dx), abs(dz)) != r: continue
                x, z = sx + dx, sz + dz
                c = levels.get((x >> 4, z >> 4))
                if not c: continue
                for y in range(126, 1, -1):
                    name = block_at(c, x & 15, y, z & 15) or "air"
                    if name.split(":")[-1] in clear: continue
                    if not any(b in name for b in bad):
                        return x + 0.5, y + 1.1, z + 0.5, name
                    break  # a tree, water or lava on top here: try the next column
    return sx + 0.5, 100.0, sz + 0.5, None


# ------------------------------------------------------------------ the server

class Server:
    def __init__(self, a):
        self.a, self.dir, self.proc, self.lines = a, Path(a.dir), None, []

    def logs(self):
        return [p for p in (self.dir / "server.log", self.dir / "logs" / "latest.log") if p.exists()]

    def start(self, timeout=1200):
        self.mark = {p: p.stat().st_size for p in self.logs()}
        self.lines = []
        if self.a.local:
            self.proc = subprocess.Popen(self.a.local, shell=True, cwd=self.dir, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                         stderr=subprocess.STDOUT, text=True, errors="replace")
            threading.Thread(target=lambda p=self.proc: [self.lines.append(l) for l in p.stdout], daemon=True).start()
        else:
            subprocess.run(["sudo", "systemctl", "start", self.a.service], check=True)
        end = time.time() + timeout
        last = time.time()
        while time.time() < end:
            new = self.new_text()
            if re.search(r"Done \(", new): return True
            if self.a.local and self.proc.poll() is not None: return False
            if not self.a.local and time.time() - last > 20:
                last = time.time()
                if subprocess.run(["systemctl", "is-active", "--quiet", self.a.service]).returncode != 0 and "Done" not in new:
                    time.sleep(20)
                    if subprocess.run(["systemctl", "is-active", "--quiet", self.a.service]).returncode != 0: return False
                p = re.findall(r"Preparing spawn area: (\d+%)", new)
                if p: say("   ... preparing spawn area", p[-1])
            time.sleep(3)
        return False

    def new_text(self):
        if self.a.local: return "".join(self.lines)
        out = ""
        for p in self.logs():
            data = p.read_bytes()
            start = self.mark.get(p, 0)
            out += data[start if len(data) >= start else 0:].decode("utf-8", "replace")
        return out

    def stop(self):
        if self.a.local:
            if self.proc and self.proc.poll() is None:
                self.proc.stdin.write("stop\n"); self.proc.stdin.flush()
                try: self.proc.wait(180)
                except subprocess.TimeoutExpired: self.proc.kill()
        else:
            subprocess.run(["sudo", "systemctl", "stop", self.a.service], check=True)
        time.sleep(5)


# ------------------------------------------------------------------ the reset

def prop(text, key, value):
    if re.search(r"(?m)^%s=.*$" % re.escape(key), text): return re.sub(r"(?m)^%s=.*$" % re.escape(key), "%s=%s" % (key, value), text)
    return text.rstrip("\n") + "\n%s=%s\n" % (key, value)


def base_name(jar):
    return re.sub(r"[-_]?\d.*$", "", Path(jar).stem).lower()


def disable_moc(d, upload):
    cfg = d / "config" / "mocreatures" / "MocreaturesCFG.yml"
    if not cfg.exists():
        cfg.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy(Path(upload) / "MocreaturesCFG.yml", cfg)
    lines, done = cfg.read_text(encoding="utf-8", errors="replace").splitlines(), set()
    values = {m.group(1): m.group(2) for m in (re.match(r"^\s*([A-Za-z_]+):\s*(\S+)\s*$", l) for l in lines) if m}
    was_off = sum(values.get(k) in ("0", "false") for k in MOC_MOBS)
    say("   Mo' Creatures before: %d of %d spawn settings already off" % (was_off, sum(k in values for k in MOC_MOBS)))
    for i, l in enumerate(lines):
        m = re.match(r"^(\s*)([A-Za-z_]+):\s*(\S+)\s*$", l)
        if m and m.group(2) in MOC_MOBS and m.group(2) not in VANILLA_KEYS:
            lines[i] = "%s%s: %s" % (m.group(1), m.group(2), "false" if m.group(3) in ("true", "false") else "0")
            done.add(m.group(2))
    cfg.write_text("\n".join(lines) + "\n", encoding="utf-8")
    say("   Mo' Creatures: %d spawn settings set to off; vanilla cows, pigs, sheep, chickens, squid left as they were" % len(done))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dir", required=True)
    ap.add_argument("--service", default="mcs-modpack")
    ap.add_argument("--upload", required=True)
    ap.add_argument("--local", default="")
    a = ap.parse_args()
    d = Path(a.dir).expanduser().resolve()
    a.dir = str(d)
    props = d / "server.properties"
    if not props.exists() or not list((d / "mods").glob("ee-balance*.jar")):
        sys.exit("No server.properties or ee-balance jar in %s: wrong folder? Nothing changed." % d)
    level = (re.search(r"(?m)^level-name=(.*)$", props.read_text()) or [None, "world"])[1].strip() or "world"
    world = d / level
    if not (world / "level.dat").exists():
        sys.exit("No world at %s. Nothing changed." % world)
    up = Path(a.upload)
    server = Server(a)
    stamp = time.strftime("%Y%m%d-%H%M%S")
    backup = d / ("backup-reset-" + stamp)

    say("== stopping the server")
    server.stop()
    say("== backing up to", backup)
    backup.mkdir()
    shutil.copytree(d / "mods", backup / "mods")
    if (d / "config").exists(): shutil.copytree(d / "config", backup / "config")
    shutil.copy(props, backup / "server.properties")
    shutil.move(str(world), str(backup / level))
    old = backup / level
    players = sorted((old / "players").glob("*.dat")) if (old / "players").exists() else []
    say("   world moved there; players in it:", ", ".join(p.stem for p in players) or "(none)")
    if (old / "players").exists() is False: say("   !! no players folder in the old world")

    def roll_back(why):
        say("!! %s: putting everything back" % why)
        server.stop()
        if world.exists(): shutil.move(str(world), str(backup / ("failed-new-world")))
        shutil.move(str(old), str(world))
        shutil.rmtree(d / "mods"); shutil.copytree(backup / "mods", d / "mods")
        if (backup / "config").exists(): shutil.rmtree(d / "config", ignore_errors=True); shutil.copytree(backup / "config", d / "config")
        shutil.copy(backup / "server.properties", props)
        ok = server.start()
        if a.local: server.stop()
        say("   old setup restored; server %s" % ("running" if ok else "did NOT start: check server.log"))
        sys.exit(1)

    try:
        say("== mods and settings")
        for j in (d / "mods").glob("ee-balance*.jar"): j.unlink()
        shutil.copy(up / "mods" / "ee-balance-1.2.0.jar", d / "mods" / "ee-balance-1.2.0.jar")
        have = {base_name(p.name) for p in (d / "mods").iterdir()}
        added = [j for j in sorted((up / "mods").glob("*.jar")) if base_name(j.name) not in have]
        for j in added: shutil.copy(j, d / "mods" / j.name)
        say("   EE Balance updated; added missing mods:", ", ".join(j.name for j in added) or "(none)")
        diff = [p.name for p in (d / "mods").iterdir() if (up / "mods" / p.name).exists() is False and base_name(p.name) in {base_name(j.name) for j in (up / "mods").glob("*.jar")} and not p.name.startswith("ee-balance")]
        if diff: say("   kept different versions already there:", ", ".join(diff))
        say("   mods now:", ", ".join(sorted(p.name for p in (d / "mods").iterdir())))
        text = props.read_text()
        for k, v in (("death-chest", "true"), ("spawn-monsters", "true")): text = prop(text, k, v)
        props.write_text(text)
        say("   death-chest=true, spawn-monsters=true (difficulty Easy)")
        disable_moc(d, up)

        say("== making the new world (this takes a while on a Pi)")
        if not server.start(): roll_back("the server did not start")
        time.sleep(30 if not a.local else 5)
        server.stop()
        if not (world / "level.dat").exists(): roll_back("no new world was made")

        say("== putting the players back")
        data = load_gz(world / "level.dat")[2]["Data"][1]
        sx, sz = data["SpawnX"][1], data["SpawnZ"][1]
        x, y, z, under = safe_spot(world, sx, sz)
        say("   new world: seed %d, spawn %d %d; players placed at %.1f %.1f %.1f (on %s)" % (data["RandomSeed"][1], sx, sz, x, y, z, under))
        (world / "players").mkdir(exist_ok=True)
        for p in players:
            root = load_gz(p)
            tags = root[2]
            items = len(tags.get("Inventory", (9, ("list", 10, [])))[1][2])
            tags["Pos"] = (9, ("list", 6, [x, y, z]))
            tags["Motion"] = (9, ("list", 6, [0.0, 0.0, 0.0]))
            tags["FallDistance"] = (5, 0.0)
            tags["Dimension"] = (3, 0)
            tags["Sleeping"] = (1, 0)
            for k in ("SpawnX", "SpawnY", "SpawnZ"): tags.pop(k, None)  # a bed in the old world
            save_gz(world / "players" / p.name, root)
            say("   %s: %d inventory stacks, health %s, moved to the new spawn" % (p.stem, items, tags.get("Health", (0, "?"))[1]))
        if (old / "accessories").exists():
            shutil.copytree(old / "accessories", world / "accessories", dirs_exist_ok=True)
            say("   accessories:", ", ".join(f.name for f in (old / "accessories").iterdir()) or "(none)")
        carried = []
        if (old / "data").exists():
            (world / "data").mkdir(exist_ok=True)
            for f in (old / "data").iterdir():
                if f.name.startswith(WORLD_ONLY_DATA): continue
                shutil.copy(f, world / "data" / f.name); carried.append(f.name)
        say("   world data carried over:", ", ".join(carried) or "(none)")
        other = [str(f.relative_to(old)) for f in old.iterdir() if f.name not in ("region", "level.dat", "level.dat_old", "session.lock", "players", "accessories", "data") and not f.name.startswith("DIM")]
        say("   left in the backup only:", ", ".join(other + ["old regions and dimensions"]))

        say("== starting the new world")
        if not server.start(): roll_back("the server did not start with the players back")
    except SystemExit:
        raise
    except Exception as e:
        import traceback; traceback.print_exc()
        roll_back("an error: %s" % e)

    time.sleep(20 if not a.local else 3)
    log = server.new_text()
    say("== report")
    m = re.findall(r"Extras: [^\n]*", log)
    say("   " + (m[-1] if m else "no Extras line in the log"))
    bad = [l for l in log.splitlines() if re.search(r"Exception|SEVERE|\[ERROR\]|crash", l, re.I) and not re.search(r"ban list|banned-|ops\.txt|white-list|ClassNotFound|Recipe viewer", l)]
    say("   errors in the server log since the reset: %d" % len(bad))
    for l in bad[:12]: say("     " + l[:220])
    if a.local: server.stop()
    blocks, entities, n = {}, {}, 0
    for c in chunks(world / "region"):
        n += 1
        names = set()
        for s in c.get("stationapi:sections", (9, ("list", 10, [])))[1][2]:
            for p in s.get("block_states", (10, {}))[1].get("palette", (9, ("list", 10, [])))[1][2]: names.add(p["Name"][1])
        for b in names: blocks[b] = blocks.get(b, 0) + 1
        for e in c.get("Entities", (9, ("list", 10, [])))[1][2]:
            eid = e.get("id", (8, "?"))[1]; entities[eid] = entities.get(eid, 0) + 1
    modded = {}
    for b, k in blocks.items():
        ns = b.split(":")[0]
        if ns != "minecraft": modded.setdefault(ns, []).append("%s (%d chunks)" % (b.split(":", 1)[1], k))
    say("   chunks generated: %d" % n)
    for ns in sorted(modded): say("   mod blocks [%s]: %s" % (ns, ", ".join(sorted(modded[ns])[:10])))
    if not modded: say("   no mod blocks found in the overworld chunks")
    say("   entities in those chunks: " + (", ".join("%s %d" % kv for kv in sorted(entities.items())) or "(none)"))
    say("== done. Old world and settings are in", backup)
    say("   to go back: sudo systemctl stop %s; mv %s %s/new-world; mv %s %s; cp %s/server.properties %s/; rm -rf %s/mods; cp -r %s/mods %s/; sudo systemctl start %s"
        % (a.service, world, backup, old, world, backup, d, d, backup, d, a.service))


if __name__ == "__main__":
    main()
