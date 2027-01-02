#!/usr/bin/env python3
"""Open the diagnostics control dialog when the personal-setting diagnostics switch is enabled."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
APP = ROOT / "app/src/main/java/com/fongmi/android/tv/ui/activity/PersonalSettingActivity.java"
IMPORT = "import com.fongmi.android.tv.ui.dialog.DebugLogDialog;\n"
OLD = """        addAppearanceRow(personalContent, "调试日志", PersonalSettings.label(Setting.isDebugLog()), v -> {
            Setting.putDebugLog(!Setting.isDebugLog());
            updateAppearanceRow("调试日志", PersonalSettings.label(Setting.isDebugLog()));
        });"""
NEW = """        addAppearanceRow(personalContent, "调试日志", PersonalSettings.label(Setting.isDebugLog()), v -> {
            boolean enable = !Setting.isDebugLog();
            Setting.putDebugLog(enable);
            updateAppearanceRow("调试日志", PersonalSettings.label(Setting.isDebugLog()));
            if (enable) DebugLogDialog.show(this);
        }); // fengmi.debug-log-dialog"""

def main() -> None:
    if not APP.is_file():
        raise SystemExit("[fengmi] ERROR debug log dialog: PersonalSettingActivity.java missing")
    text = APP.read_text(encoding="utf-8")
    if "fengmi.debug-log-dialog" in text:
        print("[fengmi] debug log dialog: already wired")
        return
    if text.count(OLD) != 1:
        raise SystemExit("[fengmi] ERROR debug log dialog: diagnostics row anchor mismatch")
    if IMPORT not in text:
        anchor = "import com.fongmi.android.tv.ui.dialog.CspWarmupDialog;\n"
        if text.count(anchor) != 1:
            raise SystemExit("[fengmi] ERROR debug log dialog: import anchor mismatch")
        text = text.replace(anchor, anchor + IMPORT, 1)
    text = text.replace(OLD, NEW, 1)
    APP.write_text(text, encoding="utf-8")
    print("[fengmi] debug log dialog: enabling diagnostics now opens DebugLogDialog")

if __name__ == "__main__":
    main()
