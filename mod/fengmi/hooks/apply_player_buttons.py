#!/usr/bin/env python3
"""Fengmi: configurable playback action order/visibility on mobile and TV."""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
FILES = {
    "mobile": ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
    "leanback": ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
}
LAYOUTS = {
    "mobile": ROOT / "app/src/mobile/res/layout/view_control_vod_action.xml",
    "leanback": ROOT / "app/src/leanback/res/layout/view_control_vod_action.xml",
}
MARK = "fengmi.player.buttons"

def patch_layout(flavor, path):
    text = path.read_text(encoding="utf-8")
    if 'android:id="@+id/actionContainer"' not in text:
        anchor = '    <androidx.appcompat.widget.LinearLayoutCompat\n        android:layout_width="wrap_content"'
        if text.count(anchor) != 1:
            raise SystemExit(f"[player-buttons] action container anchor mismatch: {flavor}")
        text = text.replace(anchor, '    <androidx.appcompat.widget.LinearLayoutCompat\n        android:id="@+id/actionContainer"\n        android:layout_width="wrap_content"', 1)
    if flavor == "mobile" and 'android:id="@+id/prev"' not in text:
        anchor = '        <com.google.android.material.textview.MaterialTextView\n            android:id="@+id/parse"'
        buttons = '''        <com.google.android.material.textview.MaterialTextView
            android:id="@+id/prev"
            style="@style/Control"
            android:text="@string/play_prev" />

        <com.google.android.material.textview.MaterialTextView
            android:id="@+id/next"
            style="@style/Control"
            android:text="@string/play_next" />

'''
        if text.count(anchor) != 1:
            raise SystemExit("[player-buttons] mobile prev/next anchor mismatch")
        text = text.replace(anchor, buttons + anchor, 1)
    if flavor == "leanback" and 'android:id="@+id/episodes"' not in text:
        anchor = '        <com.google.android.material.textview.MaterialTextView\n            android:id="@+id/next"'
        button = '''        <com.google.android.material.textview.MaterialTextView
            android:id="@+id/episodes"
            style="@style/Control"
            android:text="@string/detail_episode" />

'''
        if text.count(anchor) != 1:
            raise SystemExit("[player-buttons] leanback episodes anchor mismatch")
        text = text.replace(anchor, button + anchor, 1)
    path.write_text(text, encoding="utf-8")

def patch_activity(flavor, path):
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print("[player-buttons] already patched:", flavor)
        return
    import_anchor = "import com.fongmi.android.tv.setting.PlayerSetting;\n"
    imports = ("import com.fongmi.android.tv.setting.PlayerButtonSetting;\n"
               "import com.fongmi.android.tv.ui.dialog.PlayerButtonConfigDialog;\n")
    if imports.splitlines()[0] not in text:
        if text.count(import_anchor) != 1:
            raise SystemExit(f"[player-buttons] import anchor mismatch: {flavor}")
        text = text.replace(import_anchor, imports + import_anchor, 1)
    setup = "        PlayerEngineDialog.setText(mBinding.control.action.player);\n"
    if text.count(setup) != 1:
        raise SystemExit(f"[player-buttons] setup anchor mismatch: {flavor}")
    text = text.replace(setup, setup + "        applyFengmiPlayerButtonOrder(); // " + MARK + "\n", 1)
    click = "        mBinding.control.action.player.setOnClickListener(view -> onPlayer());\n"
    extra = ("        mBinding.control.action.player.setOnLongClickListener(view -> {\n"
             "            PlayerButtonConfigDialog.show(this, this::applyFengmiPlayerButtonOrder);\n"
             "            return true;\n"
             "        }); // " + MARK + "\n")
    if text.count(click) != 1:
        raise SystemExit(f"[player-buttons] player click anchor mismatch: {flavor}")
    text = text.replace(click, click + extra, 1)
    if flavor == "mobile":
        text = text.replace(click, click +
            "        mBinding.control.action.prev.setOnClickListener(view -> checkPrev());\n"
            "        mBinding.control.action.next.setOnClickListener(view -> checkNext());\n", 1)
    else:
        text = text.replace(click, click +
            "        mBinding.control.action.episodes.setOnClickListener(view -> { hideControl(); mBinding.episode.requestFocus(); });\n", 1)
    show = "        mBinding.control.getRoot().setVisibility(View.VISIBLE);\n"
    if text.count(show) != 1:
        raise SystemExit(f"[player-buttons] show anchor mismatch: {flavor}")
    text = text.replace(show, "        applyFengmiPlayerButtonOrder();\n" + show, 1)
    helper = '''
    private void applyFengmiPlayerButtonOrder() {
        java.util.Map<String, android.view.View> buttons = new java.util.LinkedHashMap<>();
        buttons.put(PlayerButtonSetting.EPISODES, mBinding.control.action.episodes);
        buttons.put(PlayerButtonSetting.PREV, mBinding.control.action.prev);
        buttons.put(PlayerButtonSetting.NEXT, mBinding.control.action.next);
        buttons.put(PlayerButtonSetting.CHANGE, mBinding.control.action.parse);
        buttons.put(PlayerButtonSetting.PLAYER, mBinding.control.action.player);
        buttons.put(PlayerButtonSetting.DECODE, mBinding.control.action.decoder);
        buttons.put(PlayerButtonSetting.RESET, mBinding.control.action.reset);
        buttons.put(PlayerButtonSetting.REPLAY, mBinding.control.action.replay);
        buttons.put(PlayerButtonSetting.REPEAT, mBinding.control.action.repeat);
        buttons.put(PlayerButtonSetting.SPEED, mBinding.control.action.speed);
        buttons.put(PlayerButtonSetting.SCALE, mBinding.control.action.scale);
        buttons.put(PlayerButtonSetting.TEXT, mBinding.control.action.text);
        buttons.put(PlayerButtonSetting.AUDIO, mBinding.control.action.audio);
        buttons.put(PlayerButtonSetting.VIDEO, mBinding.control.action.video);
        buttons.put(PlayerButtonSetting.DANMAKU, mBinding.control.action.danmaku);
        buttons.put(PlayerButtonSetting.EDITION, mBinding.control.action.edition);
        buttons.put(PlayerButtonSetting.TITLE, mBinding.control.action.chapter);
        buttons.put(PlayerButtonSetting.DISC_MENU, mBinding.control.action.discMenu);
        buttons.put(PlayerButtonSetting.OPENING, mBinding.control.action.opening);
        buttons.put(PlayerButtonSetting.ENDING, mBinding.control.action.ending);
        PlayerButtonSetting.applyOrder(mBinding.control.action.actionContainer, buttons);
    }
'''
    last = text.rfind("\n}")
    if last < 0:
        raise SystemExit(f"[player-buttons] class end missing: {flavor}")
    text = text[:last] + helper + text[last:]
    path.write_text(text, encoding="utf-8")

def main():
    for flavor, path in LAYOUTS.items():
        patch_layout(flavor, path)
    for flavor, path in FILES.items():
        patch_activity(flavor, path)
    print("[player-buttons] order, visibility, and configuration dialog wired")

if __name__ == "__main__":
    main()
