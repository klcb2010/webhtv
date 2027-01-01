package com.fongmi.android.tv.ui.custom;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.Nullable;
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
 * 第二行 subtitle：只显示当前视频分辨率（不再重复英文标题）。
 */
public final class VodOverlay {

    private static final WeakHashMap<View, Boolean> BOUND = new WeakHashMap<>();
    private static volatile int LAST_W = 0;
    private static volatile int LAST_H = 0;
    private static volatile boolean HOOKED = false;
    private static volatile String sCn = "";
    private static volatile String sEn = "";

    private VodOverlay() {
    }

    private static final class State {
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

    /** 来自 renderPlaybackMetadata(MediaMetadata) 的 hook：中文标题 + 英文名合成一行。 */
    public static void onMetadata(TextView title, TextView subtitle, String cn, String en) {
        sCn = cn == null ? "" : cn;
        sEn = en == null ? "" : en;
        String combined = combined();
        if (title != null) {
            title.setText(combined);
            title.setSelected(true);
        }
        // 第一行已经滚动了完整标题，第二行只留给分辨率，避免标题重复出现两次。
        if (subtitle != null) {
            subtitle.setText("");
            subtitle.setVisibility(View.GONE);
        }
    }

    private static String combined() {
        String t = sCn == null ? "" : sCn;
        String e = sEn == null ? "" : sEn;
        if (!TextUtils.isEmpty(e) && !t.contains(e)) t = t + "：" + e;
        return t;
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
                String combined = combined();
                if (!combined.isEmpty() && !combined.equals(st.lastTitle)) {
                    st.lastTitle = combined;
                    title.setText(combined);
                    title.setSelected(true);
                }

                String size = sizeText(act);
                String curSub = subtitle.getText() == null ? "" : subtitle.getText().toString();
                if (!size.equals(st.lastSize) || !size.equals(curSub)) {
                    st.lastSize = size;
                    subtitle.setText(size);
                }
                int want = TextUtils.isEmpty(size) ? View.GONE : View.VISIBLE;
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
