#!/usr/bin/env python3
"""Fengmi WebDAV: add the "WebDAV sync" entry to both leanback and mobile settings."""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

LEANBACK_LAYOUT = ROOT / "app/src/leanback/res/layout/activity_setting.xml"
LEANBACK_ACTIVITY = ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/activity/SettingActivity.java"
MOBILE_LAYOUT = ROOT / "app/src/mobile/res/layout/fragment_setting.xml"
MOBILE_FRAGMENT = ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/fragment/SettingFragment.java"

LEANBACK_ROW = """        <androidx.appcompat.widget.LinearLayoutCompat
            android:id="@+id/fengmiWebdav"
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
                android:text="@string/fengmi_webdav_title"
                android:textColor="@color/white"
                android:textSize="18sp" />
        </androidx.appcompat.widget.LinearLayoutCompat>

"""

MOBILE_ENTRY = """
                <com.google.android.material.textview.MaterialTextView
                    android:id="@+id/fengmiWebdav"
                    android:layout_width="0dp"
                    android:layout_height="wrap_content"
                    android:layout_weight="1"
                    android:background="?android:attr/selectableItemBackground"
                    android:gravity="end"
                    android:paddingStart="12dp"
                    android:paddingTop="8dp"
                    android:paddingEnd="12dp"
                    android:paddingBottom="8dp"
                    android:text="@string/fengmi_webdav_title"
                    android:textColor="@color/white"
                    android:textSize="16sp" />"""


def patch_leanback() -> None:
    text = LEANBACK_LAYOUT.read_text(encoding="utf-8")
    if '@+id/fengmiWebdav' not in text:
        anchor = '        <androidx.appcompat.widget.LinearLayoutCompat\n            android:id="@+id/cache"'
        if anchor not in text:
            raise SystemExit("[webdav] leanback layout anchor (@+id/cache) not found")
        text = text.replace(anchor, LEANBACK_ROW + anchor, 1)
        LEANBACK_LAYOUT.write_text(text, encoding="utf-8")
        print("[webdav] leanback setting layout: added fengmiWebdav row")
    else:
        print("[webdav] leanback setting layout already patched")

    source = LEANBACK_ACTIVITY.read_text(encoding="utf-8")
    if "fengmiWebdav" in source:
        print("[webdav] leanback SettingActivity already patched")
        return
    anchor = "mBinding.restore.setOnClickListener(this::onRestore);"
    if anchor not in source:
        raise SystemExit("[webdav] leanback SettingActivity anchor not found")
    line = ("\n        mBinding.fengmiWebdav.setOnClickListener(v -> "
            "com.fongmi.android.tv.fengmi.webdav.FengmiWebDavDialog.show(this));")
    source = source.replace(anchor, anchor + line, 1)
    LEANBACK_ACTIVITY.write_text(source, encoding="utf-8")
    print("[webdav] leanback SettingActivity: added fengmiWebdav click listener")


def patch_mobile() -> None:
    text = MOBILE_LAYOUT.read_text(encoding="utf-8")
    if '@+id/fengmiWebdav' in text:
        print("[webdav] mobile setting layout already patched")
    else:
        pattern = re.compile(
            r'(<com\.google\.android\.material\.textview\.MaterialTextView\s+'
            r'android:id="@\+id/restore"[\s\S]*?/>)'
        )
        match = pattern.search(text)
        if not match:
            raise SystemExit("[webdav] mobile layout anchor (@+id/restore) not found")
        text = text[:match.end()] + MOBILE_ENTRY + text[match.end():]
        MOBILE_LAYOUT.write_text(text, encoding="utf-8")
        print("[webdav] mobile setting layout: added fengmiWebdav entry")

    source = MOBILE_FRAGMENT.read_text(encoding="utf-8")
    if "fengmiWebdav" in source:
        print("[webdav] mobile SettingFragment already patched")
        return
    anchor = "mBinding.restore.setOnClickListener(this::onRestore);"
    if anchor not in source:
        raise SystemExit("[webdav] mobile SettingFragment anchor not found")
    line = ("\n        mBinding.fengmiWebdav.setOnClickListener(v -> "
            "com.fongmi.android.tv.fengmi.webdav.FengmiWebDavDialog.show(requireActivity()));")
    source = source.replace(anchor, anchor + line, 1)
    MOBILE_FRAGMENT.write_text(source, encoding="utf-8")
    print("[webdav] mobile SettingFragment: added fengmiWebdav click listener")


def main() -> None:
    patch_leanback()
    patch_mobile()


if __name__ == "__main__":
    main()
