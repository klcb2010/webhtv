#!/usr/bin/env python3
"""fengmi: site dialog search box (mobile) — port of fish main branch.

dialog_site.xml gets an EditText (id keyword) above the RecyclerView,
SiteAdapter gets filter(keyword) filtering by name/key.
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

DIALOG_XML = ROOT / "app/src/mobile/res/layout/dialog_site.xml"
DIALOG_JAVA = ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/dialog/SiteDialog.java"
ADAPTER_JAVA = ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/adapter/SiteAdapter.java"

NEW_XML = '''<?xml version="1.0" encoding="utf-8"?>
<!-- fengmi.site.search -->
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:app="http://schemas.android.com/apk/res-auto"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:orientation="vertical"
    android:paddingStart="24dp"
    android:paddingTop="16dp"
    android:paddingEnd="24dp"
    android:paddingBottom="24dp">

    <EditText
        android:id="@+id/keyword"
        android:layout_width="match_parent"
        android:layout_height="44dp"
        android:background="@drawable/shape_item"
        android:hint="搜索站点…"
        android:imeOptions="actionSearch"
        android:inputType="text"
        android:paddingStart="12dp"
        android:paddingEnd="12dp"
        android:singleLine="true"
        android:textColor="@color/white"
        android:textColorHint="#80FFFFFF"
        android:textSize="14sp" />

    <com.fongmi.android.tv.ui.custom.CustomRecyclerView
        android:id="@+id/recycler"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="8dp"
        android:clipChildren="false"
        android:clipToPadding="false"
        android:overScrollMode="never"
        app:layoutManager="androidx.recyclerview.widget.LinearLayoutManager"
        app:maxHeight="376dp" />

</LinearLayout>
'''

WATCH_ANCHOR = "        binding.recycler.setAdapter(adapter);\n"
WATCH_NEW = WATCH_ANCHOR + '''        // fengmi.site.search
        binding.keyword.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                adapter.filter(s == null ? "" : s.toString());
            }
        });
'''

FILTER_METHOD = '''    // fengmi.site.search
    public void filter(String keyword) {
        String text = keyword == null ? "" : keyword.trim().toLowerCase();
        mItems.clear();
        for (Site site : mAllItems) {
            if (text.isEmpty() || site.getName().toLowerCase().contains(text) || site.getKey().toLowerCase().contains(text)) mItems.add(site);
        }
        notifyDataSetChanged();
    }

'''

FIELD_ANCHOR = "    private final List<Site> mItems;\n"
FIELD_NEW = FIELD_ANCHOR + "    private final List<Site> mAllItems = new java.util.ArrayList<>(); // fengmi.site.search\n"

ADD_ALL_OLD = "        for (Site site : VodConfig.get().getSites()) if (!site.isHide()) mItems.add(site);\n"
ADD_ALL_NEW = "        for (Site site : VodConfig.get().getSites()) if (!site.isHide()) mAllItems.add(site); // fengmi.site.search\n"

SORT_OLD = ".sortSites(mItems);\n"
SORT_NEW = ".sortSites(mAllItems);\n        mItems.clear(); // fengmi.site.search\n        mItems.addAll(mAllItems);\n"

GET_ITEMS_ANCHOR = "    public List<Site> getItems() {\n"


def patch_xml() -> None:
    text = DIALOG_XML.read_text(encoding="utf-8")
    if "fengmi.site.search" in text:
        print("[site-search] xml already patched")
        return
    DIALOG_XML.write_text(NEW_XML, encoding="utf-8")
    print("[site-search] dialog_site.xml rewritten (keyword + recycler)")


def patch_dialog() -> None:
    text = DIALOG_JAVA.read_text(encoding="utf-8")
    if "fengmi.site.search" in text:
        print("[site-search] SiteDialog already patched")
        return
    if WATCH_ANCHOR not in text:
        raise SystemExit("[site-search] ERROR: SiteDialog anchor missing")
    DIALOG_JAVA.write_text(text.replace(WATCH_ANCHOR, WATCH_NEW, 1), encoding="utf-8")
    print("[site-search] SiteDialog keyword watcher added")


def patch_adapter() -> None:
    text = ADAPTER_JAVA.read_text(encoding="utf-8")
    if "fengmi.site.search" in text:
        print("[site-search] SiteAdapter already patched")
        return
    for anchor in (FIELD_ANCHOR, ADD_ALL_OLD, SORT_OLD, GET_ITEMS_ANCHOR):
        if text.count(anchor) != 1:
            raise SystemExit(f"[site-search] ERROR: SiteAdapter anchor count != 1: {anchor!r} ({text.count(anchor)})")
    text = text.replace(FIELD_ANCHOR, FIELD_NEW, 1)
    text = text.replace(ADD_ALL_OLD, ADD_ALL_NEW, 1)
    text = text.replace(SORT_OLD, SORT_NEW, 1)
    text = text.replace(GET_ITEMS_ANCHOR, FILTER_METHOD + GET_ITEMS_ANCHOR, 1)
    ADAPTER_JAVA.write_text(text, encoding="utf-8")
    print("[site-search] SiteAdapter filter(keyword) added")


def main() -> None:
    patch_xml()
    patch_dialog()
    patch_adapter()


if __name__ == "__main__":
    main()
