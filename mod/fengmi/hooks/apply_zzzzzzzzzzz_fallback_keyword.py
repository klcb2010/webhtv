#!/usr/bin/env python3
"""fengmi: 失效历史记录（详情为空）→ 用「能搜到东西的关键词」自动搜索并直达播放。

历史里点开一条失效记录（例如快映那条 vodName 直接是站点名「快映」、remarks 是「未找到夸克网盘链接」），
上游会用 vodName 去全网搜索 —— 搜「快映」什么都搜不到，10 秒后就只剩「暂无播放数据」。
这里：
  1) 详情为空进入自动兜底时，用 FallbackKeyword 推导关键词：
     名称无效（太短 / 是站点名 / 含"未找到/失效/网盘链接"）时改用 episodeUrl 里的文件名推导
     （如 Q~Harry.Potter....S01E01.2026.2160p... → "Harry Potter and the Philosophers Stone"）；
  2) 自动兜底（autoFallback）且按名字过滤后一条不剩时，放宽为保留全部原始结果（网盘优先排序后取第一条）；
  3) 整个兜底链路（emptyDetail / search / result）写 ModDebugLog，tag=Fallback；
  4) MPV 引擎也接 ExoSubtitleFix.onTracks：默认没有选中字幕轨时自动选中文轨。
"""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.fallback-keyword"
POLICY = "app/src/main/java/com/fongmi/android/tv/playback/vod/VodFallbackPolicy.java"
MPV_ENGINE = "app/src/main/java/com/fongmi/android/tv/player/mpv/MpvPlayerEngine.java"

OLD_NEXT = """    private void fallbackToNextSource(boolean force) {
        if (!state.hasSources()) search(host.getVodName(), true);
        else if (state.isAutoFallback() || force) nextSource();
    }
"""

NEW_NEXT = """    private void fallbackToNextSource(boolean force) {
        // fengmi.fallback-keyword: 失效记录用推导出的有效关键词搜索
        if (!state.hasSources()) search(fallbackKeyword(), true);
        else if (state.isAutoFallback() || force) nextSource();
    }

    private String fallbackKeyword() {
        String name = host.getVodName();
        try {
            com.fongmi.android.tv.bean.History history = state.getHistory();
            if (history == null) history = com.fongmi.android.tv.bean.History.find(host.getHistoryKey());
            if (history != null) {
                String site = "";
                try {
                    site = history.getSiteName();
                } catch (Throwable ignored) {
                }
                String resolved = com.fongmi.android.tv.utils.FallbackKeyword.resolve(name, site, history.getVodRemarks(), history.getEpisodeUrl());
                com.fongmi.android.tv.utils.ModDebugLog.i("Fallback", "keyword raw=" + name + " site=" + site + " remarks=" + history.getVodRemarks() + " ep=" + history.getEpisodeUrl() + " -> " + resolved);
                if (resolved != null && !resolved.isEmpty()) return resolved;
            }
        } catch (Throwable t) {
            com.fongmi.android.tv.utils.ModDebugLog.w("Fallback", "keyword failed: " + t);
        }
        return name;
    }
"""

OLD_EMPTY = """    void emptyDetail() {
        fallbackToNextSource(false);
    }
"""

NEW_EMPTY = """    void emptyDetail() {
        com.fongmi.android.tv.utils.ModDebugLog.i("Fallback", "emptyDetail name=" + host.getVodName());
        fallbackToNextSource(false);
    }
"""

OLD_SEARCH = """    void search(String keyword, boolean autoFallback) {
        state.setSearchKeyword(keyword);
        state.setAutoFallback(autoFallback);
        state.setSelectFirstSource(autoFallback);
        host.onSearchStarted(keyword);
        dataSource.searchContent(getSearchableSites(), keyword, true);
    }
"""

NEW_SEARCH = """    void search(String keyword, boolean autoFallback) {
        state.setSearchKeyword(keyword);
        state.setAutoFallback(autoFallback);
        state.setSelectFirstSource(autoFallback);
        host.onSearchStarted(keyword);
        try {
            List<Site> fengmiSites = getSearchableSites();
            com.fongmi.android.tv.utils.ModDebugLog.i("Fallback", "search kw=" + keyword + " auto=" + autoFallback + " sites=" + fengmiSites.size());
            dataSource.searchContent(fengmiSites, keyword, true);
        } catch (Throwable t) {
            com.fongmi.android.tv.utils.ModDebugLog.w("Fallback", "search failed: " + t);
        }
    }
"""

OLD_RESULT = """    void onSearchResult(Result result) {
        List<Vod> items = new ArrayList<>(result.getList());
        items.removeIf(this::mismatch);
        items = com.fongmi.android.tv.utils.PanSiteHelper.sortPlaybackVods(items); // fengmi.pan-playback-priority
        state.setSources(items);
"""

NEW_RESULT = """    void onSearchResult(Result result) {
        List<Vod> raw = new ArrayList<>(result.getList());
        List<Vod> items = new ArrayList<>(raw);
        items.removeIf(this::mismatch);
        if (items.isEmpty() && !raw.isEmpty() && state.isAutoFallback()) items = raw; // fengmi.fallback-keyword
        items = com.fongmi.android.tv.utils.PanSiteHelper.sortPlaybackVods(items); // fengmi.pan-playback-priority
        try {
            com.fongmi.android.tv.utils.ModDebugLog.i("Fallback", "result kw=" + state.getSearchKeyword() + " raw=" + raw.size() + " kept=" + items.size());
        } catch (Throwable ignored) {
        }
        state.setSources(items);
"""

OLD_MPV_TRACKS = """        effect.applyVideoEffect();
        com.fongmi.android.tv.player.mpv.MpvCommand.reloadSubtitles(player, 450L); // fengmi.mpv-subtitle-reload
    }
"""

NEW_MPV_TRACKS = """        effect.applyVideoEffect();
        com.fongmi.android.tv.player.mpv.MpvCommand.reloadSubtitles(player, 450L); // fengmi.mpv-subtitle-reload
        com.fongmi.android.tv.player.subtitle.ExoSubtitleFix.onTracks(player, tracks); // fengmi.fallback-keyword
    }
"""


OLD_RENDER = """        if (state.isSelectFirstSource() && state.hasSources()) nextSource();
        else host.renderSources(state.getSources());
"""

NEW_RENDER = """        if (state.isSelectFirstSource() && state.hasSources()) nextSource();
        else if (!state.isAutoFallback()) host.renderSources(state.getSources());
"""

OLD_NEXTSRC = """    private void nextSource() {
        if (!state.hasSources()) return;
        Vod item = state.removeFirstSource();
        host.renderSources(state.getSources());
"""

NEW_NEXTSRC = """    private void nextSource() {
        if (!state.hasSources()) return;
        Vod item = state.removeFirstSource();
        if (!state.isAutoFallback()) host.renderSources(state.getSources()); // fengmi.fallback-keyword: 自动兜底不展示其他来源
"""

OLD_MANUAL = """    void manualSwitchSource() {
        fallbackToNextSource(true);
    }
"""

NEW_MANUAL = """    void manualSwitchSource() {
        state.setAutoFallback(false); // fengmi.fallback-keyword: 手动换源时恢复展示来源列表
        fallbackToNextSource(true);
    }
"""


def patch(rel: str, old: str, new: str, label: str) -> None:
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit(f"[fallback-keyword] missing {rel}")
    text = path.read_text(encoding="utf-8")
    if new in text:
        print(f"[fallback-keyword] {label} already patched")
        return
    if text.count(old) != 1:
        raise SystemExit(f"[fallback-keyword] {label} anchor count={text.count(old)}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")
    print(f"[fallback-keyword] {label} patched")


def main() -> None:
    patch(POLICY, OLD_NEXT, NEW_NEXT, "fallbackToNextSource")
    patch(POLICY, OLD_EMPTY, NEW_EMPTY, "emptyDetail")
    patch(POLICY, OLD_SEARCH, NEW_SEARCH, "search")
    patch(POLICY, OLD_RESULT, NEW_RESULT, "onSearchResult")
    patch(POLICY, OLD_RENDER, NEW_RENDER, "autoHideSources")
    patch(POLICY, OLD_NEXTSRC, NEW_NEXTSRC, "nextSource hide")
    patch(POLICY, OLD_MANUAL, NEW_MANUAL, "manualSwitchSource")
    patch(MPV_ENGINE, OLD_MPV_TRACKS, NEW_MPV_TRACKS, "MpvPlayerEngine.onTracksChanged")
    print("[fallback-keyword] done")


if __name__ == "__main__":
    main()
