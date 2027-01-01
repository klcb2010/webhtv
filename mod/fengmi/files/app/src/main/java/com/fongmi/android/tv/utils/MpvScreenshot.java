package com.fongmi.android.tv.utils;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.annotation.Nullable;
import androidx.media3.ui.PlayerView;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** MPV 原画截图：screenshot-to-file <file> video；mpv 异步写文件，需轮询等待；失败返回 null。 */
public final class MpvScreenshot {
    private static final long WRITE_TIMEOUT_MS = 4000L;

    private MpvScreenshot() {}

    @Nullable
    public static Bitmap captureVideoFrame(@Nullable Activity activity, @Nullable PlayerView playerView) {
        if (activity == null) return null;
        File out = null;
        try {
            Object player = null;
            try {
                if (playerView != null) player = playerView.getPlayer();
            } catch (Throwable ignored) {
            }
            if (player != null && !player.getClass().getName().toLowerCase().contains("mpv")) return null;
            out = new File(activity.getCacheDir(), "mpv_shot_" + System.currentTimeMillis() + ".png");
            if (out.exists()) out.delete();
            if (!sendCommand(out.getAbsolutePath(), player)) return null;
            if (!waitForFile(out)) return null;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(out.getAbsolutePath(), opts);
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (out != null) {
                try { out.delete(); } catch (Throwable ignored) {}
            }
        }
    }

    private static boolean sendCommand(String path, @Nullable Object mpvPlayer) {
        String[] cmd = {"screenshot-to-file", path, "video"};
        if (invokeMpvLib(cmd)) return true;
        return mpvPlayer != null && invokeClientCommand(mpvPlayer, cmd);
    }

    /** 5.8.9 的 mpv 运行时暴露 is.xyz.mpv.MPVLib.command(String[])（static native）。 */
    private static boolean invokeMpvLib(String[] cmd) {
        String[] classes = {"is.xyz.mpv.MPVLib", "dev.jdtech.mpv.MPVLib", "androidx.media3.mpvplayer.MPVLib"};
        for (String name : classes) {
            try {
                Class<?> cl = Class.forName(name);
                Method m = cl.getMethod("command", String[].class);
                Object result = m.invoke(null, (Object) cmd);
                if (result instanceof Integer && ((Integer) result) < 0) continue;
                return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    /** 备用：MpvPlayer 持有私有 MpvClient（其 command(String[]) 走队列）。 */
    private static boolean invokeClientCommand(Object mpvPlayer, String[] cmd) {
        try {
            Object client = mpvPlayer;
            for (Class<?> c = mpvPlayer.getClass(); c != null; c = c.getSuperclass()) {
                try {
                    Field f = c.getDeclaredField("client");
                    f.setAccessible(true);
                    Object v = f.get(mpvPlayer);
                    if (v != null) {
                        client = v;
                        break;
                    }
                } catch (NoSuchFieldException ignored) {
                }
            }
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

    private static boolean waitForFile(File out) {
        long deadline = System.currentTimeMillis() + WRITE_TIMEOUT_MS;
        long lastSize = -1L;
        while (System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(60L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
            if (!out.isFile()) continue;
            long size = out.length();
            if (size > 32 && size == lastSize) return true;
            lastSize = size;
        }
        return out.isFile() && out.length() > 32;
    }
}
