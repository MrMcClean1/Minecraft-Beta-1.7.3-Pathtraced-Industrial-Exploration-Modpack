#!/usr/bin/env python3
"""
Executable repository linter replacing unstructured agent-facing prose rules
from CLAUDE.md and HANDOFF.md with fast, deterministic mechanical checks.

Usage:
  python tools/repo_lint.py           # checks all 5 repos in workspace
  python tools/repo_lint.py --repo <path>  # checks a single repo (e.g., modpack-repo copy)
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import pathlib
import re
import subprocess
import sys
from typing import List, Tuple

WORKSPACE_ROOT = pathlib.Path(__file__).resolve().parent.parent.parent
REPOS = ["modpack-repo", "betapt", "alphapt", "classicpt", "tekkitsmp-pt"]
TEXT_EXTS = {".java", ".py", ".ps1", ".sh", ".glsl", ".comp", ".vert", ".frag", ".json", ".properties", ".cfg", ".txt", ".md", ".yml", ".yaml", ".gradle", ".kts"}
LEAK_PATTERNS = [
    ("personal_email", re.compile(r"[\w.+-]+@(?:gmail|outlook|hotmail|yahoo|icloud|protonmail)\.com", re.IGNORECASE)),
    ("hardcoded_user_path", re.compile(r"C:\\Users\\(?!%USERPROFILE%|YourUser|Player)[A-Za-z0-9._-]+\\", re.IGNORECASE)),
]


def git_tracked_files(repo: pathlib.Path) -> List[pathlib.Path]:
    out = subprocess.check_output(["git", "-C", str(repo), "ls-files"], text=True, errors="ignore")
    return [repo / line for line in out.splitlines() if line.strip() and (repo / line).is_file()]


def sha256_file(p: pathlib.Path) -> str:
    return hashlib.sha256(p.read_bytes()).hexdigest()


def check_repo_text_rules(repo: pathlib.Path) -> Tuple[List[str], List[str]]:
    """L01 (no em/en dashes) & L02 (no personal leaks) on all tracked text files."""
    dashes: List[str] = []
    leaks: List[str] = []
    for fp in git_tracked_files(repo):
        if fp.suffix.lower() not in TEXT_EXTS:
            continue
        rel = fp.relative_to(repo).as_posix()
        # Allow this linter itself and historic audit/tool patterns to mention regex strings
        if rel in ("tools/repo_lint.py", "tools/update-pi-mods.ps1", "tools/reset-pi-world.ps1", "tools/setup-pi-readonly.ps1", "tools/update-pi-death-chest.ps1"):
            continue
        txt = fp.read_text(encoding="utf-8", errors="ignore")
        if "\u2014" in txt or "\u2013" in txt:
            dashes.append(f"{repo.name}/{rel}")
        for label, pat in LEAK_PATTERNS:
            if pat.search(txt):
                leaks.append(f"{repo.name}/{rel} ({label})")
    return dashes, leaks


def check_modpack_repo(repo: pathlib.Path) -> List[str]:
    errs: List[str] = []
    # L04: Client/server ee-balance jar parity
    srv_ee = repo / "server" / "mods" / "ee-balance-1.0.0.jar"
    cli_ee = repo / "client" / "instance" / ".minecraft" / "mods" / "ee-balance-1.0.0.jar"
    if srv_ee.is_file() and cli_ee.is_file():
        if sha256_file(srv_ee) != sha256_file(cli_ee):
            errs.append("L04_JAR_PARITY: server/mods/ee-balance-1.0.0.jar != client/instance/.minecraft/mods/ee-balance-1.0.0.jar")

    # L05: No armed autotest/modtest flags in shipped client instance
    cli_cfg = repo / "client" / "instance" / ".minecraft" / "config"
    if cli_cfg.is_dir():
        for prop in cli_cfg.glob("*.properties"):
            t = prop.read_text(encoding="utf-8", errors="ignore")
            if re.search(r"^(autotest|modtest)\s*=\s*true\b", t, re.MULTILINE | re.IGNORECASE):
                errs.append(f"L05_NO_ARMED_TESTS: armed test flag in {prop.relative_to(repo).as_posix()}")

    # L07: Pack specs & goals JSON schema
    packs_dir = repo / "packs"
    if packs_dir.is_dir():
        for pf in sorted(packs_dir.glob("*.json")):
            spec = json.loads(pf.read_text(encoding="utf-8"))
            for req in ("slug", "name", "packmods"):
                if req not in spec:
                    errs.append(f"L07_PACK_SPEC: {pf.name} missing required key '{req}'")
            preset = spec.get("packmods", {}).get("preset")
            if preset not in ("All Mods", "Adventure", "Science"):
                errs.append(f"L07_PACK_SPEC: {pf.name} invalid preset {preset!r}")
            gfile = spec.get("goals_file")
            if gfile:
                gp = repo / gfile
                if not gp.is_file():
                    errs.append(f"L07_PACK_SPEC: {pf.name} missing goals_file {gfile}")
                else:
                    goals = json.loads(gp.read_text(encoding="utf-8"))
                    seen_ids = set()
                    for g in goals:
                        gid = g.get("id", "")
                        if not gid or gid in seen_ids:
                            errs.append(f"L07_GOALS: {gfile} empty or duplicate id {gid!r}")
                        seen_ids.add(gid)
                        if g.get("stage") not in ("Early", "Mid", "Late"):
                            errs.append(f"L07_GOALS: {gfile} invalid stage on {gid!r}")
                        if g.get("kind", "item") not in ("item", "kill", "dimension", "height", "town"):
                            errs.append(f"L07_GOALS: {gfile} invalid kind on {gid!r}")
            for src_rel in spec.get("extra_files", {}):
                if not (repo / src_rel).is_file():
                    errs.append(f"L07_PACK_SPEC: {pf.name} missing extra_file {src_rel}")

    # L11: pack-mod mixin registration parity & critical Beta Pi invariant guards
    pm_root = repo / "pack-mod" / "src" / "main"
    mj = pm_root / "resources" / "eebalance.mixins.json"
    if mj.is_file():
        cfg = json.loads(mj.read_text(encoding="utf-8"))
        reg = set(cfg.get("mixins", []) + cfg.get("client", []) + cfg.get("server", []))
        mdir = pm_root / "java" / "com" / "mrmcclean" / "eebalance" / "mixin"
        if mdir.is_dir():
            top_mixins = {p.stem for p in mdir.glob("*.java")}
            for unreg in sorted(top_mixins - reg):
                errs.append(f"L11_UNREGISTERED_MIXIN: {unreg}.java not in eebalance.mixins.json")
            for missing in sorted(reg - top_mixins):
                errs.append(f"L11_MISSING_MIXIN_FILE: {missing} in eebalance.mixins.json has no file")
        sm = mdir / "SmeltingCacheMixin.java"
        if sm.is_file() and ").copy()" not in sm.read_text(encoding="utf-8"):
            errs.append("L11_SMELT_DEFENSIVE_COPY: SmeltingCacheMixin must return defensive ItemStack.copy()")
        ear = mdir / "ServerEntityEarMixin.java"
        if ear.is_file() and "BotEntity" not in ear.read_text(encoding="utf-8"):
            errs.append("L11_EAR_BOT_EXEMPTION: ServerEntityEarMixin must exempt BotEntity and bosses")
    return errs


def check_tekkit_version_sync(repo: pathlib.Path) -> List[str]:
    """L03: pathtracer/gradle.properties mod_version == @Mod(version = ...) in BetaPT.java."""
    gp = repo / "pathtracer" / "gradle.properties"
    bp = repo / "pathtracer" / "src" / "main" / "java" / "com" / "mrmcclean" / "betapt" / "BetaPT.java"
    if not (gp.is_file() and bp.is_file()):
        return []
    m1 = re.search(r"^mod_version\s*=\s*(\S+)", gp.read_text(encoding="utf-8"), re.MULTILINE)
    m2 = re.search(r'@Mod\([^)]*version\s*=\s*"([^"]+)"', bp.read_text(encoding="utf-8"))
    if m1 and m2 and m1.group(1) != m2.group(1):
        return [f"L03_VERSION_SYNC: gradle.properties={m1.group(1)} != BetaPT.java={m2.group(1)}"]
    return []


def check_commit_identity(repo: pathlib.Path) -> List[str]:
    """L08: HEAD author must not leak personal handle."""
    try:
        out = subprocess.check_output(["git", "-C", str(repo), "log", "-1", "--format=%an <%ae>"], text=True).strip()
        if re.search(r"@(?:gmail|outlook|hotmail|yahoo|icloud|protonmail)\.com", out, re.IGNORECASE):
            return [f"L08_COMMIT_IDENTITY: {repo.name} HEAD author leaks personal handle: {out}"]
    except Exception:
        pass
    return []


def check_claude_md_paths(repo: pathlib.Path) -> List[str]:
    """L10: Backticked relative file paths in CLAUDE.md / AGENTS.md must exist."""
    errs = []
    for fname in ("CLAUDE.md", "AGENTS.md"):
        cm = repo / fname
        if not cm.is_file():
            continue
        txt = cm.read_text(encoding="utf-8", errors="ignore")
        for m in re.finditer(r"`([A-Za-z0-9_./-]+\.(?:java|py|ps1|sh|md|json|properties|glsl|comp))`", txt):
            cand = m.group(1)
            if cand.startswith(("http", "C:", "%", "tekkitpt-", "betapt-", "alphapt-", "classicpt-", "eebalance-", "../", "..\\")):
                continue
            if "/" not in cand or "*" in cand:
                continue
            if not (repo / cand).exists() and not (repo / "pathtracer" / cand).exists() and not (repo / "src" / "main" / "java" / "com" / "mrmcclean" / "betapt" / cand).exists() and not (repo / "pathtracer" / "src" / "main" / "java" / "com" / "mrmcclean" / "betapt" / cand).exists() and not (repo / "src" / "assets" / "classicpt" / cand).exists():
                errs.append(f"L10_DEAD_DOC_REF: {repo.name}/{fname} references missing path `{cand}`")
    return errs


def check_fsr3_parity(workspace: pathlib.Path) -> List[str]:
    """L06: All 36 deduplicated FSR3 shaders expand cleanly and match across all 4 tracer repos."""
    roots = [
        workspace / "betapt" / "src" / "main" / "resources" / "assets" / "betapt" / "shaders",
        workspace / "alphapt" / "src" / "main" / "resources" / "assets" / "betapt" / "shaders",
        workspace / "classicpt" / "src" / "assets" / "classicpt",
        workspace / "tekkitsmp-pt" / "pathtracer" / "src" / "main" / "resources" / "assets" / "betapt" / "shaders",
    ]
    if not all((r / "fsr3").is_dir() for r in roots):
        return []

    def expand(rt: pathlib.Path, src: str, done=None) -> str:
        done = set() if done is None else done
        out = []
        for line in src.split("\n"):
            t = line.strip()
            if t.startswith('#include "') and t.endswith('"'):
                inc = t[10:-1]
                if inc not in done:
                    done.add(inc)
                    out.append(expand(rt, (rt / inc).read_text(encoding="utf-8"), done))
                out.append("\n")
            elif not t.startswith("#extension GL_GOOGLE_include_directive"):
                out.append(line + "\n")
        return "".join(out)

    errs = []
    ref_hashes = {}
    for idx, rt in enumerate(roots):
        comps = sorted((rt / "fsr3").glob("*.comp"))
        if len(comps) != 9:
            errs.append(f"L06_FSR3_PARITY: {rt} has {len(comps)} .comp files, expected 9")
            continue
        for cp in comps:
            try:
                exp = expand(rt, cp.read_text(encoding="utf-8"))
            except FileNotFoundError as exc:
                errs.append(f"L06_FSR3_PARITY: missing include in {cp}: {exc}")
                continue
            if "#include" in exp:
                errs.append(f"L06_FSR3_PARITY: unresolved #include in {cp}")
            h = hashlib.sha256(exp.encode()).hexdigest()
            if idx == 0:
                ref_hashes[cp.name] = h
            elif ref_hashes.get(cp.name) != h:
                errs.append(f"L06_FSR3_PARITY: {rt.parts[2]}/{cp.name} diverged from betapt")
    return errs


def main() -> int:
    ap = argparse.ArgumentParser(description="Executable repo linter replacing prose rules.")
    ap.add_argument("--repo", type=pathlib.Path, default=None, help="Check a single repo path")
    args = ap.parse_args()

    errors: List[str] = []
    if args.repo is not None:
        r = args.repo.resolve()
        d, l = check_repo_text_rules(r)
        errors.extend(f"L01_NO_EM_EN_DASH: {x}" for x in d)
        errors.extend(f"L02_NO_PERSONAL_LEAK: {x}" for x in l)
        errors.extend(check_modpack_repo(r))
        errors.extend(check_tekkit_version_sync(r))
        errors.extend(check_commit_identity(r))
        errors.extend(check_claude_md_paths(r))
    else:
        for name in REPOS:
            r = WORKSPACE_ROOT / name
            if not (r / ".git").exists():
                continue
            d, l = check_repo_text_rules(r)
            errors.extend(f"L01_NO_EM_EN_DASH: {x}" for x in d)
            errors.extend(f"L02_NO_PERSONAL_LEAK: {x}" for x in l)
            if name == "modpack-repo":
                errors.extend(check_modpack_repo(r))
            if name == "tekkitsmp-pt":
                errors.extend(check_tekkit_version_sync(r))
            errors.extend(check_commit_identity(r))
            errors.extend(check_claude_md_paths(r))
        errors.extend(check_fsr3_parity(WORKSPACE_ROOT))

    if errors:
        print(f"REPO LINT FAILED ({len(errors)} findings):")
        for e in errors[:50]:
            print("  FAIL ", e)
        if len(errors) > 50:
            print(f"  ... and {len(errors) - 50} more")
        return 1
    print("REPO LINT PASSED: 0 violations across all mechanical checks (L01-L11).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
