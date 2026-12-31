#!/usr/bin/env python3
"""Gate the existing FongMi backup call with the Fengmi auto-backup preference."""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
ACTIVITIES = (
    ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/activity/HomeActivity.java",
    ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/activity/HomeActivity.java",
)
MARK = "// fengmi.auto-backup"

def patch(path):
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print("[auto-backup] already patched", path.name)
        return
    old = "            BackupManager.backup();"
    if text.count(old) != 1:
        raise SystemExit(f"[auto-backup] expected one BackupManager.backup() in {path.name}, found {text.count(old)}")
    new = (
        "            if (com.fongmi.android.tv.setting.AutoBackupPolicy.shouldRun("
        "com.fongmi.android.tv.setting.Setting.isAutoBackup(), "
        "com.fongmi.android.tv.setting.Setting.hasFileAccess(), "
        "isFinishing(), isChangingConfigurations())) {\n"
        "                BackupManager.backup(); " + MARK + "\n"
        "            }"
    )
    path.write_text(text.replace(old, new, 1), encoding="utf-8")
    print("[auto-backup] patched", path.name)

def main():
    for path in ACTIVITIES:
        if not path.is_file():
            raise SystemExit(f"[auto-backup] missing {path}")
        patch(path)

if __name__ == "__main__":
    main()
