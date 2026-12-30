#!/usr/bin/env python3
"""Avoid InvalidSetHasFixedSize on mobile RecyclerViews whose XML height wraps content."""
from pathlib import Path
import sys

root = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
path = root / "app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"
if not path.exists():
    raise SystemExit(f"[fengmi] mobile lint: missing {path}")

text = path.read_text(encoding="utf-8")
updated = text
for name in ("flag", "episode", "quality"):
    updated = updated.replace(f"mBinding.{name}.setHasFixedSize(true);", f"mBinding.{name}.setHasFixedSize(false);")

if updated == text:
    if all(f"mBinding.{name}.setHasFixedSize(false);" in text for name in ("flag", "episode", "quality")):
        print("[fengmi] mobile lint: RecyclerView fixed-size flags already disabled")
    else:
        raise SystemExit("[fengmi] mobile lint: expected RecyclerView calls not found")
else:
    path.write_text(updated, encoding="utf-8")
    print("[fengmi] mobile lint: disabled fixed-size optimization for wrap_content RecyclerViews")
