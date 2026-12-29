package com.fongmi.android.tv.ui.custom;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.ui.PlayerView;

import com.fongmi.android.tv.R;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

/**
 * fengmi: 点播播放页顶部标题区改造（参考鱼壳）。
 * 第一行 title ：中文剧名 + 自带英文名合成一行，match_parent + 无限 marquee 滚动；
 * 第二行 subtitle：改为显示当前视频分辨率（如 "3840 x 1740"），来源优先级：
 *   1) PlaybackActivity.onVideoSizeChanged(VideoSize) 回调 → onVideoSize()
 *   2) PlayerView.getPlayer().getVideoSize()
 *   3) 反射 PlayerManager.getSizeText()
 */
public final class VodOverlay {

    private static final WeakHashMap<View, Boolean> BOUND = new WeakHashMap<>();
    private static volatile int LAST_W = 0;
    private static volatile int LAST_H = 0;
    private static volatile boolean HOOKED = false;

    private VodOverlay() {
    }

    private static final class State {
        String cn = "";
        String english = "";
        String lastTitle = "";
        String lastSize = "";
    }

    /** 来自 PlaybackActivity.onVideoSizeChanged(VideoSize) 的 hook */
    public static void onVideoSize(VideoSize size) {
        if (size == null) return;
        HOOKED = true;
        if (size.width > 0 && size.height > 0) {
            LAST_W = size.width;
            LAST_H = size.height;
        }
    }

    /** 来自 renderPlaybackMetadata(MediaMetadata) 的 hook：中文标题 + 英文名合成一行 */
    public static void onMetadata(TextView title, TextView subtitle, String cn, String en) {
        if (title == null) return;
        String t = cn == null ? "" : cn;
        String e = en == null ? "" : en;
        if (!TextUtils.isEmpty(e) && !t.contains(e)) t = t + "：" + e;
        title.setText(t);
        title.setSelected(true);
    }

    public static void attach(Activity activity, TextView title, TextView subtitle) {
        if (activity == null || title == null || subtitle == null) return;
        if (BOUND.containsKey(title)) return;
        BOUND.put(title, Boolean.TRUE);

        ViewGroup.LayoutParams tlp = title.getLayoutParams();
        if (tlp != null) {
            tlp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            title.setLayoutParams(tlp);
        }
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        title.setMarqueeRepeatLimit(-1);
        title.setSelected(true);

        final State st = new State();
        final WeakReference<Activity> ref = new WeakReference<>(activity);
        final Handler handler = new Handler(Looper.getMainLooper());
        Runnable task = new Runnable() {
            @Override
            public void run() {
                Activity act = ref.get();
                if (act == null || act.isFinishing() || act.isDestroyed()) return;
                if (!title.isAttachedToWindow()) {
                    handler.postDelayed(this, 400);
                    return;
                }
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

                String size = sizeText(act);
                String show = size;
                if (TextUtils.isEmpty(show)) {
                    show = "分辨率读取中 w=" + LAST_W + " h=" + LAST_H + " hook=" + (HOOKED ? 1 : 0);
                }
                if (!show.equals(st.lastSize)) {
                    st.lastSize = show;
                    subtitle.setText(show);
                }
                int want = View.VISIBLE;
                if (subtitle.getVisibility() != want) subtitle.setVisibility(want);
                handler.postDelayed(this, 400);
            }
        };
        handler.postDelayed(task, 300);
    }

    private static String sizeText(Activity activity) {
        int w = LAST_W, h = LAST_H;
        if (w <= 0 || h <= 0) {
            try {
                View pv = activity.findViewById(R.id.player);
                if (pv instanceof PlayerView) {
                    Player p = ((PlayerView) pv).getPlayer();
                    if (p != null) {
                        VideoSize vs = p.getVideoSize();
                        if (vs != null && vs.width > 0 && vs.height > 0) {
                            w = vs.width;
                            h = vs.height;
                        }
                    }
                }
            } catch (Throwable ignore) {
            }
        }
        if (w <= 0 || h <= 0) {
            try {
                Object pm = invokeNoArg(activity, "player");
                if (pm != null) {
                    Object s = invokeNoArg(pm, "getSizeText");
                    if (s != null && s.toString().length() > 0) return s.toString();
                }
            } catch (Throwable ignore) {
            }
        }
        return (w > 0 && h > 0) ? (w + " x " + h) : "";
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
