#!/usr/bin/env python3
"""
Through the Ages Hub: desktop GUI (Tkinter) + CLI launcher for all 5 path-traced Minecraft eras.

Usage:
  python hub.py                         # Opens desktop Hub window
  python hub.py --status                # Prints chapter & bot roster status in terminal
  python hub.py --launch <chapter>      # Launches chapter in MultiMC (classic|indev|alpha|beta|tekkit)
  python hub.py --setup-group           # Adds "Through the Ages" group to MultiMC instgroups.json
  python hub.py --export-html out.html  # Writes standalone HTML progress & roster dashboard
"""
import argparse
from pathlib import Path
import sys

from chapters import (
    CHAPTERS,
    default_multimc_dir,
    default_tta_dir,
    launch_chapter,
    load_chapter_states,
    load_roster,
    read_properties,
    render_html,
    set_chapter_done,
    set_freeplay,
    sync_multimc_group,
)


def print_status(tta_dir: Path, freeplay: bool = False):
    states = load_chapter_states(tta_dir, freeplay=True if freeplay else None)
    done = sum(1 for s in states if s["completed"])
    print(f"=== Through the Ages ({done}/{len(CHAPTERS)} chapters completed) ===")
    for s in states:
        ch = s["chapter"]
        tag = "DONE" if s["completed"] else ("OPEN" if s["unlocked"] else "LOCKED")
        print(f"  [{tag:6s}] Ch.{ch.number} {ch.title} ({ch.era}) | {s['goals']}/{s['total']} goals | {ch.instance} | Look: {ch.look}")
    bots = load_roster(tta_dir)
    print(f"\n=== Traveling Bot Roster ({len(bots)}) ===")
    if not bots:
        print("  (none yet - run /bot export in any era)")
    for b in bots:
        print(f"  - {b['name']} ({b['archetype']}, from {b['origin']}, keepsake: {b['keepsake']}, eras: {b['chapters']})")


def run_gui(tta_dir: Path, multimc_dir: Path):
    import tkinter as tk
    from tkinter import messagebox

    root = tk.Tk()
    root.title("Through the Ages - 5-Era Path-Traced Hub")
    root.geometry("880x720")
    root.configure(bg="#11151c")

    props = read_properties(tta_dir / "chapters.properties")
    freeplay_var = tk.BooleanVar(value=props.get("freeplay", "false").lower() == "true")
    status_var = tk.StringVar(value=f"Progress dir: {tta_dir}")

    header = tk.Frame(root, bg="#11151c", pady=10, padx=16)
    header.pack(fill="x")
    tk.Label(header, text="Through the Ages", fg="#e6edf3", bg="#11151c", font=("Segoe UI", 18, "bold")).pack(side="left")

    def on_freeplay():
        set_freeplay(freeplay_var.get(), tta_dir)
        refresh()

    tk.Checkbutton(
        header,
        text="Freeplay (all chapters unlocked)",
        variable=freeplay_var,
        command=on_freeplay,
        fg="#c9d1d9",
        bg="#11151c",
        selectcolor="#1b222c",
        activebackground="#11151c",
        activeforeground="#ffffff",
    ).pack(side="right")

    body = tk.Frame(root, bg="#11151c", padx=16)
    body.pack(fill="both", expand=True)

    chapters_frame = tk.Frame(body, bg="#11151c")
    chapters_frame.pack(fill="x")

    roster_frame = tk.LabelFrame(body, text="Traveling Companion Bot Roster", fg="#79c0ff", bg="#1b222c", padx=10, pady=8)
    roster_frame.pack(fill="both", expand=True, pady=(10, 8))
    roster_text = tk.Text(roster_frame, height=8, bg="#0d1117", fg="#e6edf3", relief="flat", font=("Consolas", 10))
    roster_text.pack(fill="both", expand=True)

    footer = tk.Frame(root, bg="#161b22", pady=8, padx=16)
    footer.pack(fill="x")

    def on_group():
        p = sync_multimc_group(multimc_dir)
        status_var.set(f"Updated MultiMC group 'Through the Ages' in {p}")

    def on_html():
        out = tta_dir / "through-the-ages-status.html"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(render_html(tta_dir), encoding="utf-8")
        status_var.set(f"Exported dashboard to {out}")

    tk.Button(footer, text="Refresh", command=lambda: refresh(), bg="#21262d", fg="#e6edf3", relief="flat", padx=10).pack(side="left", padx=(0, 6))
    tk.Button(footer, text="Setup MultiMC Group", command=on_group, bg="#21262d", fg="#e6edf3", relief="flat", padx=10).pack(side="left", padx=(0, 6))
    tk.Button(footer, text="Export HTML Status", command=on_html, bg="#21262d", fg="#e6edf3", relief="flat", padx=10).pack(side="left", padx=(0, 6))
    tk.Label(footer, textvariable=status_var, fg="#8b949e", bg="#161b22").pack(side="right")

    def refresh():
        for w in chapters_frame.winfo_children():
            w.destroy()
        states = load_chapter_states(tta_dir)
        for s in states:
            ch = s["chapter"]
            border = "#3fb950" if s["completed"] else ("#58a6ff" if s["unlocked"] else "#30363d")
            card = tk.Frame(chapters_frame, bg="#1b222c", highlightbackground=border, highlightthickness=1, padx=10, pady=8)
            card.pack(fill="x", pady=4)

            left = tk.Frame(card, bg="#1b222c")
            left.pack(side="left", fill="x", expand=True)
            badge = "COMPLETED" if s["completed"] else ("UNLOCKED" if s["unlocked"] else "LOCKED")
            bcolor = "#7ee787" if s["completed"] else ("#79c0ff" if s["unlocked"] else "#8b949e")
            tk.Label(
                left,
                text=f"Chapter {ch.number}: {ch.title}  ({ch.era})  [{badge}]",
                fg=bcolor,
                bg="#1b222c",
                font=("Segoe UI", 11, "bold"),
            ).pack(anchor="w")
            tk.Label(
                left,
                text=f"Goals: {s['goals']}/{s['total']} (unlock next at {ch.unlock_goals})  |  Look: {ch.look}  |  {ch.pack_ref}",
                fg="#9aa7b8",
                bg="#1b222c",
                font=("Segoe UI", 9),
            ).pack(anchor="w")
            tk.Label(left, text=ch.summary, fg="#c9d1d9", bg="#1b222c", font=("Segoe UI", 9)).pack(anchor="w")

            right = tk.Frame(card, bg="#1b222c")
            right.pack(side="right")

            def do_launch(k=ch.key, ok_open=s["unlocked"]):
                if not ok_open and not freeplay_var.get():
                    if not messagebox.askyesno("Chapter Locked", "Previous chapter is not complete yet. Launch anyway in Freeplay?"):
                        return
                ok, msg = launch_chapter(k, multimc_dir)
                status_var.set(msg)
                if not ok:
                    messagebox.showwarning("Launch", msg)

            tk.Button(
                right,
                text="Launch",
                command=do_launch,
                bg="#238636" if s["unlocked"] else "#30363d",
                fg="#ffffff",
                relief="flat",
                width=10,
            ).pack(pady=2)

            def do_toggle(k=ch.key, cur=s["completed"]):
                set_chapter_done(k, not cur, tta_dir)
                refresh()

            tk.Button(
                right,
                text="Reset" if s["completed"] else "Mark Done",
                command=do_toggle,
                bg="#21262d",
                fg="#c9d1d9",
                relief="flat",
                width=10,
            ).pack(pady=2)

        bots = load_roster(tta_dir)
        roster_text.configure(state="normal")
        roster_text.delete("1.0", "end")
        if not bots:
            roster_text.insert("end", "No exported bots yet.\nUse /bot export [name] in Classic, Indev, Alpha, Beta, or Tekkit, then /bot import in the next era.\n")
        else:
            for b in bots:
                roster_text.insert(
                    "end",
                    f"{b['name']:14s} | {b['archetype']:10s} | Origin: {b['origin']:16s} | Keepsake: {b['keepsake']:18s} | Eras: {b['chapters']}\n"
                )
                if b["diary"]:
                    roster_text.insert("end", f"    Diary: {b['diary']}\n")
        roster_text.configure(state="disabled")

    refresh()
    root.mainloop()


def main():
    ap = argparse.ArgumentParser(description="Through the Ages 5-era Hub")
    ap.add_argument("--tta-dir", default="", help="Override ~/.minecraft-through-the-ages directory")
    ap.add_argument("--multimc", default="", help="Override MultiMC root directory")
    ap.add_argument("--status", action="store_true", help="Print status and bot roster to stdout")
    ap.add_argument("--freeplay", action="store_true", help="Treat all chapters as unlocked")
    ap.add_argument("--launch", default="", help="Launch a chapter by key (classic|indev|alpha|beta|tekkit)")
    ap.add_argument("--setup-group", action="store_true", help="Add Through the Ages group to MultiMC instgroups.json")
    ap.add_argument("--export-html", default="", help="Write standalone HTML dashboard")
    args = ap.parse_args()

    tta_dir = Path(args.tta_dir) if args.tta_dir else default_tta_dir()
    multimc_dir = Path(args.multimc) if args.multimc else default_multimc_dir()

    if args.setup_group:
        p = sync_multimc_group(multimc_dir)
        print(f"Updated MultiMC group in {p}")
        return
    if args.export_html:
        out = Path(args.export_html)
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(render_html(tta_dir), encoding="utf-8")
        print(f"Wrote {out}")
        return
    if args.launch:
        ok, msg = launch_chapter(args.launch, multimc_dir)
        print(msg)
        sys.exit(0 if ok else 1)
    if args.status:
        print_status(tta_dir, args.freeplay)
        return
    run_gui(tta_dir, multimc_dir)


if __name__ == "__main__":
    main()
