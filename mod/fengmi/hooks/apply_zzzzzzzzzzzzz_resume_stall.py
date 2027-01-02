#!/usr/bin/env python3
"""fengmi: 起播诊断日志（仅记录，不干预播放）。

在 PlayerManager.startMediaItem 的入口插一行 ResumeStallGuard.onStart(...)，把
「带位置起播」的位置/超时/线路写进 mod.log（tag=Play）；不再拦截 onPlayTimeout，
也不会做「超时后从 0 重来」这种会丢进度的动作。
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MANAGER = "app/src/main/java/com/fongmi/android/tv/player/PlayerManager.java"

START_ANCHOR = """        if (newMedia) mpvDrmExoFallback = false;
"""
START_CALL = """        com.fongmi.android.tv.playback.ResumeStallGuard.onStart(spec, startPositionMs, timeout, newMedia); // fengmi.resume-stall
"""


def main() -> None:
    path = ROOT / MANAGER
    if not path.is_file():
        raise SystemExit(f"[resume-stall] missing {MANAGER}")
    text = path.read_text(encoding="utf-8")
    if "ResumeStallGuard.onStart" not in text:
        if text.count(START_ANCHOR) != 1:
            raise SystemExit(f"[resume-stall] startMediaItem anchor count={text.count(START_ANCHOR)}")
        text = text.replace(START_ANCHOR, START_ANCHOR + START_CALL, 1)
        print("[resume-stall] patched startMediaItem")
    else:
        print("[resume-stall] already patched startMediaItem")
    path.write_text(text, encoding="utf-8")


if __name__ == "__main__":
    main()
