package com.fongmi.android.tv.playback;

import android.text.TextUtils;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.bean.History;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Sub;
import com.github.catvod.utils.Prefers;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.MessageDigest;

/** Remembers a manually selected external subtitle for the same episode. */
public final class SubtitleRestoreCoordinator {

    private static final String PREFIX = "fengmi_external_sub_";

    private SubtitleRestoreCoordinator() {
    }

    public static void remember(History history, Sub sub) {
        if (history == null || sub == null || TextUtils.isEmpty(sub.getUrl())) return;
        try {
            Sub durable = makeDurable(sub);
            SubtitleSource source = new SubtitleSource(
                    durable.getName(), durable.getUrl(), durable.getLang(),
                    durable.getFormat(), history.getEpisodeUrl());
            Prefers.put(key(history.getKey()), App.gson().toJson(source));
        } catch (Throwable ignored) {
        }
    }

    public static void restore(History history, Result result) {
        if (history == null || result == null) return;
        try {
            String json = Prefers.getString(key(history.getKey()));
            if (TextUtils.isEmpty(json)) return;
            SubtitleSource source = App.gson().fromJson(json, SubtitleSource.class);
            if (source == null || TextUtils.isEmpty(source.url)) return;
            String savedEpisode = source.episodeUrl == null ? "" : source.episodeUrl;
            String currentEpisode = history.getEpisodeUrl();
            if (!savedEpisode.isEmpty() && !currentEpisode.isEmpty()
                    && !savedEpisode.equals(currentEpisode)) return;
            if (!source.url.contains("://") && !new File(source.url).isFile()) return;
            result.addSub(Sub.from(source.name, source.url, source.lang, source.format));
        } catch (Throwable ignored) {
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

        SubtitleSource(String name, String url, String lang, String format, String episodeUrl) {
            this.name = name;
            this.url = url;
            this.lang = lang;
            this.format = format;
            this.episodeUrl = episodeUrl;
        }
    }
}
