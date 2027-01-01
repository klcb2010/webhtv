package com.fongmi.android.tv.utils;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.media3.ui.PlayerView;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 屏幕级备用截图：MPV 原画帧导出（screenshot-to-file / grabThumbnail）失败时，
 * 直接对播放器的视频 Surface 做 PixelCopy（分辨率 = Surface 尺寸，含硬解画面）。
 * 必须在主线程调用。
 */
public final class SurfaceFrameGrab {

    public interface Callback {
        void onResult(@Nullable Bitmap bitmap);
    }

    private SurfaceFrameGrab() {}

    public static void grab(@Nullable PlayerView playerView, @Nullable Handler main, Callback callback) {
        View sv = null;
        try {
            sv = playerView == null ? null : playerView.getVideoSurfaceView();
        } catch (Throwable ignored) {
        }
        if (sv == null) {
            callback.onResult(null);
            return;
        }
        if (sv instanceof TextureView) {
            try {
                Bitmap b = ((TextureView) sv).getBitmap();
                callback.onResult(b);
            } catch (Throwable ignored) {
                callback.onResult(null);
            }
            return;
        }
        if (!(sv instanceof SurfaceView) || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            callback.onResult(null);
            return;
        }
        SurfaceView surfaceView = (SurfaceView) sv;
        SurfaceHolder holder = surfaceView.getHolder();
        Surface surface = holder == null ? null : holder.getSurface();
        if (surface == null || !surface.isValid()) {
            callback.onResult(null);
            return;
        }
        int w = 0;
        int h = 0;
        try {
            Rect frame = holder.getSurfaceFrame();
            if (frame != null) {
                w = frame.width();
                h = frame.height();
            }
        } catch (Throwable ignored) {
        }
        if (w <= 0) w = surfaceView.getWidth();
        if (h <= 0) h = surfaceView.getHeight();
        if (w <= 0 || h <= 0) {
            callback.onResult(null);
            return;
        }
        Bitmap bitmap;
        try {
            bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        } catch (Throwable ignored) {
            callback.onResult(null);
            return;
        }
        AtomicBoolean done = new AtomicBoolean(false);
        android.view.PixelCopy.OnPixelCopyFinishedListener listener = result -> {
            if (!done.compareAndSet(false, true)) return;
            if (result != android.view.PixelCopy.SUCCESS) {
                try {
                    bitmap.recycle();
                } catch (Throwable ignored) {
                }
                callback.onResult(null);
                return;
            }
            callback.onResult(bitmap);
        };
        Handler handler = main == null ? new Handler(android.os.Looper.getMainLooper()) : main;
        try {
            android.view.PixelCopy.request(surface, bitmap, listener, handler);
        } catch (Throwable e) {
            try {
                android.view.PixelCopy.request(surfaceView, bitmap, listener, handler);
            } catch (Throwable e2) {
                try {
                    bitmap.recycle();
                } catch (Throwable ignored) {
                }
                callback.onResult(null);
            }
        }
    }
}
