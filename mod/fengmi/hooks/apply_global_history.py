#!/usr/bin/env python3
"""Port cross-config global history to the pinned FongMi/TV 5.8.9 base."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.global-history"

def patch(path: Path, old: str, new: str, label: str) -> None:
    if not path.is_file():
        raise SystemExit(f"[global-history] missing {path}")
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print(f"[global-history] {label}: already patched")
        return
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"[global-history] {label}: expected one anchor, got {count}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")

def main() -> None:
    setting = ROOT / "app/src/main/java/com/fongmi/android/tv/setting/Setting.java"
    text = setting.read_text(encoding="utf-8")
    if "isGlobalHistoryEnabled()" not in text:
        anchor = "public class Setting {\n"
        addition = """public class Setting {
    public static final int GLOBAL_HISTORY_OFF = 0;
    public static final int GLOBAL_HISTORY_AUTO = 1;
    public static final int GLOBAL_HISTORY_SEARCH = 2;

    public static int getGlobalHistoryMode() {
        int mode = Prefers.getInt("global_history_mode", GLOBAL_HISTORY_OFF);
        return mode == GLOBAL_HISTORY_AUTO || mode == GLOBAL_HISTORY_SEARCH ? mode : GLOBAL_HISTORY_OFF;
    }

    public static void putGlobalHistoryMode(int mode) {
        Prefers.put("global_history_mode", mode == GLOBAL_HISTORY_AUTO || mode == GLOBAL_HISTORY_SEARCH ? mode : GLOBAL_HISTORY_OFF);
    }

    public static boolean isGlobalHistoryEnabled() {
        return getGlobalHistoryMode() != GLOBAL_HISTORY_OFF;
    }

    public static boolean isGlobalHistorySearch() {
        return getGlobalHistoryMode() == GLOBAL_HISTORY_SEARCH;
    }

    // fengmi.global-history
"""
        if text.count(anchor) != 1:
            raise SystemExit("[global-history] Setting class anchor mismatch")
        setting.write_text(text.replace(anchor, addition, 1), encoding="utf-8")
    else:
        print("[global-history] Setting already patched")

    history = ROOT / "app/src/main/java/com/fongmi/android/tv/bean/History.java"
    text = history.read_text(encoding="utf-8")
    if MARK not in text:
        text = patch_import(text)
        old = """    public static List<History> get() {
        return get(VodConfig.getCid());
    }
"""
        new = """    public static List<History> get() {
        if (com.fongmi.android.tv.setting.Setting.isGlobalHistoryEnabled()) {
            List<History> items = new java.util.ArrayList<>(AppDatabase.get().getHistoryDao().findAll());
            items.sort((a, b) -> Long.compare(b.getCreateTime(), a.getCreateTime()));
            return items;
        }
        return get(VodConfig.getCid());
    }
"""
        if text.count(old) != 1:
            raise SystemExit("[global-history] History.get anchor mismatch")
        text = text.replace(old, new, 1)
        old_site = """    public String getSiteName() {
        return VodConfig.get().getSite(getSiteKey()).getName();
    }
"""
        new_site = """    public String getSiteName() {
        try {
            Site site = VodConfig.get().getSite(getSiteKey());
            return site == null ? getSiteKey() : site.getName();
        } catch (Exception e) {
            return getSiteKey();
        }
    }
"""
        if text.count(old_site) != 1:
            raise SystemExit("[global-history] History.getSiteName anchor mismatch")
        text = text.replace(old_site, new_site, 1)
        old_clear = """    public static void clear(int cid) {
        Task.executeSerial(() -> delete(cid));
    }
"""
        new_clear = old_clear + """
    public static void clearAll() {
        Task.executeSerial(() -> AppDatabase.get().getHistoryDao().delete());
    }
"""
        if text.count(old_clear) != 1:
            raise SystemExit("[global-history] History.clear anchor mismatch")
        text = text.replace(old_clear, new_clear, 1)
        text = text.replace("public class History implements Diffable<History> {", "public class History implements Diffable<History> {\n    // fengmi.global-history", 1)
        history.write_text(text, encoding="utf-8")

    mobile_activity = ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/activity/HistoryActivity.java"
    text = mobile_activity.read_text(encoding="utf-8")
    text = replace_once(text,
        "        VideoActivity.start(this, item.getSiteKey(), item.getVodId(), item.getVodName(), item.getVodPic());",
        "        com.fongmi.android.tv.utils.HistoryResume.open(this, item); // fengmi.global-history",
        "mobile history resume")
    mobile_activity.write_text(text, encoding="utf-8")

    mobile_adapter = ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/adapter/HistoryAdapter.java"
    text = mobile_adapter.read_text(encoding="utf-8")
    text = replace_once(text,
        "        History.clear(VodConfig.getCid());",
        "        if (com.fongmi.android.tv.setting.Setting.isGlobalHistoryEnabled()) History.clearAll();\n        else History.clear(VodConfig.getCid()); // fengmi.global-history",
        "mobile clear history")
    mobile_adapter.write_text(text, encoding="utf-8")

    home = ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/activity/HomeActivity.java"
    text = home.read_text(encoding="utf-8")
    text = replace_once(text,
        "        VideoActivity.start(this, item.getSiteKey(), item.getVodId(), item.getVodName(), item.getVodPic());",
        "        com.fongmi.android.tv.utils.HistoryResume.open(this, item); // fengmi.global-history",
        "leanback history resume")
    text = replace_once(text,
        "        History.clear(VodConfig.getCid());",
        "        if (com.fongmi.android.tv.setting.Setting.isGlobalHistoryEnabled()) History.clearAll();\n        else History.clear(VodConfig.getCid()); // fengmi.global-history",
        "leanback clear history")
    home.write_text(text, encoding="utf-8")
    print("[global-history] global list, cross-config resume, and clear-all wired")

def patch_import(text: str) -> str:
    anchor = "import com.fongmi.android.tv.api.config.VodConfig;\n"
    if text.count(anchor) != 1:
        raise SystemExit("[global-history] History import anchor mismatch")
    return text.replace(anchor, anchor + "import com.fongmi.android.tv.bean.Site;\n", 1)

def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"[global-history] {label}: expected one anchor, got {count}")
    return text.replace(old, new, 1)

if __name__ == "__main__":
    main()
