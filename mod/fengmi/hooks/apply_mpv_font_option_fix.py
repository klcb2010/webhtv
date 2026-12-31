#!/usr/bin/env python3
"""Fix duplicate MPV per-file sub-fonts-dir options in the pinned 5.8.9 source.

MpvPlayerConfig.Builder.setDefaultFontDirectories() already adds sub-fonts-dir.
The pinned MpvUtil.buildSubtitleOptions() also added it through
MpvSubtitleOptions.setFontsDirectory() whenever a custom font was selected.
Both options are later composed with MpvPerFileOptions.add(), which rejects
duplicate names and crashes playback. Keep exactly one source of that option,
pointing it at the selected font's directory when one is selected.
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = ROOT / "app/src/main/java/com/fongmi/android/tv/player/mpv/MpvUtil.java"

OLD_CONFIG = """        File defaultFontsDirectory = ExternalFont.getDirectory();
        AndroidFontConfig.prepare();
        MpvPlayerConfig.Builder builder = new MpvPlayerConfig.Builder().setDataSourceFactory(createDataSourceFactory()).setDefaultFontDirectories(defaultFontsDirectory, defaultFontsDirectory).addConfigDirectory(Path.mpv());
"""
NEW_CONFIG = """        File defaultFontsDirectory = ExternalFont.getDirectory();
        // fengmi: setDefaultFontDirectories owns the single sub-fonts-dir option.
        // Use the selected font's directory without adding it a second time below.
        File subtitleFontsDirectory = font == null ? defaultFontsDirectory : font.directory();
        AndroidFontConfig.prepare();
        MpvPlayerConfig.Builder builder = new MpvPlayerConfig.Builder().setDataSourceFactory(createDataSourceFactory()).setDefaultFontDirectories(subtitleFontsDirectory, defaultFontsDirectory).addConfigDirectory(Path.mpv());
"""

OLD_FONT_DIR = """        if (font != null) builder.setFontsDirectory(font.directory().getAbsolutePath());
"""
NEW_FONT_DIR = ""

def replace_once(source: str, old: str, new: str, label: str, already: str) -> str:
    count = source.count(old)
    if count == 1:
        return source.replace(old, new, 1)
    if count == 0 and already in source:
        print(f"[fengmi] MPV font option fix already applied: {label}")
        return source
    raise SystemExit(f"[fengmi] MPV font option fix: expected one {label} anchor, found {count}")

def main() -> None:
    if not TARGET.is_file():
        raise SystemExit(f"[fengmi] MPV font option fix: missing {TARGET}")
    source = TARGET.read_text(encoding="utf-8")
    source = replace_once(
        source, OLD_CONFIG, NEW_CONFIG, "font-directory configuration",
        "File subtitleFontsDirectory = font == null ? defaultFontsDirectory : font.directory();",
    )
    source = replace_once(
        source, OLD_FONT_DIR, NEW_FONT_DIR, "duplicate setFontsDirectory call",
        "if (font != null) builder.setFontFamily(font.familyName());",
    )
    TARGET.write_text(source, encoding="utf-8")
    if source.count('"sub-fonts-dir"') > 0:
        print("[fengmi] MPV font directory is now configured from one option source")
    else:
        print("[fengmi] MPV font directory configuration hook applied")

if __name__ == "__main__":
    main()
