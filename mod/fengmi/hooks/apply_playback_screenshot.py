#!/usr/bin/env python3
"""Fengmi queue 4.2: add one screenshot action to mobile and TV playback controls."""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
LAYOUTS = {
    "mobile": ROOT / "app/src/mobile/res/layout/view_control_vod_action.xml",
    "leanback": ROOT / "app/src/leanback/res/layout/view_control_vod_action.xml",
}
ACTIVITIES = {
    "mobile": ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
    "leanback": ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
}
MARK = "fengmi.playback-screenshot"


def patch_layout(flavor: str, path: Path) -> None:
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        if 'android:id="@+id/screenshot"' in text and 'android:visibility="gone"' not in text:
            text = text.replace('android:tag="fengmi.playback-screenshot" />', 'android:tag="fengmi.playback-screenshot"\n            android:visibility="gone" />', 1)
            path.write_text(text, encoding="utf-8")
        print(f"[fengmi] screenshot layout already patched: {flavor}")
        return
    anchor = '        <com.fongmi.android.tv.ui.custom.PlaybackButtonsView'
    if text.count(anchor) != 1:
        raise SystemExit(f"[fengmi] screenshot layout anchor mismatch: {flavor}")
    if flavor == "leanback":
        widget = '''        <com.fongmi.android.tv.ui.custom.CustomUpDownView
            android:id="@+id/screenshot"
            style="@style/Control"
            android:layout_marginEnd="8dp"
            android:text="截图"
            android:tag="fengmi.playback-screenshot"
            android:visibility="gone" />

'''
    else:
        widget = '''        <com.google.android.material.textview.MaterialTextView
            android:id="@+id/screenshot"
            style="@style/Control"
            android:text="截图"
            android:tag="fengmi.playback-screenshot"
            android:visibility="gone" />

'''
    text = text.replace(anchor, widget + anchor, 1)
    path.write_text(text, encoding="utf-8")
    print(f"[fengmi] screenshot layout patched: {flavor}")


def patch_activity(flavor: str, path: Path) -> None:
    text = path.read_text(encoding="utf-8")
    visible = "mBinding.control.action.screenshot.setVisibility(com.fongmi.android.tv.setting.PlayerSetting.isMpv() && com.fongmi.android.tv.setting.Setting.isMpvScreenshotEnabled() ? android.view.View.VISIBLE : android.view.View.GONE);"
    imp = "import com.fongmi.android.tv.utils.PlaybackScreenshot;\n"
    anchor_import = "import com.fongmi.android.tv.utils.Notify;\n"
    if imp not in text:
        if text.count(anchor_import) != 1:
            raise SystemExit(f"[fengmi] screenshot import anchor mismatch: {flavor}")
        text = text.replace(anchor_import, anchor_import + imp, 1)
    anchor = "        mBinding.control.action.decoder.setOnClickListener(view -> onDecoder());\n"
    listener = '''        mBinding.control.action.screenshot.setOnClickListener(view ->
                PlaybackScreenshot.capture(this, mBinding.player, new PlaybackScreenshot.Callback() {
                    @Override public void onSuccess() {
                        android.widget.Toast.makeText(VideoActivity.this, "截图已保存到相册", android.widget.Toast.LENGTH_SHORT).show();
                    }
                    @Override public void onError(String message) {
                        android.widget.Toast.makeText(VideoActivity.this, message == null ? "截图失败" : message, android.widget.Toast.LENGTH_SHORT).show();
                    }
                })); // ''' + MARK + "\n"
    if listener not in text:
        if text.count(anchor) != 1:
            raise SystemExit(f"[fengmi] screenshot click anchor mismatch: {flavor}")
        text = text.replace(anchor, anchor + listener, 1)
    if visible not in text:
        listener_anchor = "        mBinding.control.action.screenshot.setOnClickListener(view ->"
        if text.count(listener_anchor) != 1:
            raise SystemExit(f"[fengmi] screenshot visibility anchor mismatch: {flavor}")
        text = text.replace(listener_anchor, "        " + visible + " // " + MARK + "\n" + listener_anchor, 1)
    playback_mode = """    private void setPlaybackMode() {
        if (isWebPlaybackActive()) return;
        PlaybackAction.setPlaybackMode(player(), mBinding.control.action.player);
    }
"""
    refreshed_mode = """    private void setPlaybackMode() {
        updateFengmiScreenshotVisibility();
        if (isWebPlaybackActive()) return;
        PlaybackAction.setPlaybackMode(player(), mBinding.control.action.player);
    }

    private void updateFengmiScreenshotVisibility() {
        boolean visible = !isWebPlaybackActive()
                && com.fongmi.android.tv.setting.PlayerSetting.isMpv()
                && com.fongmi.android.tv.setting.Setting.isMpvScreenshotEnabled();
        mBinding.control.action.screenshot.setVisibility(visible ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mBinding != null) updateFengmiScreenshotVisibility();
    }
"""
    if "updateFengmiScreenshotVisibility()" not in text:
        if text.count(playback_mode) != 1:
            raise SystemExit(f"[fengmi] playback mode refresh anchor mismatch: {flavor}")
        text = text.replace(playback_mode, refreshed_mode, 1)
    path.write_text(text, encoding="utf-8")
    print(f"[fengmi] screenshot activity patched: {flavor}")


def main() -> None:
    for flavor, path in LAYOUTS.items():
        if not path.is_file():
            raise SystemExit(f"[fengmi] missing screenshot layout: {flavor}")
        patch_layout(flavor, path)
    for flavor, path in ACTIVITIES.items():
        if not path.is_file():
            raise SystemExit(f"[fengmi] missing screenshot activity: {flavor}")
        patch_activity(flavor, path)
    print("[fengmi] playback screenshot hook done")


if __name__ == "__main__":
    main()
