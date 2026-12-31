#!/usr/bin/env python3
"""Prefer Simplified Chinese subtitle tracks in the Fengmi ExoPlayer selector."""
from pathlib import Path
import re
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
SOURCE = ROOT / "app/src/main/java/com/fongmi/android/tv/player/exo/ExoUtil.java"
MARK = "fengmi.preferred-text-language"


def main() -> None:
    if not SOURCE.is_file():
        raise SystemExit(f"[fengmi] missing ExoUtil: {SOURCE}")

    text = SOURCE.read_text(encoding="utf-8")
    if MARK in text:
        print("[fengmi] preferred subtitle language already wired")
        return
    if "LangUtil.getPreferredTextLanguages()" in text:
        print("[fengmi] preferred subtitle language call already exists")
        return

    pattern = re.compile(
        r"(?m)^(?P<indent>[ \\t]*)"
        r"(?:DefaultTrackSelector\\.)?Parameters\\.Builder\\s+"
        r"(?P<builder>[A-Za-z_$][A-Za-z0-9_$]*)\\s*=\\s*"
        r"trackSelector\\.buildUponParameters\\(\\);\\s*$"
    )
    matches = list(pattern.finditer(text))
    if len(matches) != 1:
        raise SystemExit(
            "[fengmi] ExoUtil track-selector builder anchor mismatch "
            f"(expected 1, found {len(matches)})"
        )

    match = matches[0]
    line = (
        f"{match.group('indent')}{match.group('builder')}.setPreferredTextLanguages("
        "com.fongmi.android.tv.player.track.LangUtil.getPreferredTextLanguages()); "
        f"// {MARK}\\n"
    )
    text = text[:match.end()] + "\\n" + line.rstrip("\\n") + text[match.end():]
    SOURCE.write_text(text, encoding="utf-8")

    verified = SOURCE.read_text(encoding="utf-8")
    if verified.count(MARK) != 1 or "setPreferredTextLanguages(" not in verified:
        raise SystemExit("[fengmi] preferred subtitle language verification failed")
    print("[fengmi] Simplified-Chinese-first subtitle preference wired")


if __name__ == "__main__":
    main()
