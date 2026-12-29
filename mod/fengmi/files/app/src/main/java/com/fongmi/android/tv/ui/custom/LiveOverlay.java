package com.fongmi.android.tv.ui.custom;

import android.app.Activity;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.widget.LinearLayoutCompat;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.ui.PlayerView;

import com.fongmi.android.tv.R;

import java.util.regex.Pattern;

/**
 * fengmi: 直播画面覆盖层。
 * 1) 仅电台类频道（频道名含 广播/电台/FM）且无画面（videoSize 为 0）时显示默认占位图 R.drawable.artwork；
 * 2) 有画面时控制栏标题行变成：频道名  1920 × 1080  节目名（heading 改横向，节目名取自 subtitle 去掉时间前缀）；
 * 3) 整个控制栏顶行（control.top）整体上移一点，避免压住画面自带的台标。
 */
public final class LiveOverlay {

    private static final String TAG = "fengmi.live.overlay";
    private static final Pattern TIME_PREFIX = Pattern.compile("^\\s*\\d{1,2}[:：]\\d{2}(\\s*[~～\\-—至]\\s*\\d{1,2}[:：]\\d{2})?\\s*");

    private LiveOverlay() {
    }

    public static void attach(Activity activity, ViewGroup container, PlayerView playerView,
                              ViewGroup heading, TextView subtitle, TextView titleView, View topRow) {
        if (activity == null || container == null || playerView == null) return;
        if (container.findViewWithTag(TAG) != null) return;

        float density = activity.getResources().getDisplayMetrics().density;
        int gap = Math.round(density * 10);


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
        TextView program = null;
        if (subtitle != null) subtitle.setVisibility(View.GONE);
        if (heading != null) {
            heading.setTranslationY(-Math.round(density * 10));
            res = newResView(activity);
            program = newResView(activity);
            program.setEllipsize(TextUtils.TruncateAt.END);
            if (heading instanceof LinearLayout) {
                LinearLayout ll = (LinearLayout) heading;
                ll.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.leftMargin = gap;
                lp.gravity = Gravity.CENTER_VERTICAL;
                ll.addView(res, lp);
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                plp.leftMargin = gap;
                plp.gravity = Gravity.CENTER_VERTICAL;
                ll.addView(program, plp);
            } else if (heading instanceof LinearLayoutCompat) {
                LinearLayoutCompat ll = (LinearLayoutCompat) heading;
                ll.setOrientation(LinearLayoutCompat.HORIZONTAL);
                LinearLayoutCompat.LayoutParams lp = new LinearLayoutCompat.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMarginStart(gap);
                lp.gravity = Gravity.CENTER_VERTICAL;
                ll.addView(res, lp);
                LinearLayoutCompat.LayoutParams plp = new LinearLayoutCompat.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                plp.setMarginStart(gap);
                plp.gravity = Gravity.CENTER_VERTICAL;
                ll.addView(program, plp);
            } else {
                heading.addView(res, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                heading.addView(program, new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }
        final TextView resView = res;
        final TextView programView = program;

        Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] lastArt = {false};
        final String[] lastText = {""};
        final String[] lastProgram = {""};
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
                if (showArt != lastArt[0]) {
                    lastArt[0] = showArt;
                    artwork.setVisibility(showArt ? View.VISIBLE : View.GONE);
                }
                if (resView != null) {
                    resView.setVisibility(hasVideo ? View.VISIBLE : View.GONE);
                    if (hasVideo) {
                        String text = w + " × " + h;
                        if (!text.equals(lastText[0])) {
                            lastText[0] = text;
                            resView.setText(text);
                        }
                    }
                }
                if (programView != null) {
                    String epg = "";
                    if (subtitle != null) {
                        CharSequence cs = subtitle.getText();
                        epg = cs == null ? "" : cs.toString();
                    }
                    epg = TIME_PREFIX.matcher(epg).replaceFirst("").trim();
                    if (hasVideo && !epg.isEmpty()) {
                        programView.setVisibility(View.VISIBLE);
                        if (!epg.equals(lastProgram[0])) {
                            lastProgram[0] = epg;
                            programView.setText(epg);
                        }
                    } else {
                        programView.setVisibility(View.GONE);
                    }
                }
                handler.postDelayed(this, 500);
            }
        };
        handler.post(task);
    }

    private static TextView newResView(Activity activity) {
        TextView tv = new TextView(activity);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTextColor(Color.parseColor("#CCFFFFFF"));
        tv.setSingleLine(true);
        tv.setVisibility(View.GONE);
        return tv;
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
