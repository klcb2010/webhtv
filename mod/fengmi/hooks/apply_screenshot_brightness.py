#!/usr/bin/env python3
"""Fengmi: 个性设置里的「MPV截图亮度值」「MPV截图对比度」（+5..+55 递增），应用到保存的截图上。"""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.screenshot-brightness"

HELPER = ROOT / "app/src/main/java/com/fongmi/android/tv/utils/ScreenshotBrightness.java"
SCREENSHOT = ROOT / "app/src/main/java/com/fongmi/android/tv/utils/PlaybackScreenshot.java"
ACTIVITY = ROOT / "app/src/main/java/com/fongmi/android/tv/ui/activity/PersonalSettingActivity.java"
LAYOUTS = [
    ROOT / "app/src/mobile/res/layout/activity_personal_setting.xml",
    ROOT / "app/src/leanback/res/layout/activity_personal_setting.xml",
]

HELPER_SOURCE = r'''package com.fongmi.android.tv.utils;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;

import com.github.catvod.utils.Prefers;

/** MPV 截图亮度 / 对比度调节：+5..+55 递增，亮度默认 +55、对比度默认 +30。 */
// fengmi.screenshot-brightness v2
public final class ScreenshotBrightness {
    private static final int[] LEVELS = {5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55};
    private static final int DEFAULT_BRIGHTNESS = 55;
    private static final int DEFAULT_CONTRAST = 30;

    private ScreenshotBrightness() {}

    public static int getBrightness() {
        int value = Prefers.getInt("mpv_screenshot_brightness", DEFAULT_BRIGHTNESS);
        for (int level : LEVELS) if (level == value) return value;
        return DEFAULT_BRIGHTNESS;
    }

    public static void cycleBrightness() {
        Prefers.put("mpv_screenshot_brightness", next(getBrightness()));
    }

    public static String labelBrightness() {
        return "+" + getBrightness();
    }

    public static int getContrast() {
        int value = Prefers.getInt("mpv_screenshot_contrast", DEFAULT_CONTRAST);
        for (int level : LEVELS) if (level == value) return value;
        return DEFAULT_CONTRAST;
    }

    public static void cycleContrast() {
        Prefers.put("mpv_screenshot_contrast", next(getContrast()));
    }

    public static String labelContrast() {
        return "+" + getContrast();
    }

    private static int next(int current) {
        int index = 0;
        for (int i = 0; i < LEVELS.length; i++) if (LEVELS[i] == current) { index = i; break; }
        return LEVELS[(index + 1) % LEVELS.length];
    }

    /** 亮度：各通道 + brightness；对比度：(v-128)*c+128（c = 1 + contrast/100）。 */
    public static Bitmap apply(Bitmap source) {
        if (source == null || source.isRecycled()) return source;
        int brightness = getBrightness();
        int contrast = getContrast();
        Bitmap output = null;
        try {
            float c = 1f + contrast / 100f;
            float t = brightness + (1f - c) * 128f;
            output = Bitmap.createBitmap(source.getWidth(), source.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(output);
            Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
            ColorMatrix matrix = new ColorMatrix(new float[] {
                    c, 0, 0, 0, t,
                    0, c, 0, 0, t,
                    0, 0, c, 0, t,
                    0, 0, 0, 1, 0
            });
            paint.setColorFilter(new ColorMatrixColorFilter(matrix));
            canvas.drawBitmap(source, 0, 0, paint);
            return output;
        } catch (Throwable ignored) {
            if (output != null && !output.isRecycled()) output.recycle();
            return source;
        }
    }
}
'''


def row(row_id: str, label: str, text_id: str, tv: bool) -> str:
    bg = "@drawable/selector_item" if tv else "@drawable/shape_item"
    size = "18sp" if tv else "16sp"
    focus = '            android:focusable="true"\n            android:focusableInTouchMode="true"\n' if tv else '            android:focusable="true"\n'
    return f'''        <androidx.appcompat.widget.LinearLayoutCompat
            android:id="@+id/{row_id}"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="16dp"
            android:background="{bg}"
{focus}            android:orientation="horizontal"
            android:padding="8dp">

            <com.google.android.material.textview.MaterialTextView
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1"
                android:text="{label}"
                android:textColor="@color/white"
                android:textSize="{size}" />

            <com.google.android.material.textview.MaterialTextView
                android:id="@+id/{text_id}"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:gravity="end"
                android:textColor="@color/white"
                android:textSize="{size}" />
        </androidx.appcompat.widget.LinearLayoutCompat>

'''


def patch_layout(path: Path) -> None:
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        updated = text.replace('android:text="MPV截图亮度"', 'android:text="MPV截图亮度值"')
        if updated != text:
            path.write_text(updated, encoding="utf-8")
        return
    tv = "leanback" in str(path)
    block = row("mpvScreenshotBrightness", "MPV截图亮度值", "mpvScreenshotBrightnessText", tv)
    block += row("mpvScreenshotContrast", "MPV截图对比度", "mpvScreenshotContrastText", tv)
    close = "    </androidx.appcompat.widget.LinearLayoutCompat>\n\n</androidx.core.widget.NestedScrollView>"
    if text.count(close) != 1:
        raise SystemExit(f"[fengmi] screenshot brightness layout anchor mismatch: {path}")
    text = text.replace(close, block + "    </androidx.appcompat.widget.LinearLayoutCompat>\n\n</androidx.core.widget.NestedScrollView>", 1)
    text = text.replace('android:text="个性设置"', 'android:text="个性设置" ' + f'android:tag="{MARK}"', 1)
    path.write_text(text, encoding="utf-8")


def patch_activity() -> None:
    text = ACTIVITY.read_text(encoding="utf-8")
    if MARK in text:
        return
    anchor = "        binding.managePage.setOnClickListener(v -> ManagePageDialog.show(this));"
    if text.count(anchor) != 1:
        raise SystemExit("[fengmi] screenshot brightness activity anchor mismatch")
    addition = f'''
        binding.mpvScreenshotBrightness.setOnClickListener(v -> {{
            com.fongmi.android.tv.utils.ScreenshotBrightness.cycleBrightness();
            binding.mpvScreenshotBrightnessText.setText(com.fongmi.android.tv.utils.ScreenshotBrightness.labelBrightness());
        }});
        binding.mpvScreenshotContrast.setOnClickListener(v -> {{
            com.fongmi.android.tv.utils.ScreenshotBrightness.cycleContrast();
            binding.mpvScreenshotContrastText.setText(com.fongmi.android.tv.utils.ScreenshotBrightness.labelContrast());
        }}); // {MARK}
'''
    text = text.replace(anchor, anchor + "\n" + addition, 1)
    refresh_anchor = '        binding.cspWarmupText.setText(getCspWarmupText());'
    if text.count(refresh_anchor) != 1:
        raise SystemExit("[fengmi] screenshot brightness refresh anchor mismatch")
    text = text.replace(refresh_anchor, refresh_anchor + '''
        binding.mpvScreenshotBrightnessText.setText(com.fongmi.android.tv.utils.ScreenshotBrightness.labelBrightness());
        binding.mpvScreenshotContrastText.setText(com.fongmi.android.tv.utils.ScreenshotBrightness.labelContrast());''', 1)
    ACTIVITY.write_text(text, encoding="utf-8")


def patch_screenshot() -> None:
    text = SCREENSHOT.read_text(encoding="utf-8")
    if MARK in text:
        return
    anchor = '''            boolean saved = false;
            try { saved = savePng(activity, bitmap) != null; }
            catch (Throwable ignored) {}
            finally { try { bitmap.recycle(); } catch (Throwable ignored) {} }
'''
    if text.count(anchor) != 1:
        raise SystemExit("[fengmi] screenshot save anchor mismatch")
    replacement = '''            boolean saved = false;
            Bitmap adjusted = bitmap;
            try {
                adjusted = ScreenshotBrightness.apply(bitmap);
                saved = savePng(activity, adjusted) != null;
            } catch (Throwable ignored) {}
            finally {
                try {
                    if (adjusted != bitmap && adjusted != null) adjusted.recycle();
                    if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
                } catch (Throwable ignored) {}
            }
'''
    text = text.replace(anchor, replacement, 1)
    text = text.replace("    private static void saveAsync(Activity activity, Bitmap bitmap, Callback callback, Handler main) {",
                        "    private static void saveAsync(Activity activity, Bitmap bitmap, Callback callback, Handler main) { // " + MARK, 1)
    SCREENSHOT.write_text(text, encoding="utf-8")


def main() -> None:
    HELPER.parent.mkdir(parents=True, exist_ok=True)
    if not HELPER.exists() or "mpv_screenshot_contrast" not in HELPER.read_text(encoding="utf-8") or "fengmi.screenshot-brightness v2" not in HELPER.read_text(encoding="utf-8"):
        HELPER.write_text(HELPER_SOURCE, encoding="utf-8")
    for path in LAYOUTS:
        if not path.is_file():
            raise SystemExit(f"[fengmi] missing personal settings layout: {path}")
        patch_layout(path)
    patch_activity()
    patch_screenshot()
    print("[fengmi] screenshot brightness settings and EXO/MPV processing applied")


if __name__ == "__main__":
    main()
