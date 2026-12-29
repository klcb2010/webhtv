#!/usr/bin/env python3
"""fengmi: 直播页交互（鱼壳风格）+ 无画面直播默认占位图。

手机端 LiveActivity：
  1) 单点命中坐标由 dispatchTouchEvent 记录（mFengmiTapX / mFengmiTapW）；
  2) onSingleTap 改为鱼壳逻辑：左半屏 → 频道列表（recycler），右半屏 → 控制栏（含右侧旋转按钮）；
  3) 控制栏「直播源」按钮文字固定「直播源」，onHome → LiveSourceDialog（右侧抽屉含「选择直播源」）；
  4) renderChannelSelection 里 setArtwork() → LiveArtwork.apply(...)（无 logo/加载失败 → R.drawable.artwork）。
TV 端（leanback）LiveActivity：
  1) 控制栏按钮文字「直播源」（onHome → LiveDialog.create().show(this) 已是直播源列表，保持不动）；
  2) renderChannelSelection 的 setArtwork() → LiveArtwork.apply(...)。
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

MOBILE = "app/src/mobile/java/com/fongmi/android/tv/ui/activity/LiveActivity.java"
LEANBACK = "app/src/leanback/java/com/fongmi/android/tv/ui/activity/LiveActivity.java"

MARK = "// fengmi.live"

OLD_TAP = """    @Override
    public void onSingleTap() {
        onToggle();
    }
"""

NEW_TAP = """    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            mFengmiTapX = ev.getX();
            mFengmiTapW = mBinding != null && mBinding.getRoot() != null && mBinding.getRoot().getWidth() > 0
                    ? mBinding.getRoot().getWidth() : getResources().getDisplayMetrics().widthPixels;
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public void onSingleTap() {
        // fengmi.live: 左半屏 → 频道列表；右半屏 → 控制栏（鱼壳逻辑）
        float x = mFengmiTapX;
        float w = mFengmiTapW > 0 ? mFengmiTapW : getResources().getDisplayMetrics().widthPixels;
        if (isLock() || x <= 0f) {
            onToggle();
            hideInfo();
            return;
        }
        if (x < w / 2f) {
            if (isVisible(mBinding.recycler)) hideUI();
            else {
                hideControl();
                showUI();
            }
        } else {
            if (isVisible(mBinding.control.getRoot())) hideControl();
            else {
                hideUI();
                showControl();
            }
        }
        hideInfo();
    }
"""

OLD_HOME = "        else LiveDialog.show(this);"
OLD_LABEL = "        mBinding.control.action.home.setText(LiveConfig.isOnly() ? getString(R.string.live_refresh) : getHome().getName());"
NEW_LABEL = '        mBinding.control.action.home.setText("直播源"); ' + MARK

OVERLAY_ANCHOR = "        mBinding.video.setOnTouchListener((view, event) -> mInput.onTouchEvent(event));\n"
OVERLAY_CALL_MOBILE = "        LiveOverlay.attach(this, mBinding.video, mBinding.player, mBinding.control.heading, mBinding.control.subtitle, mBinding.control.title, mBinding.control.top); // fengmi.live.overlay\n"
OVERLAY_CALL_TV = "        LiveOverlay.attach(this, mBinding.video, mBinding.player, null, null, null, null); // fengmi.live.overlay\n"

OLD_ART = "        setArtwork();\n"
NEW_ART = '        LiveArtwork.apply(this, mBinding.player, mChannel == null ? "" : mChannel.getLogo()); ' + MARK + "\n"


def add_import(text: str, imp: str, fallback_anchor: str) -> str:
    if imp in text:
        return text
    anchor = "import com.fongmi.android.tv.ui."
    pos = text.find(anchor)
    if pos >= 0:
        return text[:pos] + imp + "\n" + text[pos:]
    anchor2 = fallback_anchor
    if anchor2 in text:
        return text.replace(anchor2, anchor2 + "\n" + imp, 1)
    return text


def patch_mobile() -> None:
    path = ROOT / MOBILE
    if not path.is_file():
        print(f"[fengmi] WARN live edge: missing {MOBILE}")
        return
    text = path.read_text(encoding="utf-8")
    text = add_import(text, "import com.fongmi.android.tv.ui.dialog.LiveSourceDialog;", "import com.fongmi.android.tv.R;")
    text = add_import(text, "import com.fongmi.android.tv.utils.LiveArtwork;", "import com.fongmi.android.tv.R;")
    text = add_import(text, "import com.fongmi.android.tv.ui.custom.LiveOverlay;", "import com.fongmi.android.tv.R;")

    # 覆盖层（占位图 + 分辨率）
    if "fengmi.live.overlay" not in text and OVERLAY_ANCHOR in text:
        text = text.replace(OVERLAY_ANCHOR, OVERLAY_ANCHOR + OVERLAY_CALL_MOBILE, 1)

    # 清掉上一版错误的左侧热区（LiveSourceEdge）
    text = re.sub(r"^\s*LiveSourceEdge\.attach\(.*\n", "", text, flags=re.M)
    text = re.sub(r"^import com\.fongmi\.android\.tv\.ui\.custom\.LiveSourceEdge;\n", "", text, flags=re.M)

    # 字段
    if "mFengmiTapX" not in text:
        m = re.search(r"^(public class LiveActivity extends PlaybackActivity[^\n]*\{\n)", text, flags=re.M)
        if m:
            text = text[:m.end()] + "\n    private float mFengmiTapX;\n    private float mFengmiTapW;\n" + text[m.end():]
        else:
            print("[fengmi] WARN live edge: class anchor not found")

    # onSingleTap（含 dispatchTouchEvent 记录坐标）
    if "// fengmi.live: 左半屏" not in text:
        if OLD_TAP in text:
            text = text.replace(OLD_TAP, NEW_TAP, 1)
        else:
            print("[fengmi] WARN live edge: onSingleTap anchor not found")

    # onHome → 鱼壳抽屉
    if OLD_HOME in text:
        text = text.replace(OLD_HOME, "        else LiveSourceDialog.show(this); " + MARK, 1)

    # 控制栏按钮文字
    if OLD_LABEL in text:
        text = text.replace(OLD_LABEL, NEW_LABEL, 1)

    # 无画面直播默认图
    if NEW_ART.strip() not in text and OLD_ART in text:
        text = text.replace(OLD_ART, NEW_ART, 1)

    path.write_text(text, encoding="utf-8")
    print("[fengmi] live edge: patched mobile LiveActivity")


def patch_leanback() -> None:
    path = ROOT / LEANBACK
    if not path.is_file():
        print(f"[fengmi] WARN live edge: missing {LEANBACK}")
        return
    text = path.read_text(encoding="utf-8")
    text = add_import(text, "import com.fongmi.android.tv.utils.LiveArtwork;", "import com.fongmi.android.tv.R;")
    text = add_import(text, "import com.fongmi.android.tv.ui.custom.LiveOverlay;", "import com.fongmi.android.tv.R;")
    if "fengmi.live.overlay" not in text and OVERLAY_ANCHOR in text:
        text = text.replace(OVERLAY_ANCHOR, OVERLAY_ANCHOR + OVERLAY_CALL_TV, 1)
    text = re.sub(r"^\s*LiveSourceEdge\.attach\(.*\n", "", text, flags=re.M)
    text = re.sub(r"^import com\.fongmi\.android\.tv\.ui\.custom\.LiveSourceEdge;\n", "", text, flags=re.M)
    if OLD_LABEL in text:
        text = text.replace(OLD_LABEL, NEW_LABEL, 1)
    if NEW_ART.strip() not in text and OLD_ART in text:
        text = text.replace(OLD_ART, NEW_ART, 1)
    path.write_text(text, encoding="utf-8")
    print("[fengmi] live edge: patched leanback LiveActivity")


def main() -> None:
    patch_mobile()
    patch_leanback()


if __name__ == "__main__":
    main()
