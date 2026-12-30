#!/usr/bin/env python3
"""Expose MPV audio decoder mode through the pinned FongMi 5.8.9 PlayerSetting API."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = ROOT / "app/src/main/java/com/fongmi/android/tv/setting/PlayerSetting.java"

OLD_KEY = """        if (engine == ENGINE_MPV) return trackType == C.TRACK_TYPE_VIDEO ? "decode_mpv_video_mode" : null;
"""
NEW_KEY = """        if (engine == ENGINE_MPV) {
            return switch (trackType) {
                case C.TRACK_TYPE_AUDIO -> "decode_mpv_audio_mode";
                case C.TRACK_TYPE_VIDEO -> "decode_mpv_video_mode";
                default -> null;
            };
        }
"""
OLD_SUPPORTED = """        return engine != ENGINE_MPV || mode != DecoderMode.SOFTWARE;
"""
NEW_SUPPORTED = """        return engine == ENGINE_MPV || engine == ENGINE_EXO;
"""

def replace_once(source: str, old: str, new: str, label: str) -> str:
    count = source.count(old)
    if count == 0:
        if new in source:
            print(f"[fengmi] MPV audio decoder mode: {label} already patched")
            return source
        raise SystemExit(f"[fengmi] MPV audio decoder mode: missing {label}")
    if count != 1:
        raise SystemExit(f"[fengmi] MPV audio decoder mode: ambiguous {label}: {count}")
    return source.replace(old, new, 1)

def main() -> None:
    if not TARGET.is_file():
        raise SystemExit(f"[fengmi] MPV audio decoder mode: missing target {TARGET}")
    source = TARGET.read_text(encoding="utf-8")
    source = replace_once(source, OLD_KEY, NEW_KEY, "MPV decoder preference key")
    source = replace_once(source, OLD_SUPPORTED, NEW_SUPPORTED, "decoder mode support")
    TARGET.write_text(source, encoding="utf-8")
    print("[fengmi] MPV audio/video decoder preferences now persist and can select software mode")

if __name__ == "__main__":
    main()
