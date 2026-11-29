#!/usr/bin/env python3
"""Read-only: what generated in a server world, dimension by dimension (mod blocks, ores, entities, block entities).

  python3 scan_world.py <server folder>/world
"""
import collections, sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from reset_world import chunks  # the NBT and region reading

DIMS = [("Overworld", "region"), ("Nether", "DIM-1/region"), ("Skylands", "DIM1/region"), ("Aether", "DIM2/region")]


def main():
    world = Path(sys.argv[1])
    for name, sub in DIMS:
        region = world / sub
        if not region.exists():
            continue
        n, blocks, ores, ents, tiles = 0, collections.Counter(), collections.Counter(), collections.Counter(), collections.Counter()
        for c in chunks(region):
            n += 1
            seen = set()
            for s in c.get("stationapi:sections", (9, ("list", 10, [])))[1][2]:
                pal = s.get("block_states", (10, {}))[1].get("palette", (9, ("list", 10, [])))[1][2]
                seen |= {p["Name"][1] for p in pal}
            for b in seen:
                if not b.startswith("minecraft:"):
                    blocks[b] += 1
                elif b.endswith("_ore"):
                    ores[b.split(":")[1]] += 1
            for e in c.get("Entities", (9, ("list", 10, [])))[1][2]:
                ents[e.get("id", (8, "?"))[1]] += 1
            for t in c.get("TileEntities", (9, ("list", 10, [])))[1][2]:
                tiles[t.get("id", (8, "?"))[1]] += 1
        if not n:
            continue
        print("-- %s: %d chunks" % (name, n))
        by_ns = collections.defaultdict(list)
        for b, k in blocks.items():
            ns, rest = b.split(":", 1)
            by_ns[ns].append((k, rest))
        for ns in sorted(by_ns):
            top = sorted(by_ns[ns], reverse=True)
            print("   [%s] %d kinds: %s" % (ns, len(top), ", ".join("%s %d" % (r, k) for k, r in top[:14])))
        print("   vanilla ores (chunks): " + (", ".join("%s %d" % kv for kv in sorted(ores.items())) or "none"))
        print("   entities: " + (", ".join("%s %d" % kv for kv in ents.most_common(10)) or "none"))
        print("   block entities: " + (", ".join("%s %d" % kv for kv in tiles.most_common(10)) or "none"))


if __name__ == "__main__":
    main()
