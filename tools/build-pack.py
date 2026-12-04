#!/usr/bin/env python3
"""
Pack Builder (Foundation 3 for multi-pack releases and Through the Ages).
Builds a MultiMC client instance zip and a matching server folder from a JSON pack definition,
reusing modpack-repo/client/instance and modpack-repo/server with per-pack PackMods presets,
EE Balance configs, tracer style defaults, bot settings, and custom goals JSON.

Usage:
  python tools/build-pack.py packs/adventure.json --out dist/
  python tools/build-pack.py packs/hardcore.json --out dist/
  python tools/build-pack.py packs/all-mods.json --out dist/
"""
import argparse
import hashlib
import json
import os
import shutil
import urllib.request
import zipfile
from pathlib import Path


STORED_EXTS = {".jar", ".zip", ".png", ".ogg", ".mp3", ".gz", ".bz2", ".xz", ".7z"}


def _compress_type(name: str) -> int:
    return zipfile.ZIP_STORED if Path(name).suffix.lower() in STORED_EXTS else zipfile.ZIP_DEFLATED


def _merge_properties_text(existing: str, updates: dict, header: str = None) -> str:
    lines = []
    seen = set()
    if existing is not None:
        for raw in existing.splitlines():
            stripped = raw.strip()
            if "=" in stripped and not stripped.startswith("#"):
                k = stripped.split("=", 1)[0].strip()
                if k in updates:
                    lines.append(f"{k}={updates[k]}")
                    seen.add(k)
                    continue
            lines.append(raw)
    elif header:
        lines.append(header)
    for k, v in updates.items():
        if k not in seen:
            lines.append(f"{k}={v}")
    return "\n".join(lines) + "\n"


def write_properties(path: Path, updates: dict, header: str = None):
    existing = path.read_text(encoding="utf-8", errors="replace") if path.exists() else None
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(_merge_properties_text(existing, updates, header), encoding="utf-8", newline="\n")


def _load_hash_cache(cache_path: Path) -> dict:
    try:
        if cache_path.is_file():
            return json.loads(cache_path.read_text(encoding="utf-8"))
    except Exception:
        pass
    return {"files": {}, "modrinth": {}}


def _save_hash_cache(cache_path: Path, cache: dict) -> None:
    try:
        cache_path.parent.mkdir(parents=True, exist_ok=True)
        cache_path.write_text(json.dumps(cache, indent=1) + "\n", encoding="utf-8")
    except Exception:
        pass


def _lookup_modrinth_hashes(sha1_list: list, cache: dict = None) -> dict:
    """Batch-resolves SHA-1 hashes against Modrinth API v2 with local cache; returns {sha1: {url}}."""
    if not sha1_list:
        return {}
    mr_cache = cache.setdefault("modrinth", {}) if cache is not None else {}
    missing = [h for h in sha1_list if h not in mr_cache]
    if missing:
        try:
            payload = json.dumps({"hashes": missing, "algorithm": "sha1"}).encode("utf-8")
            req = urllib.request.Request(
                "https://api.modrinth.com/v2/version_files",
                data=payload,
                headers={"Content-Type": "application/json", "User-Agent": "MinecraftRaytracingPackBuilder/1.0"},
            )
            with urllib.request.urlopen(req, timeout=20) as resp:
                raw = json.loads(resp.read().decode("utf-8"))
            for h in missing:
                ver = raw.get(h)
                url = ""
                if ver:
                    fentry = next((x for x in ver.get("files", []) if x.get("hashes", {}).get("sha1") == h), None)
                    if fentry and fentry.get("url"):
                        url = fentry["url"]
                mr_cache[h] = url
        except Exception:
            pass
    return {h: mr_cache[h] for h in sha1_list if mr_cache.get(h)}


def _hash_file_cached(p: Path, cache: dict) -> tuple:
    st = p.stat()
    key = str(p.resolve())
    fcache = cache.setdefault("files", {})
    rec = fcache.get(key)
    if rec and rec.get("size") == st.st_size and rec.get("mtime_ns") == st.st_mtime_ns:
        return rec["sha1"], rec["sha512"], st.st_size
    data = p.read_bytes()
    s1 = hashlib.sha1(data).hexdigest()
    s512 = hashlib.sha512(data).hexdigest()
    fcache[key] = {"size": st.st_size, "mtime_ns": st.st_mtime_ns, "sha1": s1, "sha512": s512}
    return s1, s512, st.st_size


VALID_PRESETS = ("All Mods", "Adventure", "Science")
VALID_STAGES = ("Early", "Mid", "Late")
VALID_GOAL_KINDS = ("item", "kill", "dimension", "height", "town")


def _validate_safe_single_name(value, field: str) -> None:
    if not isinstance(value, str) or not value.strip():
        raise ValueError(f"Pack spec '{field}' must be a non-empty string")
    if value in (".", "..") or any(ch in value for ch in ("/", "\\", ":", "\x00")):
        raise ValueError(f"Pack spec '{field}' contains unsafe path characters: {value!r}")


def _validate_safe_rel_dest(dst_rel, label: str) -> None:
    if not isinstance(dst_rel, str) or not dst_rel.strip():
        raise ValueError(f"{label} destination must be a non-empty relative path")
    if "\x00" in dst_rel or ":" in dst_rel or dst_rel.startswith(("/", "\\")):
        raise ValueError(f"{label} destination is unsafe: {dst_rel!r}")
    norm = dst_rel.replace("\\", "/")
    parts = norm.split("/")
    if any(p in ("", ".", "..") for p in parts):
        raise ValueError(f"{label} destination contains traversal or empty segment: {dst_rel!r}")
    virtual_root = Path("virtual_mc_root").resolve()
    resolved = (virtual_root / norm).resolve()
    if virtual_root not in resolved.parents:
        raise ValueError(f"{label} destination escapes target directory: {dst_rel!r}")


def _resolve_contained_source(repo_root: Path, rel_path, label: str) -> Path:
    if not isinstance(rel_path, str) or not rel_path.strip() or "\x00" in rel_path:
        raise ValueError(f"{label} must be a valid relative path string")
    root_res = repo_root.resolve()
    p = (root_res / rel_path).resolve()
    if p != root_res and root_res not in p.parents:
        raise ValueError(f"{label} escapes repository root: {rel_path!r}")
    if not p.is_file():
        raise ValueError(f"{label} does not exist: {rel_path!r}")
    return p


def validate_pack_spec(spec: dict, repo_root: Path) -> None:
    if not isinstance(spec, dict):
        raise ValueError("Pack spec must be a JSON object")
    for req in ("slug", "name", "packmods"):
        if req not in spec:
            raise ValueError(f"Pack spec missing required key '{req}'")
    _validate_safe_single_name(spec["slug"], "slug")
    _validate_safe_single_name(spec["name"], "name")

    packmods = spec["packmods"]
    if not isinstance(packmods, dict):
        raise ValueError("Pack spec 'packmods' must be a JSON object")
    preset = packmods.get("preset")
    if preset not in VALID_PRESETS:
        raise ValueError(f"Invalid packmods preset {preset!r}; expected one of {VALID_PRESETS}")
    for list_key in ("on", "off"):
        val = packmods.get(list_key, [])
        if not isinstance(val, list) or not all(isinstance(x, str) for x in val):
            raise ValueError(f"packmods.{list_key} must be a list of strings")

    opt_jars = spec.get("enable_optional_jars", [])
    if not isinstance(opt_jars, list) or not all(isinstance(x, str) and x.strip() for x in opt_jars):
        raise ValueError("enable_optional_jars must be a list of non-empty strings")

    goals_src = spec.get("goals_file")
    if goals_src is not None:
        gpath = _resolve_contained_source(repo_root, goals_src, "goals_file")
        try:
            goals = json.loads(gpath.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError) as exc:
            raise ValueError(f"goals_file is not valid JSON: {exc}") from exc
        if not isinstance(goals, list) or not goals:
            raise ValueError("goals_file must be a non-empty JSON array")
        seen_ids = set()
        for g in goals:
            if not isinstance(g, dict):
                raise ValueError("Each goal entry must be an object")
            gid = g.get("id")
            if not isinstance(gid, str) or not gid.strip() or gid in seen_ids:
                raise ValueError(f"Goal has missing or duplicate id: {gid!r}")
            seen_ids.add(gid)
            if g.get("stage") not in VALID_STAGES:
                raise ValueError(f"Goal '{gid}' has invalid stage {g.get('stage')!r}")
            if g.get("kind", "item") not in VALID_GOAL_KINDS:
                raise ValueError(f"Goal '{gid}' has invalid kind {g.get('kind')!r}")
            cnt = g.get("count", 1)
            if isinstance(cnt, bool) or not isinstance(cnt, int) or cnt < 1:
                raise ValueError(f"Goal '{gid}' has invalid count {cnt!r}")

    extra_files = spec.get("extra_files", {})
    if not isinstance(extra_files, dict):
        raise ValueError("extra_files must be a JSON object mapping src_rel -> dst_rel")
    for src_rel, dst_rel in extra_files.items():
        _resolve_contained_source(repo_root, src_rel, f"extra_files source ({src_rel})")
        _validate_safe_rel_dest(dst_rel, f"extra_files ({src_rel})")


def verify_pack(pack_file: Path, repo_root: Path) -> int:
    try:
        spec = json.loads(pack_file.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        raise ValueError(f"Could not read pack spec {pack_file}: {exc}") from exc
    validate_pack_spec(spec, repo_root)
    client_src = repo_root / "client" / "instance"
    if not client_src.is_dir():
        raise ValueError(f"Missing client template directory: {client_src}")
    plan, _ = _collect_client_plan(client_src, spec, repo_root)
    return len(plan)


def _collect_client_plan(client_src: Path, spec: dict, repo_root: Path):
    """Builds a virtual file plan {rel_posix: Path | bytes} for the client MultiMC instance without copying to disk."""
    name = spec["name"]
    enable_set = set(spec.get("enable_optional_jars") or [])
    plan = {}

    for root, _, files in os.walk(client_src):
        for fn in files:
            full = Path(root) / fn
            rel = full.relative_to(client_src).as_posix()
            # Rename enabled optional jars virtually
            if rel.startswith(".minecraft/mods/") and fn.endswith(".disabled"):
                base_name = fn[:-len(".disabled")]
                if base_name in enable_set:
                    rel = ".minecraft/mods/" + base_name
            plan[rel] = full

    # instance.cfg name update
    if "instance.cfg" in plan and isinstance(plan["instance.cfg"], Path):
        existing = plan["instance.cfg"].read_text(encoding="utf-8", errors="replace")
        plan["instance.cfg"] = _merge_properties_text(existing, {"name": name}).encode("utf-8")

    def overlay_props(rel_path: str, updates: dict, header: str):
        existing = None
        cur = plan.get(rel_path)
        if isinstance(cur, Path):
            existing = cur.read_text(encoding="utf-8", errors="replace")
        elif isinstance(cur, bytes):
            existing = cur.decode("utf-8", errors="replace")
        plan[rel_path] = _merge_properties_text(existing, updates, header).encode("utf-8")

    packmods = spec.get("packmods") or {}
    pm_props = None
    if packmods:
        pm_props = {
            "preset": packmods.get("preset", "All Mods"),
            "on": ",".join(packmods.get("on") or []),
            "off": ",".join(packmods.get("off") or []),
            "disabledFiles": "",
        }
        overlay_props(".minecraft/config/packmods.properties", pm_props, "# Generated by build-pack.py")

    if spec.get("eebalance_client"):
        overlay_props(".minecraft/config/eebalance.properties", spec["eebalance_client"], "# Generated by build-pack.py")
    if spec.get("bots"):
        overlay_props(".minecraft/config/classicbots.properties", spec["bots"], "# Generated by build-pack.py")
    if spec.get("tracer"):
        overlay_props(".minecraft/config/betapt-settings.properties", spec["tracer"], "# Per-pack Beta PT style defaults")

    goals_src = spec.get("goals_file")
    if goals_src:
        gpath = (repo_root / goals_src).resolve()
        if gpath.is_file():
            plan[".minecraft/config/eebalance-goals.json"] = gpath

    for src_rel, dst_rel in (spec.get("extra_files") or {}).items():
        sp = (repo_root / src_rel).resolve()
        if sp.is_file():
            plan[".minecraft/" + dst_rel.replace("\\", "/")] = sp

    return plan, pm_props


def write_mrpack_from_plan(plan: dict, out_mrpack: Path, spec: dict, slim: bool = False, cache: dict = None):
    """Exports a standard Modrinth/Prism Launcher .mrpack archive directly from the virtual client plan."""
    resolved_files = []
    skip_mc_rels = set()

    if slim:
        jar_info = {}
        for rel, src in plan.items():
            if rel.startswith(".minecraft/mods/") and rel.endswith(".jar") and "/" not in rel[len(".minecraft/mods/"):]:
                if isinstance(src, Path):
                    s1, s512, size = _hash_file_cached(src, cache if cache is not None else {})
                else:
                    s1 = hashlib.sha1(src).hexdigest()
                    s512 = hashlib.sha512(src).hexdigest()
                    size = len(src)
                jar_info[s1] = (rel[len(".minecraft/"):], size, s512)
        lookup = _lookup_modrinth_hashes(list(jar_info.keys()), cache=cache)
        for s1, url in lookup.items():
            if s1 not in jar_info:
                continue
            mc_rel, size, s512 = jar_info[s1]
            resolved_files.append({
                "path": mc_rel,
                "hashes": {"sha1": s1, "sha512": s512},
                "env": {"client": "required", "server": "optional"},
                "downloads": [url],
                "fileSize": size,
            })
            skip_mc_rels.add(mc_rel)

    index = {
        "formatVersion": 1,
        "game": "minecraft",
        "versionId": spec.get("version", "1.0.0"),
        "name": spec["name"],
        "summary": spec.get("description", "Beta 1.7.3 Path-Traced Modpack"),
        "files": resolved_files,
        "dependencies": {
            "minecraft": "b1.7.3",
        },
    }
    with zipfile.ZipFile(out_mrpack, "w", zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("modrinth.index.json", json.dumps(index, indent=2) + "\n")
        for rel, src in sorted(plan.items()):
            if not rel.startswith(".minecraft/"):
                continue
            mc_rel = rel[len(".minecraft/"):]
            if mc_rel in skip_mc_rels:
                continue
            arc = "overrides/" + mc_rel
            comp = _compress_type(arc)
            if isinstance(src, Path):
                zf.write(src, arc, compress_type=comp)
            else:
                zf.writestr(arc, src, compress_type=comp)
    return len(resolved_files)


def build_pack(pack_file: Path, out_dir: Path, repo_root: Path, also_mrpack: bool = False, slim_mrpack: bool = False, skip_server: bool = False):
    spec = json.loads(pack_file.read_text(encoding="utf-8"))
    validate_pack_spec(spec, repo_root)
    slug = spec["slug"]
    name = spec["name"]
    pack_out = out_dir / slug
    if pack_out.exists():
        shutil.rmtree(pack_out)
    pack_out.mkdir(parents=True, exist_ok=True)

    # 1. Build virtual client plan (zero intermediate copytree) and stream straight into MultiMC zip
    client_src = repo_root / "client" / "instance"
    plan, pm_props = _collect_client_plan(client_src, spec, repo_root)

    zip_path = pack_out / f"{slug}-client-multimc.zip"
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as zf:
        for rel, src in sorted(plan.items()):
            arc = f"{name}/{rel}"
            comp = _compress_type(arc)
            if isinstance(src, Path):
                zf.write(src, arc, compress_type=comp)
            else:
                zf.writestr(arc, src, compress_type=comp)

    # 2. Build server folder
    server_dst = pack_out / "server"
    if not skip_server:
        server_src = repo_root / "server"
        shutil.copytree(server_src, server_dst)
        for jar_name in spec.get("enable_optional_jars", []):
            dis = server_dst / "mods" / (jar_name + ".disabled")
            en = server_dst / "mods" / jar_name
            if dis.is_file() and not en.exists():
                dis.rename(en)
        for src_rel, dst_rel in spec.get("extra_files", {}).items():
            sp = (repo_root / src_rel).resolve()
            if sp.is_file():
                dp = server_dst / dst_rel
                dp.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy2(sp, dp)
        srv_cfg = server_dst / "config"
        srv_cfg.mkdir(parents=True, exist_ok=True)

        if pm_props:
            write_properties(srv_cfg / "packmods.properties", pm_props, "# Generated by build-pack.py")
        if spec.get("server_properties"):
            write_properties(server_dst / "server.properties", spec["server_properties"])
        if spec.get("bots"):
            write_properties(srv_cfg / "classicbots.properties", spec["bots"], "# Generated by build-pack.py")
        goals_src = spec.get("goals_file")
        if goals_src:
            gpath = (repo_root / goals_src).resolve()
            if gpath.is_file():
                shutil.copy2(gpath, srv_cfg / "eebalance-goals.json")

    print(f"[build-pack] Built {name}:")
    print(f"  Client zip: {zip_path} ({zip_path.stat().st_size:,} bytes)")
    if also_mrpack or slim_mrpack:
        cache_path = out_dir / ".build-pack-cache.json"
        cache = _load_hash_cache(cache_path)
        mrpack_path = pack_out / f"{slug}{'-slim' if slim_mrpack else ''}.mrpack"
        resolved = write_mrpack_from_plan(plan, mrpack_path, spec, slim=slim_mrpack, cache=cache)
        _save_hash_cache(cache_path, cache)
        extra = f", {resolved} Modrinth URLs resolved" if slim_mrpack else ""
        print(f"  Modrinth .mrpack: {mrpack_path} ({mrpack_path.stat().st_size:,} bytes{extra})")
    if not skip_server:
        print(f"  Server dir: {server_dst}")


def main():
    ap = argparse.ArgumentParser(description="Build a Beta 1.7.3 modpack release from a pack JSON definition.")
    ap.add_argument("pack", type=Path, help="Path to pack JSON file (e.g. packs/adventure.json)")
    ap.add_argument("--out", type=Path, default=Path("dist"), help="Output directory")
    ap.add_argument("--mrpack", action="store_true", help="Also export an offline Prism/Modrinth .mrpack archive")
    ap.add_argument("--mrpack-slim", action="store_true", help="Export a slim .mrpack resolving Modrinth jars to download URLs")
    ap.add_argument("--verify-only", action="store_true", help="Validate pack spec and plan without creating --out or writing files")
    args = ap.parse_args()
    repo_root = Path(__file__).resolve().parent.parent
    if args.verify_only:
        try:
            planned = verify_pack(args.pack, repo_root)
            print(f"[build-pack] Verified {args.pack.name}: {planned} client files planned.")
            return 0
        except ValueError as exc:
            print(f"[build-pack] INVALID: {exc}", file=__import__("sys").stderr)
            raise SystemExit(1)
    build_pack(args.pack, args.out, repo_root, also_mrpack=args.mrpack, slim_mrpack=args.mrpack_slim)


if __name__ == "__main__":
    main()
