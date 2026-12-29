#!/usr/bin/env python3
"""Fengmi mod: 壁纸切换改为主分支（webhtv main）内置壁纸循环。

- mobile  SettingFragment.setWallDefault: 原 1..4 循环 -> Setting.nextDefaultWall()
- leanback SettingActivity.setWallDefault: 同上
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "// fengmi.walls"
TARGETS = (
    ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/fragment/SettingFragment.java",
    ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/activity/SettingActivity.java",
)
OLD = "        Setting.putWall(Setting.getWall() == 4 ? 1 : Setting.getWall() + 1);\n"
NEW = "        Setting.putWall(Setting.nextDefaultWall()); // fengmi.walls\n"


def patch(path: Path) -> None:
    if not path.exists():
        print(f"[walls] WARN missing {path}")
        return
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print(f"[walls] already patched {path.name}")
        return
    if OLD not in text:
        print(f"[walls] WARN anchor not found in {path.name}")
        return
    text = text.replace(OLD, NEW, 1)
    path.write_text(text, encoding="utf-8")
    print(f"[walls] {path.name}: setWallDefault -> nextDefaultWall")


for t in TARGETS:
    patch(t)
