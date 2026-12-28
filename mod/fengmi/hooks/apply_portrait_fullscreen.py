#!/usr/bin/env python3
"""Fengmi mod: portrait fullscreen button on the mobile VOD player.

FongMi/TV 5.8.9 showControl() hides the whole action row in portrait:
    mBinding.control.action.getRoot().setVisibility(isFullscreen() ? VISIBLE : GONE);
so the phone player has no way to enter fullscreen while it is in portrait
(webhtv keeps a fullscreen button there). Add one:
  - new ImageView @+id/fullscreen in app/src/mobile/res/layout/view_control_vod.xml
    (right end of the top row, next to setting)
  - click -> enterFullscreen()
  - visible only when !isFullscreen()

Anchor based on FongMi/TV 5bf18d6a (5.8.9). Idempotent.
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
LAYOUT = ROOT / "app/src/mobile/res/layout/view_control_vod.xml"
JAVA = ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"

MARKER = "fengmi.portrait.fullscreen"

SETTING_SRC = '                android:src="@drawable/ic_control_setting" />\n'
FULLSCREEN_VIEW = """
            <androidx.appcompat.widget.AppCompatImageView
                android:id="@+id/fullscreen"
                android:layout_width="48dp"
                android:layout_height="48dp"
                android:background="?attr/selectableItemBackgroundBorderless"
                android:scaleType="center"
                android:src="@drawable/ic_control_fullscreen"
                android:visibility="gone" />
"""

CLICK_ANCHOR = "        mBinding.control.setting.setOnClickListener(view -> onSetting());\n"
CLICK_LINE = (
    "        mBinding.control.fullscreen.setOnClickListener(view -> enterFullscreen()); // "
    + MARKER
    + "\n"
)

VIS_ANCHOR = (
    "        mBinding.control.setting.setVisibility(mHistory == null || isFullscreen()"
    " ? View.GONE : View.VISIBLE);\n"
)
VIS_LINE = (
    "        mBinding.control.fullscreen.setVisibility(isFullscreen() ? View.GONE : View.VISIBLE); // "
    + MARKER
    + "\n"
)


def patch_layout() -> None:
    if not LAYOUT.is_file():
        raise SystemExit(f"[fengmi] FATAL: missing {LAYOUT}")
    t = LAYOUT.read_text(encoding="utf-8")
    if "@+id/fullscreen" in t:
        print("[fengmi] portrait fullscreen layout already patched")
        return
    if t.count(SETTING_SRC) != 1:
        raise SystemExit("[fengmi] FATAL: view_control_vod.xml anchor (ic_control_setting) not unique")
    t = t.replace(SETTING_SRC, SETTING_SRC + FULLSCREEN_VIEW, 1)
    LAYOUT.write_text(t, encoding="utf-8")
    print("[fengmi] view_control_vod.xml: added @+id/fullscreen")


def patch_java() -> None:
    if not JAVA.is_file():
        raise SystemExit(f"[fengmi] FATAL: missing {JAVA}")
    t = JAVA.read_text(encoding="utf-8")
    if MARKER in t:
        print("[fengmi] portrait fullscreen java already patched")
        return
    if t.count(CLICK_ANCHOR) != 1:
        raise SystemExit("[fengmi] FATAL: VideoActivity click anchor not unique")
    if t.count(VIS_ANCHOR) != 1:
        raise SystemExit("[fengmi] FATAL: VideoActivity showControl anchor not unique")
    t = t.replace(CLICK_ANCHOR, CLICK_ANCHOR + CLICK_LINE, 1)
    t = t.replace(VIS_ANCHOR, VIS_ANCHOR + VIS_LINE, 1)
    JAVA.write_text(t, encoding="utf-8")
    print("[fengmi] VideoActivity.java: portrait fullscreen button wired")


def main() -> None:
    patch_layout()
    patch_java()
    print("[fengmi] portrait fullscreen hook done")


if __name__ == "__main__":
    main()
