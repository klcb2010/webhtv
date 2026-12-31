#!/usr/bin/env python3
"""Install the global Toast gate in the app process."""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = ROOT / "app/src/main/java/com/fongmi/android/tv/App.java"
MARK = "fengmi.global-toast"

def main():
    text = TARGET.read_text(encoding="utf-8")
    if MARK in text:
        print("[global-toast] already patched")
        return
    anchor = "        Notify.createChannel();\n"
    if text.count(anchor) != 1:
        raise SystemExit("[global-toast] App Notify.createChannel anchor mismatch")
    call = "        try { com.fongmi.android.tv.utils.ToastGate.install(); } catch (Throwable ignored) {} // " + MARK + "\n"
    TARGET.write_text(text.replace(anchor, anchor + call, 1), encoding="utf-8")
    print("[global-toast] installed")

if __name__ == "__main__":
    main()
