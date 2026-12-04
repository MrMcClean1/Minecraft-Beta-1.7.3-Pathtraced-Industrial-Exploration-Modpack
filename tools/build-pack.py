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


def write_properties(path: Path, updates: dict, header: str = None):
    lines = []
    seen = set()
    if path.exists():
        for raw in path.read_text(encoding="utf-8", errors="replace").splitlines():
            stripped = raw.strip()
            if "=" in stripped and not stripped.startswith("#"):
                k = stripped.split("=", 1)[0].strip()
                if k in updates:
                    lines.append(f"{k}={updates[k]}")
                    seen.add(k)
                    continue
            lines.append(raw)
    else:
        path.parent.mkdir(parents=True, exist_ok=True)
        if header:
            lines.append(header)
    for k, v in updates.items():
        if k not in seen:
            lines.append(f"{k}={v}")
    path.write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")


def _lookup_modrinth_hashes(sha1_list: list) -> dict:
    """Batch-resolves SHA-1 hashes against Modrinth API v2; returns {sha1: version_obj}."""
    if not sha1_list:
        return {}
    try:
        payload = json.dumps({"hashes": sha1_list, "algorithm": "sha1"}).encode("utf-8")
        req = urllib.request.Request(
            "https://api.modrinth.com/v2/version_files",
            data=payload,
            headers={"Content-Type": "application/json", "User-Agent": "MinecraftRaytracingPackBuilder/1.0"},
        )
        with urllib.request.urlopen(req, timeout=20) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except Exception:
        return {}


def write_mrpack(client_dst: Path, out_mrpack: Path, spec: dict, slim: bool = False):
    """Exports a standard Modrinth/Prism Launcher .mrpack archive. If slim=True, resolves Modrinth jars to download URLs."""
    mc_dir = client_dst / ".minecraft"
    mods_dir = mc_dir / "mods"
    resolved_files = []
    skip_rel_paths = set()

    if slim and mods_dir.is_dir():
        jar_info = {}
        for p in mods_dir.iterdir():
            if p.is_file() and p.name.endswith(".jar"):
                data = p.read_bytes()
                s1 = hashlib.sha1(data).hexdigest()
                s512 = hashlib.sha512(data).hexdigest()
                jar_info[s1] = (p, len(data), s512)
        lookup = _lookup_modrinth_hashes(list(jar_info.keys()))
        for s1, ver in lookup.items():
            if s1 not in jar_info:
                continue
            p, size, s512 = jar_info[s1]
            fentry = next((x for x in ver.get("files", []) if x.get("hashes", {}).get("sha1") == s1), None)
            if not fentry or not fentry.get("url"):
                continue
            rel = "mods/" + p.name
            resolved_files.append({
                "path": rel,
                "hashes": {"sha1": s1, "sha512": s512},
                "env": {"client": "required", "server": "optional"},
                "downloads": [fentry["url"]],
                "fileSize": size,
            })
            skip_rel_paths.add(rel)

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
        for root, _, files in os.walk(mc_dir):
            for fn in files:
                full = Path(root) / fn
                rel = full.relative_to(mc_dir).as_posix()
                if rel in skip_rel_paths:
                    continue
                zf.write(full, "overrides/" + rel)
    return len(resolved_files)


def build_pack(pack_file: Path, out_dir: Path, repo_root: Path, also_mrpack: bool = False, slim_mrpack: bool = False):
    spec = json.loads(pack_file.read_text(encoding="utf-8"))
    slug = spec["slug"]
    name = spec["name"]
    pack_out = out_dir / slug
    if pack_out.exists():
        shutil.rmtree(pack_out)
    pack_out.mkdir(parents=True, exist_ok=True)

    # 1. Build client MultiMC instance folder
    client_src = repo_root / "client" / "instance"
    client_dst = pack_out / "client" / name
    shutil.copytree(client_src, client_dst)

    # Update MultiMC instance name in instance.cfg
    inst_cfg = client_dst / "instance.cfg"
    if inst_cfg.exists():
        write_properties(inst_cfg, {"name": name})

    mc_cfg = client_dst / ".minecraft" / "config"
    mc_cfg.mkdir(parents=True, exist_ok=True)

    # PackMods preset & overrides
    packmods = spec.get("packmods", {})
    if packmods:
        pm_props = {
            "preset": packmods.get("preset", "All Mods"),
            "on": ",".join(packmods.get("on", [])),
            "off": ",".join(packmods.get("off", [])),
            "disabledFiles": "",
        }
        write_properties(mc_cfg / "packmods.properties", pm_props, "# Generated by build-pack.py")

    # EE Balance client config
    if spec.get("eebalance_client"):
        write_properties(mc_cfg / "eebalance.properties", spec["eebalance_client"], "# Generated by build-pack.py")

    # Classic Bots config
    if spec.get("bots"):
        write_properties(mc_cfg / "classicbots.properties", spec["bots"], "# Generated by build-pack.py")

    # Path Tracer per-pack style defaults (Foundation 5)
    if spec.get("tracer"):
        write_properties(mc_cfg / "betapt-settings.properties", spec["tracer"], "# Per-pack Beta PT style defaults")

    # Custom goals JSON (Foundation 1)
    goals_src = spec.get("goals_file")
    if goals_src:
        gpath = (repo_root / goals_src).resolve()
        if gpath.is_file():
            shutil.copy2(gpath, mc_cfg / "eebalance-goals.json")

    # Enable any optional .disabled jars requested by this pack (e.g., hardcore-1.0.1-babric.jar)
    for jar_name in spec.get("enable_optional_jars", []):
        dis = client_dst / ".minecraft" / "mods" / (jar_name + ".disabled")
        en = client_dst / ".minecraft" / "mods" / jar_name
        if dis.is_file() and not en.exists():
            dis.rename(en)

    # Extra pack config files (e.g., Adventure Mo' Creatures rates)
    for src_rel, dst_rel in spec.get("extra_files", {}).items():
        sp = (repo_root / src_rel).resolve()
        if sp.is_file():
            dp = client_dst / ".minecraft" / dst_rel
            dp.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(sp, dp)

    # Zip the MultiMC instance
    zip_path = pack_out / f"{slug}-client-multimc.zip"
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as zf:
        for root, _, files in os.walk(client_dst):
            for fn in files:
                full = Path(root) / fn
                arc = full.relative_to(client_dst.parent)
                zf.write(full, arc.as_posix())

    # 2. Build server folder
    server_src = repo_root / "server"
    server_dst = pack_out / "server"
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

    if packmods:
        write_properties(srv_cfg / "packmods.properties", pm_props, "# Generated by build-pack.py")
    if spec.get("server_properties"):
        write_properties(server_dst / "server.properties", spec["server_properties"])
    if spec.get("bots"):
        write_properties(srv_cfg / "classicbots.properties", spec["bots"], "# Generated by build-pack.py")
    if goals_src:
        gpath = (repo_root / goals_src).resolve()
        if gpath.is_file():
            shutil.copy2(gpath, srv_cfg / "eebalance-goals.json")

    print(f"[build-pack] Built {name}:")
    print(f"  Client zip: {zip_path} ({zip_path.stat().st_size:,} bytes)")
    if also_mrpack or slim_mrpack:
        mrpack_path = pack_out / f"{slug}{'-slim' if slim_mrpack else ''}.mrpack"
        resolved = write_mrpack(client_dst, mrpack_path, spec, slim=slim_mrpack)
        extra = f", {resolved} Modrinth URLs resolved" if slim_mrpack else ""
        print(f"  Modrinth .mrpack: {mrpack_path} ({mrpack_path.stat().st_size:,} bytes{extra})")
    print(f"  Server dir: {server_dst}")


def main():
    ap = argparse.ArgumentParser(description="Build a Beta 1.7.3 modpack release from a pack JSON definition.")
    ap.add_argument("pack", type=Path, help="Path to pack JSON file (e.g. packs/adventure.json)")
    ap.add_argument("--out", type=Path, default=Path("dist"), help="Output directory")
    ap.add_argument("--mrpack", action="store_true", help="Also export an offline Prism/Modrinth .mrpack archive")
    ap.add_argument("--mrpack-slim", action="store_true", help="Export a slim .mrpack resolving Modrinth jars to download URLs")
    args = ap.parse_args()
    repo_root = Path(__file__).resolve().parent.parent
    build_pack(args.pack, args.out, repo_root, also_mrpack=args.mrpack, slim_mrpack=args.mrpack_slim)


if __name__ == "__main__":
    main()
