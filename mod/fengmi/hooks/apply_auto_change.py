#!/usr/bin/env python3
"""Port automatic source fallback and stalled-buffer recovery to FongMi/TV 5.8.9."""
from __future__ import annotations
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.auto-change"

def once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"[auto-change] {label}: expected one anchor, got {count}")
    return text.replace(old, new, 1)

def read(rel: str) -> tuple[Path, str]:
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit(f"[auto-change] missing {rel}")
    return path, path.read_text(encoding="utf-8")

def main() -> None:
    path, text = read("app/src/main/java/com/fongmi/android/tv/setting/PlayerSetting.java")
    if "isAutoChange()" not in text:
        anchor = "public class PlayerSetting {\n"
        methods = """public class PlayerSetting {
    public static boolean isAutoChange() {
        return Prefers.getBoolean("player_auto_change", true);
    }

    public static void putAutoChange(boolean value) {
        Prefers.put("player_auto_change", value);
    }

    // fengmi.auto-change
"""
        path.write_text(once(text, anchor, methods, "PlayerSetting"), encoding="utf-8")

    path, text = read("app/src/main/java/com/fongmi/android/tv/playback/vod/VodPlaybackController.java")
    if MARK not in text:
        old = "        host.resetPlaybackForError(msg);\n        fallbackPolicy.playbackError();"
        new = "        host.resetPlaybackForError(msg);\n        if (com.fongmi.android.tv.setting.PlayerSetting.isAutoChange() && host.isSiteChangeable()) fallbackPolicy.playbackError(); // " + MARK
        path.write_text(once(text, old, new, "controller fallback gate"), encoding="utf-8")

    mobile_row = """
            <androidx.appcompat.widget.LinearLayoutCompat
                android:id="@+id/autoChange"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginTop="16dp"
                android:background="@drawable/shape_item"
                android:orientation="horizontal">

                <com.google.android.material.textview.MaterialTextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginEnd="16dp"
                    android:text="自动换源"
                    android:textColor="@color/white"
                    android:textSize="16sp" />

                <com.google.android.material.textview.MaterialTextView
                    android:id="@+id/autoChangeText"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:gravity="end"
                    android:textColor="@color/white"
                    android:textSize="16sp" />

            </androidx.appcompat.widget.LinearLayoutCompat>

"""
    tv_row = """
        <androidx.appcompat.widget.LinearLayoutCompat
            android:id="@+id/autoChange"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="16dp"
            android:background="@drawable/selector_item"
            android:focusable="true"
            android:focusableInTouchMode="true"
            android:orientation="horizontal">

            <com.google.android.material.textview.MaterialTextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginEnd="16dp"
                android:text="自动换源"
                android:textColor="@color/white"
                android:textSize="18sp" />

            <com.google.android.material.textview.MaterialTextView
                android:id="@+id/autoChangeText"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:gravity="end"
                android:textColor="@color/white"
                android:textSize="18sp" />

        </androidx.appcompat.widget.LinearLayoutCompat>

"""
    for rel, row, anchor in (
        ("app/src/mobile/res/layout/fragment_setting_player.xml", mobile_row,
         '            <androidx.appcompat.widget.LinearLayoutCompat\n                android:id="@+id/buffer"'),
        ("app/src/leanback/res/layout/activity_setting_player.xml", tv_row,
         '        <androidx.appcompat.widget.LinearLayoutCompat\n            android:id="@+id/buffer"'),
    ):
        path, text = read(rel)
        if 'android:id="@+id/autoChange"' not in text:
            path.write_text(once(text, anchor, row + anchor, rel + " row"), encoding="utf-8")

    mobile_init = "        mBinding.backgroundText.setText((background = ResUtil.getStringArray(R.array.select_background))[PlayerSetting.getBackground()]);\n"
    mobile_event = "        mBinding.background.setOnClickListener(this::onBackground);\n"
    tv_init = "        mBinding.backgroundText.setText(Setting.getSwitch(PlayerSetting.isBackgroundOn()));\n"
    tv_event = "        mBinding.background.setOnClickListener(this::onBackground);\n"
    for rel, init_anchor, event_anchor, is_tv in (
        ("app/src/mobile/java/com/fongmi/android/tv/ui/fragment/SettingPlayerFragment.java", mobile_init, mobile_event, False),
        ("app/src/leanback/java/com/fongmi/android/tv/ui/activity/SettingPlayerActivity.java", tv_init, tv_event, True),
    ):
        path, text = read(rel)
        if MARK not in text:
            # The fish-shell flat playback settings page already owns this row and listener.
            if ("mBinding.autoChangeText.setText(getSwitch(FengmiPlayerSetting.isAutoChange()))" in text
                    and "mBinding.autoChange.setOnClickListener(this::setAutoChange);" in text):
                print("[auto-change] fish playback page already contains auto-change row:", rel)
                continue
            init_count = text.count(init_anchor)
            if init_count not in (1, 2):
                raise SystemExit(f"[auto-change] {rel} init: expected one or two anchors, got {init_count}")
            text = text.replace(init_anchor, init_anchor + "        mBinding.autoChangeText.setText(Setting.getSwitch(PlayerSetting.isAutoChange()));\n", init_count)
            text = once(text, event_anchor, event_anchor + "        mBinding.autoChange.setOnClickListener(this::setAutoChange);\n", rel + " event")
            method = """    private void setAutoChange(View view) {
        PlayerSetting.putAutoChange(!PlayerSetting.isAutoChange());
        mBinding.autoChangeText.setText(Setting.getSwitch(PlayerSetting.isAutoChange()));
    }

"""
            text = once(text, "    private void onBackground(View view) {\n", method + "    private void onBackground(View view) {\n", rel + " method")
            if is_tv:
                text = once(text, "        mBinding.background.setNextFocusDownId(nextFocusDownId);\n",
                            "        mBinding.background.setNextFocusDownId(R.id.autoChange);\n"
                            "        mBinding.autoChange.setNextFocusUpId(R.id.background);\n"
                            "        mBinding.autoChange.setNextFocusDownId(nextFocusDownId);\n", rel + " focus")
            text = text.replace("    private void setAutoChange(View view) {",
                                "    // " + MARK + "\n    private void setAutoChange(View view) {", 1)
            path.write_text(text, encoding="utf-8")

    for rel in ("app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
                "app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"):
        path, text = read(rel)
        if MARK in text:
            print("[auto-change] player already patched:", rel)
            continue
        text = once(text, "    private VodPlaybackController mVod;\n",
                    "    private int mFengmiStallWatchGen;\n    private VodPlaybackController mVod;\n", rel + " field")
        helper = """    private void cancelFengmiStallWatch() {
        mFengmiStallWatchGen++;
    }

    private void armFengmiStallWatch() {
        armFengmiStallWatch(30000L);
    }

    private void armFengmiStallWatch(long delayMs) {
        final int generation = ++mFengmiStallWatchGen;
        long position = -1;
        try {
            if (player() != null) position = player().getPosition();
        } catch (Throwable ignored) {
        }
        final long startPosition = position;
        com.fongmi.android.tv.App.post(() -> {
            if (generation != mFengmiStallWatchGen || isFinishing() || mVod == null) return;
            if (!com.fongmi.android.tv.setting.PlayerSetting.isAutoChange()) return;
            try {
                if (player() != null) {
                    if (player().isPlaying()) return;
                    if (startPosition >= 0 && player().getPosition() > startPosition + 1500) return;
                }
            } catch (Throwable ignored) {
            }
            mVod.playbackError("缓冲超时，自动切换播放源");
        }, delayMs);
    }

    private void maybeArmFastStallFromRemark(String remark) {
        if (remark == null || remark.isEmpty()) return;
        String r = remark;
        if (r.contains(\"未识别\") || r.contains(\"已失效\") || r.contains(\"链接失效\") || r.contains(\"提取码\") || r.contains(\"已过期\") || r.contains(\"无法播放\")) {
            armFengmiStallWatch(8000L);
        }
    }

"""
        text = once(text, "    @Override\n    protected void onStateChanged(int state) {\n", helper + "    @Override\n    protected void onStateChanged(int state) {\n", rel + " helper")
        text = once(text, "                mClock.setCallback(null);\n                break;\n            case Player.STATE_READY:\n",
                    "                mClock.setCallback(null);\n                armFengmiStallWatch();\n                break;\n            case Player.STATE_READY:\n                cancelFengmiStallWatch();\n", rel + " buffering")
        text = once(text, "            case Player.STATE_ENDED:\n",
                    "            case Player.STATE_ENDED:\n                cancelFengmiStallWatch();\n", rel + " ended")
        text = once(text, "    protected void onError(String msg) {\n        mVod.playbackError(msg);",
                    "    protected void onError(String msg) {\n        cancelFengmiStallWatch();\n        mVod.playbackError(msg);", rel + " error")
        text = once(text, "        setText(mBinding.remark, 0, item.getRemarks());\n",
                    "        setText(mBinding.remark, 0, item.getRemarks());\n        maybeArmFastStallFromRemark(item.getRemarks());\n", rel + " remark")
        text = once(text, "    protected void onDestroy() {\n",
                    "    protected void onDestroy() {\n        cancelFengmiStallWatch();\n", rel + " destroy")
        text = text.replace("    private void cancelFengmiStallWatch() {",
                            "    // " + MARK + "\n    private void cancelFengmiStallWatch() {", 1)
        path.write_text(text, encoding="utf-8")
    print("[auto-change] toggle, error fallback gate, and 30-second stalled-buffer recovery wired")

if __name__ == "__main__":
    main()
