package com.fongmi.android.tv.utils;

import android.content.Context;
import android.util.Log;

import com.fongmi.android.tv.App;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 临时播放器诊断日志：仅当前进程开启，默认关闭，最多保留 2 MiB。 */
public final class ModDebugLog {
    private static final boolean LOG_ACTIVE = true;
    private static volatile Boolean runtimeOverride;
    private static final long MAX_BYTES = 2L * 1024 * 1024;
    private static volatile File logFile;

    private ModDebugLog() {}
    public static void setRuntimeOverride(boolean on) { runtimeOverride = on; }
    public static boolean isRuntimeOverrideOn() { return runtimeOverride != null && runtimeOverride; }
    public static boolean isEnabled() { return LOG_ACTIVE && isRuntimeOverrideOn(); }

    public static void init(Context context) {
        if (!LOG_ACTIVE || context == null) return;
        try {
            File dir = new File(context.getCacheDir(), "mod_debug");
            dir.mkdirs();
            logFile = new File(dir, "mod.log");
        } catch (Throwable ignored) {}
    }

    public static void i(String tag, String msg) { if (isEnabled()) write(tag, msg, "I"); }
    public static void w(String tag, String msg) { if (isEnabled()) write(tag, msg, "W"); }

    private static void write(String tag, String msg, String level) {
        String safeTag = tag == null ? "Mod" : tag;
        String value = msg == null ? "" : msg;
        try {
            if ("W".equals(level)) Log.w(safeTag, value);
            else Log.i(safeTag, value);
        } catch (Throwable ignored) {}
        String line = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(new Date())
                + " " + level + "/" + safeTag + ": " + value + "\n";
        try {
            File file = logFile;
            if (file == null) {
                Context context = App.get();
                if (context != null) {
                    File dir = new File(context.getCacheDir(), "mod_debug");
                    dir.mkdirs();
                    logFile = file = new File(dir, "mod.log");
                }
            }
            if (file == null) return;
            if (file.length() > MAX_BYTES) file.delete();
            try (FileOutputStream out = new FileOutputStream(file, true)) {
                out.write(line.getBytes(StandardCharsets.UTF_8));
                out.flush();
            }
        } catch (Throwable ignored) {}
    }
}
