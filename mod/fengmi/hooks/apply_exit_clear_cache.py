#!/usr/bin/env python3
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
ACTIVITIES = (
    ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/activity/HomeActivity.java",
    ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/activity/HomeActivity.java",
)
IMPORT = "import com.fongmi.android.tv.setting.ExitClearCachePolicy;"
MARK = "// fengmi.exit-clear-cache"

def patch(path):
    if not path.is_file():
        raise SystemExit(f"[exit-cache] missing activity: {path}")
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        return
    if IMPORT not in text:
        setting_import = "import com.fongmi.android.tv.setting.Setting;\n"
        if setting_import in text:
            text = text.replace(setting_import, IMPORT + "\n" + setting_import, 1)
        else:
            package_line = next((line for line in text.splitlines() if line.startswith("package ")), None)
            if package_line is None:
                raise SystemExit(f"[exit-cache] package declaration missing: {path}")
            text = text.replace(package_line, package_line + "\n\n" + IMPORT, 1)
    anchor = "        VodConfig.get().clear();\n"
    call = ("        if (ExitClearCachePolicy.shouldRun(isFinishing(), isChangingConfigurations())) {\n"
            "            ExitClearCachePolicy.runAsync(); " + MARK + "\n"
            "        }\n")
    if text.count(anchor) != 1:
        raise SystemExit(f"[exit-cache] VodConfig cleanup anchor mismatch: {path.name}")
    path.write_text(text.replace(anchor, anchor + call, 1), encoding="utf-8")
    print("[exit-cache] patched", path.name)

def main():
    for path in ACTIVITIES:
        patch(path)

if __name__ == "__main__":
    main()
