package com.fongmi.android.tv.playback;

import android.text.TextUtils;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.bean.History;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Sub;
import com.fongmi.android.tv.utils.ModDebugLog;
import com.github.catvod.utils.Prefers;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.MessageDigest;

/** Remembers a manually selected external subtitle for the same episode. */
public final class SubtitleRestoreCoordinator {

    private static final String TAG = "SubRestore";
    private static final String PREFIX = "fengmi_external_sub_";

    private SubtitleRestoreCoordinator() {
    }

    public static void remember(History history, Sub sub) {
        if (history == null || sub == null || TextUtils.isEmpty(sub.getUrl())) return;
        try {
            Sub durable = makeDurable(sub);
            SubtitleSource source = new SubtitleSource(
                    durable.getName(), durable.getUrl(), durable.getLang(),
                    durable.getFormat(), history.getEpisodeUrl(), episodeId(history.getEpisodeUrl()));
            Prefers.put(key(history.getKey()), App.gson().toJson(source));
            ModDebugLog.i(TAG, "remember name=" + durable.getName() + " lang=" + durable.getLang()
                    + " fmt=" + durable.getFormat() + " ep=" + source.episodeId + " url=" + durable.getUrl());
        } catch (Throwable e) {
            ModDebugLog.w(TAG, "remember failed: " + e);
        }
    }

    /**
     * fengmi: 把上次为这一集选过的外挂字幕加回 result（必须在 startPlayer 之前调用），
     * 并给它打 DEFAULT 标记，保证进入播放就选中它。返回恢复出来的 Sub，没有则 null。
     */
    public static Sub restore(History history, Result result) {
        if (history == null || result == null) return null;
        try {
            String json = Prefers.getString(key(history.getKey()));
            if (TextUtils.isEmpty(json)) return null;
            SubtitleSource source = App.gson().fromJson(json, SubtitleSource.class);
            if (source == null || TextUtils.isEmpty(source.url)) return null;
            String savedId = !TextUtils.isEmpty(source.episodeId) ? source.episodeId : episodeId(source.episodeUrl);
            String currentId = episodeId(history.getEpisodeUrl());
            if (!savedId.isEmpty() && !currentId.isEmpty() && !savedId.equalsIgnoreCase(currentId)) {
                ModDebugLog.i(TAG, "restore skip: episode changed saved=" + savedId + " cur=" + currentId);
                return null;
            }
            if (!source.url.contains("://") && !new File(source.url).isFile()) {
                ModDebugLog.w(TAG, "restore skip: file missing " + source.url);
                return null;
            }
            Sub sub = Sub.from(source.name, source.url, source.lang, source.format);
            sub.setFlag(androidx.media3.common.C.SELECTION_FLAG_DEFAULT);
            result.addSub(sub);
            ModDebugLog.i(TAG, "restore hit name=" + source.name + " url=" + source.url);
            return sub;
        } catch (Throwable e) {
            ModDebugLog.w(TAG, "restore failed: " + e);
            return null;
        }
    }

    private static Sub makeDurable(Sub sub) {
        String url = sub.getUrl();
        if (url.contains("://")) return sub;
        File source = new File(url);
        if (!source.isFile()) return sub;
        try {
            File directory = new File(App.get().getFilesDir(), "subtitle-restore");
            if (!directory.isDirectory() && !directory.mkdirs()) return sub;
            File target = new File(directory, digest(url) + "_" + source.getName());
            if (!target.isFile() || target.length() != source.length()) {
                try (FileInputStream input = new FileInputStream(source);
                     FileOutputStream output = new FileOutputStream(target)) {
                    byte[] buffer = new byte[64 * 1024];
                    int count;
                    while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                    output.getFD().sync();
                }
            }
            return target.isFile() ? Sub.from(sub.getName(), target.getAbsolutePath(),
                    sub.getLang(), sub.getFormat()) : sub;
        } catch (Throwable ignored) {
            return sub;
        }
    }

    /**
     * fengmi: 集的稳定标识。站点给的 episodeUrl 尾部常带每次解析都变的随机 token
     * （如 Q~E01.mov__8f3a…+12da3df4a569+…），整串比较会把同一集判成「换了集」，
     * 这里只取集 id 部分：去 + 之后的站点/视频参数，再去 __ 之后的名称哈希。
     */
    private static String episodeId(String url) {
        if (TextUtils.isEmpty(url)) return "";
        String value = url.trim();
        if (value.startsWith("source://")) {
            int index = value.indexOf("id=");
            if (index >= 0) {
                String rest = value.substring(index + 3);
                int end = rest.indexOf('&');
                return end >= 0 ? rest.substring(0, end) : rest;
            }
        }
        int plus = value.indexOf('+');
        if (plus > 0) value = value.substring(0, plus);
        int sep = value.indexOf("__");
        if (sep > 0) value = value.substring(0, sep);
        return value;
    }

    private static String key(String historyKey) {
        return PREFIX + digest(historyKey == null ? "" : historyKey);
    }

    private static String digest(String value) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) out.append(String.format(java.util.Locale.ROOT, "%02x", b));
            return out.toString();
        } catch (Throwable ignored) {
            return Integer.toHexString(value.hashCode());
        }
    }

    private static final class SubtitleSource {
        final String name;
        final String url;
        final String lang;
        final String format;
        final String episodeUrl;
        final String episodeId;

        SubtitleSource(String name, String url, String lang, String format, String episodeUrl, String episodeId) {
            this.name = name;
            this.url = url;
            this.lang = lang;
            this.format = format;
            this.episodeUrl = episodeUrl;
            this.episodeId = episodeId;
        }
    }
}
