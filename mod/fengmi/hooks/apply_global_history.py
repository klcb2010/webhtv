#!/usr/bin/env python3
"""Port global playback history across FongMi configurations."""
from __future__ import annotations
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

def once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"[global-history] {label}: expected one anchor, got {count}")
    return text.replace(old, new, 1)

def patch_file(rel: str, transform) -> None:
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit(f"[global-history] missing {rel}")
    text = path.read_text(encoding="utf-8")
    updated = transform(text)
    if updated != text:
        path.write_text(updated, encoding="utf-8")
        print("[global-history] patched", rel)

def main() -> None:
    def setting(text: str) -> str:
        if "getGlobalHistoryMode()" in text:
            return text
        anchor = "public class Setting {\n"
        insert = """public class Setting {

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

"""
        return once(text, anchor, insert, "Setting")
    patch_file("app/src/main/java/com/fongmi/android/tv/setting/Setting.java", setting)

    def dao(text: str) -> str:
        if "List<History> findAll();" in text:
            return text
        anchor = "public abstract class HistoryDao extends BaseDao<History> {\n"
        return once(text, anchor, anchor + '\n    @Query("SELECT * FROM History ORDER BY createTime DESC")\n    public abstract List<History> findAll();\n', "HistoryDao")
    patch_file("app/src/main/java/com/fongmi/android/tv/db/dao/HistoryDao.java", dao)

    def history(text: str) -> str:
        if "History.getGlobalHistory" in text:
            return text
        old = """    public static List<History> get() {
        return get(VodConfig.getCid());
    }
"""
        new = """    public static List<History> get() {
        if (com.fongmi.android.tv.setting.Setting.isGlobalHistoryEnabled()) {
            List<History> items = AppDatabase.get().getHistoryDao().findAll();
            items.sort((a, b) -> Long.compare(b.getCreateTime(), a.getCreateTime()));
            return items; // History.getGlobalHistory
        }
        return get(VodConfig.getCid());
    }

    public static void clearAll() {
        Task.executeSerial(() -> AppDatabase.get().getHistoryDao().delete());
    }
"""
        return once(text, old, new, "History.get")
    patch_file("app/src/main/java/com/fongmi/android/tv/bean/History.java", history)

    resume = """package com.fongmi.android.tv.utils;

import android.app.Activity;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.History;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.ui.activity.SearchActivity;
import com.fongmi.android.tv.ui.activity.VideoActivity;

/** Reopens a history item from its original configuration, or searches globally. */
public final class HistoryResume {
    private HistoryResume() {}

    public static void open(Activity activity, History item) {
        if (activity == null || item == null) return;
        if (Setting.isGlobalHistorySearch()) {
            SearchActivity.start(activity, item.getVodName());
            return;
        }
        if (!Setting.isGlobalHistoryEnabled() || item.getCid() == VodConfig.getCid()) {
            openLocal(activity, item);
            return;
        }
        Config config = Config.find(item.getCid());
        if (config == null || config.isEmpty()) {
            SearchActivity.start(activity, item.getVodName());
            return;
        }
        VodConfig.load(config, new Callback() {
            @Override
            public void success() {
                openLocal(activity, item);
            }

            @Override
            public void error(String msg) {
                SearchActivity.start(activity, item.getVodName());
            }
        });
    }

    private static void openLocal(Activity activity, History item) {
        Site site = VodConfig.get().getSite(item.getSiteKey());
        if (site == null || site.getKey().isEmpty()) {
            SearchActivity.start(activity, item.getVodName());
            return;
        }
        VideoActivity.start(activity, item.getSiteKey(), item.getVodId(), item.getVodName(), item.getVodPic());
    }
}
"""
    path = ROOT / "app/src/main/java/com/fongmi/android/tv/utils/HistoryResume.java"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(resume, encoding="utf-8")

    def activity(text: str) -> str:
        if "HistoryResume.open" in text:
            return text
        old = "        VideoActivity.start(this, item.getSiteKey(), item.getVodId(), item.getVodName(), item.getVodPic());"
        new = "        HistoryResume.open(this, item);"
        text = once(text, old, new, "HistoryActivity click")
        anchor = "import com.fongmi.android.tv.ui.adapter.HistoryAdapter;\n"
        return once(text, anchor, anchor + "import com.fongmi.android.tv.utils.HistoryResume;\n", "HistoryActivity import")
    patch_file("app/src/mobile/java/com/fongmi/android/tv/ui/activity/HistoryActivity.java", activity)

    def adapter(text: str) -> str:
        if "Setting.isGlobalHistoryEnabled()" in text:
            return text
        old = "        History.clear(VodConfig.getCid());"
        new = """        if (com.fongmi.android.tv.setting.Setting.isGlobalHistoryEnabled()) History.clearAll();
        else History.clear(VodConfig.getCid());"""
        return once(text, old, new, "HistoryAdapter clear")
    patch_file("app/src/mobile/java/com/fongmi/android/tv/ui/adapter/HistoryAdapter.java", adapter)

    print("[global-history] global list, mode setting, cross-config resume, and clear-all wired")

if __name__ == "__main__":
    main()
