package com.fongmi.android.tv.utils;

import java.util.Locale;

/**
 * fengmi: 失效历史记录（详情为空）时的搜索关键词推导。
 *
 * 有些站点写进历史里的 vodName 直接是站点名或错误信息（例如 vodName="快映"、
 * vodRemarks="未找到夸克网盘链接"），拿它去全网搜索什么也搜不到。这种情况下改用
 * episodeUrl 里的文件名来还原片名（Q~Harry.Potter.and.the.Philosophers.Stone.S01E01.2026.2160p...
 * → "Harry Potter and the Philosophers Stone"）。
 */
public final class FallbackKeyword {

    private static final String[] CUT_TOKENS = {
            ".s0", ".s1", ".s2", ".s3", ".e0", ".e1", ".e2", ".19", ".20", ".1080", ".2160", ".720", ".480",
            ".4k", ".uhd", ".web", ".blu", ".hdr", ".dv", ".ddp", ".remux", ".hd", ".x26", ".h26", ".aac",
            ".dts", ".atmos", ".10bit", ".8bit", ".xvid", ".bdrip", ".hdrip", ".dvdrip"
    };

    private FallbackKeyword() {
    }

    public static String resolve(String vodName, String siteName, String remarks, String episodeUrl) {
        String name = clean(vodName);
        if (validName(name, siteName)) return name;
        String fromEpisode = fromEpisode(episodeUrl);
        if (!fromEpisode.isEmpty()) return fromEpisode;
        String fromRemarks = fromRemarks(remarks);
        if (!fromRemarks.isEmpty()) return fromRemarks;
        return name;
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim();
    }

    private static boolean validName(String name, String siteName) {
        if (name.length() < 2) return false;
        if (name.contains("未找到") || name.contains("失效") || name.contains("网盘链接") || name.contains("暂无") || name.contains("不存在")) return false;
        String site = clean(siteName);
        if (!site.isEmpty() && (site.equals(name) || site.contains(name))) return false;
        return !looksLikeMediaFile(name);
    }

    private static boolean looksLikeMediaFile(String text) {
        String t = text.toUpperCase(Locale.ROOT);
        return t.contains("MB") || t.contains("GB") || t.endsWith(".MP4") || t.endsWith(".MKV") || t.endsWith(".AVI");
    }

    private static String fromRemarks(String remarks) {
        String r = clean(remarks);
        if (r.isEmpty()) return "";
        if (r.contains("未找到") || r.contains("失效") || r.contains("网盘链接") || r.contains("暂无")) return "";
        if (looksLikeMediaFile(r)) return "";
        if (r.length() < 2) return "";
        return r;
    }

    private static String fromEpisode(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        int hash = s.indexOf("__");
        if (hash > 0) s = s.substring(0, hash);
        if (s.startsWith("Q~")) s = s.substring(2);
        String lowerRaw = s.toLowerCase(Locale.ROOT);
        if (lowerRaw.startsWith("http://") || lowerRaw.startsWith("https://")) {
            int q = s.indexOf('?');
            if (q > 0) s = s.substring(0, q);
        }
        int slash = Math.max(s.lastIndexOf('/'), s.lastIndexOf('\\'));
        if (slash >= 0) s = s.substring(slash + 1);
        String lower = s.toLowerCase(Locale.ROOT);
        int dot = s.lastIndexOf('.');
        if (dot > 0 && (lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".avi")
                || lower.endsWith(".ts") || lower.endsWith(".m2ts") || lower.endsWith(".flv") || lower.endsWith(".rmvb"))) {
            s = s.substring(0, dot);
        }
        String lower2 = s.toLowerCase(Locale.ROOT);
        int cut = s.length();
        for (String token : CUT_TOKENS) {
            int idx = lower2.indexOf(token);
            if (idx > 0 && idx < cut) cut = idx;
        }
        if (cut > 0 && cut < s.length()) s = s.substring(0, cut);
        s = s.replace('.', ' ').replace('_', ' ').replace('-', ' ').replace('+', ' ');
        s = s.replaceAll("\\s+", " ").trim();
        if (s.length() < 2) return "";
        if (s.length() < 4 && s.chars().allMatch(c -> c < 128)) return "";
        return s;
    }
}
