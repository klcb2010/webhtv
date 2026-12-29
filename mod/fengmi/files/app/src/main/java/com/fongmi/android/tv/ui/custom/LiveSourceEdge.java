package com.fongmi.android.tv.ui.custom;

import android.app.Activity;
import android.graphics.Color;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;

/**
 * fengmi: 直播播放页左侧边缘点击 → 弹出直播源列表（多直播源切换）。
 * 不改布局：运行时在根容器（video 之后、recycler 之前）加一条左侧透明热区，
 * 上下各留出顶部返回栏与底部操作条的宽度，避免挡住控制按钮。
 */
public final class LiveSourceEdge {

    private static final String TAG = "fengmi.live.edge";

    private LiveSourceEdge() {
    }

    public static void attach(Activity activity, View anchor, Runnable action) {
        if (activity == null || anchor == null || action == null) return;
        ViewParent parent = anchor.getParent();
        if (!(parent instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) parent;
        if (root.findViewWithTag(TAG) != null) return;

        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        int width = Math.max(dp(dm, 72), Math.min(dp(dm, 160), dm.widthPixels / 6));
        int top = dp(dm, 56);
        int bottom = dp(dm, 130);

        View edge = new View(activity);
        edge.setTag(TAG);
        edge.setBackgroundColor(Color.TRANSPARENT);
        edge.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                try {
                    action.run();
                } catch (Throwable ignored) {
                }
            }
            return true;
        });

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(width, FrameLayout.LayoutParams.MATCH_PARENT);
        lp.gravity = Gravity.START;
        lp.topMargin = top;
        lp.bottomMargin = bottom;
        int index = root.indexOfChild(anchor);
        root.addView(edge, index >= 0 ? index + 1 : root.getChildCount(), lp);
    }

    private static int dp(DisplayMetrics dm, int value) {
        return Math.round(dm.density * value);
    }
}
