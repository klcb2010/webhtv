package com.fongmi.android.tv.utils;

import android.app.Activity;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.media3.ui.PlayerView;

import com.fongmi.android.tv.setting.PlayerSetting;
import com.github.catvod.utils.Task;

import java.io.File;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** EXO surface capture and MPV original-frame capture for the playback toolbar. */
public final class PlaybackScreenshot {

    public interface Callback {
        void onSuccess();
        void onError(String message);
    }

    private PlaybackScreenshot() {
    }

    public static void capture(@Nullable Activity activity, @Nullable PlayerView playerView,
                               @Nullable Callback callback) {
        Handler main = new Handler(Looper.getMainLooper());
        if (activity == null || activity.isFinishing() || playerView == null) {
            notifyError(main, callback, "截图失败：播放器不可用");
            return;
        }
        Runnable start = () -> {
            // The Media3 PlayerView may expose a wrapper class whose name does not contain
            // "mpv". Use the same engine preference that controls the playback decoder menu.
            boolean mpv = PlayerSetting.isMpv();
            if (!mpv) {
                notifyError(main, callback, "仅 MPV 解码支持原画截图");
                return;
            }
            Task.execute(() -> {
                Bitmap frame = captureMpv(activity, playerView);
                if (frame != null) {
                    saveAsync(activity, frame, callback, main);
                } else {
                    // Some MPV output paths cannot export screenshot-to-file.
                    // Fall back to copying the displayed SurfaceView/TextureView frame.
                    main.post(() -> captureSurface(activity, playerView, callback, main));
                }
            });
        };
        if (Looper.myLooper() == Looper.getMainLooper()) start.run();
        else main.post(start);
    }

    private static Bitmap captureMpv(Activity activity, PlayerView playerView) {
        File out = null;
        try {
            out = new File(activity.getCacheDir(), "fengmi_shot_" + System.currentTimeMillis() + ".png");
            if (out.exists()) out.delete();
            String[] command = {"screenshot-to-file", out.getAbsolutePath(), "video"};
            boolean invoked = invokeMpvCommand(command);
            if (!invoked) invoked = invokePlayerCommand(playerView, command);
            if (!invoked) return null;
            long deadline = System.currentTimeMillis() + 800;
            while ((!out.isFile() || out.length() < 32) && System.currentTimeMillis() < deadline) {
                try { Thread.sleep(40); } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            }
            if (!out.isFile() || out.length() < 32) return null;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(out.getAbsolutePath(), options);
        } catch (Throwable ignored) {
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

    private static boolean invokeMpvCommand(String[] command) {
        String[] classes = {
                "androidx.media3.mpvplayer.MPVLib",
                "is.xyz.mpv.MPVLib",
                "dev.jdtech.mpv.MPVLib"
        };
        for (String name : classes) {
            try {
                Class<?> type = Class.forName(name);
                Method method = type.getMethod("command", String[].class);
                Object result = method.invoke(null, (Object) command);
                return !(result instanceof Number) || ((Number) result).intValue() >= 0;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private static boolean invokePlayerCommand(PlayerView playerView, String[] command) {
        try {
            Object player = playerView.getPlayer();
            if (player == null) return false;
            for (Method method : player.getClass().getMethods()) {
                Class<?>[] types = method.getParameterTypes();
                if ("command".equals(method.getName()) && types.length == 1 && types[0].isArray()) {
                    method.invoke(player, (Object) command);
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void captureSurface(Activity activity, PlayerView playerView,
                                       Callback callback, Handler main) {
        View surface = playerView.getVideoSurfaceView();
        if (surface == null) {
            notifyError(main, callback, "截图失败：视频画面不可用");
            return;
        }
        surface.post(() -> {
            if (surface instanceof TextureView) {
                try {
                    Bitmap bitmap = ((TextureView) surface).getBitmap();
                    if (bitmap != null && bitmap.getWidth() > 0 && bitmap.getHeight() > 0) {
                        saveAsync(activity, bitmap, callback, main);
                        return;
                    }
                } catch (Throwable ignored) {
                }
                notifyError(main, callback, "截图失败：无法读取视频画面");
                return;
            }
            if (!(surface instanceof SurfaceView) || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                notifyError(main, callback, "当前设备不支持视频画面截图");
                return;
            }
            int width = surface.getWidth();
            int height = surface.getHeight();
            if (width <= 0 || height <= 0) {
                notifyError(main, callback, "截图失败：视频画面尺寸无效");
                return;
            }
            Bitmap bitmap;
            try {
                bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            } catch (Throwable e) {
                notifyError(main, callback, "截图失败：无法分配图像");
                return;
            }
            try {
                PixelCopy.request((SurfaceView) surface, bitmap, result -> {
                    if (result == PixelCopy.SUCCESS) saveAsync(activity, bitmap, callback, main);
                    else {
                        bitmap.recycle();
                        notifyError(main, callback, "截图失败：读取视频画面失败");
                    }
                }, main);
            } catch (Throwable e) {
                bitmap.recycle();
                notifyError(main, callback, "截图失败：读取视频画面失败");
            }
        });
    }

    private static void saveAsync(Activity activity, Bitmap bitmap, Callback callback, Handler main) {
        Task.execute(() -> {
            boolean saved = false;
            try {
                saved = savePng(activity, bitmap) != null;
            } catch (Throwable ignored) {
            } finally {
                try {
                    bitmap.recycle();
                } catch (Throwable ignored) {
                }
            }
            boolean success = saved;
            main.post(() -> {
                if (callback == null) return;
                if (success) callback.onSuccess();
                else callback.onError("截图失败：保存到相册失败");
            });
        });
    }

    @Nullable
    private static Uri savePng(Activity activity, Bitmap bitmap) throws Exception {
        String name = "Fengmi_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".png";
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Fengmi");
            values.put(MediaStore.Images.Media.IS_PENDING, 1);
        } else {
            File directory = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_PICTURES), "Fengmi");
            if (!directory.exists() && !directory.mkdirs() && !directory.isDirectory()) return null;
            values.put(MediaStore.Images.Media.DATA, new File(directory, name).getAbsolutePath());
        }
        Uri uri = activity.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) return null;
        boolean ok = false;
        try (OutputStream output = activity.getContentResolver().openOutputStream(uri)) {
            if (output != null) {
                ok = bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
                output.flush();
            }
        } finally {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues update = new ContentValues();
                update.put(MediaStore.Images.Media.IS_PENDING, 0);
                activity.getContentResolver().update(uri, update, null, null);
            }
            if (!ok) activity.getContentResolver().delete(uri, null, null);
        }
        return ok ? uri : null;
    }

    private static void notifyError(Handler main, Callback callback, String message) {
        main.post(() -> {
            if (callback != null) callback.onError(message);
        });
    }
}
