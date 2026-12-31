#!/usr/bin/env python3
"""Add a dedicated Xunlei-only action to the existing subtitle track selector."""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
LAYOUTS = (
    (ROOT / "app/src/mobile/res/layout/dialog_track.xml", """        <com.fongmi.android.tv.ui.custom.DialogActionView
            android:id="@+id/choose""" , """        <com.fongmi.android.tv.ui.custom.DialogActionView
            android:id="@+id/xunlei"
            android:contentDescription="迅雷字幕搜索"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginEnd="16dp"
            android:background="?attr/selectableItemBackgroundBorderless"
            android:src="@drawable/ic_action_xunlei"
            android:visibility="gone"
            tools:visibility="visible" />

        <com.fongmi.android.tv.ui.custom.DialogActionView
            android:id="@+id/choose"""),
    (ROOT / "app/src/leanback/res/layout/dialog_track.xml", """        <com.fongmi.android.tv.ui.custom.DialogActionView
            android:id="@+id/choose""" , """        <com.fongmi.android.tv.ui.custom.DialogActionView
            android:id="@+id/xunlei"
            android:contentDescription="迅雷字幕搜索"
            android:layout_width="40dp"
            android:layout_height="wrap_content"
            android:layout_marginEnd="8dp"
            android:background="@drawable/selector_chip_round"
            android:focusable="true"
            android:padding="8dp"
            android:src="@drawable/ic_action_xunlei"
            android:visibility="gone"
            tools:visibility="visible" />

        <com.fongmi.android.tv.ui.custom.DialogActionView
            android:id="@+id/choose"""),
)

def main():
    for path, anchor, row in LAYOUTS:
        if not path.is_file():
            raise SystemExit(f"[xunlei] missing layout: {path}")
        text = path.read_text(encoding="utf-8")
        if 'android:id="@+id/xunlei"' not in text:
            if text.count(anchor) != 1:
                raise SystemExit(f"[xunlei] layout anchor mismatch: {path.name}")
            path.write_text(text.replace(anchor, row, 1), encoding="utf-8")
    java = ROOT / "app/src/main/java/com/fongmi/android/tv/ui/dialog/TrackDialog.java"
    if not java.is_file():
        raise SystemExit("[xunlei] TrackDialog.java missing")
    text = java.read_text(encoding="utf-8")
    if "// fengmi.xunlei-subtitle" not in text:
        old = "        binding.search.setVisibility(actionVisibility);"
        if text.count(old) != 1:
            raise SystemExit("[xunlei] search visibility anchor mismatch")
        text = text.replace(old, old + "\n        binding.xunlei.setVisibility(actionVisibility);", 1)
        old = "        binding.search.setOnClickListener(this::onSearch);"
        if text.count(old) != 1:
            raise SystemExit("[xunlei] search click anchor mismatch")
        text = text.replace(old, old + "\n        binding.xunlei.setOnClickListener(this::onXunlei);", 1)
        anchor = "    private void onContent(View view) {"
        if text.count(anchor) != 1:
            raise SystemExit("[xunlei] onContent anchor mismatch")
        method = """    private void onXunlei(View view) {
        FragmentActivity activity = requireActivity();
        PlayerManager current = player;
        String keyword = "";
        if (current != null && current.getMetadata() != null && current.getMetadata().title != null) {
            keyword = current.getMetadata().title.toString();
        }
        dismissNow();
        com.fongmi.android.tv.ui.dialog.XunleiSubtitleSearchDialog.show(activity, current, keyword); // fengmi.xunlei-subtitle
    }

"""
        text = text.replace(anchor, method + anchor, 1)
        java.write_text(text, encoding="utf-8")
    print("[xunlei] dedicated Thunder-only subtitle search injected")

if __name__ == "__main__":
    main()
