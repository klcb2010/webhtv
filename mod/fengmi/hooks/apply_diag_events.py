#!/usr/bin/env python3
"""fengmi: 在 mobile/leanback VideoActivity 的 onPrepare/onError/onStateChanged 插一行诊断事件，
让鱼壳 diagnostics 调试日志的「播放流程」有内容（类见 player/DiagnosticHooks.java）。
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

TARGETS = (
    "app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
    "app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
)
MARK = "// fengmi.diag"
PATCHES = (
    ("    @Override\n    protected void onPrepare() {\n",
     "        com.fongmi.android.tv.player.DiagnosticHooks.prepare(); // fengmi.diag\n"),
    ("    @Override\n    protected void onError(String msg) {\n",
     "        com.fongmi.android.tv.player.DiagnosticHooks.error(msg); // fengmi.diag\n"),
    ("    @Override\n    protected void onStateChanged(int state) {\n",
     "        com.fongmi.android.tv.player.DiagnosticHooks.state(state); // fengmi.diag\n"),
)


def main() -> None:
    for rel in TARGETS:
        path = ROOT / rel
        if not path.is_file():
            print(f"[fengmi] WARN diag events: missing {rel}")
            continue
        text = path.read_text(encoding="utf-8")
        if MARK in text:
            print(f"[fengmi] diag events: already patched ({rel})")
            continue
        changed = 0
        for anchor, call in PATCHES:
            if text.count(anchor) != 1:
                print(f"[fengmi] WARN diag events: anchor count={text.count(anchor)} for {anchor.strip().splitlines()[-1]}")
                continue
            text = text.replace(anchor, anchor + call, 1)
            changed += 1
        path.write_text(text, encoding="utf-8")
        print(f"[fengmi] diag events: {rel} patched {changed}/3")


if __name__ == "__main__":
    main()
