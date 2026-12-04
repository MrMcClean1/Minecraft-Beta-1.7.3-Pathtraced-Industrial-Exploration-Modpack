#!/usr/bin/env python3
"""
Through the Ages Hub: desktop GUI (Tkinter) + CLI launcher for all 5 path-traced Minecraft eras,
plus Optional Mods toggle manager (Alpha, Beta, Tekkit) and Museum Gallery viewer.

Usage:
  python hub.py                              # Opens desktop Hub window
  python hub.py --status                     # Prints chapter & bot roster status
  python hub.py --mods                       # Lists optional mods across Alpha, Beta, Tekkit
  python hub.py --toggle-mod <era> <mod_id>  # Toggles an optional mod ON/OFF (.jar <-> .jar.disabled)
  python hub.py --launch <chapter>           # Launches chapter in MultiMC
  python hub.py --setup-group                # Adds "Through the Ages" group to MultiMC instgroups.json
  python hub.py --export-html out.html       # Writes standalone HTML progress & roster dashboard
"""
import argparse
from pathlib import Path
import os
import sys

from chapters import (
    CHAPTERS,
    OPTIONAL_MODS,
    default_multimc_dir,
    default_tta_dir,
    discover_museum_shots,
    install_built_packs,
    launch_chapter,
    list_optional_mods,
    load_chapter_states,
    load_roster,
    read_properties,
    render_html,
    set_chapter_done,
    set_freeplay,
    sync_multimc_group,
    toggle_optional_mod,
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


def print_mods(multimc_dir: Path):
    for era in ("alpha", "beta", "tekkit"):
        items = list_optional_mods(era, multimc_dir)
        print(f"\n=== Optional Mods: {era.upper()} ({items[0]['instance'] if items else '-'}) ===")
        for it in items:
            state = "MISSING" if not it["present"] else ("ON " if it["enabled"] else "OFF")
            print(f"  [{state}] {it['id']:18s} | {it['name']} - {it['note']}")


def run_gui(tta_dir: Path, multimc_dir: Path):
    import tkinter as tk
    from tkinter import messagebox, ttk

    root = tk.Tk()
    root.title("Through the Ages - 5-Era Path-Traced Hub")
    root.geometry("920x740")
    root.configure(bg="#11151c")

    style = ttk.Style()
    try:
        style.theme_use("clam")
    except Exception:
        pass
    style.configure("TNotebook", background="#11151c", borderwidth=0)
    style.configure("TNotebook.Tab", background="#1b222c", foreground="#c9d1d9", padding=(12, 6))
    style.map("TNotebook.Tab", background=[("selected", "#238636")], foreground=[("selected", "#ffffff")])

    props = read_properties(tta_dir / "chapters.properties")
    freeplay_var = tk.BooleanVar(value=props.get("freeplay", "false").lower() == "true")
    status_var = tk.StringVar(value=f"Progress dir: {tta_dir}")

    header = tk.Frame(root, bg="#11151c", pady=10, padx=16)
    header.pack(fill="x")
    tk.Label(header, text="Through the Ages", fg="#e6edf3", bg="#11151c", font=("Segoe UI", 18, "bold")).pack(side="left")

    def on_freeplay():
        set_freeplay(freeplay_var.get(), tta_dir)
        refresh_all()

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

    nb = ttk.Notebook(root)
    nb.pack(fill="both", expand=True, padx=14, pady=(0, 6))

    tab_chapters = tk.Frame(nb, bg="#11151c", padx=8, pady=8)
    tab_mods = tk.Frame(nb, bg="#11151c", padx=8, pady=8)
    tab_museum = tk.Frame(nb, bg="#11151c", padx=8, pady=8)
    nb.add(tab_chapters, text="Chapters & Bot Roster")
    nb.add(tab_mods, text="Optional Mods (Toggle ON/OFF)")
    nb.add(tab_museum, text="Museum Gallery")

    chapters_frame = tk.Frame(tab_chapters, bg="#11151c")
    chapters_frame.pack(fill="x")

    roster_frame = tk.LabelFrame(tab_chapters, text="Traveling Companion Bot Roster", fg="#79c0ff", bg="#1b222c", padx=10, pady=8)
    roster_frame.pack(fill="both", expand=True, pady=(8, 4))
    roster_text = tk.Text(roster_frame, height=7, bg="#0d1117", fg="#e6edf3", relief="flat", font=("Consolas", 10))
    roster_text.pack(fill="both", expand=True)

    mods_frame = tk.Frame(tab_mods, bg="#11151c")
    mods_frame.pack(fill="both", expand=True)

    museum_body = tk.Frame(tab_museum, bg="#11151c")
    museum_body.pack(fill="both", expand=True, pady=(0, 8))
    museum_list = tk.Listbox(museum_body, bg="#0d1117", fg="#e6edf3", selectbackground="#238636", font=("Consolas", 10), width=46)
    museum_list.pack(side="left", fill="both", expand=True)
    preview_box = tk.Frame(museum_body, bg="#1b222c", width=360, padx=8, pady=8)
    preview_box.pack(side="right", fill="both", padx=(8, 0))
    preview_label = tk.Label(preview_box, text="Select a capture to preview", fg="#8b949e", bg="#1b222c")
    preview_label.pack(fill="both", expand=True)
    preview_meta = tk.Label(preview_box, text="", fg="#79c0ff", bg="#1b222c", wraplength=340, justify="left", font=("Segoe UI", 9))
    preview_meta.pack(fill="x", pady=(6, 0))
    museum_shots = []
    preview_img_ref = [None]

    def on_shot_select(_evt=None):
        sel = museum_list.curselection()
        if not sel or sel[0] >= len(museum_shots):
            return
        shot = museum_shots[sel[0]]
        preview_meta.configure(text=f"{shot['era']} - {shot['name']}\n{shot['meta'] or 'No PNG metadata'}")
        try:
            img = tk.PhotoImage(file=shot["path"])
            sx = max(1, img.width() // 320)
            sy = max(1, img.height() // 220)
            scale = max(sx, sy)
            if scale > 1:
                img = img.subsample(scale, scale)
            preview_img_ref[0] = img
            preview_label.configure(image=img, text="")
        except Exception:
            preview_img_ref[0] = None
            preview_label.configure(image="", text="Click 'Open Selected Capture' to view full image")

    museum_list.bind("<<ListboxSelect>>", on_shot_select)

    def open_selected_shot():
        sel = museum_list.curselection()
        if not sel:
            return
        shot = museum_shots[sel[0]]
        try:
            os.startfile(shot["path"])
        except Exception as e:
            status_var.set(f"Could not open image: {e}")

    tk.Button(tab_museum, text="Open Selected Capture", command=open_selected_shot, bg="#238636", fg="#ffffff", relief="flat", padx=12, pady=4).pack(anchor="w")

    footer = tk.Frame(root, bg="#161b22", pady=8, padx=16)
    footer.pack(fill="x")

    def on_group():
        p = sync_multimc_group(multimc_dir)
        status_var.set(f"Updated MultiMC group 'Through the Ages' in {p}")

    def on_install_packs():
        packs_dir = Path(__file__).resolve().parent.parent.parent / "packs-out"
        added = install_built_packs(packs_dir, multimc_dir)
        status_var.set("Installed into MultiMC: " + ", ".join(added) if added else f"All built packs already installed (checked {packs_dir})")

    def on_html():
        out = tta_dir / "through-the-ages-status.html"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(render_html(tta_dir), encoding="utf-8")
        status_var.set(f"Exported dashboard to {out}")

    tk.Button(footer, text="Refresh", command=lambda: refresh_all(), bg="#21262d", fg="#e6edf3", relief="flat", padx=10).pack(side="left", padx=(0, 6))
    tk.Button(footer, text="Setup MultiMC Group", command=on_group, bg="#21262d", fg="#e6edf3", relief="flat", padx=10).pack(side="left", padx=(0, 6))
    tk.Button(footer, text="Install Built Packs", command=on_install_packs, bg="#21262d", fg="#e6edf3", relief="flat", padx=10).pack(side="left", padx=(0, 6))
    tk.Button(footer, text="Export HTML Status", command=on_html, bg="#21262d", fg="#e6edf3", relief="flat", padx=10).pack(side="left", padx=(0, 6))
    tk.Label(footer, textvariable=status_var, fg="#8b949e", bg="#161b22").pack(side="right")

    def refresh_chapters():
        for w in chapters_frame.winfo_children():
            w.destroy()
        states = load_chapter_states(tta_dir)
        for s in states:
            ch = s["chapter"]
            border = "#3fb950" if s["completed"] else ("#58a6ff" if s["unlocked"] else "#30363d")
            card = tk.Frame(chapters_frame, bg="#1b222c", highlightbackground=border, highlightthickness=1, padx=10, pady=6)
            card.pack(fill="x", pady=3)
            left = tk.Frame(card, bg="#1b222c")
            left.pack(side="left", fill="x", expand=True)
            badge = "COMPLETED" if s["completed"] else ("UNLOCKED" if s["unlocked"] else "LOCKED")
            bcolor = "#7ee787" if s["completed"] else ("#79c0ff" if s["unlocked"] else "#8b949e")
            tk.Label(left, text=f"Chapter {ch.number}: {ch.title}  ({ch.era})  [{badge}]", fg=bcolor, bg="#1b222c", font=("Segoe UI", 10, "bold")).pack(anchor="w")
            tk.Label(left, text=f"Goals: {s['goals']}/{s['total']} (unlock next at {ch.unlock_goals}) | Look: {ch.look} | {ch.pack_ref}", fg="#9aa7b8", bg="#1b222c", font=("Segoe UI", 9)).pack(anchor="w")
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

            tk.Button(right, text="Launch", command=do_launch, bg="#238636" if s["unlocked"] else "#30363d", fg="#ffffff", relief="flat", width=10).pack(pady=1)

            def do_toggle(k=ch.key, cur=s["completed"]):
                set_chapter_done(k, not cur, tta_dir)
                refresh_chapters()

            tk.Button(right, text="Reset" if s["completed"] else "Mark Done", command=do_toggle, bg="#21262d", fg="#c9d1d9", relief="flat", width=10).pack(pady=1)

        bots = load_roster(tta_dir)
        roster_text.configure(state="normal")
        roster_text.delete("1.0", "end")
        if not bots:
            roster_text.insert("end", "No exported bots yet. Use /bot export [name] in any era, then /bot import in the next.\n")
        else:
            for b in bots:
                roster_text.insert("end", f"{b['name']:14s} | {b['archetype']:10s} | Origin: {b['origin']:16s} | Keepsake: {b['keepsake']:18s} | Eras: {b['chapters']}\n")
                if b["diary"]:
                    roster_text.insert("end", f"    Diary: {b['diary']}\n")
        roster_text.configure(state="disabled")

    def refresh_mods():
        for w in mods_frame.winfo_children():
            w.destroy()
        for era_key, title in (("alpha", "Alpha 1.1.2 (AlphaPT)"), ("beta", "Beta 1.7.3 (BetaPT-Modpack)"), ("tekkit", "Tekkit SMP 1.12.2 (TekkitSMP-J25)")):
            sec = tk.LabelFrame(mods_frame, text=title, fg="#79c0ff", bg="#1b222c", padx=8, pady=4)
            sec.pack(fill="x", pady=4)
            for it in list_optional_mods(era_key, multimc_dir):
                row = tk.Frame(sec, bg="#1b222c")
                row.pack(fill="x", pady=1)
                state = "Not installed" if not it["present"] else ("ON" if it["enabled"] else "OFF")
                col = "#7ee787" if it["enabled"] else "#8b949e"
                tk.Label(row, text=f"{it['name']} - {it['note']}", fg="#e6edf3", bg="#1b222c", font=("Segoe UI", 9)).pack(side="left")

                def do_mod_toggle(ek=era_key, mid=it["id"]):
                    ok, msg = toggle_optional_mod(ek, mid, multimc_dir)
                    status_var.set(msg)
                    refresh_mods()

                btn = tk.Button(row, text=state, command=do_mod_toggle, bg="#238636" if it["enabled"] else "#30363d", fg=col if not it["enabled"] else "#ffffff", relief="flat", width=12)
                if not it["present"]:
                    btn.configure(state="disabled")
                btn.pack(side="right")

    def refresh_museum():
        nonlocal museum_shots
        museum_list.delete(0, "end")
        museum_shots = discover_museum_shots(multimc_dir)
        if not museum_shots:
            museum_list.insert("end", "No museum captures or screenshots found yet.")
        for s in museum_shots:
            extra = f"  [{s['meta']}]" if s["meta"] else ""
            museum_list.insert("end", f"[{s['era']:16s}] {s['name']}{extra}")

    def refresh_all():
        refresh_chapters()
        refresh_mods()
        refresh_museum()

    refresh_all()
    root.mainloop()


def main():
    ap = argparse.ArgumentParser(description="Through the Ages 5-era Hub")
    ap.add_argument("--tta-dir", default="", help="Override ~/.minecraft-through-the-ages directory")
    ap.add_argument("--multimc", default="", help="Override MultiMC root directory")
    ap.add_argument("--status", action="store_true", help="Print status and bot roster to stdout")
    ap.add_argument("--mods", action="store_true", help="Print optional mod toggle state across Alpha, Beta, Tekkit")
    ap.add_argument("--toggle-mod", nargs=2, metavar=("ERA", "MOD_ID"), help="Toggle an optional mod ON/OFF")
    ap.add_argument("--freeplay", action="store_true", help="Treat all chapters as unlocked")
    ap.add_argument("--launch", default="", help="Launch a chapter by key (classic|indev|alpha|beta|tekkit)")
    ap.add_argument("--setup-group", action="store_true", help="Add Through the Ages group to MultiMC instgroups.json")
    ap.add_argument("--install-packs", default="", help="Unpack built pack zips from directory into MultiMC instances")
    ap.add_argument("--export-html", default="", help="Write standalone HTML dashboard")
    args = ap.parse_args()

    tta_dir = Path(args.tta_dir) if args.tta_dir else default_tta_dir()
    multimc_dir = Path(args.multimc) if args.multimc else default_multimc_dir()

    if args.install_packs:
        added = install_built_packs(Path(args.install_packs), multimc_dir)
        print("Installed:" if added else "No new packs to install.", ", ".join(added))
        return

    if args.toggle_mod:
        ok, msg = toggle_optional_mod(args.toggle_mod[0], args.toggle_mod[1], multimc_dir)
        print(msg)
        sys.exit(0 if ok else 1)
    if args.mods:
        print_mods(multimc_dir)
        return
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
