package com.fongmi.android.tv.utils;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * fengmi: 抓取本进程最近的 logcat 日志（无需权限，Android 4.1+ 应用只能读自己的日志）。
 */
public final class FengmiLogcat {

    private FengmiLogcat() {
    }

    public static String recent(int maxLines) {
        if (maxLines <= 0) maxLines = 800;
        java.lang.Process process = null;
        try {
            process = Runtime.getRuntime().exec(new String[]{"logcat", "-d", "-v", "time", "-t", String.valueOf(maxLines)});
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) sb.append(line).append('\n');
                return sb.toString();
            }
        } catch (Throwable e) {
            return "读取日志失败: " + e;
        } finally {
            if (process != null) {
                try {
                    process.destroy();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
