#!/usr/bin/env python3
from pathlib import Path
import re
import sys

root = Path(sys.argv[1])

def edit(path, transform):
    file = root / path
    if not file.exists():
        raise SystemExit(f"[video-size] missing {path}")
    original = file.read_text(encoding="utf-8")
    updated = transform(original)
    if updated != original:
        file.write_text(updated, encoding="utf-8")
        print(f"[video-size] patched {path}")

def add_before(text, marker, addition, label):
    if addition.strip() in text:
        return text
    if marker not in text:
        raise SystemExit(f"[video-size] marker missing: {label}")
    return text.replace(marker, addition + marker, 1)


LAYOUTS = (
    root / "app/src/mobile/res/layout/view_control_vod_action.xml",
    root / "app/src/leanback/res/layout/view_control_vod_action.xml",
)

def patch_layout(path):
    text = path.read_text(encoding="utf-8")
    if 'android:id="@+id/videoSize"' in text:
        return
    marker = 'android:id="@+id/parse"'
    index = text.find(marker)
    if index < 0:
        raise SystemExit(f"[video-size] change2 view missing: {path}")
    end = text.find("/>", index)
    if end < 0:
        raise SystemExit(f"[video-size] change2 view is not self-closing: {path}")
    margin = '            android:layout_marginEnd="8dp"\n' if "leanback" in str(path) else ""
    widget = '''
        <com.google.android.material.textview.MaterialTextView
            android:id="@+id/videoSize"
            style="@style/Control"
''' + margin + '''            android:visibility="gone" />
'''
    text = text[:end + 2] + "\n" + widget + text[end + 2:]
    path.write_text(text, encoding="utf-8")
    print("[video-size] inserted action view:", path)

for layout in LAYOUTS:
    if not layout.is_file():
        raise SystemExit(f"[video-size] missing layout: {layout}")
    patch_layout(layout)

for path in (
    "app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
    "app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
):
    def patch_video_activity(text):
        if "private void refreshVideoSizeAfterStart()" in text:
            return text
        text = add_before(
            text,
            "import com.fongmi.android.tv.setting.PlayerSetting;\n",
            "import com.fongmi.android.tv.player.VideoSizeProbe;\n",
            path + " import",
        )
        if "import com.fongmi.android.tv.setting.Setting;" not in text:
            text = add_before(
                text,
                "import com.fongmi.android.tv.player.VideoSizeProbe;\n",
                "import com.fongmi.android.tv.setting.Setting;\n",
                path + " Setting import",
            )
        start_pattern = re.compile(
            r"(?m)^([ \t]*)startPlayer\(getHistoryKey\(\), result, useParse, "
            r"getSite\(\)\.getTimeout\(\), startPositionMs, metadata\);\n"
        )
        text, count = start_pattern.subn(
            lambda match: match.group(0) + match.group(1) + "refreshVideoSizeAfterStart();\n",
            text,
        )
        if count == 0:
            raise SystemExit(f"[video-size] startPlayer marker missing: {path}")
        method = """    private int videoSizeRequestToken;

    private void refreshVideoSizeAfterStart() {
        int requestToken = ++videoSizeRequestToken;
        if (!Setting.isShowVideoSize()) {
            mBinding.control.action.videoSize.setVisibility(View.GONE);
            return;
        }
        mBinding.control.action.videoSize.setVisibility(View.GONE);
        mBinding.control.action.videoSize.post(() -> {
            if (requestToken != videoSizeRequestToken || isFinishing() || isDestroyed()
                    || !Setting.isShowVideoSize() || service() == null) return;
            com.fongmi.android.tv.player.PlayerManager current = player();
            if (current == null) return;
            VideoSizeProbe.query(this, current.getUrl(), current.getHeaders(), size -> runOnUiThread(() -> {
                if (requestToken != videoSizeRequestToken || isFinishing() || isDestroyed()
                        || !Setting.isShowVideoSize()) return;
                if (size == null) {
                    mBinding.control.action.videoSize.setVisibility(View.GONE);
                } else {
                    mBinding.control.action.videoSize.setText(size);
                    mBinding.control.action.videoSize.setVisibility(View.VISIBLE);
                }
            }));
        });
    }

"""
        class_end = text.rfind("\n}")
        if class_end < 0:
            raise SystemExit(f"[video-size] class end missing: {path}")
        text = text[:class_end] + "\n" + method + text[class_end:]
        return text
    edit(path, patch_video_activity)


def add_after(text, marker, addition, label):
    if addition.strip() in text:
        return text
    if marker not in text:
        raise SystemExit(f"[video-size] marker missing: {label}")
    return text.replace(marker, marker + addition, 1)


def patch_video_size_order(text):
    text = add_after(
        text,
        "        PlayerButtonSetting.applyOrder(mBinding.control.action.actionContainer, buttons);\n",
        "        placeVideoSizeAfterChange();\n",
        "video size action order",
    )
    method = """    private void placeVideoSizeAfterChange() {
        android.view.ViewGroup container = mBinding.control.action.actionContainer;
        View change = mBinding.control.action.parse;
        View videoSize = mBinding.control.action.videoSize;
        if (container == null || change == null || videoSize == null) return;
        if (videoSize.getParent() == container) container.removeView(videoSize);
        int changeIndex = container.indexOfChild(change);
        if (changeIndex >= 0) container.addView(videoSize, changeIndex + 1);
    }

"""
    if "private void placeVideoSizeAfterChange()" not in text:
        class_end = text.rfind("\n}")
        if class_end < 0:
            raise SystemExit("[video-size] class end missing while adding placement method")
        text = text[:class_end] + "\n" + method + text[class_end:]
    return text


for path in (
    "app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
    "app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
):
    edit(path, patch_video_size_order)

print("[video-size] all source hooks applied")
