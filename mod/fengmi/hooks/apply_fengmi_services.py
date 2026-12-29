#!/usr/bin/env python3
"""fengmi: 在 5.8.9 Nano.addProcess() 注册额外 HTTP 进程（对应鱼壳 server/process）。

- DriveCheck（POST /pan/check 网盘链接检测）
- DebugLogs（鱼壳 diagnostics 调试日志服务：/debug/logs 页面、/debug/stream、/debug/diag/* 等）
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

NANO = "app/src/main/java/com/fongmi/android/tv/server/Nano.java"
MARK = "// fengmi.services"
ANCHOR = "        process.add(new Action());\n"
CALLS = (
    "        process.add(new DriveCheck()); // fengmi.services\n"
    "        process.add(new DebugLogs()); // fengmi.services\n"
)
IMPORTS = (
    "import com.fongmi.android.tv.server.process.DriveCheck;",
    "import com.fongmi.android.tv.server.process.DebugLogs;",
)
IMPORT_ANCHOR = "import com.fongmi.android.tv.server.process.Action;"


def main() -> None:
    path = ROOT / NANO
    if not path.is_file():
        print(f"[fengmi] WARN services: missing {NANO}")
        return
    text = path.read_text(encoding="utf-8")
    for imp in IMPORTS:
        if imp in text:
            continue
        if IMPORT_ANCHOR in text:
            text = text.replace(IMPORT_ANCHOR, imp + "\n" + IMPORT_ANCHOR, 1)
        else:
            print(f"[fengmi] WARN services: import anchor missing for {imp}")
    if MARK not in text:
        if ANCHOR in text:
            text = text.replace(ANCHOR, ANCHOR + CALLS, 1)
            print("[fengmi] services: Nano addProcess patched (DriveCheck + DebugLogs)")
        else:
            print("[fengmi] WARN services: addProcess anchor not found")
    else:
        print("[fengmi] services: already patched")
    path.write_text(text, encoding="utf-8")


if __name__ == "__main__":
    main()
