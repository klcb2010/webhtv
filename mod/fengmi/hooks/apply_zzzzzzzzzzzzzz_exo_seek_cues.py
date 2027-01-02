#!/usr/bin/env python3
"""fengmi: 修复 EXO 对 HTTP MKV 无法 seek（拖动进度无效、历史续播卡到超时）。

FongMi 5.8.9 的 ExoMediaSourceFactory.createDefaultExtractorsFactory() 给
DefaultExtractorsFactory 设了 setMatroskaExtractorFlagsForHttpSources(
MatroskaExtractor.FLAG_DEFER_SEEK_FOR_CUES)；而 Diaojiangjun/media 分支的
MatroskaExtractor 把 FLAG_DEFER_SEEK_FOR_CUES 和 FLAG_DISABLE_SEEK_FOR_CUES 一样
处理成 seekForCuesEnabled=false：
  - 读到第一个 Cluster 时若 Cues 还没解析（绝大多数 MKV 的 Cues 在文件末尾），
    直接上报 SeekMap.Unseekable(duration)；
  - 结果 EXO 认为整条流不可 seek：拖动进度被忽略（弹回自然播放位置），
    带起播位置（历史续播 / 切换解码后的当前进度）只能从头顺序扫描，超过 15s
    起播超时就报超时（继而换源）。
MPV 走 ffmpeg 自己读 Cues，所以同一条网盘地址 MPV 能拖。

这里把该处 flag 改为 0（恢复 Media3 标准行为：按 Cues 建可 seek 的 MatroskaSeekMap），
只改一个常量实参，不动其它逻辑。
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = "app/src/main/java/com/fongmi/android/tv/player/exo/ExoMediaSourceFactory.java"
MARK = "fengmi.exo-seek-cues"

OLD = "        return new DefaultExtractorsFactory().setTsExtractorTimestampSearchBytes(TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES * 10).setMatroskaExtractorFlagsForHttpSources(MatroskaExtractor.FLAG_DEFER_SEEK_FOR_CUES);\n"
NEW = ("        // " + MARK + ": FLAG_DEFER_SEEK_FOR_CUES 在本 Media3 分支里等价于禁用「按 Cues 建 SeekMap」，\n"
       "        // 会让 MKV 被判成 Unseekable（拖动无效 / 带位置起播只能从头扫到超时），这里清掉该 flag。\n"
       "        return new DefaultExtractorsFactory().setTsExtractorTimestampSearchBytes(TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES * 10).setMatroskaExtractorFlagsForHttpSources(0);\n")


def main() -> None:
    path = ROOT / TARGET
    if not path.is_file():
        raise SystemExit(f"[exo-seek-cues] missing {TARGET}")
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print("[exo-seek-cues] already patched")
        return
    count = text.count(OLD)
    if count != 1:
        raise SystemExit(f"[exo-seek-cues] anchor count={count}")
    path.write_text(text.replace(OLD, NEW, 1), encoding="utf-8")
    print("[exo-seek-cues] patched ExoMediaSourceFactory.createDefaultExtractorsFactory")


if __name__ == "__main__":
    main()
