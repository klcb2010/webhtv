#!/usr/bin/env python3
"""Attach the existing parental-lock gate to each HomeActivity resume lifecycle."""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
ACTIVITIES = (
    ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/activity/HomeActivity.java",
    ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/activity/HomeActivity.java",
)
MARK = "// fengmi.child-lock-gate"

def patch(path):
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        return
    resume = text.find("protected void onResume()")
    if resume >= 0:
        end = text.find("\n    }", resume)
        if end < 0:
            raise SystemExit(f"[child-lock] onResume end missing: {path.name}")
        body = text[resume:end]
        call = "super.onResume();"
        if body.count(call) != 1:
            raise SystemExit(f"[child-lock] onResume super-call mismatch: {path.name}")
        pos = text.find(call, resume, end) + len(call)
        text = text[:pos] + "\n        com.fongmi.android.tv.ui.dialog.ChildLockGateDialog.showIfNeeded(this); " + MARK + text[pos:]
    else:
        anchor = "    @Override\n    protected void onSaveInstanceState("
        if text.count(anchor) != 1:
            raise SystemExit(f"[child-lock] onSaveInstanceState anchor mismatch: {path.name}")
        method = (
            "    @Override\n"
            "    protected void onResume() {\n"
            "        super.onResume();\n"
            "        com.fongmi.android.tv.ui.dialog.ChildLockGateDialog.showIfNeeded(this); " + MARK + "\n"
            "    }\n\n"
        )
        text = text.replace(anchor, method + anchor, 1)
    path.write_text(text, encoding="utf-8")
    print("[child-lock] patched", path.name)

def main():
    for path in ACTIVITIES:
        if not path.is_file():
            raise SystemExit(f"[child-lock] missing {path}")
        patch(path)

if __name__ == "__main__":
    main()
