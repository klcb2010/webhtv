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
    method_start = text.find("protected void onDestroy()")
    if method_start < 0:
        raise SystemExit(f"[exit-cache] onDestroy method missing: {path.name}")
    super_call = "super.onDestroy();"
    call_at = text.find(super_call, method_start)
    if call_at < 0 or text.find(super_call, call_at + len(super_call)) >= 0:
        raise SystemExit(f"[exit-cache] onDestroy super-call anchor mismatch: {path.name}")
    call = ("        if (ExitClearCachePolicy.shouldRun(isFinishing(), isChangingConfigurations())) {\n"
            "            ExitClearCachePolicy.runAsync(); " + MARK + "\n"
            "        }\n")
    text = text[:call_at] + call + text[call_at:]
    path.write_text(text, encoding="utf-8")
    print("[exit-cache] patched", path.name)

def main():
    for path in ACTIVITIES:
        patch(path)

if __name__ == "__main__":
    main()
