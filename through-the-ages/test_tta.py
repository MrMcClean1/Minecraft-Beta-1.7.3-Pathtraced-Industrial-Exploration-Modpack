#!/usr/bin/env python3
"""
End-to-end automated verification for Pack 7 (Through the Ages):
  1. Verifies all 5 chapters (Classic -> Indev -> Alpha -> Beta -> Tekkit) and unlock rules
  2. Verifies Freeplay mode unlocks all chapters independently
  3. Verifies cross-era bot-roster.properties parsing across all 5 eras (name, archetype, keepsake, diary)
  4. Verifies MultiMC instgroups.json group sync preserves existing groups cleanly
  5. Verifies HTML status dashboard generation
"""
import json
from pathlib import Path
import tempfile

from chapters import (
    CHAPTERS,
    list_optional_mods,
    load_chapter_states,
    load_roster,
    render_html,
    set_chapter_done,
    set_freeplay,
    sync_multimc_group,
    toggle_optional_mod,
    write_properties,
)


def main():
    assert len(CHAPTERS) == 5, f"expected 5 chapters, got {len(CHAPTERS)}"
    keys = [c.key for c in CHAPTERS]
    assert keys == ["classic", "indev", "alpha", "beta", "tekkit"], f"unexpected order: {keys}"

    with tempfile.TemporaryDirectory() as tmp:
        tta = Path(tmp) / "tta"
        tta.mkdir()

        # 1. Fresh state: only Classic unlocked
        s0 = load_chapter_states(tta)
        assert s0[0]["unlocked"] and not s0[1]["unlocked"], "fresh state should unlock only chapter 1"

        # 2. Progress sequentially through all 5 eras
        for i, ch in enumerate(CHAPTERS):
            set_chapter_done(ch.key, True, tta, player="MrMcClean")
            st = load_chapter_states(tta)
            assert st[i]["completed"], f"chapter {ch.key} should be completed"
            if i + 1 < len(CHAPTERS):
                assert st[i + 1]["unlocked"], f"completing {ch.key} should unlock {CHAPTERS[i + 1].key}"

        # 3. Freeplay unlocks all chapters even with zero progress
        tta_free = Path(tmp) / "tta_free"
        tta_free.mkdir()
        set_freeplay(True, tta_free)
        sf = load_chapter_states(tta_free)
        assert all(x["unlocked"] for x in sf), "freeplay should unlock all 5 chapters"

        # 4. Cross-era bot roster round-trip (Classic -> Indev -> Alpha -> Beta -> Tekkit format)
        roster_props = {
            "count": "2",
            "bot.0.name": "Tess",
            "bot.0.owner": "MrMcClean",
            "bot.0.archetype": "builder",
            "bot.0.origin": "Classic 0.30",
            "bot.0.keepsake": "diamond_pickaxe",
            "bot.0.chapters": "Classic 0.30, Indev 20100223, Alpha 1.1.2, Beta 1.7.3 Modpack, Tekkit SMP 1.12.2",
            "bot.0.diary": "Built Classic shelter | Founded Indev town | Reached the Moon",
            "bot.1.name": "Brock",
            "bot.1.owner": "MrMcClean",
            "bot.1.archetype": "miner",
            "bot.1.origin": "Alpha 1.1.2",
            "bot.1.keepsake": "iron_pickaxe",
            "bot.1.chapters": "Alpha 1.1.2, Beta 1.7.3 Modpack",
            "bot.1.diary": "Found diamonds at Y 12",
        }
        write_properties(tta / "bot-roster.properties", roster_props, "Through the Ages bot roster")
        bots = load_roster(tta)
        assert len(bots) == 2 and bots[0]["name"] == "Tess" and bots[0]["keepsake"] == "diamond_pickaxe"
        assert "Tekkit SMP 1.12.2" in bots[0]["chapters"]

        # 5. MultiMC instgroups.json merge preserves existing groups
        mmc = Path(tmp) / "MultiMC"
        for c in CHAPTERS:
            (mmc / "instances" / c.instance).mkdir(parents=True)
        ig = mmc / "instances" / "instgroups.json"
        ig.write_text(json.dumps({"formatVersion": "1", "groups": {"Existing": {"hidden": False, "instances": ["Other"]}}}), encoding="utf-8")
        sync_multimc_group(mmc)
        merged = json.loads(ig.read_text(encoding="utf-8"))
        assert "Existing" in merged["groups"], "existing MultiMC group must be preserved"
        assert merged["groups"]["Through the Ages"]["instances"] == [c.instance for c in CHAPTERS]

        # 6. HTML dashboard renders cleanly
        page = render_html(tta)
        assert "Through the Ages" in page and "Tess" in page and "The Space Age" in page

        # 7. Optional mods toggle round-trip across eras
        tk_mods = mmc / "instances" / "TekkitSMP-J25" / ".minecraft" / "mods"
        tk_mods.mkdir(parents=True, exist_ok=True)
        (tk_mods / "Clumps-3.1.2.jar").write_bytes(b"jar")
        ok1, msg1 = toggle_optional_mod("tekkit", "clumps", mmc)
        assert ok1 and (tk_mods / "Clumps-3.1.2.jar.disabled").is_file(), f"toggle off failed: {msg1}"
        ok2, msg2 = toggle_optional_mod("tekkit", "clumps", mmc)
        assert ok2 and (tk_mods / "Clumps-3.1.2.jar").is_file(), f"toggle on failed: {msg2}"
        assert any(x["id"] == "clumps" and x["enabled"] for x in list_optional_mods("tekkit", mmc))

        # 8. Integer done=N format compatibility from Java BotRoster.recordChapter
        tta_int = Path(tmp) / "tta_int"
        write_properties(tta_int / "chapters.properties", {"classic.done": "4", "classic.total": "5"}, "test")
        si = load_chapter_states(tta_int)
        assert si[0]["goals"] == 4 and si[0]["completed"] and si[1]["unlocked"], "integer done=4 should unlock Indev"

    print("PASS test_tta.py: all 8 Through the Ages end-to-end checks passed")


if __name__ == "__main__":
    main()
