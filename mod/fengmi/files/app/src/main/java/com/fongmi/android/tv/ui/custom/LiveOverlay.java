package com.fongmi.android.tv.ui.custom;

import android.app.Activity;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.ui.PlayerView;

import com.fongmi.android.tv.R;

/**
 * fengmi: 直播画面覆盖层。
 * 1) 无画面（电台/纯音频频道，videoSize 为 0）时显示默认占位图 R.drawable.artwork（盖在 PlayerView 之上、widget/control 之下）；
 * 2) 有画面时把分辨率 “宽 × 高” 追加到控制栏标题栏（mBinding.control.heading，标题/节目下方），随控制栏显示，不另外压字。
 */
public final class LiveOverlay {

    private static final String TAG = "fengmi.live.overlay";

    private LiveOverlay() {
    }

    public static void attach(Activity activity, ViewGroup container, PlayerView playerView, ViewGroup heading) {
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
        if (heading != null) {
            TextView tv = new TextView(activity);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tv.setTextColor(Color.parseColor("#CCFFFFFF"));
            tv.setSingleLine(true);
            tv.setVisibility(View.GONE);
            if (heading instanceof LinearLayout) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = Math.round(activity.getResources().getDisplayMetrics().density * 2);
                heading.addView(tv, lp);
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
                if (hasVideo != lastHasVideo[0]) {
                    lastHasVideo[0] = hasVideo;
                    artwork.setVisibility(hasVideo ? View.GONE : View.VISIBLE);
                    if (resView != null) resView.setVisibility(hasVideo ? View.VISIBLE : View.GONE);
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
}
