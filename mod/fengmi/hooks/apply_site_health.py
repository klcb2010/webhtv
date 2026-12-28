#!/usr/bin/env python3
"""Fengmi mod: port webhtv (fish shell) 站点健康排序 to FongMi/TV 5.8.9.

The store itself lives under mod/fengmi/files (androidx.. setting/SiteHealthStore.java).
This hook wires it into 5.8.9's code:
  1. SiteViewModel.searchContent(site, ...)  -> record per-site search result (success/count/cost)
  2. SiteViewModel.searchContent(sites, ...) -> same, wrapped around the multi-site Callable
  3. mobile CollectFragment.setSites() / leanback CollectActivity.setSites()
     -> copy the searchable sites into a mutable list and sort by health score
Anchor based on FongMi/TV 5bf18d6a (5.8.9). Idempotent.
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
SVM = ROOT / "app/src/main/java/com/fongmi/android/tv/model/SiteViewModel.java"
COL_M = ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/fragment/CollectFragment.java"
COL_T = ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/activity/CollectActivity.java"

MARKER = "fengmi.site.health"
STORE = "com.fongmi.android.tv.setting.SiteHealthStore"

OLD_SINGLE = '''    public void searchContent(Site site, String keyword, boolean quick, String page) {
        execute(TaskType.RESULT, result, new SearchTask(site, keyword, quick, page));
    }'''

NEW_SINGLE = '''    public void searchContent(Site site, String keyword, boolean quick, String page) {
        // ''' + MARKER + '''
        execute(TaskType.RESULT, result, () -> {
            long fmT0 = System.currentTimeMillis();
            try {
                Result fmResult = new SearchTask(site, keyword, quick, page).call();
                ''' + STORE + '''.recordSearch(site, true, fmResult.getList().size(), System.currentTimeMillis() - fmT0, "");
                return fmResult;
            } catch (Exception fmError) {
                ''' + STORE + '''.recordSearch(site, false, 0, System.currentTimeMillis() - fmT0, fmError.getMessage());
                throw fmError;
            }
        });
    }'''

OLD_MULTI = '''    public void searchContent(List<Site> sites, String keyword, boolean quick) {
        searches.start(sites, site -> new SearchTask(site, keyword, quick, "1"), search::postValue);
    }'''

NEW_MULTI = '''    public void searchContent(List<Site> sites, String keyword, boolean quick) {
        // ''' + MARKER + '''
        searches.start(sites, site -> () -> {
            long fmT0 = System.currentTimeMillis();
            try {
                Result fmResult = new SearchTask(site, keyword, quick, "1").call();
                ''' + STORE + '''.recordSearch(site, true, fmResult.getList().size(), System.currentTimeMillis() - fmT0, "");
                return fmResult;
            } catch (Exception fmError) {
                ''' + STORE + '''.recordSearch(site, false, 0, System.currentTimeMillis() - fmT0, fmError.getMessage());
                throw fmError;
            }
        }, search::postValue);
    }'''

OLD_DETAIL = '''    public void detailContent(String key, String id) {
        execute(TaskType.RESULT, result, () -> SiteApi.detailContent(key, id));
    }'''

NEW_DETAIL = '''    public void detailContent(String key, String id) {
        // ''' + MARKER + '''.detail
        execute(TaskType.RESULT, result, () -> {
            long fmT0 = System.currentTimeMillis();
            try {
                Result fmResult = SiteApi.detailContent(key, id);
                ''' + STORE + '''.recordDetail(key, true, System.currentTimeMillis() - fmT0, "");
                return fmResult;
            } catch (Exception fmError) {
                ''' + STORE + '''.recordDetail(key, false, System.currentTimeMillis() - fmT0, fmError.getMessage());
                throw fmError;
            }
        });
    }'''

OLD_SITES = "        mSites = VodConfig.get().getSites().stream().filter(Site::isSearchable).toList();"
NEW_SITES = (
    "        mSites = new java.util.ArrayList<>(VodConfig.get().getSites().stream().filter(Site::isSearchable).toList());\n"
    "        // " + MARKER + "\n"
    "        " + STORE + ".sortSites(mSites);"
)

# ---- site dialog SiteAdapter (mobile/leanback): health dot + optional dialog sort ----
AD_M = ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/adapter/SiteAdapter.java"
AD_T = ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/adapter/SiteAdapter.java"
LA_M = ROOT / "app/src/mobile/res/layout/adapter_site.xml"
LA_T = ROOT / "app/src/leanback/res/layout/adapter_site.xml"

DOT_VIEW = '''    <View
        android:id="@+id/health"
        android:layout_width="8dp"
        android:layout_height="8dp"
        android:layout_marginEnd="6dp"
        android:background="@drawable/shape_health_dot" />

'''
DOT_ANCHOR_M = '''    <com.google.android.material.button.MaterialButton
        android:id="@+id/text"'''
DOT_ANCHOR_T = '''    <com.google.android.material.textview.MaterialTextView
        android:id="@+id/text"'''

BIND_OLD = "        Site item = mItems.get(position);\n"
BIND_NEW = (
    BIND_OLD
    + "        // " + MARKER + ".dot\n"
    + "        try { holder.binding.health.getBackground().setTint(" + STORE + ".getColor(item)); } catch (Throwable ignored) {}\n"
)
ADDALL_OLD = '''    private void addAll() {
        for (Site site : VodConfig.get().getSites()) if (!site.isHide()) mItems.add(site);
    }'''
ADDALL_NEW = '''    private void addAll() {
        for (Site site : VodConfig.get().getSites()) if (!site.isHide()) mItems.add(site);
        // ''' + MARKER + '''.dialog
        if (com.github.catvod.utils.Prefers.getBoolean("site_health_dialog_sort", true)) ''' + STORE + '''.sortSites(mItems);
    }'''


def patch_file(path: Path, pairs: list[tuple[str, str]]) -> bool:
    if not path.is_file():
        raise SystemExit(f"[fengmi] FATAL: missing {path}")
    t = path.read_text(encoding="utf-8")
    changed = False
    for old, new in pairs:
        if new in t:
            continue
        if old not in t:
            raise SystemExit(f"[fengmi] FATAL: anchor not found in {path.name}: {old.splitlines()[0][:60]}")
        if t.count(old) != 1:
            raise SystemExit(f"[fengmi] FATAL: anchor not unique in {path.name}: {old.splitlines()[0][:60]}")
        t = t.replace(old, new, 1)
        changed = True
    if changed:
        path.write_text(t, encoding="utf-8")
        print(f"[fengmi] site health patched: {path.name}")
    else:
        print(f"[fengmi] site health already patched: {path.name}")
    return changed

def main() -> None:
    patch_file(SVM, [(OLD_DETAIL, NEW_DETAIL), (OLD_SINGLE, NEW_SINGLE), (OLD_MULTI, NEW_MULTI)])
    patch_file(COL_M, [(OLD_SITES, NEW_SITES)])
    patch_file(COL_T, [(OLD_SITES, NEW_SITES)])
    patch_file(LA_M, [(DOT_ANCHOR_M, DOT_VIEW + DOT_ANCHOR_M)])
    patch_file(LA_T, [(DOT_ANCHOR_T, DOT_VIEW + DOT_ANCHOR_T)])
    patch_file(AD_M, [(BIND_OLD, BIND_NEW), (ADDALL_OLD, ADDALL_NEW)])
    patch_file(AD_T, [(BIND_OLD, BIND_NEW), (ADDALL_OLD, ADDALL_NEW)])
    print("[fengmi] site health hook done")


if __name__ == "__main__":
    main()
