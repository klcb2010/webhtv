#!/usr/bin/env python3
"""fengmi: 直播页左侧边缘点击 → 弹出直播源列表（多直播源切换）。

手机端走 LiveDialog.show(this)，TV 端走 LiveDialog.create().show(this)。
新增类 LiveSourceEdge 在根容器 video 之后插一条左侧透明热区，不改布局。
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

TARGETS = [
    ("app/src/mobile/java/com/fongmi/android/tv/ui/activity/LiveActivity.java", "LiveDialog.show(this)"),
    ("app/src/leanback/java/com/fongmi/android/tv/ui/activity/LiveActivity.java", "LiveDialog.create().show(this)"),
]

ANCHOR = "        mBinding.video.setOnTouchListener((view, event) -> mInput.onTouchEvent(event));\n"
IMPORT = "import com.fongmi.android.tv.ui.custom.LiveSourceEdge;"
MARK = "// fengmi.live.edge"


def main() -> None:
    for rel, show in TARGETS:
        path = ROOT / rel
        if not path.is_file():
            print(f"[fengmi] WARNN live edge: missing {rel}")
            continue
        text = path.read_text(encoding="utf-8")
        if MARK in text:
            print(f"[fengmi] live edge: already patched {rel}")
            continue
        if ANCHOR not in text:
            print(f"[fengmi] WARN live edge: anchor not found in {rel}")
            continue
        if IMPORT not in text:
            anchor = "import com.fongmi.android.tv.ui.custom."
            pos = text.find(anchor)
            if pos >= 0:
                text = text[:pos] + IMPORT + "\n" + text[pos:]
            else:
                text = text.replace("import com.fongmi.android.tv.ui.dialog.",
                                    IMPORT + "\nimport com.fongmi.android.tv.ui.dialog.", 1)
        patch = ANCHOR + f"        LiveSourceEdge.attach(this, mBinding.video, () -> {show}); {MARK}\n"
        text = text.replace(ANCHOR, patch, 1)
        path.write_text(text, encoding="utf-8")
        print(f"[fengmi] live edge: patched {rel}")


if __name__ == "__main__":
    main()
