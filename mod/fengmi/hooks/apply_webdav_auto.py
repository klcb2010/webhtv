#!/usr/bin/env python3
"""fengmi: 在 5.8.9 App.onCreate() 里注册 WebDAV 自动同步（FengmiWebDavAuto）。

进入前台（上次同步超过 30 分钟时）、离开播放页、退到后台时会自动跑一次 WebDAV 同步。
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

APP = "app/src/main/java/com/fongmi/android/tv/App.java"
MARK = "// fengmi.webdav.auto"
ANCHOR = "        registerActivityLifecycleCallbacks(this);\n"
CALL = "        com.fongmi.android.tv.fengmi.webdav.FengmiWebDavAuto.register(); " + MARK + "\n"


def main() -> None:
    path = ROOT / APP
    if not path.is_file():
        print(f"[fengmi] WARN webdav auto: missing {APP}")
        return
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print("[fengmi] webdav auto: already patched")
        return
    if text.count(ANCHOR) != 1:
        print(f"[fengmi] WARN webdav auto: anchor count={text.count(ANCHOR)} in {APP}")
        return
    text = text.replace(ANCHOR, ANCHOR + CALL, 1)
    path.write_text(text, encoding="utf-8")
    print("[fengmi] webdav auto: App.onCreate patched (FengmiWebDavAuto.register)")


if __name__ == "__main__":
    main()
