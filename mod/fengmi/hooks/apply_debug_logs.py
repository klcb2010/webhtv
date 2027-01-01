#!/usr/bin/env python3
"""fengmi: 在 5.8.9 App.onCreate() 里调用 DebugLogStore.restoreEnabled()，
让个性设置「调试日志」开关在重启后恢复采集（鱼壳 diagnostics），并把同一开关
接到 ModDebugLog（播放器临时调试日志）的运行期开关。"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

APP = "app/src/main/java/com/fongmi/android/tv/App.java"
MARK = "// fengmi.debuglogs"
ANCHOR = "        initRuntime();\n"
RESTORE = "        com.github.catvod.crawler.DebugLogStore.restoreEnabled(); // fengmi.debuglogs\n"
INIT = "        com.fongmi.android.tv.utils.ModDebugLog.init(this); // fengmi.mod-debuglogs\n"
PREF = ("        try { com.fongmi.android.tv.utils.ModDebugLog.setRuntimeOverride("
        "com.fongmi.android.tv.setting.Setting.isDebugLog()); } catch (Throwable ignored) { } "
        "// fengmi.mod-debuglogs-pref\n")


def main() -> None:
    path = ROOT / APP
    if not path.is_file():
        print(f"[fengmi] WARN debuglogs: missing {APP}")
        return
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        if "ModDebugLog.init(this)" not in text:
            if RESTORE not in text:
                raise SystemExit("[fengmi] ERROR debuglogs: restore anchor missing while upgrading hook")
            text = text.replace(RESTORE, RESTORE + INIT, 1)
        if "ModDebugLog.setRuntimeOverride" not in text:
            idx = text.find(INIT)
            if idx < 0:
                raise SystemExit("[fengmi] ERROR debuglogs: init anchor missing while upgrading hook")
            end = idx + len(INIT)
            text = text[:end] + PREF + text[end:]
        path.write_text(text, encoding="utf-8")
        print("[fengmi] debuglogs: already patched (ensured runtime override from 调试日志)")
        return
    if text.count(ANCHOR) != 1:
        print(f"[fengmi] WARN debuglogs: anchor count={text.count(ANCHOR)} in {APP}")
        return
    text = text.replace(ANCHOR, ANCHOR + RESTORE + INIT + PREF, 1)
    path.write_text(text, encoding="utf-8")
    print("[fengmi] debuglogs: App.onCreate patched (diagnostics + temporary player logger)")


if __name__ == "__main__":
    main()
