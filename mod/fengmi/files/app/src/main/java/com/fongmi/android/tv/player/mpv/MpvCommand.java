package com.fongmi.android.tv.player.mpv;

import android.graphics.Bitmap;

import androidx.annotation.Nullable;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.utils.ModDebugLog;

import is.xyz.mpv.MPVLib;

/**
 * fengmi: 直接给 mpv 核心下发命令 / 读写属性的小桥。
 *
 * <p>编译期直接引用 is.xyz.mpv.MPVLib（mod 源码自带该类，JNI 绑定在 libplayer/libmpv 里），
 * 不走 Class.forName 反射，避免类被 R8 处理 / 返回值语义不同导致误判失败。</p>
 *
 * <p>media3 mpvplayer 自身发命令走的是 MPVLib.enqueueCommand(requestId, cmd)，
 * 所以这里同时发 enqueueCommand 与 command 两条通道，返回值只做日志不做成败判定。</p>
 */
public final class MpvCommand {

    private static long lastReloadAt;
    private static long nextRequestId = (System.nanoTime() & 0x3FFFFFFFL) | 1L;

    private MpvCommand() {}

    /** 同步/直接通道，返回 mpv 的 rc（异常返回 -999）。 */
    public static int command(String... cmd) {
        try {
            return MPVLib.command(cmd);
        } catch (Throwable t) {
            return -999;
        }
    }

    /** media3 使用的队列通道，返回 rc（异常返回 -999）。 */
    public static int enqueue(String... cmd) {
        try {
            return MPVLib.enqueueCommand(nextRequestId++, cmd);
        } catch (Throwable t) {
            return -999;
        }
    }

    public static int setString(String name, String value) {
        try {
            return MPVLib.setPropertyString(name, value);
        } catch (Throwable t) {
            return -999;
        }
    }

    @Nullable
    public static String getString(String name) {
        try {
            return MPVLib.getPropertyString(name);
        } catch (Throwable t) {
            return null;
        }
    }

    @Nullable
    public static Bitmap grabThumbnail(int dimension) {
        try {
            return MPVLib.grabThumbnail(dimension);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 两条通道各发一次，返回 {enqueueRc, commandRc}。 */
    public static int[] sendBoth(@Nullable Object mpvPlayer, String... cmd) {
        int a = enqueue(cmd);
        int b = command(cmd);
        return new int[]{a, b};
    }

    /** 诊断串：当前 mpv 里字幕/截图相关的属性值。 */
    public static String describe() {
        return "sub-font=" + getString("sub-font")
                + ", sub-fonts-dir=" + getString("sub-fonts-dir")
                + ", sub-ass-override=" + getString("sub-ass-override")
                + ", embeddedfonts=" + getString("embeddedfonts")
                + ", screenshot-sw=" + getString("screenshot-sw")
                + ", hwdec=" + getString("hwdec");
    }

    /**
     * mpv 改 sub-font / sub-fonts-dir 后不会重载当前字幕轨，必须 sub-reload 才生效。
     * 延迟一点等 setSubtitleOptions 的属性写入完成；1.2 秒内去重，避免 onTracksChanged 抖动。
     */
    public static void reloadSubtitles(@Nullable Object mpvPlayer, long delayMs) {
        long now = System.currentTimeMillis();
        if (now - lastReloadAt < 1500L) return;
        lastReloadAt = now;
        App.post(() -> {
            try {
                int a = enqueue("sub-reload");
                int b = command("sub-reload");
                // 内嵌字幕（mkv 里的软字幕）sub-reload 不会重新应用 sub-font，
                // 只有重新选一次字幕轨才会用新的字体：sid no -> 原值。
                String sid = getString("sid");
                int c = -999;
                int d = -999;
                if (sid != null && !sid.isEmpty() && !"no".equalsIgnoreCase(sid) && !"auto".equalsIgnoreCase(sid)) {
                    c = setString("sid", "no");
                    d = setString("sid", sid);
                }
                ModDebugLog.i("MpvCommand", "sub-reload enq=" + a + " cmd=" + b + " sid=" + sid + " toggle=" + c + "/" + d + " | " + describe());
            } catch (Throwable ignored) {
            }
        }, Math.max(0L, delayMs));
    }
}
