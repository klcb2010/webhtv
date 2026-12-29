#!/usr/bin/env python3
"""fengmi: 点播播放页顶部标题区两行显示（参考鱼壳）。

1) PlaybackActivity.onVideoSizeChanged(VideoSize) 插一行 VodOverlay.onVideoSize(size)
   —— 直接拿到当前视频真实尺寸（两端共用）；
2) mobile VideoActivity：initEvent() 插 VodOverlay.attach(title, subtitle)；
   renderPlaybackMetadata() 插 VodOverlay.onMetadata(...) 把中文剧名与英文字幕名合成一行；
3) leanback VideoActivity：同上（widget.title / widget.subtitle），并让 widget.top 随控制栏显示/隐藏。
第一行标题无限 marquee 滚动，第二行 subtitle 改写为当前视频分辨率。
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

MOBILE = "app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"
LEANBACK = "app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"
PLAYBACK = "app/src/main/java/com/fongmi/android/tv/ui/activity/PlaybackActivity.java"

MARK = "// fengmi.vod.size"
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


def drop_old(text: str) -> str:
    """移除上一版的 attach 行（旧签名）以便重新插入。"""
    return re.sub(r"^.*VodOverlay\.attach\(.*\n", "", text, flags=re.M)


def patch_playback() -> None:
    path = ROOT / PLAYBACK
    if not path.is_file():
        print(f"[fengmi] WARN vod size: missing {PLAYBACK}")
        return
    text = add_import(path.read_text(encoding="utf-8"))
    anchor = (
        "    public void onVideoSizeChanged(@NonNull VideoSize size) {\n"
        "        if (isNativePlaybackCurrent()) onSizeChanged(size);\n"
    )
    call = "        if (size != null) VodOverlay.onVideoSize(size); " + MARK + "\n"
    if "VodOverlay.onVideoSize(" not in text:
        if anchor in text:
            text = text.replace(anchor, anchor.split("\n")[0] + "\n" + call + anchor.split("\n", 1)[1], 1)
            print("[fengmi] vod size: onVideoSize hook inserted (PlaybackActivity)")
        else:
            print("[fengmi] WARN vod size: PlaybackActivity anchor not found")
    path.write_text(text, encoding="utf-8")


def patch_mobile() -> None:
    path = ROOT / MOBILE
    if not path.is_file():
        print(f"[fengmi] WARN vod size: missing {MOBILE}")
        return
    text = add_import(path.read_text(encoding="utf-8"))
    text = drop_old(text)

    attach_anchor = "        mBinding.control.heading.setOnLongClickListener(view -> onChange());\n"
    attach_call = (
        "        VodOverlay.attach(this, mBinding.control.title, mBinding.control.subtitle); " + MARK + "\n"
    )
    if "VodOverlay.attach(" not in text:
        if attach_anchor in text:
            text = text.replace(attach_anchor, attach_anchor + attach_call, 1)
            print("[fengmi] vod size: attach inserted (mobile)")
        else:
            print("[fengmi] WARN vod size: mobile attach anchor not found")

    meta_anchor = (
        "        mBinding.control.subtitle.setText(metadata.subtitle);\n"
        "        mBinding.control.subtitle.setVisibility(TextUtils.isEmpty(metadata.subtitle) ? View.GONE : View.VISIBLE);\n"
    )
    meta_call = (
        "        VodOverlay.onMetadata(mBinding.control.title, mBinding.control.subtitle,"
        " MediaItemFactory.getDisplayTitle(metadata), metadata.subtitle == null ? \"\" : metadata.subtitle.toString()); "
        + MARK
        + "\n"
    )
    if "VodOverlay.onMetadata(" not in text:
        if meta_anchor in text:
            text = text.replace(meta_anchor, meta_anchor + meta_call, 1)
            print("[fengmi] vod size: onMetadata inserted (mobile)")
        else:
            print("[fengmi] WARN vod size: mobile metadata anchor not found")
    path.write_text(text, encoding="utf-8")


def patch_leanback() -> None:
    path = ROOT / LEANBACK
    if not path.is_file():
        print(f"[fengmi] WARN vod size: missing {LEANBACK}")
        return
    text = add_import(path.read_text(encoding="utf-8"))

    attach_anchor = "        mBinding.keep.setOnClickListener(view -> onKeep());\n"
    attach_call = (
        "        VodOverlay.attach(this, mBinding.widget.title, mBinding.widget.subtitle); " + MARK + "\n"
    )
    if "VodOverlay.attach(" not in text:
        if attach_anchor in text:
            text = text.replace(attach_anchor, attach_anchor + attach_call, 1)
            print("[fengmi] vod size: attach inserted (leanback)")
        else:
            print("[fengmi] WARN vod size: leanback attach anchor not found")

    meta_anchor = (
        "        mBinding.widget.subtitle.setText(metadata.subtitle);\n"
        "        mBinding.widget.subtitle.setVisibility(TextUtils.isEmpty(metadata.subtitle) ? View.GONE : View.VISIBLE);\n"
    )
    meta_call = (
        "        VodOverlay.onMetadata(mBinding.widget.title, mBinding.widget.subtitle,"
        " MediaItemFactory.getDisplayTitle(metadata), metadata.subtitle == null ? \"\" : metadata.subtitle.toString()); "
        + MARK
        + "\n"
    )
    if "VodOverlay.onMetadata(" not in text:
        if meta_anchor in text:
            text = text.replace(meta_anchor, meta_anchor + meta_call, 1)
            print("[fengmi] vod size: onMetadata inserted (leanback)")
        else:
            print("[fengmi] WARN vod size: leanback metadata anchor not found")

    show_anchor = (
        "    private void showControl(View view) {\n"
        "        mInput.cancelSeek();\n"
    )
    show_call = (
        "        mBinding.widget.top.setVisibility(View.VISIBLE); " + MARK + "\n"
    )
    if "mBinding.widget.top.setVisibility(View.VISIBLE); " + MARK not in text:
        if show_anchor in text:
            text = text.replace(show_anchor, show_anchor.split("\n")[0] + "\n" + show_call + "        mInput.cancelSeek();\n", 1)
            print("[fengmi] vod size: leanback showControl shows widget.top")
        else:
            print("[fengmi] WARN vod size: leanback showControl anchor not found")

    hide_anchor = (
        "    private void hideControl() {\n"
        "        mBinding.control.getRoot().setVisibility(View.GONE);\n"
    )
    hide_call = "        mBinding.widget.top.setVisibility(View.GONE); " + MARK + "\n"
    if "mBinding.widget.top.setVisibility(View.GONE); " + MARK not in text:
        if hide_anchor in text:
            text = text.replace(
                hide_anchor,
                hide_anchor.split("\n")[0] + "\n" + hide_call + "        mBinding.control.getRoot().setVisibility(View.GONE);\n",
                1,
            )
            print("[fengmi] vod size: leanback hideControl hides widget.top")
        else:
            print("[fengmi] WARN vod size: leanback hideControl anchor not found")
    path.write_text(text, encoding="utf-8")


def main() -> None:
    patch_playback()
    patch_mobile()
    patch_leanback()


if __name__ == "__main__":
    main()
