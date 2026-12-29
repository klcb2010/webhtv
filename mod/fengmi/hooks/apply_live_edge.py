#!/usr/bin/env python3
"""fengmi: 直播页多直播源切换（鱼壳风格）。

- 新增 LiveSourceEdge：直播页左侧边缘透明热区，点击弹「选择直播源」右侧抽屉。
- 新增 LiveSourceDialog：右侧抽屉，标题「选择直播源」，列表复用 LiveAdapter（选中高亮）。
- 手机端 LiveActivity：
    1) initEvent 里 video.setOnTouchListener 之后插一行 LiveSourceEdge.attach(...)
    2) onHome() 的 LiveDialog.show(this) 换成 LiveSourceDialog.show(this)
    3) 控制栏按钮文本固定为「直播源」
- TV 端（leanback）只保留左侧热区，弹它自己的 LiveDialog.create().show(this)。
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

MOBILE = "app/src/mobile/java/com/fongmi/android/tv/ui/activity/LiveActivity.java"
LEANBACK = "app/src/leanback/java/com/fongmi/android/tv/ui/activity/LiveActivity.java"

ANCHOR = "        mBinding.video.setOnTouchListener((view, event) -> mInput.onTouchEvent(event));\n"
MARK = "// fengmi.live.edge"


def patch_imports(text: str, imports: list[str]) -> str:
    for imp in imports:
        if imp in text:
            continue
        anchor = "import com.fongmi.android.tv.ui."
        pos = text.find(anchor)
        if pos >= 0:
            text = text[:pos] + imp + "\n" + text[pos:]
        else:
            text = text.replace("import com.fongmi.android.tv.R;", "import com.fongmi.android.tv.R;\n" + imp, 1)
    return text


def patch_activity(rel: str, call: str, extra: bool) -> None:
    path = ROOT / rel
    if not path.is_file():
        print(f"[fengmi] WARN live edge: missing {rel}")
        return
    text = path.read_text(encoding="utf-8")
    imports = ["import com.fongmi.android.tv.ui.custom.LiveSourceEdge;"]
    if extra:
        imports.append("import com.fongmi.android.tv.ui.dialog.LiveSourceDialog;")
    text = patch_imports(text, imports)

    line = f"        LiveSourceEdge.attach(this, mBinding.video, () -> {call}); {MARK}\n"

    # 1) 左侧热区（幂等：已有 MARK 行就整行替换，保证指向最新对话框）
    if MARK in text:
        text = re.sub(r"^.*LiveSourceEdge\.attach\(.*" + re.escape(MARK) + r".*$", line.rstrip("\n"), text, flags=re.M)
    elif ANCHOR in text:
        text = text.replace(ANCHOR, ANCHOR + line, 1)
    else:
        print(f"[fengmi] WARN live edge: anchor not found in {rel}")

    if extra:
        # 2) onHome 的直播源弹窗换成鱼壳风格抽屉
        old_home = "        else LiveDialog.show(this);"
        if old_home in text and "LiveSourceDialog.show(this)" not in text.split("onHome()")[-1][:400]:
            text = text.replace(old_home, f"        else LiveSourceDialog.show(this); {MARK}", 1)
        # 3) 控制栏按钮文本固定「直播源」
        old_label = "        mBinding.control.action.home.setText(LiveConfig.isOnly() ? getString(R.string.live_refresh) : getHome().getName());"
        new_label = f'        mBinding.control.action.home.setText("直播源"); {MARK}'
        if old_label in text:
            text = text.replace(old_label, new_label, 1)

    path.write_text(text, encoding="utf-8")
    print(f"[fengmi] live edge: patched {rel}")


def main() -> None:
    patch_activity(MOBILE, "LiveSourceDialog.show(this)", True)
    patch_activity(LEANBACK, "LiveDialog.create().show(this)", False)


if __name__ == "__main__":
    main()
