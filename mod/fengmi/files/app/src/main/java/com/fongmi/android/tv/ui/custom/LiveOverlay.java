package com.fongmi.android.tv.ui.custom;

import android.app.Activity;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.widget.LinearLayoutCompat;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.ui.PlayerView;

import com.fongmi.android.tv.R;

/**
 * fengmi: 直播画面覆盖层。
 * 1) 仅电台类频道（频道名含 广播/电台/FM）且无画面（videoSize 为 0）时显示默认占位图 R.drawable.artwork
 *    （盖在 PlayerView 之上、widget/control 之下）；普通直播/WebView 直播（无 videoSize 但画面在别处渲染）绝不盖图；
 * 2) 有画面时把分辨率 “宽 × 高” 显示在控制栏频道名右侧：把标题栏 heading 改成横向，并把节目时间 subtitle 常驻隐藏。
 */
public final class LiveOverlay {

    private static final String TAG = "fengmi.live.overlay";

    private LiveOverlay() {
    }

    public static void attach(Activity activity, ViewGroup container, PlayerView playerView, ViewGroup heading, View subtitle, TextView titleView) {
        if (activity == null || container == null || playerView == null) return;
        if (container.findViewWithTag(TAG) != null) return;

        ImageView artwork = new ImageView(activity);
        artwork.setTag(TAG + ".art");
        artwork.setImageResource(R.drawable.artwork);
        artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artwork.setVisibility(View.GONE);

        FrameLayout.LayoutParams artLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        int playerIndex = container.indexOfChild(playerView);
        int insertAt = playerIndex >= 0 ? playerIndex + 1 : container.getChildCount();
        container.addView(artwork, insertAt, artLp);

        TextView res = null;
        if (subtitle != null) subtitle.setVisibility(View.GONE);
        if (heading != null) {
            int gap = Math.round(activity.getResources().getDisplayMetrics().density * 10);
            TextView tv = new TextView(activity);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tv.setTextColor(Color.parseColor("#CCFFFFFF"));
            tv.setSingleLine(true);
            tv.setVisibility(View.GONE);
            if (heading instanceof LinearLayout) {
                LinearLayout ll = (LinearLayout) heading;
                ll.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.leftMargin = gap;
                lp.gravity = Gravity.CENTER_VERTICAL;
                ll.addView(tv, lp);
            } else if (heading instanceof LinearLayoutCompat) {
                LinearLayoutCompat ll = (LinearLayoutCompat) heading;
                ll.setOrientation(LinearLayoutCompat.HORIZONTAL);
                LinearLayoutCompat.LayoutParams lp = new LinearLayoutCompat.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMarginStart(gap);
                lp.gravity = Gravity.CENTER_VERTICAL;
                ll.addView(tv, lp);
            } else {
                heading.addView(tv, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            res = tv;
        }
        final TextView resView = res;

        Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] lastHasVideo = {false};
        final String[] lastText = {""};
        Runnable task = new Runnable() {
            @Override
            public void run() {
                if (!artwork.isAttachedToWindow()) return;
                if (subtitle != null && subtitle.getVisibility() != View.GONE) subtitle.setVisibility(View.GONE);
                boolean hasVideo = false;
                int w = 0, h = 0;
                try {
                    Player p = playerView.getPlayer();
                    if (p != null) {
                        VideoSize size = p.getVideoSize();
                        w = size.width;
                        h = size.height;
                        hasVideo = w > 0 && h > 0;
                    }
                } catch (Throwable ignored) {
                }
                if (!hasVideo) {
                    // WebView 直播：画面由 WebView 渲染，分辨率取 PlaybackActivity.getWebVideoWidth/Height
                    int ww = callInt(activity, "getWebVideoWidth");
                    int hh = callInt(activity, "getWebVideoHeight");
                    if (ww > 0 && hh > 0) {
                        w = ww;
                        h = hh;
                        hasVideo = true;
                    }
                }
                boolean radio = false;
                if (titleView != null) {
                    CharSequence cs = titleView.getText();
                    String name = cs == null ? "" : cs.toString();
                    radio = name.contains("广播") || name.contains("电台") || name.contains("FM");
                }
                boolean showArt = !hasVideo && radio;
                if (showArt != lastHasVideo[0]) {
                    lastHasVideo[0] = showArt;
                    artwork.setVisibility(showArt ? View.VISIBLE : View.GONE);
                    if (resView != null) resView.setVisibility(hasVideo ? View.VISIBLE : View.GONE);
                } else if (resView != null && hasVideo != (resView.getVisibility() == View.VISIBLE)) {
                    resView.setVisibility(hasVideo ? View.VISIBLE : View.GONE);
                }
                if (hasVideo && resView != null) {
                    String text = w + " × " + h;
                    if (!text.equals(lastText[0])) {
                        lastText[0] = text;
                        resView.setText(text);
                    }
                }
                handler.postDelayed(this, 500);
            }
        };
        handler.post(task);
    }

    private static int callInt(Object target, String name) {
        Class<?> c = target == null ? null : target.getClass();
        while (c != null) {
            try {
                java.lang.reflect.Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                Object v = m.invoke(target);
                return v instanceof Integer ? (Integer) v : 0;
            } catch (Throwable ignored) {
                c = c.getSuperclass();
            }
        }
        return 0;
    }
}
