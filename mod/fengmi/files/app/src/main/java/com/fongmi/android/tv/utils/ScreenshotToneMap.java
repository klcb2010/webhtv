package com.fongmi.android.tv.utils;

import android.graphics.Bitmap;

/**
 * fengmi: HDR(PQ / HLG) 截图 → SDR 色调映射。
 *
 * <p>mpv 的软件截图（screenshot-sw 路径）不做 HDR→SDR 色调映射，DV/HDR10 的 2160p 源
 * 截出来是未映射的 PQ 值，看起来“暗很多”。这里按 100nit 参考白做 PQ EOTF → sRGB，
 * 再对中间调做 gamma 提亮（0.65），观感接近播放器画面。</p>
 */
public final class ScreenshotToneMap {

    private static final double GAMMA_BOOST = 0.65;

    private ScreenshotToneMap() {}

    public static Bitmap toSdr(Bitmap src, boolean hlg) {
        if (src == null) return null;
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= 0 || h <= 0) return src;
        Bitmap out;
        try {
            out = src.isMutable() ? src : src.copy(Bitmap.Config.ARGB_8888, true);
        } catch (Throwable e) {
            return src;
        }
        if (out == null) return src;
        int[] px = new int[w * h];
        out.getPixels(px, 0, w, 0, 0, w, h);
        int[] lut = buildLut(hlg);
        for (int i = 0; i < px.length; i++) {
            int c = px[i];
            int a = c >>> 24;
            int r = lut[(c >> 16) & 0xff];
            int g = lut[(c >> 8) & 0xff];
            int b = lut[c & 0xff];
            px[i] = (a << 24) | (r << 16) | (g << 8) | b;
        }
        out.setPixels(px, 0, w, 0, 0, w, h);
        return out;
    }

    /** limited range(16-235) 展开到 full range(0-255)。 */
    public static Bitmap expandLimited(Bitmap src) {
        if (src == null) return null;
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= 0 || h <= 0) return src;
        Bitmap out;
        try {
            out = src.isMutable() ? src : src.copy(Bitmap.Config.ARGB_8888, true);
        } catch (Throwable e) {
            return src;
        }
        if (out == null) return src;
        int[] px = new int[w * h];
        out.getPixels(px, 0, w, 0, 0, w, h);
        int[] lut = new int[256];
        for (int i = 0; i < 256; i++) {
            int v = (i - 16) * 255 / 219;
            lut[i] = Math.max(0, Math.min(255, v));
        }
        for (int i = 0; i < px.length; i++) {
            int c = px[i];
            int a = c >>> 24;
            int r = lut[(c >> 16) & 0xff];
            int g = lut[(c >> 8) & 0xff];
            int b = lut[c & 0xff];
            px[i] = (a << 24) | (r << 16) | (g << 8) | b;
        }
        out.setPixels(px, 0, w, 0, 0, w, h);
        return out;
    }

    private static int[] buildLut(boolean hlg) {
        int[] lut = new int[256];
        for (int i = 0; i < 256; i++) {
            double v = i / 255.0;
            double nits = hlg ? hlgToNits(v) : pqToNits(v);
            double x = Math.max(0.0, Math.min(1.0, nits / 100.0));
            double s = x <= 0.0031308 ? x * 12.92 : 1.055 * Math.pow(x, 1.0 / 2.4) - 0.055;
            s = Math.pow(Math.max(0.0, Math.min(1.0, s)), GAMMA_BOOST);
            lut[i] = (int) Math.round(Math.max(0.0, Math.min(1.0, s)) * 255.0);
        }
        return lut;
    }

    /** SMPTE 2084 (PQ) EOTF：8bit 码值 → nits。 */
    private static double pqToNits(double v) {
        if (v <= 0) return 0;
        final double m1 = 2610.0 / 16384.0;
        final double m2 = 2523.0 / 4096.0 * 128.0;
        final double c1 = 3424.0 / 4096.0;
        final double c2 = 2413.0 / 4096.0 * 32.0;
        final double c3 = 2392.0 / 4096.0 * 32.0;
        double p = Math.pow(v, 1.0 / m2);
        double e = Math.pow(Math.max(p - c1, 0.0) / (c2 - c3 * p), 1.0 / m1);
        return e * 10000.0;
    }

    /** ARIB STD-B67 (HLG) EOTF：8bit 码值 → nits（峰值 1000）。 */
    private static double hlgToNits(double v) {
        final double a = 0.17883277;
        final double b = 1.0 - 4.0 * a;
        final double c = 0.5 - a * Math.log(4.0 * a);
        double e = v <= 0.5 ? (v * v) / 3.0 : (Math.exp((v - c) / a) + b) / 12.0;
        return e * 1000.0;
    }
}
