#!/usr/bin/env python3
"""Fengmi queue 4.1: configurable playback action order/visibility on TV and mobile."""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
FILES = (
    "app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
    "app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
)
MARK = "fengmi.player.buttons"


def patch(path: Path) -> None:
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print("[fengmi] player buttons already patched:", path.name)
        return

    imp = "import com.fongmi.android.tv.setting.PlayerButtonSetting;\n"
    anchor = "import com.fongmi.android.tv.setting.PlayerSetting;\n"
    if imp not in text:
        if text.count(anchor) != 1:
            raise SystemExit(f"[fengmi] player buttons import anchor mismatch: {path}")
        text = text.replace(anchor, imp + anchor, 1)

    setup_anchor = "        PlayerEngineDialog.setText(mBinding.control.action.player);\n"
    setup_call = "        PlayerButtonSetting.setup(mBinding.control.action.getRoot()); // " + MARK + "\n"
    if text.count(setup_anchor) != 1:
        raise SystemExit(f"[fengmi] player buttons setup anchor mismatch: {path}")
    text = text.replace(setup_anchor, setup_anchor + setup_call, 1)

    click_anchor = "        mBinding.control.action.player.setOnClickListener(view -> onPlayer());\n"
    long_click = (
        "        mBinding.control.action.player.setOnLongClickListener(view -> "
        "PlayerButtonSetting.show(this, mBinding.control.action.getRoot())); // " + MARK + "\n"
    )
    if text.count(click_anchor) != 1:
        raise SystemExit(f"[fengmi] player buttons long-click anchor mismatch: {path}")
    text = text.replace(click_anchor, click_anchor + long_click, 1)

    show_anchor = "        mBinding.control.getRoot().setVisibility(View.VISIBLE);\n"
    hidden_call = "        PlayerButtonSetting.applyHidden(mBinding.control.action.getRoot()); // " + MARK + "\n"
    if text.count(show_anchor) != 1:
        raise SystemExit(f"[fengmi] player buttons visibility anchor mismatch: {path}")
    text = text.replace(show_anchor, hidden_call + show_anchor, 1)

    path.write_text(text, encoding="utf-8")
    print("[fengmi] player buttons patched:", path.name)


def main() -> None:
    for rel in FILES:
        path = ROOT / rel
        if not path.is_file():
            raise SystemExit(f"[fengmi] missing player activity: {rel}")
        patch(path)
    print("[fengmi] player buttons hook done")


if __name__ == "__main__":
    main()
