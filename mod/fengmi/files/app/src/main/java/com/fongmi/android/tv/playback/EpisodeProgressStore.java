package com.fongmi.android.tv.playback;

import android.text.TextUtils;

import androidx.media3.common.C;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.History;
import com.github.catvod.utils.Prefers;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** 按集独立保存播放进度，不改变 History 数据库结构。 */
public final class EpisodeProgressStore {

    private static final String PREFIX = "ep_prog_";

    private EpisodeProgressStore() {
    }

    private static String md5(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("MD5").digest(
                    (value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte item : digest) result.append(String.format("%02x", item));
            return result.toString();
        } catch (Throwable error) {
            return String.valueOf((value == null ? "" : value).hashCode());
        }
    }

    private static String cacheKey(String historyKey, String episodeUrl, String episodeName) {
        String id = !TextUtils.isEmpty(episodeUrl) ? episodeUrl : (episodeName == null ? "" : episodeName);
        return PREFIX + md5((historyKey == null ? "" : historyKey) + "\u0001" + id);
    }

    public static void saveCurrent(History history) {
        if (history == null) return;
        long position = history.getPosition();
        if (position <= 0 || position == C.TIME_UNSET) return;
        try {
            String key = cacheKey(history.getKey(), history.getEpisodeUrl(), history.getVodRemarks());
            Prefers.put(key, position + "\u0001" + (history.getDuration() > 0 ? history.getDuration() : 0));
        } catch (Throwable ignored) {
        }
    }

    public static void applyToHistory(History history, Episode episode) {
        if (history == null || episode == null) return;
        try {
            String key = cacheKey(history.getKey(), episode.getUrl(), episode.getName());
            String raw = Prefers.getString(key);
            if (TextUtils.isEmpty(raw)) return;
            String[] parts = raw.split("\u0001", -1);
            long position = Long.parseLong(parts[0]);
            long duration = parts.length > 1 ? Long.parseLong(parts[1]) : 0;
            if (position <= 0) return;
            history.setPosition(position);
            if (duration > 0) history.setDuration(duration);
        } catch (Throwable ignored) {
        }
    }
}
