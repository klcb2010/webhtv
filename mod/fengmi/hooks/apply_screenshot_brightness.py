#!/usr/bin/env python3
"""Fengmi queue 4.4: persist per-engine screenshot brightness and apply it to saved frames."""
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

/** Per-engine screenshot brightness adjustment; 0 disables processing. */
public final class ScreenshotBrightness {
    private static final int[] LEVELS = {0, 5, 10, 15, 20, 25, 35};
    private ScreenshotBrightness() {}

    public static int get(boolean mpv) {
        int value = Prefers.getInt(mpv ? "mpv_screenshot_brightness" : "exo_screenshot_brightness", 15);
        for (int level : LEVELS) if (level == value) return value;
        return 15;
    }

    public static void cycle(boolean mpv) {
        int current = get(mpv);
        int index = 0;
        for (int i = 0; i < LEVELS.length; i++) if (LEVELS[i] == current) { index = i; break; }
        Prefers.put(mpv ? "mpv_screenshot_brightness" : "exo_screenshot_brightness",
                LEVELS[(index + 1) % LEVELS.length]);
    }

    public static String label(boolean mpv) {
        int value = get(mpv);
        return value == 0 ? "关" : "+" + value;
    }

    public static Bitmap apply(Bitmap source, boolean mpv) {
        if (source == null || source.isRecycled()) return source;
        int boost = get(mpv);
        if (boost <= 0) return source;
        Bitmap output = null;
        try {
            output = Bitmap.createBitmap(source.getWidth(), source.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(output);
            Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
            ColorMatrix matrix = new ColorMatrix(new float[] {
                    1, 0, 0, 0, boost,
                    0, 1, 0, 0, boost,
                    0, 0, 1, 0, boost,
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
        return
    tv = "leanback" in str(path)
    block = row("exoScreenshotBrightness", "EXO截图亮度", "exoScreenshotBrightnessText", tv)
    block += row("mpvScreenshotBrightness", "MPV截图亮度", "mpvScreenshotBrightnessText", tv)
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
        binding.exoScreenshotBrightness.setOnClickListener(v -> {{
            com.fongmi.android.tv.utils.ScreenshotBrightness.cycle(false);
            binding.exoScreenshotBrightnessText.setText(com.fongmi.android.tv.utils.ScreenshotBrightness.label(false));
        }});
        binding.mpvScreenshotBrightness.setOnClickListener(v -> {{
            com.fongmi.android.tv.utils.ScreenshotBrightness.cycle(true);
            binding.mpvScreenshotBrightnessText.setText(com.fongmi.android.tv.utils.ScreenshotBrightness.label(true));
        }}); // {MARK}
'''
    text = text.replace(anchor, anchor + "\n" + addition, 1)
    refresh_anchor = '        binding.cspWarmupText.setText(getCspWarmupText());'
    if text.count(refresh_anchor) != 1:
        raise SystemExit("[fengmi] screenshot brightness refresh anchor mismatch")
    text = text.replace(refresh_anchor, refresh_anchor + '''
        binding.exoScreenshotBrightnessText.setText(com.fongmi.android.tv.utils.ScreenshotBrightness.label(false));
        binding.mpvScreenshotBrightnessText.setText(com.fongmi.android.tv.utils.ScreenshotBrightness.label(true));''', 1)
    ACTIVITY.write_text(text, encoding="utf-8")

def patch_screenshot() -> None:
    text = SCREENSHOT.read_text(encoding="utf-8")
    if MARK in text:
        return
    anchor = '''            boolean saved = false;
            try {
                saved = savePng(activity, bitmap) != null;
'''
    if text.count(anchor) != 1:
        raise SystemExit("[fengmi] screenshot save anchor mismatch")
    replacement = '''            boolean saved = false;
            Bitmap adjusted = bitmap;
            try {
                boolean mpv = false;
                try {
                    mpv = com.fongmi.android.tv.setting.PlayerSetting.getPlayer()
                            == com.fongmi.android.tv.setting.PlayerSetting.MPV;
                } catch (Throwable ignored) {}
                adjusted = ScreenshotBrightness.apply(bitmap, mpv);
                saved = savePng(activity, adjusted) != null;
'''
    text = text.replace(anchor, replacement, 1)
    old = '''                try {
                    bitmap.recycle();
                } catch (Throwable ignored) {
                }
'''
    new = '''                try {
                    if (adjusted != bitmap && adjusted != null) adjusted.recycle();
                    if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
                } catch (Throwable ignored) {
                }
'''
    if text.count(old) != 1:
        raise SystemExit("[fengmi] screenshot recycle anchor mismatch")
    text = text.replace(old, new, 1)
    text = text.replace("    private static void saveAsync(Activity activity, Bitmap bitmap, Callback callback, Handler main) {",
                        "    private static void saveAsync(Activity activity, Bitmap bitmap, Callback callback, Handler main) { // " + MARK, 1)
    SCREENSHOT.write_text(text, encoding="utf-8")

def main() -> None:
    HELPER.parent.mkdir(parents=True, exist_ok=True)
    if not HELPER.exists():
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
