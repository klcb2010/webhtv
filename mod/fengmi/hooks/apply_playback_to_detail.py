#!/usr/bin/env python3
"""Port the player back-to-detail preference to FongMi/TV 5.8.9."""
from __future__ import annotations
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.playback-to-detail"

def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"[playback-to-detail] {label}: expected one anchor, got {count}")
    return text.replace(old, new, 1)

def main() -> None:
    setting = ROOT / "app/src/main/java/com/fongmi/android/tv/setting/Setting.java"
    text = setting.read_text(encoding="utf-8")
    if "isPlayBackToDetail()" not in text:
        anchor = "public class Setting {\n"
        methods = """public class Setting {
    public static boolean isPlayBackToDetail() {
        return Prefers.getBoolean("play_back_to_detail", true);
    }

    public static void putPlayBackToDetail(boolean value) {
        Prefers.put("play_back_to_detail", value);
    }

    // fengmi.playback-to-detail
"""
        text = replace_once(text, anchor, methods, "Setting")
        setting.write_text(text, encoding="utf-8")

    for flavor in ("mobile", "leanback"):
        path = ROOT / f"app/src/{flavor}/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"
        text = path.read_text(encoding="utf-8")
        if MARK in text:
            print(f"[playback-to-detail] {flavor}: already patched")
            continue
        if flavor == "mobile":
            old = """        } else if (isFullscreen() && !isLock()) {
            exitFullscreen();
"""
            new = """        } else if (isFullscreen() && !isLock()) {
            if (com.fongmi.android.tv.setting.Setting.isPlayBackToDetail()) exitFullscreen();
            else {
                mViewModel.stopSearch();
                if (isTaskRoot()) startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                super.onBackInvoked();
            } // fengmi.playback-to-detail
"""
        else:
            old = """        } else if (isFullscreen()) {
            exitFullscreen();
"""
            new = """        } else if (isFullscreen()) {
            if (com.fongmi.android.tv.setting.Setting.isPlayBackToDetail()) exitFullscreen();
            else {
                mViewModel.stopSearch();
                if (isTaskRoot()) startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                super.onBackInvoked();
            } // fengmi.playback-to-detail
"""
        text = replace_once(text, old, new, flavor + " back")
        path.write_text(text, encoding="utf-8")
    print("[playback-to-detail] preference wired into mobile and leanback players")

if __name__ == "__main__":
    main()
