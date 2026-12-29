package com.fongmi.android.tv.ui.custom;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

/**
 * fengmi: 点播控制栏标题区改造（参考鱼壳 view_control_vod 的 title + size 两行）。
 * 第一行 title ：原标题（中文剧名）与 subtitle（自带英文名/文件名）合成一行，match_parent + 无限 marquee 滚动；
 * 第二行 subtitle：改为显示当前视频分辨率（PlayerManager.getSizeText()，如 "1920 x 1080"）。
 */
public final class VodOverlay {

    private static final WeakHashMap<View, Boolean> BOUND = new WeakHashMap<>();

    private VodOverlay() {
    }

    private static final class State {
        String cn = "";
        String english = "";
        String lastTitle = "";
        String lastSize = "";
    }

    public static void attach(Activity activity, View heading, TextView title, TextView subtitle) {
        if (activity == null || title == null || subtitle == null) return;
        View key = heading != null ? heading : title;
        if (BOUND.containsKey(key)) return;
        BOUND.put(key, Boolean.TRUE);

        ViewGroup.LayoutParams tlp = title.getLayoutParams();
        if (tlp != null) {
            tlp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            title.setLayoutParams(tlp);
        }
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        title.setMarqueeRepeatLimit(-1);
        title.setSelected(true);

        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);

        final State st = new State();
        final WeakReference<Activity> ref = new WeakReference<>(activity);
        final Handler handler = new Handler(Looper.getMainLooper());
        Runnable task = new Runnable() {
            @Override
            public void run() {
                if (!title.isAttachedToWindow()) return;
                String curTitle = title.getText() == null ? "" : title.getText().toString();
                if (!curTitle.equals(st.lastTitle)) st.cn = curTitle;
                String curSub = subtitle.getText() == null ? "" : subtitle.getText().toString();
                if (!curSub.equals(st.lastSize)) st.english = curSub;

                String combined = st.cn;
                if (!TextUtils.isEmpty(st.english) && !combined.contains(st.english)) {
                    combined = combined + "：" + st.english;
                }
                if (!combined.equals(st.lastTitle)) {
                    st.lastTitle = combined;
                    title.setText(combined);
                    title.setSelected(true);
                }

                String size = sizeText(ref.get());
                if (!size.equals(st.lastSize)) {
                    st.lastSize = size;
                    subtitle.setText(size);
                }
                int want = TextUtils.isEmpty(size) ? View.GONE : View.VISIBLE;
                if (subtitle.getVisibility() != want) subtitle.setVisibility(want);
                handler.postDelayed(this, 400);
            }
        };
        handler.postDelayed(task, 400);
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
