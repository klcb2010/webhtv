#!/usr/bin/env python3
"""Add the option to return from fullscreen playback to the detail page."""
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.play-back-to-detail"

def read(rel):
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit(f"[play-back-to-detail] missing {rel}")
    return path, path.read_text(encoding="utf-8")

def once(text, old, new, label):
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"[play-back-to-detail] {label}: expected one anchor, got {count}")
    return text.replace(old, new, 1)

def main():
    # Persisted preference, enabled by default to match the MPV branch.
    path, text = read("app/src/main/java/com/fongmi/android/tv/setting/Setting.java")
    if "isPlayBackToDetail()" not in text:
        anchor = "public class Setting {\n"
        methods = """public class Setting {
    public static boolean isPlayBackToDetail() {
        return Prefers.getBoolean("play_back_to_detail", true);
    }

    public static void putPlayBackToDetail(boolean value) {
        Prefers.put("play_back_to_detail", value);
    }

    // fengmi.play-back-to-detail
"""
        text = once(text, anchor, methods, "Setting")
        path.write_text(text, encoding="utf-8")

    mobile_row = """
            <androidx.appcompat.widget.LinearLayoutCompat
                android:id="@+id/playBackToDetail"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginTop="16dp"
                android:background="@drawable/shape_item"
                android:orientation="horizontal">

                <com.google.android.material.textview.MaterialTextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginEnd="16dp"
                    android:text="播放返回详情页"
                    android:textColor="@color/white"
                    android:textSize="16sp" />

                <com.google.android.material.textview.MaterialTextView
                    android:id="@+id/playBackToDetailText"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:gravity="end"
                    android:textColor="@color/white"
                    android:textSize="16sp" />

            </androidx.appcompat.widget.LinearLayoutCompat>

"""
    tv_row = """
            <androidx.appcompat.widget.LinearLayoutCompat
                android:id="@+id/playBackToDetail"
                android:layout_width="0dp"
                android:layout_height="match_parent"
                android:layout_weight="1"
                android:background="@drawable/selector_item"
                android:focusable="true"
                android:focusableInTouchMode="true"
                android:orientation="horizontal">

                <com.google.android.material.textview.MaterialTextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginEnd="16dp"
                    android:text="播放返回详情页"
                    android:textColor="@color/white"
                    android:textSize="18sp" />

                <com.google.android.material.textview.MaterialTextView
                    android:id="@+id/playBackToDetailText"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:gravity="end"
                    android:textColor="@color/white"
                    android:textSize="18sp" />

            </androidx.appcompat.widget.LinearLayoutCompat>

"""
    for rel, row in (
        ("app/src/mobile/res/layout/fragment_setting_player.xml", mobile_row),
        ("app/src/leanback/res/layout/activity_setting_player.xml", tv_row),
    ):
        path, text = read(rel)
        if 'android:id="@+id/playBackToDetail"' not in text:
            target = 'android:id="@+id/background"'
            idx = text.find(target)
            if idx < 0:
                raise SystemExit(f"[play-back-to-detail] {rel}: background row anchor missing")
            anchor_start = text.rfind('<androidx.appcompat.widget.LinearLayoutCompat', 0, idx)
            if anchor_start < 0:
                raise SystemExit(f"[play-back-to-detail] {rel}: background container missing")
            text = text[:anchor_start] + row + text[anchor_start:]
            path.write_text(text, encoding="utf-8")

    for rel in (
        "app/src/mobile/java/com/fongmi/android/tv/ui/fragment/SettingPlayerFragment.java",
        "app/src/leanback/java/com/fongmi/android/tv/ui/activity/SettingPlayerActivity.java",
    ):
        path, text = read(rel)
        if MARK not in text:
            init_anchor = "        mBinding.backgroundText.setText("
            idx = text.find(init_anchor)
            if idx < 0:
                raise SystemExit(f"[play-back-to-detail] {rel}: init anchor missing")
            end = text.find("\n", idx)
            text = text[:end+1] + "        mBinding.playBackToDetailText.setText(Setting.getSwitch(Setting.isPlayBackToDetail()));\n" + text[end+1:]
            event_anchor = "        mBinding.background.setOnClickListener(this::onBackground);\n"
            text = once(text, event_anchor, event_anchor + "        mBinding.playBackToDetail.setOnClickListener(this::setPlayBackToDetail);\n", rel + " event")
            method_anchor = "    private void onBackground(View view) {\n"
            method = """    // fengmi.play-back-to-detail
    private void setPlayBackToDetail(View view) {
        Setting.putPlayBackToDetail(!Setting.isPlayBackToDetail());
        mBinding.playBackToDetailText.setText(Setting.getSwitch(Setting.isPlayBackToDetail()));
    }

"""
            text = once(text, method_anchor, method + method_anchor, rel + " method")
            if "SettingPlayerActivity.java" in rel:
                # Focus navigation is optional across upstream layouts. The row remains
                # focusable and clickable even when the upstream anchor changes.
                focus_anchor = "        mBinding.background.setNextFocusDownId(nextFocusDownId);\n"
                focus = ("        mBinding.background.setNextFocusDownId(R.id.playBackToDetail);\n"
                         "        mBinding.playBackToDetail.setNextFocusUpId(R.id.background);\n"
                         "        mBinding.playBackToDetail.setNextFocusDownId(nextFocusDownId);\n")
                if text.count(focus_anchor) == 1:
                    text = text.replace(focus_anchor, focus, 1)
                else:
                    print("[play-back-to-detail] leanback focus anchor unavailable; keep native focus order")
            path.write_text(text, encoding="utf-8")

    # Back from fullscreen exits fullscreen first; another Back returns to detail.
    for rel in (
        "app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
        "app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
    ):
        path, text = read(rel)
        setting_import = "import com.fongmi.android.tv.setting.Setting;\n"
        if setting_import not in text:
            anchor_import = "import com.fongmi.android.tv.R;\n"
            text = once(text, anchor_import, anchor_import + setting_import, rel + " Setting import")
        if MARK in text:
            path.write_text(text, encoding="utf-8")
            continue
        old = "        } else if (isFullscreen() && !isLock()) {\n            exitFullscreen();"
        if old not in text:
            old = "        } else if (isFullscreen()) {\n            exitFullscreen();"
        new = old.replace("            exitFullscreen();",
                          "            if (Setting.isPlayBackToDetail()) exitFullscreen();\n"
                          "            else finishVideoPlaybackFromSystemBack();")
        if "finishVideoPlaybackFromSystemBack()" not in text:
            new = old.replace("            exitFullscreen();",
                              "            if (Setting.isPlayBackToDetail()) exitFullscreen();\n"
                              "            else {\n"
                              "                mViewModel.stopSearch();\n"
                              "                if (isTaskRoot()) startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));\n"
                              "                super.onBackInvoked();\n"
                              "            }")
        text = once(text, old, new, rel + " back")
        path.write_text(text, encoding="utf-8")
    print("[play-back-to-detail] setting and mobile/leanback back behavior applied")

if __name__ == "__main__":
    main()
