#!/usr/bin/env python3
"""Apply the configured per-engine preload-ahead window to Media3 disk preload."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = ROOT / "app/src/main/java/com/fongmi/android/tv/player/exo/ExoDiskPreload.java"

OLD = "setDurationMs(PreloadSetting.getDurationMs())"
NEW = "setDurationMs(PreloadSetting.getEffectiveDurationMs())"

def main() -> None:
    if not TARGET.is_file():
        raise SystemExit(f"[fengmi] ERROR preload ahead: missing {TARGET}")
    source = TARGET.read_text(encoding="utf-8")
    if NEW in source:
        print("[fengmi] preload ahead window already applied")
        return
    count = source.count(OLD)
    if count != 1:
        raise SystemExit(f"[fengmi] ERROR preload ahead: expected one duration anchor, found {count}")
    TARGET.write_text(source.replace(OLD, NEW, 1), encoding="utf-8")
    print("[fengmi] configured preload-ahead window wired into DiskPreloadManager")

if __name__ == "__main__":
    main()
