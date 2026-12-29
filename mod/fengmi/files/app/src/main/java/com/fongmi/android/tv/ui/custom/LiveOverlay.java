package com.fongmi.android.tv.ui.custom;

import android.app.Activity;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.ui.PlayerView;

import com.fongmi.android.tv.R;

/**
 * fengmi: 直播画面覆盖层。
 * 1) 无画面（电台/纯音频频道，videoSize 为 0）时显示默认占位图 R.drawable.artwork；
 * 2) 有画面时在左上角显示分辨率 “宽 × 高”。
 * 覆盖层插在 PlayerView 之后、widget/control 之前，不挡控制按钮。
 */
public final class LiveOverlay {

    private static final String TAG = "fengmi.live.overlay";

    private LiveOverlay() {
    }

    public static void attach(Activity activity, ViewGroup container, PlayerView playerView) {
        if (activity == null || container == null || playerView == null) return;
        if (container.findViewWithTag(TAG) != null) return;

        int pad = Math.round(activity.getResources().getDisplayMetrics().density * 16);

        ImageView artwork = new ImageView(activity);
        artwork.setTag(TAG + ".art");
        artwork.setImageResource(R.drawable.artwork);
        artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artwork.setVisibility(View.GONE);

        TextView res = new TextView(activity);
        res.setTag(TAG + ".res");
        res.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        res.setTextColor(Color.parseColor("#CCFFFFFF"));
        res.setShadowLayer(2f, 0f, 1f, 0xCC000000);
        res.setVisibility(View.GONE);

        FrameLayout.LayoutParams artLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        int playerIndex = container.indexOfChild(playerView);
        int insertAt = playerIndex >= 0 ? playerIndex + 1 : container.getChildCount();
        container.addView(artwork, insertAt, artLp);

        FrameLayout.LayoutParams resLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        resLp.gravity = Gravity.TOP | Gravity.START;
        resLp.leftMargin = pad;
        resLp.topMargin = pad + Math.round(activity.getResources().getDisplayMetrics().density * 36);
        container.addView(res, insertAt + 1, resLp);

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
                    res.setVisibility(hasVideo ? View.VISIBLE : View.GONE);
                }
                if (hasVideo) {
                    String text = w + " × " + h;
                    if (!text.equals(lastText[0])) {
                        lastText[0] = text;
                        res.setText(text);
                    }
                }
                handler.postDelayed(this, 500);
            }
        };
        handler.post(task);
    }
}
