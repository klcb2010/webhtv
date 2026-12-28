#!/usr/bin/env python3
"""Fengmi mod: 「个性设置」 entry in FongMi/TV 5.8.9 (mobile SettingFragment + leanback SettingActivity).

Adds a row that opens PersonalSettings.show(ctx) -> AlertDialog multi-choice list with
all ported-feature toggles (default ON; values live in Prefers).
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

LAYOUT_M = ROOT / "app/src/mobile/res/layout/fragment_setting.xml"
LAYOUT_T = ROOT / "app/src/leanback/res/layout/activity_setting.xml"
JAVA_M = ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/fragment/SettingFragment.java"
JAVA_T = ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/activity/SettingActivity.java"

MARKER = "fengmi.personal"

MOBILE_ANCHOR = '''            <androidx.appcompat.widget.LinearLayoutCompat
                android:id="@+id/doh"'''

MOBILE_ROW = '''            <androidx.appcompat.widget.LinearLayoutCompat
                android:id="@+id/fengmiPersonal"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginTop="16dp"
                android:background="@drawable/shape_item"
                android:orientation="horizontal">

                <com.google.android.material.textview.MaterialTextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="个性设置"
                    android:textColor="@color/white"
                    android:textSize="16sp" />

            </androidx.appcompat.widget.LinearLayoutCompat>

'''

TV_ANCHOR = '''        <androidx.appcompat.widget.LinearLayoutCompat
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="16dp"
            android:orientation="horizontal">

            <androidx.appcompat.widget.LinearLayoutCompat
                android:id="@+id/incognito"'''

TV_ROW = '''        <androidx.appcompat.widget.LinearLayoutCompat
            android:id="@+id/fengmiPersonal"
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
                android:text="个性设置"
                android:textColor="@color/white"
                android:textSize="18sp" />

        </androidx.appcompat.widget.LinearLayoutCompat>

'''

MOBILE_CLICK_ANCHOR = "        mBinding.incognito.setOnClickListener(this::setIncognito);\n"
MOBILE_CLICK_LINE = (
    "        mBinding.fengmiPersonal.setOnClickListener(v -> "
    "com.fongmi.android.tv.ui.activity.PersonalSettingActivity.start(requireActivity())); // " + MARKER + "\n"
)

TV_CLICK_ANCHOR = "        mBinding.module.setOnClickListener(view -> ModuleActivity.start(this));\n"
TV_CLICK_LINE = (
    "        mBinding.fengmiPersonal.setOnClickListener(view -> "
    "com.fongmi.android.tv.ui.activity.PersonalSettingActivity.start(this)); // " + MARKER + "\n"
)


MANIFEST = ROOT / "app/src/main/AndroidManifest.xml"
MANIFEST_ANCHOR = '''        <activity
            android:name=".ui.activity.WebActivity"'''
MANIFEST_ACTIVITY = '''        <activity
            android:name=".ui.activity.PersonalSettingActivity"
            android:exported="false"
            android:configChanges="screenSize|smallestScreenSize|screenLayout|orientation|keyboard|keyboardHidden"
            android:theme="@style/FengmiPersonalTheme" />

'''


def patch(path: Path, old: str, new: str) -> None:
    if not path.is_file():
        raise SystemExit(f"[fengmi] FATAL: missing {path}")
    t = path.read_text(encoding="utf-8")
    if new in t or (MARKER in t and "@+id/fengmiPersonal" in t and old not in t):
        print(f"[fengmi] personal settings already patched: {path.name}")
        return
    if old not in t:
        raise SystemExit(f"[fengmi] FATAL: anchor not found in {path.name}")
    if t.count(old) != 1:
        raise SystemExit(f"[fengmi] FATAL: anchor not unique in {path.name}")
    path.write_text(t.replace(old, new, 1), encoding="utf-8")
    print(f"[fengmi] personal settings patched: {path.name}")


def main() -> None:
    patch(LAYOUT_M, MOBILE_ANCHOR, MOBILE_ROW + MOBILE_ANCHOR)
    patch(JAVA_M, MOBILE_CLICK_ANCHOR, MOBILE_CLICK_ANCHOR + MOBILE_CLICK_LINE)
    patch(LAYOUT_T, TV_ANCHOR, TV_ROW + TV_ANCHOR)
    patch(JAVA_T, TV_CLICK_ANCHOR, TV_CLICK_ANCHOR + TV_CLICK_LINE)
    patch(MANIFEST, MANIFEST_ANCHOR, MANIFEST_ACTIVITY + MANIFEST_ANCHOR)
    print("[fengmi] personal settings hook done")


if __name__ == "__main__":
    main()
