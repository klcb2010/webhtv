package com.fongmi.android.tv.setting;

import java.io.File;
import com.github.catvod.utils.Path;

/** 退出 App 时按档位清理缓存：0 不清理；6/8/10 表示缓存达到对应 GB 后清理。 */
public final class ExitClearCachePolicy {
    private ExitClearCachePolicy() {}

    public static boolean shouldRun(boolean finishing, boolean changingConfigurations) {
        return finishing && !changingConfigurations && Setting.getExitClearCacheGb() > 0;
    }

    private static long directorySize(File file) {
        if (file == null || !file.exists()) return 0L;
        if (file.isFile()) return file.length();
        long total = 0L;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) total += directorySize(child);
        return total;
    }

    public static void runAsync() {
        final int gb = Setting.getExitClearCacheGb();
        if (gb <= 0) return;
        final long limit = gb * 1024L * 1024L * 1024L;
        new Thread(() -> {
            try {
                long size = directorySize(Path.cache());
                if (size >= limit) Path.clear(Path.cache());
            } catch (Throwable ignored) {
            }
        }, "exit-clear-cache").start();
    }
}
