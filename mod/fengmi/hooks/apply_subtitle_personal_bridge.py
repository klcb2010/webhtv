#!/usr/bin/env python3
"""Bridge personal subtitle appearance changes to FongMi's native player settings."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "// fengmi.subtitle-personal-bridge"

def patch(path: Path, old: str, new: str, label: str) -> None:
    if not path.is_file():
        raise SystemExit(f"[subtitle-personal] missing {path}")
    source = path.read_text(encoding="utf-8")
    if MARK in source:
        print(f"[subtitle-personal] already patched {label}")
        return
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"[subtitle-personal] {label}: expected one anchor, found {count}")
    path.write_text(source.replace(old, new, 1), encoding="utf-8")
    print(f"[subtitle-personal] patched {label}")

def patch_player_manager() -> None:
    """Re-apply the stored subtitle style every time a media item starts."""
    path = ROOT / "app/src/main/java/com/fongmi/android/tv/player/PlayerManager.java"
    if not path.is_file():
        raise SystemExit(f"[subtitle-personal] missing {path}")
    source = path.read_text(encoding="utf-8")
    mark = "// fengmi.subtitle-style-on-start"
    if mark in source:
        print("[subtitle-personal] already patched PlayerManager")
        return
    old = "        ensureEngine(spec.checkUa());\n        if (newMedia) timeshift.start(spec);\n"
    new = ("        ensureEngine(spec.checkUa());\n"
           "        try { if (engine != null) engine.applySubtitleStyle(); } catch (Throwable ignored) { } " + mark + "\n"
           "        if (newMedia) timeshift.start(spec);\n")
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"[subtitle-personal] PlayerManager anchor count={count}")
    path.write_text(source.replace(old, new, 1), encoding="utf-8")
    print("[subtitle-personal] patched PlayerManager subtitle style on media start")


def main() -> None:
    event = ROOT / "app/src/main/java/com/fongmi/android/tv/event/RefreshEvent.java"
    patch(
        event,
        '    public static void danmaku(String path) {\n',
        '    public static void subtitleStyle() { // ' + MARK + '\n'
        '        EventBus.getDefault().post(new RefreshEvent(Type.SUBTITLE_STYLE));\n'
        '    }\n\n'
        '    public static void danmaku(String path) {\n',
        "RefreshEvent",
    )
    source = event.read_text(encoding="utf-8")
    old_enum = "HOME, CATEGORY, HISTORY, KEEP, SIZE, THEME, LIVE, DETAIL, PLAYER, SUBTITLE, DANMAKU"
    new_enum = "HOME, CATEGORY, HISTORY, KEEP, SIZE, THEME, LIVE, DETAIL, PLAYER, SUBTITLE, SUBTITLE_STYLE, DANMAKU"
    if new_enum not in source:
        if source.count(old_enum) != 1:
            raise SystemExit("[subtitle-personal] RefreshEvent enum anchor mismatch")
        event.write_text(source.replace(old_enum, new_enum, 1), encoding="utf-8")

    old = '        else if (event.getType() == RefreshEvent.Type.SUBTITLE) player().setSub(Sub.from(event.getPath()));\n'
    new = old + '        else if (event.getType() == RefreshEvent.Type.SUBTITLE_STYLE) player().applySubtitleStyle(); ' + MARK + '\n'
    for flavor in ("mobile", "leanback"):
        path = ROOT / f"app/src/{flavor}/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"
        patch(path, old, new, f"{flavor} VideoActivity")
    patch_player_manager()

if __name__ == "__main__":
    main()
