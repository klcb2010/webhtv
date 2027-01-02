#!/usr/bin/env python3
"""fengmi: 外挂字幕搜索关键词预填。

5.8.9 的 SubtitleSearchDialog.getTitle() 直接拿 player.getMetadata().title 预填；
盘搜/分享类结果（九七搜索、快映夸克…）的剧名是「夸克分享」这类占位名，
预填就成了「夸克分享」。这里改成走 SubtitleKeywordResolver.resolve(metadata)：
从视频标题（剧名 + 集名/文件名）里抽片名，优先中文片名（《…》或中文片段），
其次其它语言片名（如 Odyssey）。只改 getTitle() 一个方法体。
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = "app/src/main/java/com/fongmi/android/tv/ui/dialog/SubtitleSearchDialog.java"
MARK = "fengmi.subtitle-prefill"

OLD = """    private CharSequence getTitle() {
        MediaMetadata metadata = player.getMetadata();
        return metadata == null || TextUtils.isEmpty(metadata.title) ? "" : metadata.title;
    }
"""

NEW = """    private CharSequence getTitle() {
        MediaMetadata metadata = player.getMetadata();
        // """ + MARK + """: 盘搜/分享类结果的剧名是「夸克分享」这类占位名，改从视频标题（集名/文件名）里抽片名预填
        CharSequence keyword = "";
        try {
            keyword = com.fongmi.android.tv.playback.SubtitleKeywordResolver.resolve(metadata);
            com.fongmi.android.tv.utils.ModDebugLog.i("SubPrefill", "ver=" + com.fongmi.android.tv.BuildConfig.VERSION_NAME
                    + " title=" + (metadata == null ? "" : metadata.title)
                    + " artist=" + (metadata == null ? "" : metadata.artist) + " -> " + keyword);
        } catch (Throwable ignored) {
        }
        if (TextUtils.isEmpty(keyword)) keyword = metadata == null || TextUtils.isEmpty(metadata.title) ? "" : metadata.title;
        return keyword;
    }
"""


def main() -> None:
    path = ROOT / TARGET
    if not path.is_file():
        raise SystemExit(f"[subtitle-prefill] missing {TARGET}")
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print("[subtitle-prefill] already patched")
        return
    count = text.count(OLD)
    if count != 1:
        raise SystemExit(f"[subtitle-prefill] anchor count={count}")
    path.write_text(text.replace(OLD, NEW, 1), encoding="utf-8")
    print("[subtitle-prefill] patched SubtitleSearchDialog.getTitle")


if __name__ == "__main__":
    main()
