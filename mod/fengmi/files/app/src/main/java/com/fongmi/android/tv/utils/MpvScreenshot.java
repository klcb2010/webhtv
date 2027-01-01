package com.fongmi.android.tv.utils;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.annotation.Nullable;
import androidx.media3.ui.PlayerView;

import com.fongmi.android.tv.player.mpv.MpvCommand;

import java.io.File;

/**
 * MPV 原画截图。
 *
 * <p>5.8.9 的 MpvPlayer 会被 R8 混淆（pi2/mx0…），不能靠类名判断引擎；
 * 直接走 is.xyz.mpv.MPVLib 发 screenshot-to-file（先带 video 标志，失败再不带），
 * 再退化为 grabThumbnail 软渲染缩略图。失败原因记在 lastError()，会进 toast。</p>
 */
public final class MpvScreenshot {

    private static volatile String lastError = "";

    private static final StringBuilder fengmiMpvLog = new StringBuilder();
    private static volatile boolean fengmiLogHooked;

    private MpvScreenshot() {}

    private static void hookMpvLog() {
        if (fengmiLogHooked) return;
        fengmiLogHooked = true;
        try {
            is.xyz.mpv.MPVLib.addLogObserver((prefix, level, text) -> {
                try {
                    if (text == null) return;
                    String s = text.toLowerCase(java.util.Locale.ROOT);
                    if (s.contains("screenshot") || s.contains("snapshot") || s.contains("error") || s.contains("fail")) {
                        synchronized (fengmiMpvLog) {
                            if (fengmiMpvLog.length() > 800) fengmiMpvLog.setLength(0);
                            fengmiMpvLog.append('[').append(prefix).append(']').append(text.trim()).append(" | ");
                        }
                    }
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }
    }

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
            hookMpvLog();
            File dir = activity.getCacheDir();
            if (dir == null || (!dir.exists() && !dir.mkdirs())) {
                fail("no-cache-dir");
                return null;
            }
            out = new File(dir, "mpv_shot_" + System.currentTimeMillis() + ".png");
            if (out.exists()) out.delete();

            // 关键：screenshot-sw=no（默认）才会走 mpv 的 VOCTRL_SCREENSHOT —— 由 vo(gpu/gpu-next)
            // 从渲染管线直接读回帧：硬解也能截，且是渲染后的颜色（HDR 已 tone-map、full range）。
            // 之前设成 yes 会强制 software 路径（从 CPU 帧取），mediacodec 硬解帧读不回来必失败。
            MpvCommand.setString("screenshot-sw", "no");

            Object player = null;
            try {
                if (playerView != null) player = playerView.getPlayer();
            } catch (Throwable ignored) {
            }
            ModDebugLog.i("MpvScreenshot", "start player=" + (player == null ? "null" : player.getClass().getName()) + " | " + MpvCommand.describe());

            String path = out.getAbsolutePath();
            boolean swShot = false;
            // media3 mpvplayer 自己发命令走的是 enqueueCommand（command() 在这个 mpv 运行时恒返回 -12）
            int rc1 = MpvCommand.enqueue("screenshot-to-file", path, "video");
            waitForFile(out, 2500L);
            int rc2 = 0;
            if (!isValid(out)) {
                rc2 = MpvCommand.enqueue("screenshot-to-file", path);
                waitForFile(out, 1200L);
            }
            if (!isValid(out)) {
                // GPU 渲染截图（VOCTRL_SCREENSHOT）也不行时才走下面这条：切 hwdec 让 mpv 退回 software 截图
                swShot = true;
                // hwdec=mediacodec 的硬解帧做不了 mpv 软件截图（mpv log: Taking screenshot failed）
                // → 先切 mediacodec-copy（copy-back，画面观感与硬解一致，不必整段软解），
                //   仍失败再切 hwdec=no 软解；截完恢复原 hwdec。
                String hwdec = null;
                try {
                    hwdec = MpvCommand.getString("hwdec");
                } catch (Throwable ignored) {
                }
                if (hwdec != null && !hwdec.isEmpty() && !"no".equalsIgnoreCase(hwdec)) {
                    if (hwdec.contains("mediacodec") && !hwdec.startsWith("mediacodec-copy")) {
                        ModDebugLog.i("MpvScreenshot", "retry with hwdec=mediacodec-copy (was " + hwdec + ")");
                        MpvCommand.setString("hwdec", "mediacodec-copy");
                        sleepQuiet(1800L);
                        if (!isValid(out)) {
                            rc2 = MpvCommand.enqueue("screenshot-to-file", path, "video");
                            waitForFile(out, 4000L);
                        }
                        if (!isValid(out)) {
                            rc2 = MpvCommand.enqueue("screenshot-to-file", path);
                            waitForFile(out, 1500L);
                        }
                    }
                    if (!isValid(out)) {
                        ModDebugLog.i("MpvScreenshot", "retry with hwdec=no (was " + hwdec + ")");
                        MpvCommand.setString("hwdec", "no");
                        sleepQuiet(2000L);
                        if (!isValid(out)) {
                            rc2 = MpvCommand.enqueue("screenshot-to-file", path, "video");
                            waitForFile(out, 4000L);
                        }
                        if (!isValid(out)) {
                            rc2 = MpvCommand.enqueue("screenshot-to-file", path);
                            waitForFile(out, 1500L);
                        }
                    }
                    MpvCommand.setString("hwdec", hwdec);
                }
            }
            if (isValid(out)) {
                Bitmap shot = decode(out);
                if (shot != null) {
                    shot = processColor(shot, swShot);
                    ModDebugLog.i("MpvScreenshot", "ok size=" + shot.getWidth() + "x" + shot.getHeight() + " rc=" + rc1 + "/" + rc2 + " gpu=" + !swShot);
                    return shot;
                }
            }
            fail("rc=" + rc1 + "/" + rc2 + ",file=" + (out.isFile() ? out.length() : -1));
            try {
                String mpvlog;
                synchronized (fengmiMpvLog) {
                    mpvlog = fengmiMpvLog.toString();
                }
                if (mpvlog.length() > 600) mpvlog = mpvlog.substring(mpvlog.length() - 600);
                if (!mpvlog.isEmpty()) ModDebugLog.i("MpvScreenshot", "mpvlog: " + mpvlog);
            } catch (Throwable ignored) {
            }
            return null;
        } catch (Throwable e) {
            fail("ex:" + e.getClass().getSimpleName());
            return null;
        } finally {
            if (out != null) {
                try {
                    out.delete();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /**
     * 只做电平校正：video-params/colorlevels=limited 时把 16-235 展开成 0-255
     * （PNG 按 full range 解释，不展开会黑位停 16 → 发灰）。
     * 不做任何加亮/色调映射 —— 亮度用个性设置里的 MPV截图亮度/对比度自己调。
     */
    private static Bitmap processColor(Bitmap shot, boolean swShot) {
        if (shot == null) return null;
        try {
            String gamma = MpvCommand.getString("video-params/gamma");
            String light = MpvCommand.getString("video-params/light");
            String primaries = MpvCommand.getString("video-params/primaries");
            String levels = MpvCommand.getString("video-params/colorlevels");
            String sigPeak = MpvCommand.getString("video-params/sig-peak");
            ModDebugLog.i("MpvScreenshot", "params gamma=" + gamma + " light=" + light + " primaries=" + primaries
                    + " levels=" + levels + " sigPeak=" + sigPeak + " sw=" + swShot);
            // GPU 渲染截图（VOCTRL_SCREENSHOT）出来的已经是渲染后的 full-range RGB，不能再展开。
            if (swShot && levels != null && levels.toLowerCase(java.util.Locale.ROOT).contains("limited")) {
                Bitmap m = ScreenshotToneMap.expandLimited(shot);
                if (m != null && m != shot) {
                    try { shot.recycle(); } catch (Throwable ignored) {}
                    shot = m;
                }
                ModDebugLog.i("MpvScreenshot", "limited range 16-235 expanded");
            }
        } catch (Throwable ignored) {
        }
        return shot;
    }

    private static void sleepQuiet(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean isValid(File out) {
        return out != null && out.isFile() && out.length() > 32;
    }

    private static void waitForFile(File out, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        long lastSize = -1L;
        while (System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(60L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            if (!out.isFile()) continue;
            long size = out.length();
            if (size > 32 && size == lastSize) return;
            lastSize = size;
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
}
