#!/usr/bin/env python3
"""fengmi: 点播控制栏标题区两行显示（参考鱼壳 view_control_vod 的 title + size）。

手机端 VideoActivity：initEvent() 里插一行
    VodOverlay.attach(this, mBinding.control.title);
把原标题改成无限 marquee 滚动，并在其下方追加第二行显示当前视频分辨率
（PlayerManager.getSizeText()，如 "1920 x 1080"，title 可见时才显示）。
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

MOBILE = "app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"

MARK = "// fengmi.vod.size"
ANCHOR = "        mBinding.control.title.setOnLongClickListener(view -> onChange());\n"
CALL = "        VodOverlay.attach(this, mBinding.control.title); // fengmi.vod.size\n"
IMP = "import com.fongmi.android.tv.ui.custom.VodOverlay;"


def add_import(text: str) -> str:
    if IMP in text:
        return text
    anchor = "import com.fongmi.android.tv.ui.custom."
    pos = text.find(anchor)
    if pos >= 0:
        return text[:pos] + IMP + "\n" + text[pos:]
    anchor2 = "import com.fongmi.android.tv.R;"
    if anchor2 in text:
        return text.replace(anchor2, anchor2 + "\n" + IMP, 1)
    return text


def main() -> None:
    path = ROOT / MOBILE
    if not path.is_file():
        print(f"[fengmi] WARN vod size: missing {MOBILE}")
        return
    text = path.read_text(encoding="utf-8")
    text = add_import(text)
    if MARK not in text:
        if ANCHOR in text:
            text = text.replace(ANCHOR, ANCHOR + CALL, 1)
            print("[fengmi] vod size: VodOverlay.attach inserted")
        else:
            print("[fengmi] WARN vod size: anchor not found")
    else:
        print("[fengmi] vod size: already patched")
    path.write_text(text, encoding="utf-8")


if __name__ == "__main__":
    main()
