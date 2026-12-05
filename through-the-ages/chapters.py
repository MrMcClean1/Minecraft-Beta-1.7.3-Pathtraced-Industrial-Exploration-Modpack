#!/usr/bin/env python3
"""
Through the Ages: shared 5-era chapter progression, unlock engine, bot roster reader,
and MultiMC launcher/group integration.

Reads the exact .properties files written by all five Java eras:
  ~/.minecraft-through-the-ages/chapters.properties
  ~/.minecraft-through-the-ages/bot-roster.properties
"""
from dataclasses import dataclass
from pathlib import Path
import html
import json
import os
import struct
import subprocess
from typing import Dict, List, Optional, Tuple


@dataclass(frozen=True)
class Chapter:
    key: str
    number: int
    title: str
    era: str
    instance: str
    look: str
    unlock_goals: int
    total_goals: int
    summary: str
    pack_ref: str


CHAPTERS: List[Chapter] = [
    Chapter(
        key="classic",
        number=1,
        title="The Beginning",
        era="Classic 0.30",
        instance="c0.30-s-1858",
        look="Classic",
        unlock_goals=3,
        total_goals=5,
        summary="Build a first shelter and landmark, recruit a companion bot, and run /bot export.",
        pack_ref="Classic PT",
    ),
    Chapter(
        key="indev",
        number=2,
        title="The Island",
        era="Indev 20100223",
        instance="in-20100223",
        look="Indev / Faithful",
        unlock_goals=4,
        total_goals=9,
        summary="Survive a finite island scenario (/scenario castaway) and grow a bot settlement.",
        pack_ref="Pack 4 (Indev Island Survival)",
    ),
    Chapter(
        key="alpha",
        number=3,
        title="The Frontier",
        era="Alpha 1.1.2_01",
        instance="AlphaPT",
        look="Faithful",
        unlock_goals=6,
        total_goals=10,
        summary="Explore an endless frontier with Golden Age comforts (waypoints, recipes, death chest).",
        pack_ref="Pack 3 (Alpha Golden Age)",
    ),
    Chapter(
        key="beta",
        number=4,
        title="Age of Machines & Dimensions",
        era="Beta 1.7.3 Modpack",
        instance="BetaPT-Modpack",
        look="Traced / Per-Dimension",
        unlock_goals=8,
        total_goals=20,
        summary="Master industry or conquer the Aether, Tropicraft, Battle Towers, and Twilight Forest.",
        pack_ref="Main / Pack 1 (Adventure) / Pack 2 (Hardcore)",
    ),
    Chapter(
        key="tekkit",
        number=5,
        title="The Space Age",
        era="Tekkit SMP 1.12.2",
        instance="TekkitSMP-J25",
        look="Cinematic",
        unlock_goals=5,
        total_goals=10,
        summary="Bring your companion bots into 1.12.2, build rockets, and reach Galacticraft worlds.",
        pack_ref="Tekkit SMP PT + TekkitBots",
    ),
]


def default_tta_dir() -> Path:
    return Path.home() / ".minecraft-through-the-ages"


def default_multimc_dir() -> Path:
    return Path.home() / "Desktop" / "MultiMC"


def _unescape_prop(s: str) -> str:
    out: List[str] = []
    i = 0
    n = len(s)
    while i < n:
        ch = s[i]
        if ch == "\\" and i + 1 < n:
            nxt = s[i + 1]
            if nxt == "n":
                out.append("\n")
            elif nxt == "r":
                out.append("\r")
            elif nxt == "t":
                out.append("\t")
            else:
                out.append(nxt)
            i += 2
        else:
            out.append(ch)
            i += 1
    return "".join(out)


def _escape_prop(s: str, is_key: bool = False) -> str:
    out: List[str] = []
    for i, ch in enumerate(s):
        if ch == "\\":
            out.append("\\\\")
        elif ch == "\n":
            out.append("\\n")
        elif ch == "\r":
            out.append("\\r")
        elif ch == "\t":
            out.append("\\t")
        elif ch in ("=", ":") and is_key:
            out.append("\\" + ch)
        elif ch == " " and (is_key or i == 0 or i == len(s) - 1):
            out.append("\\ ")
        else:
            out.append(ch)
    return "".join(out)


def read_properties(path: Path) -> Dict[str, str]:
    out: Dict[str, str] = {}
    if not path.is_file():
        return out
    for raw in path.read_text(encoding="utf-8", errors="ignore").splitlines():
        line = raw.lstrip(" \t")
        if not line or line.startswith("#") or line.startswith("!"):
            continue
        sep = -1
        bs = 0
        for i, ch in enumerate(line):
            if ch == "\\":
                bs += 1
                continue
            if ch in ("=", ":") and (bs % 2 == 0):
                sep = i
                break
            bs = 0
        if sep <= 0:
            continue
        # Trim only unescaped trailing spaces/tabs before the separator
        end_k = sep
        while end_k > 0 and line[end_k - 1] in (" ", "\t"):
            pbs = 0
            j = end_k - 2
            while j >= 0 and line[j] == "\\":
                pbs += 1
                j -= 1
            if pbs % 2 == 1:
                break
            end_k -= 1
        k = _unescape_prop(line[:end_k])
        v_raw = line[sep + 1:].lstrip(" \t")
        # Preserve trailing escaped spaces while trimming unescaped trailing whitespace
        v = _unescape_prop(v_raw)
        out[k] = v
    return out


def write_properties(path: Path, data: Dict[str, str], header: str = "Through the Ages") -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    lines = [f"# {header}"]
    for k in sorted(data.keys()):
        ek = _escape_prop(str(k), is_key=True)
        ev = _escape_prop(str(data[k]), is_key=False)
        lines.append(f"{ek}={ev}")
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def load_chapter_states(tta_dir: Optional[Path] = None, freeplay: Optional[bool] = None) -> List[Dict]:
    base = tta_dir or default_tta_dir()
    props = read_properties(base / "chapters.properties")
    is_freeplay = freeplay if freeplay is not None else (props.get("freeplay", "false").lower() == "true")

    states: List[Dict] = []
    prev_done = True
    for ch in CHAPTERS:
        raw_done = props.get(f"{ch.key}.done", "false").strip().lower()
        done_flag = raw_done == "true"
        done_int = int(raw_done) if raw_done.isdigit() else 0
        try:
            goals_done = max(int(props.get(f"{ch.key}.goals", "0")), done_int)
        except ValueError:
            goals_done = done_int
        try:
            raw_tot = props.get(f"{ch.key}.goalCount", props.get(f"{ch.key}.total", str(ch.total_goals)))
            goals_total = int(raw_tot)
        except ValueError:
            goals_total = ch.total_goals
        if goals_total <= 0:
            goals_total = ch.total_goals
        completed = done_flag or (goals_done >= ch.unlock_goals)
        unlocked = True if (ch.number == 1 or prev_done or is_freeplay) else False
        states.append({
            "chapter": ch,
            "goals": goals_done,
            "total": goals_total,
            "completed": completed,
            "unlocked": unlocked,
            "locked_by_order": not (ch.number == 1 or prev_done),
            "player": props.get(f"{ch.key}.player", ""),
            "updated": props.get(f"{ch.key}.updated", ""),
        })
        prev_done = completed
    return states


def set_chapter_done(key: str, completed: bool, tta_dir: Optional[Path] = None, player: str = "Player") -> None:
    base = tta_dir or default_tta_dir()
    path = base / "chapters.properties"
    props = read_properties(path)
    ch = next((c for c in CHAPTERS if c.key == key), None)
    if ch is None:
        raise ValueError(f"Unknown chapter key: {key}")
    props[f"{key}.done"] = "true" if completed else "false"
    if completed:
        raw_g = props.get(f"{key}.goals", "0")
        cur = int(raw_g) if raw_g.strip().isdigit() else 0
        props[f"{key}.goals"] = str(max(cur, ch.unlock_goals))
        props[f"{key}.goalCount"] = str(ch.total_goals)
        props[f"{key}.player"] = player
    else:
        props[f"{key}.goals"] = "0"
    write_properties(path, props, "Through the Ages chapter progress")


def set_freeplay(enabled: bool, tta_dir: Optional[Path] = None) -> None:
    base = tta_dir or default_tta_dir()
    path = base / "chapters.properties"
    props = read_properties(path)
    props["freeplay"] = "true" if enabled else "false"
    write_properties(path, props, "Through the Ages chapter progress")


def load_roster(tta_dir: Optional[Path] = None) -> List[Dict[str, str]]:
    base = tta_dir or default_tta_dir()
    props = read_properties(base / "bot-roster.properties")
    try:
        count = int(props.get("count", "0"))
    except ValueError:
        count = 0
    bots: List[Dict[str, str]] = []
    for i in range(count):
        pre = f"bot.{i}."
        name = props.get(pre + "name", "").strip()
        if not name:
            continue
        bots.append({
            "name": name,
            "owner": props.get(pre + "owner", ""),
            "archetype": props.get(pre + "archetype", "explorer"),
            "origin": props.get(pre + "origin", "Unknown"),
            "keepsake": props.get(pre + "keepsake", "none"),
            "chapters": props.get(pre + "chapters", ""),
            "diary": props.get(pre + "diary", ""),
            "stats": props.get(pre + "stats", ""),
        })
    return bots


def sync_multimc_group(multimc_dir: Optional[Path] = None, group_name: str = "Through the Ages") -> Path:
    root = multimc_dir or default_multimc_dir()
    ig_path = root / "instances" / "instgroups.json"
    if ig_path.is_file():
        data = json.loads(ig_path.read_text(encoding="utf-8"))
    else:
        data = {"formatVersion": "1", "groups": {}}
    groups = data.setdefault("groups", {})
    existing = groups.get(group_name, {}).get("instances", [])
    ordered: List[str] = []
    for ch in CHAPTERS:
        if (root / "instances" / ch.instance).is_dir() or ch.instance in existing:
            if ch.instance not in ordered:
                ordered.append(ch.instance)
    for inst in existing:
        if inst not in ordered:
            ordered.append(inst)
    if not ordered:
        ordered = [ch.instance for ch in CHAPTERS]
    groups[group_name] = {"hidden": False, "instances": ordered}
    ig_path.parent.mkdir(parents=True, exist_ok=True)
    ig_path.write_text(json.dumps(data, indent=4) + "\n", encoding="utf-8")
    return ig_path


def launch_chapter(key: str, multimc_dir: Optional[Path] = None) -> Tuple[bool, str]:
    ch = next((c for c in CHAPTERS if c.key == key), None)
    if ch is None:
        return False, f"Unknown chapter '{key}'."
    root = multimc_dir or default_multimc_dir()
    exe = root / "MultiMC.exe"
    if not exe.is_file():
        return False, f"MultiMC.exe not found at {exe}"
    inst_dir = root / "instances" / ch.instance
    if not inst_dir.is_dir():
        return False, f"Instance '{ch.instance}' not found in {root / 'instances'}"
    subprocess.Popen([str(exe), "-l", ch.instance])
    return True, f"Launching Chapter {ch.number} ({ch.title} / {ch.era}) in MultiMC..."


# ------------------------------------------------------------------ optional mods toggle manager

OPTIONAL_MODS: Dict[str, List[Dict[str, str]]] = {
    "alpha": [
        {"id": "alternate_current", "name": "Alternate Current (Redstone)", "prefix": "alternate-current-", "note": "Faster non-locational redstone dust"},
        {"id": "win_priority", "name": "Windows Priority Boost", "prefix": "WindowsPriorityBoost-", "note": "Registers Minecraft as a Windows game for steadier frame pacing"},
        {"id": "legacyfix", "name": "LegacyFix (Legacy Patches)", "prefix": "legacyfix-", "note": "Legacy JVM/audio technical fixes"},
    ],
    "beta": [
        {"id": "smoothbeta", "name": "SmoothBeta (Chunk & Render Perf)", "prefix": "SmoothBeta-", "note": "Faster chunk cache and OpenGL multidraw rendering (ON by default)"},
        {"id": "book_and_quill", "name": "Book and Quill", "prefix": "BookAndQuill-", "note": "Craftable written books and journals"},
        {"id": "modern_sounds", "name": "Modern Sounds for Beta", "prefix": "Modern Sounds for Beta-", "note": "Adds missing modern sound effects"},
        {"id": "mining_parity", "name": "Mining Delay Parity", "prefix": "mp_mining_parity-", "note": "Responsive click-mining on multiplayer servers"},
        {"id": "screenshot_meta", "name": "Screenshot Metadata", "prefix": "screenshotmetadata-", "note": "Embeds seed/coords/world into PNG metadata"},
        {"id": "betalan", "name": "BetaLAN (Open to LAN)", "prefix": "BetaLAN-", "note": "Open singleplayer worlds to LAN"},
        {"id": "win_priority", "name": "Windows Priority Boost", "prefix": "WindowsPriorityBoost-", "note": "Windows Game Mode scheduling"},
        {"id": "release_tweaks", "name": "Release Tweaks (Top Slabs)", "prefix": "release-tweaks-", "note": "Upside-down stairs and top slabs"},
        {"id": "hardcore", "name": "Hardcore Mode (1 life)", "prefix": "hardcore-", "note": "True 1-life hardcore worlds"},
    ],
    "tekkit": [
        {"id": "clumps", "name": "Clumps (XP Orb Merging)", "prefix": "Clumps-", "note": "Merges nearby XP orbs to reduce farm lag"},
        {"id": "packet_fixer", "name": "Packet Fixer", "prefix": "PacketFixer-", "note": "Prevents large-NBT packet disconnects"},
        {"id": "patchouli", "name": "Patchouli (Chapter 5 Handbook)", "prefix": "Patchouli-", "note": "In-game Through the Ages Chapter 5 guidebook"},
        {"id": "cherished_worlds", "name": "Cherished Worlds", "prefix": "cherishedworlds-", "note": "Pin favorite worlds to the top of singleplayer"},
        {"id": "ambientsounds", "name": "AmbientSounds 3", "prefix": "AmbientSounds_", "note": "Dynamic biome and weather soundscapes (paired with CreativeCore)"},
    ],
}


def list_optional_mods(era: str, multimc_dir: Optional[Path] = None) -> List[Dict]:
    ch = next((c for c in CHAPTERS if c.key == era), None)
    if ch is None or era not in OPTIONAL_MODS:
        return []
    root = multimc_dir or default_multimc_dir()
    mods_dir = root / "instances" / ch.instance / ".minecraft" / "mods"
    files = list(mods_dir.iterdir()) if mods_dir.is_dir() else []
    out: List[Dict] = []
    for spec in OPTIONAL_MODS[era]:
        pref = spec["prefix"]
        found = None
        for f in files:
            if f.is_file() and f.name.startswith(pref) and (f.name.endswith(".jar") or f.name.endswith(".jar.disabled")):
                found = f
                break
        out.append({
            **spec,
            "era": era,
            "instance": ch.instance,
            "present": found is not None,
            "enabled": found is not None and found.name.endswith(".jar"),
            "file": found,
        })
    return out


def toggle_optional_mod(era: str, mod_id: str, multimc_dir: Optional[Path] = None) -> Tuple[bool, str]:
    items = list_optional_mods(era, multimc_dir)
    item = next((x for x in items if x["id"] == mod_id), None)
    if item is None:
        return False, f"Unknown optional mod '{mod_id}' for era '{era}'."
    f: Optional[Path] = item["file"]
    if f is None:
        return False, f"{item['name']} is not installed in {item['instance']}."
    if f.name.endswith(".jar.disabled"):
        target = f.with_name(f.name[:-len(".disabled")])
        f.rename(target)
        return True, f"Enabled {item['name']} ({target.name})"
    target = f.with_name(f.name + ".disabled")
    f.rename(target)
    return True, f"Disabled {item['name']} ({target.name})"


# ------------------------------------------------------------------ museum gallery & PNG metadata reader

def read_png_text_chunks(png_path: Path) -> Dict[str, str]:
    """Reads standard PNG tEXt metadata chunks with zero-syscall mmap chunk skipping over IDAT pixel data."""
    import mmap
    meta: Dict[str, str] = {}
    try:
        with png_path.open("rb") as fp:
            with mmap.mmap(fp.fileno(), 0, access=mmap.ACCESS_READ) as mm:
                size = len(mm)
                if size < 16 or mm[0:8] != b"\x89PNG\r\n\x1a\n":
                    return meta
                pos = 8
                while pos + 8 <= size:
                    length, ctype = struct.unpack_from(">I4s", mm, pos)
                    pos += 8
                    end = pos + length
                    if end > size:
                        break
                    if ctype == b"tEXt":
                        data = mm[pos:end]
                        if b"\x00" in data:
                            k, v = data.split(b"\x00", 1)
                            meta[k.decode("latin-1", "ignore")] = v.decode("latin-1", "ignore")
                    elif ctype == b"IEND":
                        break
                    pos = end + 4  # skip chunk data + 4-byte CRC in userspace
    except (OSError, ValueError):
        pass
    return meta


def discover_museum_shots(multimc_dir: Optional[Path] = None, workspace_root: Optional[Path] = None, limit: int = 24) -> List[Dict[str, str]]:
    """Finds vanilla vs path-traced Museum captures and recent era screenshots."""
    root = multimc_dir or default_multimc_dir()
    ws = workspace_root or Path(__file__).resolve().parent.parent.parent
    candidates: List[Tuple[str, Path]] = [
        ("Museum", ws / "tekkitsmp-pt" / "tools" / "museum"),
    ]
    for ch in CHAPTERS:
        inst_mc = root / "instances" / ch.instance / ".minecraft"
        candidates.append((ch.era, inst_mc / "classicpt-test"))
        candidates.append((ch.era, inst_mc / "screenshots"))
    shots: List[Dict[str, str]] = []
    seen = set()
    for era_label, folder in candidates:
        if not folder.is_dir():
            continue
        pngs = sorted(folder.glob("*.png"), key=lambda p: p.stat().st_mtime, reverse=True)
        for p in pngs[:6]:
            key = str(p.resolve())
            if key in seen:
                continue
            seen.add(key)
            meta = read_png_text_chunks(p)
            shots.append({
                "era": era_label,
                "name": p.name,
                "path": str(p),
                "meta": ", ".join(f"{k}={v}" for k, v in list(meta.items())[:4]) if meta else "",
            })
            if len(shots) >= limit:
                return shots
    return shots


def install_built_packs(packs_dir: Path, multimc_dir: Optional[Path] = None) -> List[str]:
    """Unpacks any built MultiMC pack zips from packs_dir into MultiMC/instances/ (skips already-installed ones, guards Zip Slip)."""
    import zipfile
    root = multimc_dir or default_multimc_dir()
    inst_root = (root / "instances").resolve()
    inst_root.mkdir(parents=True, exist_ok=True)
    installed: List[str] = []
    if not packs_dir.is_dir():
        return installed
    for zp in sorted(packs_dir.rglob("*-client-multimc.zip")):
        with zipfile.ZipFile(zp, "r") as zf:
            infos = zf.infolist()
            names = [info.filename for info in infos if "/" in info.filename]
            if not names:
                continue
            top_dirs = {n.split("/", 1)[0] for n in names}
            if len(top_dirs) != 1:
                continue
            top_dir = next(iter(top_dirs))
            if not top_dir or top_dir in (".", "..") or "\\" in top_dir or ":" in top_dir:
                continue
            dest = (inst_root / top_dir).resolve()
            if dest.parent != inst_root or dest.exists():
                continue
            # Validate every archive member path stays strictly inside dest (prevents Zip Slip)
            safe = True
            for info in infos:
                target = (inst_root / info.filename).resolve()
                if target != dest and dest not in target.parents:
                    safe = False
                    break
            if not safe:
                continue
            zf.extractall(inst_root)
            installed.append(top_dir)
    if installed:
        sync_multimc_group(root)
    return installed


def export_progress_snapshot(
    tta_dir: Optional[Path] = None,
    multimc_dir: Optional[Path] = None,
    out_json: Optional[Path] = None,
) -> Dict:
    """Exports a deterministic JSON snapshot of chapter states, traveling bot roster, and optional mods."""
    states = load_chapter_states(tta_dir)
    roster = load_roster(tta_dir)
    chapters_list: List[Dict] = []
    for s in states:
        ch: Chapter = s["chapter"]
        chapters_list.append({
            "key": ch.key,
            "number": ch.number,
            "title": ch.title,
            "goals": s["goals"],
            "total": s["total"],
            "completed": s["completed"],
            "unlocked": s["unlocked"],
        })
    opt_mods: Dict[str, List[Dict]] = {}
    enabled_mods = 0
    for era in sorted(OPTIONAL_MODS.keys()):
        era_items: List[Dict] = []
        for item in list_optional_mods(era, multimc_dir):
            if item["enabled"]:
                enabled_mods += 1
            era_items.append({
                "id": item["id"],
                "name": item["name"],
                "present": bool(item["present"]),
                "enabled": bool(item["enabled"]),
                "file": item["file"].name if item["file"] is not None else None,
            })
        opt_mods[era] = era_items

    completed_count = sum(1 for c in chapters_list if c["completed"])
    snapshot = {
        "chapters": chapters_list,
        "roster": roster,
        "optional_mods": opt_mods,
        "summary": {
            "completed_chapters": completed_count,
            "total_chapters": len(chapters_list),
            "bot_count": len(roster),
            "enabled_optional_mods": enabled_mods,
        },
    }
    if out_json is not None:
        out_path = Path(out_json)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(json.dumps(snapshot, indent=2, sort_keys=True, ensure_ascii=False) + "\n", encoding="utf-8")
    return snapshot


def import_progress_snapshot(snapshot_path: Path, tta_dir: Optional[Path] = None) -> int:
    """Validates a snapshot JSON completely before atomically updating chapters.properties. Returns completed count."""
    try:
        raw_text = Path(snapshot_path).read_text(encoding="utf-8")
        data = json.loads(raw_text)
    except (OSError, json.JSONDecodeError, UnicodeDecodeError) as exc:
        raise ValueError(f"Invalid snapshot file: {exc}") from exc

    if not isinstance(data, dict):
        raise ValueError("Snapshot root must be a JSON object")
    ch_entries = data.get("chapters")
    if not isinstance(ch_entries, list) or not ch_entries:
        raise ValueError("Snapshot must contain a non-empty 'chapters' list")

    by_key = {c.key: c for c in CHAPTERS}
    seen_keys = set()
    validated: List[Tuple[Chapter, int, int, bool]] = []
    for entry in ch_entries:
        if not isinstance(entry, dict):
            raise ValueError("Each chapter entry must be a JSON object")
        key = entry.get("key")
        if not isinstance(key, str) or key not in by_key:
            raise ValueError(f"Unknown chapter key: {key!r}")
        if key in seen_keys:
            raise ValueError(f"Duplicate chapter key: {key!r}")
        seen_keys.add(key)
        ch = by_key[key]

        has_completed = "completed" in entry
        has_goals = "goals" in entry
        if not has_completed and not has_goals:
            raise ValueError(f"Chapter '{key}' must specify 'completed' or 'goals'")

        goals = 0
        if has_goals:
            g_val = entry["goals"]
            if isinstance(g_val, bool) or not isinstance(g_val, int) or g_val < 0:
                raise ValueError(f"Chapter '{key}' has invalid 'goals': {g_val!r}")
            goals = g_val

        total = ch.total_goals
        if "total" in entry:
            t_val = entry["total"]
            if isinstance(t_val, bool) or not isinstance(t_val, int) or t_val <= 0:
                raise ValueError(f"Chapter '{key}' has invalid 'total': {t_val!r}")
            total = t_val

        if has_completed:
            c_val = entry["completed"]
            if not isinstance(c_val, bool):
                raise ValueError(f"Chapter '{key}' has non-boolean 'completed': {c_val!r}")
            if not c_val and goals >= ch.unlock_goals:
                raise ValueError(f"Chapter '{key}' has completed=false but goals={goals} >= unlock_goals={ch.unlock_goals}")
            completed = c_val
        else:
            completed = goals >= ch.unlock_goals

        validated.append((ch, goals, total, completed))

    base = tta_dir or default_tta_dir()
    prop_path = base / "chapters.properties"
    props = read_properties(prop_path)
    completed_count = 0
    for ch, goals, total, completed in validated:
        props[f"{ch.key}.done"] = "true" if completed else "false"
        props[f"{ch.key}.goals"] = str(max(goals, ch.unlock_goals) if completed else goals)
        props[f"{ch.key}.goalCount"] = str(total)
        if f"{ch.key}.total" in props:
            props[f"{ch.key}.total"] = str(total)
        if completed:
            completed_count += 1
    write_properties(prop_path, props, "Through the Ages chapter progress")
    return completed_count


def render_html(tta_dir: Optional[Path] = None, packs_dir: Optional[Path] = None) -> str:
    states = load_chapter_states(tta_dir)
    bots = load_roster(tta_dir)
    done_count = sum(1 for s in states if s["completed"])
    cards = []
    for s in states:
        ch: Chapter = s["chapter"]
        pct = int(min(100, round(100 * s["goals"] / max(1, s["total"]))))
        badge = "COMPLETED" if s["completed"] else ("UNLOCKED" if s["unlocked"] else "LOCKED")
        cls = "done" if s["completed"] else ("open" if s["unlocked"] else "locked")
        cards.append(
            f"<div class='card {cls}'>"
            f"<div class='row'><span class='num'>Chapter {ch.number}</span><span class='badge {cls}'>{badge}</span></div>"
            f"<h3>{html.escape(ch.title)}</h3>"
            f"<div class='meta'>{html.escape(ch.era)} | Instance: <code>{html.escape(ch.instance)}</code> | Look: {html.escape(ch.look)}</div>"
            f"<p>{html.escape(ch.summary)}</p>"
            f"<div class='bar'><div class='fill' style='width:{pct}%'></div></div>"
            f"<div class='small'>Goals: {s['goals']} / {s['total']} (unlock next at {ch.unlock_goals}) | {html.escape(ch.pack_ref)}</div>"
            f"</div>"
        )
    if bots:
        roster_html = "".join(
            f"<tr><td><b>{html.escape(b['name'])}</b></td><td>{html.escape(b['archetype'])}</td>"
            f"<td>{html.escape(b['origin'])}</td><td>{html.escape(b['keepsake'])}</td>"
            f"<td>{html.escape(b['chapters'])}</td><td>{html.escape(b['diary'])}</td></tr>"
            for b in bots
        )
        roster_block = f"<table><tr><th>Bot</th><th>Role</th><th>Origin</th><th>Keepsake</th><th>Eras Visited</th><th>Diary</th></tr>{roster_html}</table>"
    else:
        roster_block = "<p class='small'>No companion bots exported yet. Use <code>/bot export</code> in any era to bring your companions along.</p>"

    return f"""<!doctype html>
<html lang="en"><head><meta charset="utf-8"><title>Through the Ages Hub</title>
<style>
body{{background:#11151c;color:#e6edf3;font-family:Segoe UI,Arial,sans-serif;max-width:980px;margin:24px auto;padding:0 16px}}
h1,h2,h3{{margin:6px 0}} .small{{color:#9aa7b8;font-size:13px}} .meta{{color:#8ab4f8;font-size:13px;margin-bottom:6px}}
.card{{background:#1b222c;border:1px solid #2d3748;border-radius:10px;padding:14px;margin:12px 0}}
.card.done{{border-color:#3fb950}} .card.open{{border-color:#58a6ff}} .card.locked{{opacity:0.7}}
.row{{display:flex;justify-content:space-between;align-items:center}} .num{{font-weight:700;color:#cbd5e1}}
.badge{{font-size:11px;padding:2px 8px;border-radius:999px;font-weight:700}}
.badge.done{{background:#1f4d2b;color:#7ee787}} .badge.open{{background:#1c3d5a;color:#79c0ff}} .badge.locked{{background:#30363d;color:#8b949e}}
.bar{{height:8px;background:#0d1117;border-radius:4px;overflow:hidden;margin:8px 0}} .fill{{height:100%;background:#3fb950}}
table{{width:100%;border-collapse:collapse;background:#1b222c;border-radius:8px;overflow:hidden}}
th,td{{padding:8px 10px;border-bottom:1px solid #2d3748;text-align:left;font-size:13px}} th{{background:#222b38}}
code{{background:#0d1117;padding:2px 5px;border-radius:4px}}
</style></head><body>
<h1>Through the Ages: 5-Era Path-Traced Journey</h1>
<p class="small">Chapters completed: {done_count} / {len(CHAPTERS)} | Shared roster &amp; progress: <code>~/.minecraft-through-the-ages/</code></p>
<h2>Chapters</h2>
{"".join(cards)}
<h2>Traveling Bot Roster ({len(bots)})</h2>
{roster_block}
</body></html>
"""
