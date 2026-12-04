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


def read_properties(path: Path) -> Dict[str, str]:
    out: Dict[str, str] = {}
    if not path.is_file():
        return out
    for raw in path.read_text(encoding="utf-8", errors="ignore").splitlines():
        line = raw.strip()
        if not line or line.startswith("#") or line.startswith("!"):
            continue
        sep = -1
        for i, ch in enumerate(line):
            if ch in ("=", ":") and (i == 0 or line[i - 1] != "\\"):
                sep = i
                break
        if sep <= 0:
            continue
        k = line[:sep].strip().replace("\\:", ":").replace("\\=", "=")
        v = line[sep + 1:].strip().replace("\\:", ":").replace("\\=", "=").replace("\\\\", "\\")
        out[k] = v
    return out


def write_properties(path: Path, data: Dict[str, str], header: str = "Through the Ages") -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    lines = [f"# {header}"]
    for k in sorted(data.keys()):
        v = str(data[k]).replace("\\", "\\\\").replace("\n", " ")
        lines.append(f"{k}={v}")
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def load_chapter_states(tta_dir: Optional[Path] = None, freeplay: Optional[bool] = None) -> List[Dict]:
    base = tta_dir or default_tta_dir()
    props = read_properties(base / "chapters.properties")
    is_freeplay = freeplay if freeplay is not None else (props.get("freeplay", "false").lower() == "true")

    states: List[Dict] = []
    prev_done = True
    for ch in CHAPTERS:
        done_flag = props.get(f"{ch.key}.done", "false").lower() == "true"
        try:
            goals_done = int(props.get(f"{ch.key}.goals", "0"))
        except ValueError:
            goals_done = 0
        try:
            goals_total = int(props.get(f"{ch.key}.goalCount", str(ch.total_goals)))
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
        cur = int(props.get(f"{key}.goals", "0") or "0")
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
