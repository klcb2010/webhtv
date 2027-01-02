#!/usr/bin/env python3
"""fengmi: 「播放设置」里加 YouTube 登录（壳子 WebView 登录，Cookie 交给 innertube 兜底）。"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.youtube-login"
INIT = "        mBinding.youtubeLoginText.setText(com.fongmi.android.tv.player.extractor.YouTubeLogin.loggedIn() ? \"已登录\" : \"未登录\");\n"
EVENT = "        mBinding.youtubeLogin.setOnClickListener(this::onYoutubeLogin);\n"
METHOD = r"""    // fengmi.youtube-login
    private void onYoutubeLogin(View view) {
        try {
            com.fongmi.android.tv.player.extractor.YouTubeLogin.watchLogin();
            com.fongmi.android.tv.ui.activity.WebActivity.openWeb("{\"url\":\"https://www.youtube.com\"}");
        } catch (Throwable ignored) {
        }
    }

"""

RESUME_LINE = "        if (mBinding != null) mBinding.youtubeLoginText.setText(com.fongmi.android.tv.player.extractor.YouTubeLogin.loggedIn() ? \"已登录\" : \"未登录\");\n"

MOBILE_RESUME = """    // fengmi.youtube-login
    @Override
    public void onResume() {
        super.onResume();
        if (mBinding != null) mBinding.youtubeLoginText.setText(com.fongmi.android.tv.player.extractor.YouTubeLogin.loggedIn() ? "已登录" : "未登录");
    }

"""

MOBILE_ROW = """
            <androidx.appcompat.widget.LinearLayoutCompat
                android:id="@+id/youtubeLogin"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginTop="16dp"
                android:background="@drawable/shape_item"
                android:orientation="horizontal">

                <com.google.android.material.textview.MaterialTextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginEnd="16dp"
                    android:text="YouTube 登录"
                    android:textColor="@color/white"
                    android:textSize="16sp" />

                <com.google.android.material.textview.MaterialTextView
                    android:id="@+id/youtubeLoginText"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:gravity="end"
                    android:textColor="@color/white"
                    android:textSize="16sp" />

            </androidx.appcompat.widget.LinearLayoutCompat>

"""

TV_ROW = """
        <androidx.appcompat.widget.LinearLayoutCompat
            android:id="@+id/youtubeLogin"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="16dp"
            android:background="@drawable/selector_item"
            android:focusable="true"
            android:focusableInTouchMode="true"
            android:orientation="horizontal"
            android:padding="8dp">

            <com.google.android.material.textview.MaterialTextView
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1"
                android:text="YouTube 登录"
                android:textColor="@color/white"
                android:textSize="18sp" />

            <com.google.android.material.textview.MaterialTextView
                android:id="@+id/youtubeLoginText"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:gravity="end"
                android:textColor="@color/white"
                android:textSize="18sp" />
        </androidx.appcompat.widget.LinearLayoutCompat>

"""


def read(rel: str) -> Path:
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit(f"[youtube-login] missing {rel}")
    return path


def patch_layout(rel: str, row: str) -> None:
    path = read(rel)
    text = path.read_text(encoding="utf-8")
    if 'android:id="@+id/youtubeLogin"' in text:
        print(f"[youtube-login] layout already patched {rel}")
        return
    target = 'android:id="@+id/background"'
    idx = text.find(target)
    if idx < 0:
        raise SystemExit(f"[youtube-login] {rel}: background row anchor missing")
    start = text.rfind("<androidx.appcompat.widget.LinearLayoutCompat", 0, idx)
    if start < 0:
        raise SystemExit(f"[youtube-login] {rel}: background row start missing")
    path.write_text(text[:start] + row.lstrip("\n") + text[start:], encoding="utf-8")
    print(f"[youtube-login] layout patched {rel}")


def patch_java(rel: str) -> None:
    path = read(rel)
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print(f"[youtube-login] java already patched {rel}")
        return
    init_anchor = "        mBinding.playBackToDetailText.setText(Setting.getSwitch(Setting.isPlayBackToDetail()));\n"
    if text.count(init_anchor) < 1:
        raise SystemExit(f"[youtube-login] {rel}: init anchor count {text.count(init_anchor)}")
    text = text.replace(init_anchor, init_anchor + INIT, 1)
    event_anchor = "        mBinding.playBackToDetail.setOnClickListener(this::setPlayBackToDetail);\n"
    if text.count(event_anchor) != 1:
        raise SystemExit(f"[youtube-login] {rel}: event anchor count {text.count(event_anchor)}")
    text = text.replace(event_anchor, event_anchor + EVENT, 1)
    method_anchor = "    private void onBackground(View view) {\n"
    if text.count(method_anchor) != 1:
        raise SystemExit(f"[youtube-login] {rel}: method anchor count {text.count(method_anchor)}")
    text = text.replace(method_anchor, METHOD + method_anchor, 1)
    if "SettingPlayerActivity.java" in rel:
        resume_anchor = "        super.onResume();\n"
        if text.count(resume_anchor) != 1:
            raise SystemExit(f"[youtube-login] {rel}: resume anchor count {text.count(resume_anchor)}")
        text = text.replace(resume_anchor, resume_anchor + RESUME_LINE, 1)
    else:
        if "public void onResume()" not in text:
            text = text.replace(method_anchor, MOBILE_RESUME + method_anchor, 1)
    path.write_text(text, encoding="utf-8")
    print(f"[youtube-login] java patched {rel}")


def main() -> None:
    patch_layout("app/src/mobile/res/layout/fragment_setting_player.xml", MOBILE_ROW)
    patch_layout("app/src/leanback/res/layout/activity_setting_player.xml", TV_ROW)
    patch_java("app/src/mobile/java/com/fongmi/android/tv/ui/fragment/SettingPlayerFragment.java")
    patch_java("app/src/leanback/java/com/fongmi/android/tv/ui/activity/SettingPlayerActivity.java")
    print("[youtube-login] done")


if __name__ == "__main__":
    main()
