package com.fongmi.android.tv.player.subtitle;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;

import com.fongmi.android.tv.utils.ModDebugLog;

import java.util.Locale;

/**
 * fengmi: EXO 字幕轨兜底。
 *
 * <p>1) 把当前所有文本轨（mime / 语言 / 名称 / 是否选中）写进 mod.log，便于定位“EXO 不出字幕”；</p>
 * <p>2) 若存在文本轨但一条都没被 DefaultTrackSelector 选中（例如 flag/lang 不满足自动选轨条件），
 * 强制覆盖选中评分最高的一条（优先中文 / ASS / SRT）。</p>
 */
public final class ExoSubtitleFix {

    private static long lastForceAt;

    private ExoSubtitleFix() {}

    public static void onTracks(Player player, Tracks tracks) {
        try {
            if (player == null || tracks == null) return;
            int total = 0;
            boolean anySelected = false;
            StringBuilder dump = new StringBuilder();
            Tracks.Group bestGroup = null;
            int bestIndex = -1;
            int bestScore = Integer.MIN_VALUE;
            for (Tracks.Group group : tracks.getGroups()) {
                if (group.getType() != C.TRACK_TYPE_TEXT) continue;
                for (int i = 0; i < group.length; i++) {
                    Format format = group.getTrackFormat(i);
                    boolean selected = group.isTrackSelected(i);
                    total++;
                    if (selected) anySelected = true;
                    dump.append(" [").append(format.sampleMimeType).append('|').append(format.language)
                            .append('|').append(format.label).append('|').append(selected ? "SEL" : "-").append(']');
                    int score = score(format);
                    if (score > bestScore) {
                        bestScore = score;
                        bestGroup = group;
                        bestIndex = i;
                    }
                }
            }
            ModDebugLog.i("ExoSubtitle", "textTracks=" + total + " selected=" + anySelected + dump);
            if (total > 0 && !anySelected && bestGroup != null) {
                long now = System.currentTimeMillis();
                if (now - lastForceAt < 2500L) return;
                lastForceAt = now;
                player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                        .setOverrideForType(new TrackSelectionOverride(bestGroup.getMediaTrackGroup(), bestIndex)).build());
                ModDebugLog.i("ExoSubtitle", "force select text track idx=" + bestIndex + " score=" + bestScore);
            }
        } catch (Throwable t) {
            ModDebugLog.w("ExoSubtitle", "fix failed: " + t);
        }
    }

    private static int score(Format format) {
        int score = 0;
        String mime = format.sampleMimeType == null ? "" : format.sampleMimeType.toLowerCase(Locale.ROOT);
        if (mime.contains("ssa")) score += 60;
        else if (mime.contains("subrip")) score += 40;
        else if (mime.contains("vtt")) score += 30;
        String lang = format.language == null ? "" : format.language.toLowerCase(Locale.ROOT);
        if (lang.startsWith("zh") || lang.equals("chi") || lang.equals("zho") || lang.equals("chs") || lang.equals("cht")) score += 100;
        if (lang.contains("hans") || lang.equals("zh-cn") || lang.equals("chs")) score += 20;
        if (format.label != null && (format.label.contains("中") || format.label.toLowerCase(Locale.ROOT).contains("chs"))) score += 10;
        return score;
    }
}
