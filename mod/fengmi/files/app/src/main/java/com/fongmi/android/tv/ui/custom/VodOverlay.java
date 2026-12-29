package com.fongmi.android.tv.ui.custom;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;

/**
 * fengmi: 点播控制栏标题区改造（参考鱼壳 view_control_vod 的 title + size 两行）。
 * 第一行：原标题（"剧名 : 集名"），宽度 match_parent + 无限 marquee 滚动；
 * 第二行：当前视频分辨率（player().getSizeText()，如 1920 x 1080），11sp 半透明白。
 */
public final class VodOverlay {

    private static final String TAG = "fengmi.vod.size";

    private VodOverlay() {
    }

    public static void attach(Activity activity, TextView title) {
        if (activity == null || title == null) return;
        final ViewGroup parent;
        try {
            if (!(title.getParent() instanceof ViewGroup)) return;
            parent = (ViewGroup) title.getParent();
        } catch (Throwable t) {
            return;
        }
        if (parent.findViewWithTag(TAG) != null) return;

        float density = activity.getResources().getDisplayMetrics().density;
        int index = parent.indexOfChild(title);
        parent.removeView(title);

        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        title.setMarqueeRepeatLimit(-1);
        title.setSelected(true);

        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_VERTICAL);
        column.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final TextView size = new TextView(activity);
        size.setTag(TAG);
        size.setSingleLine(true);
        size.setEllipsize(TextUtils.TruncateAt.END);
        size.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        size.setTextColor(0xCCFFFFFF);
        size.setVisibility(View.GONE);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Math.round(density * 1);
        column.addView(size, slp);

        ViewGroup.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL);
        if (index >= 0) parent.addView(column, index, lp);
        else parent.addView(column, lp);

        final WeakReference<Activity> ref = new WeakReference<>(activity);
        final String[] last = {""};
        final Handler handler = new Handler(Looper.getMainLooper());
        Runnable task = new Runnable() {
            @Override
            public void run() {
                if (!size.isAttachedToWindow()) return;
                if (!title.isSelected()) title.setSelected(true);
                String text = sizeText(ref.get());
                if (!TextUtils.equals(text, last[0])) {
                    last[0] = text;
                    size.setText(text);
                }
                boolean show = title.getVisibility() == View.VISIBLE && !TextUtils.isEmpty(text);
                int want = show ? View.VISIBLE : View.GONE;
                if (size.getVisibility() != want) size.setVisibility(want);
                handler.postDelayed(this, 500);
            }
        };
        handler.postDelayed(task, 300);
    }

    private static String sizeText(Activity activity) {
        if (activity == null) return "";
        try {
            Object pm = invokeNoArg(activity, "player");
            if (pm == null) return "";
            Object s = invokeNoArg(pm, "getSizeText");
            return s == null ? "" : s.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    private static Object invokeNoArg(Object target, String name) throws Exception {
        Class<?> c = target.getClass();
        Method m = null;
        while (c != null && m == null) {
            try {
                m = c.getDeclaredMethod(name);
            } catch (NoSuchMethodException e) {
                c = c.getSuperclass();
            }
        }
        if (m == null) return null;
        m.setAccessible(true);
        return m.invoke(target);
    }
}
