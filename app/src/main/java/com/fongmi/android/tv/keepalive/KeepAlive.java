package com.fongmi.android.tv.keepalive;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;

import com.fongmi.android.tv.BuildConfig;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 创维保活（仅 BuildConfig.NO_FINISH = true 的包启用）。
 *
 * 组成：
 *  1. :guard 常驻前台服务（KeepAliveGuardService），只要它活着主进程被杀就会被动拉起；
 *  2. 主进程心跳文件 ka_beat（20s 一次），guard 超过 90s 没看到心跳即判定死亡并拉起；
 *  3. AlarmManager 每 4 分钟兜底唤醒 guard（guard 自己被杀也能回来）；
 *  4. 首次运行请求「忽略电池优化」，这是厂商 ROM 上最有效的一条。
 *
 * 全部逻辑 try/catch 兜底，任何异常都不影响播放。
 */
public final class KeepAlive {

    static final String FILE_BEAT = "ka_beat";
    static final String FILE_PLAY = "ka_play";
    static final long HEARTBEAT_MS = 20_000L;
    static final long ALARM_MS = 4 * 60 * 1000L;
    static final int ALARM_REQUEST = 0x4b41;

    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static final String SP = "keepalive_pref";
    private static final String SP_ASKED = "battery_asked";

    private static Context app;
    private static boolean started;

    private static final Runnable BEAT = new Runnable() {
        @Override
        public void run() {
            try {
                write(new File(app.getFilesDir(), FILE_BEAT), String.valueOf(System.currentTimeMillis()));
            } catch (Throwable ignored) {
            }
            HANDLER.postDelayed(this, HEARTBEAT_MS);
        }
    };

    private KeepAlive() {
    }

    public static void start(Context context) {
        if (!BuildConfig.NO_FINISH || started) return;
        if (isGuardProcess()) return;
        started = true;
        try {
            app = context.getApplicationContext();
            startGuard(app);
            scheduleAlarm(app);
            HANDLER.removeCallbacks(BEAT);
            HANDLER.post(BEAT);
            HANDLER.postDelayed(() -> requestIgnoreBattery(app), 4000L);
        } catch (Throwable ignored) {
        }
    }

    /** 进入播放页：记住它，主进程被杀后 guard 能直接拉回这一页。 */
    public static void markPlaying(String key, String id, String name) {
        if (!BuildConfig.NO_FINISH || app == null) return;
        try {
            write(new File(app.getFilesDir(), FILE_PLAY), nz(key) + "\n" + nz(id) + "\n" + nz(name));
        } catch (Throwable ignored) {
        }
    }

    /** 正常离开播放页：清掉标记，guard 就不会再拉回来。 */
    public static void clearPlaying() {
        if (!BuildConfig.NO_FINISH || app == null) return;
        try {
            File f = new File(app.getFilesDir(), FILE_PLAY);
            if (f.exists()) f.delete();
        } catch (Throwable ignored) {
        }
    }

    /** :guard 进程不参与主进程初始化（否则会重复起 HTTP 服务、抢 9978 端口）。 */
    public static boolean isGuardProcess() {
        try {
            String name;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) name = android.app.Application.getProcessName();
            else name = readCmdline();
            return name != null && name.endsWith(":guard");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String readCmdline() {
        try (java.io.FileInputStream in = new java.io.FileInputStream("/proc/self/cmdline")) {
            byte[] buf = new byte[128];
            int len = in.read(buf);
            if (len <= 0) return null;
            int end = 0;
            while (end < len && buf[end] != 0) end++;
            return new String(buf, 0, end, StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        }
    }

    public static void startGuard(Context context) {
        try {
            Intent intent = new Intent(context, KeepAliveGuardService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent);
            else context.startService(intent);
        } catch (Throwable ignored) {
        }
    }

    public static void scheduleAlarm(Context context) {
        try {
            Intent intent = new Intent(context, KeepAliveReceiver.class).setAction(KeepAliveReceiver.ACTION_WATCHDOG);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pending = PendingIntent.getBroadcast(context, ALARM_REQUEST, intent, flags);
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            long trigger = SystemClock.elapsedRealtime() + ALARM_MS;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, trigger, pending);
            else am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, trigger, pending);
        } catch (Throwable ignored) {
        }
    }

    private static void requestIgnoreBattery(Context context) {
        try {
            SharedPreferences sp = context.getSharedPreferences(SP, Context.MODE_PRIVATE);
            if (sp.getBoolean(SP_ASKED, false)) return;
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null && pm.isIgnoringBatteryOptimizations(context.getPackageName())) return;
            sp.edit().putBoolean(SP_ASKED, true).apply();
            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Throwable ignored) {
        }
    }

    static String nz(String s) {
        return s == null ? "" : s.replace('\n', ' ');
    }

    static void write(File file, String text) {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    static String read(File file) {
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[256];
            int len;
            while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return "";
        }
    }
}
