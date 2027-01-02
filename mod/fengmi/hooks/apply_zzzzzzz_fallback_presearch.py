#!/usr/bin/env python3
"""fengmi: 缓冲等待（30 秒）期间后台预搜索换源结果；超时后直接用已搜到的首个站源
切换播放（直达播放），不再等超时后才去搜索。"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.pre-search"


def patch(rel: str, old: str, new: str, label: str, mark: str = MARK) -> None:
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit(f"[pre-search] missing {rel}")
    text = path.read_text(encoding="utf-8")
    if mark in text:
        print(f"[pre-search] already patched {label}")
        return
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"[pre-search] {label}: anchor count={count}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")
    print(f"[pre-search] patched {label}")


def main() -> None:
    policy = "app/src/main/java/com/fongmi/android/tv/playback/vod/VodFallbackPolicy.java"
    patch(
        policy,
        "    private final VodDataSource dataSource;\n",
        "    private final VodDataSource dataSource;\n    private boolean preSearching; // " + MARK + "\n",
        "policy field",
        "preSearching",
    )
    patch(
        policy,
        "    void search(String keyword, boolean autoFallback) {\n"
        "        state.setSearchKeyword(keyword);\n"
        "        state.setAutoFallback(autoFallback);\n"
        "        state.setSelectFirstSource(autoFallback);\n"
        "        host.onSearchStarted(keyword);\n"
        "        dataSource.searchContent(getSearchableSites(), keyword, true);\n"
        "    }\n",
        "    void search(String keyword, boolean autoFallback) {\n"
        "        state.setSearchKeyword(keyword);\n"
        "        state.setAutoFallback(autoFallback);\n"
        "        state.setSelectFirstSource(autoFallback);\n"
        "        host.onSearchStarted(keyword);\n"
        "        dataSource.searchContent(getSearchableSites(), keyword, true);\n"
        "    }\n\n"
        "    /** 缓冲等待期间的静默预搜索：结果只入队，不弹 UI、不自动切源。 */\n"
        "    void preSearch(String keyword) { // " + MARK + "\n"
        "        if (keyword == null || keyword.isEmpty()) return;\n"
        "        if (state.hasSources() || state.isAutoFallback() || preSearching) return;\n"
        "        state.setSearchKeyword(keyword);\n"
        "        state.setAutoFallback(true);\n"
        "        state.setSelectFirstSource(false);\n"
        "        preSearching = true;\n"
        "        dataSource.searchContent(getSearchableSites(), keyword, true);\n"
        "    }\n",
        "policy preSearch",
        "void preSearch(String keyword)",
    )
    patch(
        policy,
        "        state.setSources(items);\n"
        "        if (state.isSelectFirstSource() && state.hasSources()) nextSource();\n",
        "        state.setSources(items);\n"
        "        if (preSearching) { preSearching = false; return; } // " + MARK + "\n"
        "        if (state.isSelectFirstSource() && state.hasSources()) nextSource();\n",
        "policy onSearchResult silent",
        "if (preSearching) { preSearching = false; return; }",
    )
    patch(
        policy,
        "    void playbackError() {\n"
        "        fallbackToNextLineOrSource();\n"
        "    }\n",
        "    void playbackError() { playbackError(false); }\n\n"
        "    void playbackError(boolean allowPush) { // " + MARK + "\n"
        "        fallbackToNextLineOrSource(allowPush);\n"
        "    }\n",
        "policy playbackError overload",
        "void playbackError(boolean allowPush)",
    )
    patch(
        policy,
        "    private void fallbackToNextLineOrSource() {\n"
        "        if (!host.isSiteChangeable()) return;\n",
        "    private void fallbackToNextLineOrSource() { // " + MARK + ": preserve default call sites\n"
        "        fallbackToNextLineOrSource(false);\n"
        "    }\n\n"
        "    private void fallbackToNextLineOrSource(boolean allowPush) {\n"
        "        if (!host.isSiteChangeable() && !allowPush) return; // " + MARK + "\n"
        "        if (state.isAutoFallback() && state.hasSources()) {\n"
        "            nextSource();\n"
        "            return;\n"
        "        }\n",
        "policy site permission",
        "fallbackToNextLineOrSource(boolean allowPush)",
    )
    patch(
        policy,
        "    private void fallbackToNextLineOrSource(boolean allowPush) {\n"
        "        if (!host.isSiteChangeable() && !allowPush) return; // " + MARK + ": respect current site permission\n",
        "    private void fallbackToNextLineOrSource(boolean allowPush) {\n"
        "        if (!host.isSiteChangeable() && !allowPush) return; // " + MARK + ": respect current site permission\n"
        "        if (state.isAutoFallback() && state.hasSources()) {\n"
        "            nextSource();\n"
        "            return;\n"
        "        }\n",
        "policy nextLineOrSource",
        "nextSource();\n            return;",
    )
    patch(
        "app/src/main/java/com/fongmi/android/tv/playback/vod/VodPlaybackController.java",
        "    public void search(String keyword) {\n"
        "        fallbackPolicy.search(keyword, false);\n"
        "    }\n",
        "    public void search(String keyword) {\n"
        "        fallbackPolicy.search(keyword, false);\n"
        "    }\n\n"
        "    public void preSearchFallback() { // " + MARK + "\n"
        "        if (!host.isSiteChangeable()) return;\n"
        "        fallbackPolicy.preSearch(host.getVodName());\n"
        "    }\n\n"
        "    /** 仅缓冲超时允许无站点的 push 分享链接尝试跨站搜索。 */\n"
        "    public void playbackTimeout(String msg) { // " + MARK + "\n"
        "        playbackError(msg);\n"
        "        if (SiteApi.PUSH.equals(host.getVodKey())) fallbackPolicy.playbackError(true);\n"
        "    }\n",
        "controller preSearchFallback",
    )
    for rel in ("app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
                "app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"):
        patch(
            rel,
            "            mVod.playbackError(\"缓冲超时，自动切换播放源\");\n"
            "        }, delayMs);\n"
            "    }\n",
            "            if (delayMs >= 30000L) mVod.playbackTimeout(\"缓冲超时，自动切换播放源\");\n"
            "            else mVod.playbackError(\"缓冲超时，自动切换播放源\");\n"
            "        }, delayMs);\n"
            "        if (com.fongmi.android.tv.setting.PlayerSetting.isAutoChange() && delayMs >= 6000L) { // " + MARK + "\n"
            "            com.fongmi.android.tv.App.post(() -> {\n"
            "                if (generation != mFengmiStallWatchGen || isFinishing() || mVod == null) return;\n"
            "                if (!com.fongmi.android.tv.setting.PlayerSetting.isAutoChange()) return;\n"
            "                try { mVod.preSearchFallback(); } catch (Throwable ignored) { }\n"
            "            }, delayMs >= 20000L ? 4000L : 2000L);\n"
            "        }\n"
            "    }\n",
            rel + " preSearch arm",
        )


if __name__ == "__main__":
    main()
