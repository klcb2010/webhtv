#!/usr/bin/env python3
"""fengmi: 续播（历史记录带起播定位）卡住 → 同源从 0 重试一次，不再直接超时换源。

PlayerManager.onPlayTimeout 里插 ResumeStallGuard.handleTimeout；
startMediaItem 里插 ResumeStallGuard.onStart 记录起播位置/超时/线路（tag=Play）。
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.resume-stall"
MANAGER = "app/src/main/java/com/fongmi/android/tv/player/PlayerManager.java"

START_ANCHOR = """        if (newMedia) mpvDrmExoFallback = false;
"""
START_CALL = """        com.fongmi.android.tv.playback.ResumeStallGuard.onStart(spec, startPositionMs, timeout, newMedia); // fengmi.resume-stall
"""

TIMEOUT_OLD = """    private void onPlayTimeout() {
        callback.onError(ResUtil.getString(R.string.error_play_timeout));
        stop();
    }
"""

TIMEOUT_NEW = """    private void onPlayTimeout() {
        if (com.fongmi.android.tv.playback.ResumeStallGuard.handleTimeout(this, spec)) return; // fengmi.resume-stall
        callback.onError(ResUtil.getString(R.string.error_play_timeout));
        stop();
    }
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
    if "ResumeStallGuard.handleTimeout" not in text:
        count = text.count(TIMEOUT_OLD)
        if count != 1:
            raise SystemExit(f"[resume-stall] onPlayTimeout anchor count={count}")
        text = text.replace(TIMEOUT_OLD, TIMEOUT_NEW, 1)
        print("[resume-stall] patched onPlayTimeout")
    else:
        print("[resume-stall] already patched onPlayTimeout")
    path.write_text(text, encoding="utf-8")


if __name__ == "__main__":
    main()
