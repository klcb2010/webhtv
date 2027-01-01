#!/usr/bin/env python3
"""Rename the mobile Chinese home category label."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = ROOT / "app/src/mobile/res/values-zh-rCN/strings.xml"
OLD = '<string name="vod_home">推荐</string>'
NEW = '<string name="vod_home">热门影片推荐</string>'


def main() -> None:
    if not TARGET.is_file():
        raise SystemExit("[mobile-vod-home] missing mobile zh-rCN strings.xml")
    text = TARGET.read_text(encoding="utf-8")
    if NEW in text:
        print("[mobile-vod-home] already updated")
        return
    count = text.count(OLD)
    if count != 1:
        raise SystemExit(f"[mobile-vod-home] expected one vod_home label, got {count}")
    TARGET.write_text(text.replace(OLD, NEW, 1), encoding="utf-8")
    print("[mobile-vod-home] vod_home -> 热门影片推荐")


if __name__ == "__main__":
    main()
