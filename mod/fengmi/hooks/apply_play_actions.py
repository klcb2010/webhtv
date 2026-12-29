#!/usr/bin/env python3
"""Fengmi mod: port webhtv (fish shell) player UI actions to FongMi/TV 5.8.9.

Reference: klcb2010/webhtv MPV branch (webhtv/webhtv main is identical).
  1. Hide the control-layer cast / setting buttons on the mobile VOD player
     (fish does `mBinding.control.cast.setVisibility(View.GONE)` and
      `mBinding.control.setting.setVisibility(View.GONE)` in showControl()).
  2. Add a bottom action row on the VOD video page: 短显 / 搜索 / 投屏 / 设置
     (mobile: activity_video.xml + VideoActivity; leanback: activity_video.xml
      row2 + VideoActivity).
  3. 短显 = compact episode titles (fish `Setting.isCompactEpisodeTitle()` +
     `EpisodeTitleCompact.apply(items)` + `Episode.getDisplayName()`).
  4. 搜索 = FongMi 5.8.9's built-in quick search (`onName()` / `mVod.search(name)`).

Anchor based on FongMi/TV 5bf18d6a (5.8.9). Idempotent.
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

MOBILE_JAVA = "app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"
LB_JAVA = "app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"
MOBILE_XML = "app/src/mobile/res/layout/activity_video.xml"
LB_XML = "app/src/leanback/res/layout/activity_video.xml"
MOBILE_ADAPTER = "app/src/mobile/java/com/fongmi/android/tv/ui/adapter/EpisodeAdapter.java"
LB_ADAPTER = "app/src/leanback/java/com/fongmi/android/tv/ui/adapter/EpisodeAdapter.java"
MOBILE_HORI_HOLDER = "app/src/mobile/java/com/fongmi/android/tv/ui/holder/EpisodeHoriHolder.java"
MOBILE_GRID_HOLDER = "app/src/mobile/java/com/fongmi/android/tv/ui/holder/EpisodeGridHolder.java"
EPISODE = "app/src/main/java/com/fongmi/android/tv/bean/Episode.java"

MARK = "// fengmi.play.actions"

# ---------------------------------------------------------------- layouts

MOBILE_ACTION_ROW = """                    <!-- fengmi.play.actions -->
                    <androidx.appcompat.widget.LinearLayoutCompat
                        android:id="@+id/actionRow"
                        android:layout_width="match_parent"
                        android:layout_height="wrap_content"
                        android:layout_marginStart="8dp"
                        android:layout_marginTop="10dp"
                        android:layout_marginEnd="8dp"
                        android:gravity="center"
                        android:orientation="horizontal">

                        <com.google.android.material.textview.MaterialTextView
                            android:id="@+id/shortDisplay"
                            style="@style/FengmiVideoAction"
                            android:text="@string/fengmi_short_display"
                            app:drawableTopCompat="@drawable/ic_action_short_display" />

                        <com.google.android.material.textview.MaterialTextView
                            android:id="@+id/search"
                            style="@style/FengmiVideoAction"
                            android:text="@string/fengmi_search"
                            app:drawableTopCompat="@drawable/ic_action_search" />

                        <com.google.android.material.textview.MaterialTextView
                            android:id="@+id/castAction"
                            style="@style/FengmiVideoAction"
                            android:text="@string/fengmi_cast"
                            app:drawableTopCompat="@drawable/ic_control_cast" />

                        <com.google.android.material.textview.MaterialTextView
                            android:id="@+id/settingAction"
                            style="@style/FengmiVideoAction"
                            android:text="@string/fengmi_setting"
                            app:drawableTopCompat="@drawable/ic_control_setting" />

                    </androidx.appcompat.widget.LinearLayoutCompat>

"""

MOBILE_XML_ANCHOR = """                    <com.google.android.material.textview.MaterialTextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:layout_marginStart="16dp"
                        android:layout_marginTop="16dp"
                        android:layout_marginEnd="16dp"
                        android:text="@string/detail_flag"
                        android:textColor="@color/white"
                        android:textSize="16sp" />"""

LB_BUTTONS = """        <!-- fengmi.play.actions -->
        <com.google.android.material.textview.MaterialTextView
            android:id="@+id/shortDisplay"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginEnd="16dp"
            android:background="@drawable/selector_item"
            android:drawablePadding="6dp"
            android:focusable="true"
            android:focusableInTouchMode="true"
            android:gravity="center"
            android:nextFocusUp="@id/actor"
            android:nextFocusDown="@id/flag"
            android:singleLine="true"
            android:text="@string/fengmi_short_display"
            android:textColor="@color/white"
            android:textSize="16sp"
            app:drawableStartCompat="@drawable/ic_action_short_display" />

        <com.google.android.material.textview.MaterialTextView
            android:id="@+id/search"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginEnd="16dp"
            android:background="@drawable/selector_item"
            android:drawablePadding="6dp"
            android:focusable="true"
            android:focusableInTouchMode="true"
            android:gravity="center"
            android:nextFocusUp="@id/actor"
            android:nextFocusDown="@id/flag"
            android:singleLine="true"
            android:text="@string/fengmi_search"
            android:textColor="@color/white"
            android:textSize="16sp"
            app:drawableStartCompat="@drawable/ic_action_search" />

"""

LB_XML_ANCHOR = """        <com.google.android.material.textview.MaterialTextView
            android:id="@+id/keep"
"""

# ---------------------------------------------------------------- java

MOBILE_BIND_ANCHOR = "        mBinding.name.setOnClickListener(view -> onName());\n"
MOBILE_BIND = (
    "        mBinding.shortDisplay.setOnClickListener(view -> onShortDisplay()); " + MARK + "\n"
    "        mBinding.search.setOnClickListener(view -> onName()); " + MARK + "\n"
    "        mBinding.castAction.setOnClickListener(view -> onCast()); " + MARK + "\n"
    "        mBinding.settingAction.setOnClickListener(view -> onSetting()); " + MARK + "\n"
    "        setShortDisplay(); " + MARK + "\n"
)

MOBILE_METHODS = """    // fengmi.play.actions
    private void onShortDisplay() {
        com.fongmi.android.tv.setting.Setting.putCompactEpisodeTitle(!com.fongmi.android.tv.setting.Setting.isCompactEpisodeTitle());
        setShortDisplay();
        refreshShortDisplay();
    }

    private void setShortDisplay() {
        if (mBinding.shortDisplay == null) return;
        boolean on = com.fongmi.android.tv.setting.Setting.isCompactEpisodeTitle();
        mBinding.shortDisplay.setSelected(on);
        mBinding.shortDisplay.setAlpha(on ? 1f : 0.55f);
    }

    private void refreshShortDisplay() {
        if (mEpisodeAdapter == null) return;
        java.util.List<com.fongmi.android.tv.bean.Episode> items = mEpisodeAdapter.getItems();
        com.fongmi.android.tv.utils.EpisodeTitleCompact.apply(items);
        mEpisodeAdapter.notifyDataSetChanged();
    }

"""
MOBILE_METHODS_ANCHOR = "    private void onName() {\n"

MOBILE_CONTROL_ANCHOR = (
    "        mBinding.control.cast.setVisibility(player().isEmpty() ? View.GONE : View.VISIBLE);\n"
)
MOBILE_CONTROL_INSERT = (
    "        mBinding.control.cast.setVisibility(View.GONE); " + MARK + "\n"
    "        mBinding.control.setting.setVisibility(View.GONE); " + MARK + "\n"
)

LB_BIND_ANCHOR = "        mBinding.content.setOnClickListener(view -> onContent());\n"
LB_BIND = (
    '        mBinding.shortDisplay.setOnClickListener(view -> onShortDisplay()); ' + MARK + "\n"
    '        mBinding.search.setOnClickListener(view -> onSearch()); ' + MARK + "\n"
    '        setShortDisplay(); ' + MARK + "\n"
)

LB_METHODS = """    // fengmi.play.actions
    private void onShortDisplay() {
        com.fongmi.android.tv.setting.Setting.putCompactEpisodeTitle(!com.fongmi.android.tv.setting.Setting.isCompactEpisodeTitle());
        setShortDisplay();
        refreshShortDisplay();
    }

    private void setShortDisplay() {
        if (mBinding.shortDisplay == null) return;
        boolean on = com.fongmi.android.tv.setting.Setting.isCompactEpisodeTitle();
        mBinding.shortDisplay.setSelected(on);
        mBinding.shortDisplay.setAlpha(on ? 1f : 0.55f);
    }

    private void refreshShortDisplay() {
        if (mEpisodeAdapter == null) return;
        java.util.List<com.fongmi.android.tv.bean.Episode> items = mEpisodeAdapter.getItems();
        com.fongmi.android.tv.utils.EpisodeTitleCompact.apply(items);
        mEpisodeAdapter.notifyDataSetChanged();
    }

    private void onSearch() {
        String name = mBinding.name.getText() == null ? "" : mBinding.name.getText().toString();
        if (android.text.TextUtils.isEmpty(name)) return;
        mVod.search(name);
    }

"""
LB_METHODS_ANCHOR = "    private void setEpisodeAdapter(List<Episode> items) {\n"

ADAPTER_ANCHOR = """    public void addAll(List<Episode> items) {
        mItems.clear();
        mItems.addAll(items);
        notifyDataSetChanged();
    }
"""
ADAPTER_NEW = """    public void addAll(List<Episode> items) {
        com.fongmi.android.tv.utils.EpisodeTitleCompact.apply(items); // fengmi.play.actions
        mItems.clear();
        mItems.addAll(items);
        notifyDataSetChanged();
    }
"""

TEXT_OLD = "binding.text.setText(item.getDesc().concat(item.getName()));"
TEXT_NEW = "binding.text.setText(item.getDisplayName()); // fengmi.play.actions"

LB_GET_ITEMS_ANCHOR = "    @Override\n    public int getItemCount() {\n"
LB_GET_ITEMS = """    public List<Episode> getItems() {
        return mItems;
    }

"""

EPISODE_FIELD_ANCHOR = "    private boolean selected;\n"
EPISODE_FIELD_NEW = "    private boolean selected;\n    private transient String displayName; // fengmi.play.actions\n"

EPISODE_DESC_ANCHOR = """    public String getDesc() {
        return TextUtils.isEmpty(desc) ? "" : desc;
    }
"""
EPISODE_DESC_NEW = EPISODE_DESC_ANCHOR + """
    public String getRawDisplayName() {
        return getDesc().concat(getName());
    }

    public String getDisplayName() {
        return TextUtils.isEmpty(displayName) ? getRawDisplayName() : displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }
"""


def replace_once(text: str, old: str, new: str, label: str) -> str:
    if old not in text:
        raise SystemExit(f"[fengmi] FATAL play_actions: anchor not found ({label})")
    if text.count(old) != 1:
        raise SystemExit(f"[fengmi] FATAL play_actions: anchor not unique ({label}) count={text.count(old)}")
    return text.replace(old, new, 1)


def patch_layout(path: str, anchor: str, insert: str, mark: str, label: str) -> None:
    p = ROOT / path
    if not p.is_file():
        raise SystemExit(f"[fengmi] FATAL play_actions: missing {path}")
    t = p.read_text(encoding="utf-8")
    if mark in t:
        print(f"[fengmi] play_actions: {label} already patched")
        return
    t = replace_once(t, anchor, insert + anchor, label)
    p.write_text(t, encoding="utf-8")
    print(f"[fengmi] play_actions: {label} patched")


def patch_mobile_java() -> None:
    p = ROOT / MOBILE_JAVA
    t = p.read_text(encoding="utf-8")
    if MARK in t:
        print("[fengmi] play_actions: mobile VideoActivity already patched")
        return
    t = replace_once(t, MOBILE_BIND_ANCHOR, MOBILE_BIND_ANCHOR + MOBILE_BIND, "mobile bind")
    t = replace_once(t, MOBILE_METHODS_ANCHOR, MOBILE_METHODS + MOBILE_METHODS_ANCHOR, "mobile methods")
    t = replace_once(t, MOBILE_CONTROL_ANCHOR, MOBILE_CONTROL_ANCHOR + MOBILE_CONTROL_INSERT, "mobile control")
    p.write_text(t, encoding="utf-8")
    print("[fengmi] play_actions: mobile VideoActivity patched")


def patch_lb_java() -> None:
    p = ROOT / LB_JAVA
    t = p.read_text(encoding="utf-8")
    if MARK in t:
        print("[fengmi] play_actions: leanback VideoActivity already patched")
        return
    t = replace_once(t, LB_BIND_ANCHOR, LB_BIND_ANCHOR + LB_BIND, "lb bind")
    t = replace_once(t, LB_METHODS_ANCHOR, LB_METHODS + LB_METHODS_ANCHOR, "lb methods")
    p.write_text(t, encoding="utf-8")
    print("[fengmi] play_actions: leanback VideoActivity patched")


def patch_adapters() -> None:
    for rel in (MOBILE_ADAPTER, LB_ADAPTER):
        p = ROOT / rel
        t = p.read_text(encoding="utf-8")
        if "fengmi.play.actions" in t:
            print(f"[fengmi] play_actions: adapter {rel} already patched")
            continue
        t = replace_once(t, ADAPTER_ANCHOR, ADAPTER_NEW, f"{rel} addAll")
        if rel == LB_ADAPTER:
            # mobile adapter delegates text to EpisodeHoriHolder / EpisodeGridHolder
            t = replace_once(t, TEXT_OLD, TEXT_NEW, f"{rel} displayName")
        p.write_text(t, encoding="utf-8")
        print(f"[fengmi] play_actions: adapter {rel} patched")
    # leanback adapter needs getItems()
    p = ROOT / LB_ADAPTER
    t = p.read_text(encoding="utf-8")
    if LB_GET_ITEMS_ANCHOR in t and "getItems()" not in t:
        t = replace_once(t, LB_GET_ITEMS_ANCHOR, LB_GET_ITEMS + LB_GET_ITEMS_ANCHOR, "lb adapter getItems")
        p.write_text(t, encoding="utf-8")
        print("[fengmi] play_actions: lb adapter getItems added")
    for rel in (MOBILE_HORI_HOLDER, MOBILE_GRID_HOLDER):
        p = ROOT / rel
        if not p.is_file():
            print(f"[fengmi] WARN play_actions: missing {rel}")
            continue
        t = p.read_text(encoding="utf-8")
        if "fengmi.play.actions" in t:
            print(f"[fengmi] play_actions: holder {rel} already patched")
            continue
        if TEXT_OLD not in t:
            print(f"[fengmi] WARN play_actions: holder anchor not found in {rel}")
            continue
        t = t.replace(TEXT_OLD, TEXT_NEW, 1)
        p.write_text(t, encoding="utf-8")
        print(f"[fengmi] play_actions: holder {rel} patched")


def patch_episode() -> None:
    p = ROOT / EPISODE
    t = p.read_text(encoding="utf-8")
    if "fengmi.play.actions" in t:
        print("[fengmi] play_actions: Episode already patched")
        return
    t = replace_once(t, EPISODE_FIELD_ANCHOR, EPISODE_FIELD_NEW, "Episode field")
    t = replace_once(t, EPISODE_DESC_ANCHOR, EPISODE_DESC_NEW, "Episode methods")
    p.write_text(t, encoding="utf-8")
    print("[fengmi] play_actions: Episode patched")


def main() -> None:
    patch_layout(MOBILE_XML, MOBILE_XML_ANCHOR, MOBILE_ACTION_ROW, "fengmi.play.actions", "mobile activity_video.xml")
    patch_layout(LB_XML, LB_XML_ANCHOR, LB_BUTTONS, "fengmi.play.actions", "leanback activity_video.xml")
    patch_mobile_java()
    patch_lb_java()
    patch_adapters()
    patch_episode()
    print("[fengmi] play_actions hook done")


if __name__ == "__main__":
    main()
