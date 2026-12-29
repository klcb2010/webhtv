#!/usr/bin/env python3
"""fengmi: 在 5.8.9 App.onCreate() 里调用 DebugLogStore.restoreEnabled()，
让个性设置「调试日志」开关在重启后恢复采集（鱼壳 diagnostics）。
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

APP = "app/src/main/java/com/fongmi/android/tv/App.java"
MARK = "// fengmi.debuglogs"
ANCHOR = "        initRuntime();\n"
CALL = "        com.github.catvod.crawler.DebugLogStore.restoreEnabled(); // fengmi.debuglogs\n"


def main() -> None:
    path = ROOT / APP
    if not path.is_file():
        print(f"[fengmi] WARN debuglogs: missing {APP}")
        return
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print("[fengmi] debuglogs: already patched")
        return
    if text.count(ANCHOR) != 1:
        print(f"[fengmi] WARN debuglogs: anchor count={text.count(ANCHOR)} in {APP}")
        return
    text = text.replace(ANCHOR, ANCHOR + CALL, 1)
    path.write_text(text, encoding="utf-8")
    print("[fengmi] debuglogs: App.onCreate patched (DebugLogStore.restoreEnabled)")


if __name__ == "__main__":
    main()
