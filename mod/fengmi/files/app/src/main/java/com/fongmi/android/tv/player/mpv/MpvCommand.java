package com.fongmi.android.tv.player.mpv;

import androidx.annotation.Nullable;

import com.fongmi.android.tv.App;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * fengmi: 直接给 mpv 核心下发命令的小桥。
 * 5.8.9 的 mpv 运行时暴露 is.xyz.mpv.MPVLib.command(String[])，MpvPlayer 另持有
 * 私有 MpvClient（command(String[]) 走命令队列）；两条通道依次尝试。
 */
public final class MpvCommand {

    private static final String[] LIB_CLASSES = {
            "is.xyz.mpv.MPVLib", "dev.jdtech.mpv.MPVLib", "androidx.media3.mpvplayer.MPVLib"
    };
    private static long lastReloadAt;

    private MpvCommand() {}

    /** 通过 MPVLib 静态入口发命令；成功（返回 >= 0 或无法判定）返回 true。 */
    public static boolean send(String... cmd) {
        for (String name : LIB_CLASSES) {
            try {
                Class<?> cl = Class.forName(name);
                Method m = cl.getMethod("command", String[].class);
                Object result = m.invoke(null, (Object) cmd);
                if (result instanceof Integer) return ((Integer) result) >= 0;
                return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    /** 通过 MpvPlayer 持有的 MpvClient 发命令。 */
    public static boolean send(@Nullable Object mpvPlayer, String... cmd) {
        if (mpvPlayer == null) return false;
        try {
            Object client = findClient(mpvPlayer);
            if (client == null) client = mpvPlayer;
            for (Method m : client.getClass().getMethods()) {
                if (!"command".equals(m.getName())) continue;
                Class<?>[] pts = m.getParameterTypes();
                if (pts.length == 1 && pts[0] == String[].class) {
                    Object r = m.invoke(client, (Object) cmd);
                    if (r instanceof Boolean) return (Boolean) r;
                    if (r instanceof Integer) return ((Integer) r) >= 0;
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static boolean sendAny(@Nullable Object mpvPlayer, String... cmd) {
        return send(cmd) || send(mpvPlayer, cmd);
    }

    /**
     * mpv 改 sub-font / sub-fonts-dir 后不会重载当前字幕轨，必须 sub-reload 才生效。
     * 延迟一点等 setSubtitleOptions 的属性写入完成；1.2 秒内去重，避免 onTracksChanged 抖动。
     */
    public static void reloadSubtitles(@Nullable Object mpvPlayer, long delayMs) {
        long now = System.currentTimeMillis();
        if (now - lastReloadAt < 1200L) return;
        lastReloadAt = now;
        final Object target = mpvPlayer;
        App.post(() -> {
            try {
                boolean ok = sendAny(target, "sub-reload");
                com.fongmi.android.tv.utils.ModDebugLog.i("MpvCommand", "sub-reload ok=" + ok);
            } catch (Throwable ignored) {
            }
        }, Math.max(0L, delayMs));
    }

    @Nullable
    private static Object findClient(Object mpvPlayer) {
        try {
            for (Class<?> c = mpvPlayer.getClass(); c != null; c = c.getSuperclass()) {
                try {
                    Field f = c.getDeclaredField("client");
                    f.setAccessible(true);
                    Object v = f.get(mpvPlayer);
                    if (v != null) return v;
                } catch (NoSuchFieldException ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
