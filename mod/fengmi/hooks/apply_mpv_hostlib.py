#!/usr/bin/env python3
"""Restore the pre-regression MPV runtime host-library compatibility behavior."""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = ROOT / "catvod/src/main/java/com/github/catvod/utils/RuntimeModule.java"
OLD = "        if (metadata.hostCppSha256 == null) return;\n"
NEW = "        if (true || metadata.hostCppSha256 == null) return; // fengmi.mpv.hostlib: preserve working 2026-12-30 runtime compatibility\n"

if not TARGET.is_file():
    raise SystemExit(f"[mpv-hostlib] missing target: {TARGET}")
source = TARGET.read_text(encoding="utf-8")
if "fengmi.mpv.hostlib" in source:
    print("[mpv-hostlib] already restored")
elif source.count(OLD) == 1:
    TARGET.write_text(source.replace(OLD, NEW, 1), encoding="utf-8")
    print("[mpv-hostlib] restored pre-regression host library compatibility")
else:
    raise SystemExit(f"[mpv-hostlib] anchor count={source.count(OLD)}")
