#!/usr/bin/env python3
"""Port MPV live preferences onto the Fengmi 5.8.9 playback architecture.

Fengmi 5.8.9 already owns BrowserWebView/startWebPlayback. Do not copy the
older MPV WebViewPlayer implementation; only gate the existing live path.
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()


def read(rel: str) -> tuple[Path, str]:
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit(f"[live-preferences] missing {rel}")
    return path, path.read_text(encoding="utf-8")


def write(path: Path, old: str, new: str) -> None:
    if new != old:
        path.write_text(new, encoding="utf-8")


def add_import(text: str, name: str) -> str:
    line = f"import {name};"
    if line in text:
        return text
    anchor = "package com.fongmi.android.tv.ui.activity;\n"
    if text.count(anchor) != 1:
        raise SystemExit("[live-preferences] activity package anchor mismatch")
    return text.replace(anchor, anchor + "\n" + line + "\n", 1)


def patch_setting() -> None:
    path, text = read("app/src/main/java/com/fongmi/android/tv/setting/Setting.java")
    if "isLiveDefaultFullscreen()" not in text:
        methods = """
    /** 进入直播时默认全屏；默认值按 MPV 个性设置清单开启。 */
    public static boolean isLiveDefaultFullscreen() {
        return Prefers.getBoolean("live_default_fullscreen", true);
    }

    public static void putLiveDefaultFullscreen(boolean value) {
        Prefers.put("live_default_fullscreen", value);
    }

    /** webview:// 直播地址使用系统 BrowserWebView 播放。 */
    public static boolean isWebViewLiveEnabled() {
        return Prefers.getBoolean("webview_live_enabled", true);
    }

    public static void putWebViewLiveEnabled(boolean value) {
        Prefers.put("webview_live_enabled", value);
    }
"""
        end = text.rfind("\n}")
        if end < 0:
            raise SystemExit("[live-preferences] Setting class end missing")
        text = text[:end] + "\n" + methods + text[end:]
    elif "isWebViewLiveEnabled()" not in text:
        raise SystemExit("[live-preferences] partial Setting methods; refusing unsafe patch")
    write(path, path.read_text(encoding="utf-8"), text)


def patch_personal_activity() -> None:
    path, text = read("app/src/main/java/com/fongmi/android/tv/ui/activity/PersonalSettingActivity.java")
    anchor = """        binding.homePush.setOnClickListener(v -> {
            Setting.putHomePush(!Setting.isHomePush());
            com.fongmi.android.tv.event.RefreshEvent.homePush();
            refreshState();
        });"""
    listeners = anchor + """
        binding.liveDefaultFullscreen.setOnClickListener(v -> {
            Setting.putLiveDefaultFullscreen(!Setting.isLiveDefaultFullscreen());
            refreshState();
        });
        binding.webviewLive.setOnClickListener(v -> {
            Setting.putWebViewLiveEnabled(!Setting.isWebViewLiveEnabled());
            refreshState();
        });"""
    if "binding.liveDefaultFullscreen.setOnClickListener" not in text:
        if text.count(anchor) != 1:
            raise SystemExit("[live-preferences] PersonalSettingActivity listener anchor mismatch")
        text = text.replace(anchor, listeners, 1)
    refresh_anchor = "        binding.homePushText.setText(PersonalSettings.label(Setting.isHomePush()));"
    refresh = refresh_anchor + """
        binding.liveDefaultFullscreenText.setText(PersonalSettings.label(Setting.isLiveDefaultFullscreen()));
        binding.webviewLiveText.setText(PersonalSettings.label(Setting.isWebViewLiveEnabled()));"""
    if "binding.liveDefaultFullscreenText.setText" not in text:
        if text.count(refresh_anchor) != 1:
            raise SystemExit("[live-preferences] PersonalSettingActivity refresh anchor mismatch")
        text = text.replace(refresh_anchor, refresh, 1)
    write(path, path.read_text(encoding="utf-8"), text)


def row_xml(tv: bool) -> str:
    background = "@drawable/selector_item" if tv else "@drawable/shape_item"
    size = "18sp" if tv else "16sp"
    focus = ('            android:focusable="true"\n'
             '            android:focusableInTouchMode="true"\n') if tv else ""
    return f"""
        <androidx.appcompat.widget.LinearLayoutCompat
            android:id="@+id/liveDefaultFullscreen"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="16dp"
            android:background="{background}"
{focus}            android:orientation="horizontal"
            android:padding="8dp">

            <com.google.android.material.textview.MaterialTextView
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1"
                android:text="直播默认全屏"
                android:textColor="@color/white"
                android:textSize="{size}" />

            <com.google.android.material.textview.MaterialTextView
                android:id="@+id/liveDefaultFullscreenText"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:gravity="end"
                android:textColor="@color/white"
                android:textSize="{size}" />
        </androidx.appcompat.widget.LinearLayoutCompat>

        <androidx.appcompat.widget.LinearLayoutCompat
            android:id="@+id/webviewLive"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="16dp"
            android:background="{background}"
{focus}            android:orientation="horizontal"
            android:padding="8dp">

            <com.google.android.material.textview.MaterialTextView
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1"
                android:text="WebView 直播"
                android:textColor="@color/white"
                android:textSize="{size}" />

            <com.google.android.material.textview.MaterialTextView
                android:id="@+id/webviewLiveText"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:gravity="end"
                android:textColor="@color/white"
                android:textSize="{size}" />
        </androidx.appcompat.widget.LinearLayoutCompat>
"""


def patch_layout(rel: str, tv: bool) -> None:
    path, text = read(rel)
    if '@+id/liveDefaultFullscreen' in text or '@+id/webviewLive' in text:
        if '@+id/liveDefaultFullscreen' in text and '@+id/webviewLive' in text:
            return
        raise SystemExit(f"[live-preferences] partial live rows in {rel}")
    anchor = '        <androidx.appcompat.widget.LinearLayoutCompat\n            android:id="@+id/driveCheck"'
    if text.count(anchor) != 1:
        raise SystemExit(f"[live-preferences] driveCheck insertion anchor mismatch: {rel}")
    text = text.replace(anchor, row_xml(tv) + "\n" + anchor, 1)
    write(path, path.read_text(encoding="utf-8"), text)


MOBILE_PREFS = """
    private boolean mFengmiDefaultFullscreenApplied;

    private void applyFengmiLivePreferences() {
        if (com.fongmi.android.tv.setting.Setting.isLiveDefaultFullscreen()) {
            if (!isRotate()) setRotate(true);
            setRequestedOrientation(com.fongmi.android.tv.playback.PlaybackOrientation.getEnterFullscreenOrientation(false));
            mFengmiDefaultFullscreenApplied = true;
            App.post(this::hideUI, 100);
        } else if (mFengmiDefaultFullscreenApplied) {
            setRotate(false);
            setRequestedOrientation(com.fongmi.android.tv.playback.PlaybackOrientation.getExitFullscreenOrientation(false));
            showUI();
            mFengmiDefaultFullscreenApplied = false;
        }
        if (!com.fongmi.android.tv.setting.Setting.isWebViewLiveEnabled() && isWebPlaybackActive()) {
            stopWebPlayback();
            resetPlaybackForError("WebView 直播已关闭");
        }
    }
"""

TV_PREFS = """
    private boolean mFengmiDefaultFullscreenApplied;

    private void applyFengmiLivePreferences() {
        if (com.fongmi.android.tv.setting.Setting.isLiveDefaultFullscreen()) {
            App.post(this::hideUI, 100);
            mFengmiDefaultFullscreenApplied = true;
        } else if (mFengmiDefaultFullscreenApplied) {
            showUI();
            mFengmiDefaultFullscreenApplied = false;
        }
        if (!com.fongmi.android.tv.setting.Setting.isWebViewLiveEnabled() && isWebPlaybackActive()) {
            stopWebPlayback();
            resetPlaybackForError("WebView 直播已关闭");
        }
    }
"""


def patch_live_activity(rel: str, mobile: bool) -> None:
    path, text = read(rel)
    text = add_import(text, "com.fongmi.android.tv.setting.Setting")
    text = add_import(text, "com.fongmi.android.tv.utils.UrlUtil")

    if "applyFengmiLivePreferences()" not in text:
        method = MOBILE_PREFS if mobile else TV_PREFS
        on_resume = """
    @Override
    protected void onResume() {
        super.onResume();
        applyFengmiLivePreferences();
    }

"""
        anchor = "    @Override\n    protected void onDestroy()"
        if text.count(anchor) != 1:
            raise SystemExit(f"[live-preferences] onDestroy anchor mismatch: {rel}")
        text = text.replace(anchor, on_resume + method + "\n" + anchor, 1)

    old = """    private boolean startWebPlayback(Result result) {
        if (!startWebPlayback(mBinding.video, result, mInput::onTouchEvent)) return false;"""
    new = """    private boolean startWebPlayback(Result result) {
        if (UrlUtil.isWebView(result.getRealUrl()) && !Setting.isWebViewLiveEnabled()) {
            resetPlaybackForError("WebView 直播已关闭");
            return true;
        }
        if (!startWebPlayback(mBinding.video, result, mInput::onTouchEvent)) return false;"""
    if "UrlUtil.isWebView(result.getRealUrl()) && !Setting.isWebViewLiveEnabled()" not in text:
        if text.count(old) != 1:
            raise SystemExit(f"[live-preferences] startWebPlayback anchor mismatch: {rel}")
        text = text.replace(old, new, 1)

    write(path, path.read_text(encoding="utf-8"), text)


def main() -> None:
    patch_setting()
    patch_personal_activity()
    patch_layout("app/src/mobile/res/layout/activity_personal_setting.xml", False)
    patch_layout("app/src/leanback/res/layout/activity_personal_setting.xml", True)
    patch_live_activity("app/src/mobile/java/com/fongmi/android/tv/ui/activity/LiveActivity.java", True)
    patch_live_activity("app/src/leanback/java/com/fongmi/android/tv/ui/activity/LiveActivity.java", False)
    print("[live-preferences] live fullscreen + WebView live injected")


if __name__ == "__main__":
    main()
