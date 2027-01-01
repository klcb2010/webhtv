package com.fongmi.android.tv.utils;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.annotation.Nullable;
import androidx.media3.ui.PlayerView;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * MPV 原画截图。
 * 策略：screenshot-sw=yes + screenshot-to-file <file> video（MPVLib / MpvPlayer.client 两条通道）
 *      → 失败再试不带 video 标志 → 再退化为 grabThumbnail（软渲染缩略图）。
 * mpv 可能异步写文件，最多等 WRITE_TIMEOUT_MS；失败原因记在 lastError()。
 */
public final class MpvScreenshot {
    private static final long WRITE_TIMEOUT_MS = 5000L;
    private static final String[] MPV_LIB_CLASSES = {
            "is.xyz.mpv.MPVLib", "dev.jdtech.mpv.MPVLib", "androidx.media3.mpvplayer.MPVLib"
    };
    private static volatile String lastError = "";

    private MpvScreenshot() {}

    public static String lastError() {
        String e = lastError;
        return e == null ? "" : e;
    }

    private static void fail(String reason) {
        lastError = reason;
        ModDebugLog.w("MpvScreenshot", "fail: " + reason);
    }

    @Nullable
    public static Bitmap captureVideoFrame(@Nullable Activity activity, @Nullable PlayerView playerView) {
        lastError = "";
        if (activity == null) {
            fail("no-activity");
            return null;
        }
        File out = null;
        try {
            Object player = null;
            try {
                if (playerView != null) player = playerView.getPlayer();
            } catch (Throwable ignored) {
            }
            boolean mpv = player != null && player.getClass().getName().toLowerCase().contains("mpv");
            ModDebugLog.i("MpvScreenshot", "start player=" + (player == null ? "null" : player.getClass().getName()) + " mpv=" + mpv);
            if (player != null && !mpv) {
                fail("not-mpv");
                return null;
            }
            File dir = activity.getCacheDir();
            if (dir == null || (!dir.exists() && !dir.mkdirs())) {
                fail("no-cache-dir");
                return null;
            }
            out = new File(dir, "mpv_shot_" + System.currentTimeMillis() + ".png");
            if (out.exists()) out.delete();

            // 软渲染截图：硬件解码 / 特殊 vo 下自带渲染路径截图会失败。
            setScreenshotSw(player);

            String path = out.getAbsolutePath();
            String channel = sendCommand(player, new String[]{"screenshot-to-file", path, "video"});
            if (channel != null && waitForFile(out, WRITE_TIMEOUT_MS)) {
                Bitmap bitmap = decode(out);
                if (bitmap != null) return bitmap;
                fail("decode-failed");
                return null;
            }
            // 第二次机会：不带 video 标志（部分版本要求省略）。
            String channel2 = channel == null ? null : sendCommand(player, new String[]{"screenshot-to-file", path});
            if (channel2 != null && waitForFile(out, 2500L)) {
                Bitmap bitmap = decode(out);
                if (bitmap != null) return bitmap;
                fail("decode-failed");
                return null;
            }
            // 兜底：mpv 自带缩略图（同步返回 Bitmap）。
            Bitmap thumb = grabThumbnail(player);
            if (thumb != null) {
                ModDebugLog.i("MpvScreenshot", "grabThumbnail fallback ok " + thumb.getWidth() + "x" + thumb.getHeight());
                return thumb;
            }
            fail("cmd=" + (channel == null ? "none" : channel) + ",file=" + (out.isFile() ? out.length() : -1) + ",thumb=fail");
            return null;
        } catch (Throwable e) {
            fail("ex:" + e.getClass().getSimpleName() + ":" + e.getMessage());
            return null;
        } finally {
            if (out != null) {
                try { out.delete(); } catch (Throwable ignored) {}
            }
        }
    }

    @Nullable
    private static Bitmap decode(File out) {
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(out.getAbsolutePath(), opts);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void setScreenshotSw(@Nullable Object mpvPlayer) {
        try {
            for (String name : MPV_LIB_CLASSES) {
                try {
                    Class<?> cl = Class.forName(name);
                    Method m = cl.getMethod("setPropertyString", String.class, String.class);
                    m.invoke(null, "screenshot-sw", "yes");
                    return;
                } catch (Throwable ignored) {
                }
            }
            if (mpvPlayer != null) invokeClientString(mpvPlayer, "setPropertyString", "screenshot-sw", "yes");
        } catch (Throwable ignored) {
        }
    }

    /** 返回使用的通道名，null 表示没有可用通道。 */
    @Nullable
    private static String sendCommand(@Nullable Object mpvPlayer, String[] cmd) {
        Integer rc = mpvLibCommand(cmd);
        if (rc != null) {
            ModDebugLog.i("MpvScreenshot", "MPVLib command rc=" + rc);
            if (rc >= 0) return "lib";
        }
        if (mpvPlayer != null) {
            Boolean ok = clientCommand(mpvPlayer, cmd);
            if (ok != null) {
                ModDebugLog.i("MpvScreenshot", "MpvClient command ok=" + ok);
                if (ok) return "client";
            }
        }
        return null;
    }

    @Nullable
    private static Integer mpvLibCommand(String[] cmd) {
        for (String name : MPV_LIB_CLASSES) {
            try {
                Class<?> cl = Class.forName(name);
                Method m = cl.getMethod("command", String[].class);
                Object result = m.invoke(null, (Object) cmd);
                if (result instanceof Integer) return (Integer) result;
                return 0;
            } catch (Throwable ignored) {
            }
        }
        return null;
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

    @Nullable
    private static Boolean clientCommand(Object mpvPlayer, String[] cmd) {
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
                    return Boolean.TRUE;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void invokeClientString(Object mpvPlayer, String name, String key, String value) {
        try {
            Object client = findClient(mpvPlayer);
            if (client == null) client = mpvPlayer;
            for (Method m : client.getClass().getMethods()) {
                if (!name.equals(m.getName())) continue;
                Class<?>[] pts = m.getParameterTypes();
                if (pts.length == 2 && pts[0] == String.class && pts[1] == String.class) {
                    m.invoke(client, key, value);
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    @Nullable
    private static Bitmap grabThumbnail(@Nullable Object mpvPlayer) {
        for (String name : MPV_LIB_CLASSES) {
            try {
                Class<?> cl = Class.forName(name);
                Method m = cl.getMethod("grabThumbnail", int.class);
                Object r = m.invoke(null, 1080);
                if (r instanceof Bitmap) return (Bitmap) r;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static boolean waitForFile(File out, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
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
