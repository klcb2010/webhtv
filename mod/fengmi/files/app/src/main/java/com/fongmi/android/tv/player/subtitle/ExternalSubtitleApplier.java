package com.fongmi.android.tv.player.subtitle;

import android.text.TextUtils;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.bean.Sub;
import com.fongmi.android.tv.bean.Track;
import com.fongmi.android.tv.player.PlayerManager;
import com.fongmi.android.tv.player.track.TrackUtil;
import com.fongmi.android.tv.utils.ModDebugLog;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * fengmi: 外挂字幕挂载（射手 / 迅雷）后的统一收尾。
 *
 * <p>1) 调用 {@link PlayerManager#setSub(Sub)} 挂载字幕；</p>
 * <p>2) 之后在若干延时点扫描文本轨，把刚挂上去的外挂轨列出来（写 mod.log），
 * 若它已经在轨列表里但没被选中（EXO 重载后/MPV 轨晚出现），则主动选中它。</p>
 */
public final class ExternalSubtitleApplier {

    private static final String TAG = "ExtSub";
    private static final long[] DELAYS = {500L, 1500L, 3000L, 6000L, 10000L, 15000L};
    private static final long[] RESTORE_DELAYS = {600L, 1500L, 3000L, 6000L};
    private static final long[] SWITCH_DELAYS = {500L, 1500L, 3000L, 6000L, 10000L};

    /** 最近一次挂载/恢复的外挂字幕：切换解码后重新选中时用。 */
    private static volatile Sub last;

    private ExternalSubtitleApplier() {
    }

    public static void apply(PlayerManager player, Sub sub, String source) {
        if (player == null || sub == null || sub.isEmpty()) return;
        last = sub;
        ModDebugLog.i(TAG, "apply src=" + source + " name=" + sub.getName() + " lang=" + sub.getLang()
                + " fmt=" + sub.getFormat() + " url=" + sub.getUrl());
        try {
            player.setSub(sub);
        } catch (Throwable e) {
            ModDebugLog.w(TAG, "setSub failed src=" + source + " err=" + e);
            return;
        }
        selectLater(player, sub, source);
    }

    /**
     * fengmi: 只在若干延时点扫描文本轨并选中指定外挂字幕（不再调用 setSub / 不重载播放）。
     * 用于「上次播放选过的外挂字幕」在重新进入播放时自动恢复选中。
     */
    public static void selectLater(PlayerManager player, Sub sub, String source) {
        if (player == null || sub == null || sub.isEmpty()) return;
        last = sub;
        ModDebugLog.i(TAG, "selectLater src=" + source + " name=" + sub.getName() + " url=" + sub.getUrl());
        for (long delay : RESTORE_DELAYS) {
            final long at = delay;
            App.post(() -> select(player, sub, source, at), delay);
        }
    }

    /**
     * fengmi: 切换解码（EXO ↔ MPV）后引擎重建，外挂字幕虽然还在 spec.subs 里，
     * 但新引擎默认会选中内嵌轨（或没选中任何轨），表现为「已下载的字幕消失」。
     * 这里把最近一次挂载/恢复的外挂字幕延时重新选中。
     */
    public static void afterEngineSwitch(PlayerManager player) {
        Sub sub = last;
        if (player == null) return;
        ModDebugLog.i(TAG, "engineSwitch reschedule has=" + (sub != null));
        if (sub == null || sub.isEmpty()) return;
        for (long delay : SWITCH_DELAYS) {
            final long at = delay;
            App.post(() -> select(player, sub, "decode", at), delay);
        }
    }

    private static void select(PlayerManager player, Sub sub, String source, long delay) {
        try {
            if (player == null || player.isReleased() || player.isEmpty()) return;
            Tracks tracks = player.getCurrentTracks();
            Tracks.Group matchedGroup = null;
            int matchedIndex = -1;
            boolean matchedSelected = false;
            int total = 0;
            StringBuilder dump = new StringBuilder();
            String wantedId = "external:" + UUID.nameUUIDFromBytes(sub.getUrl().getBytes(StandardCharsets.UTF_8));
            for (Tracks.Group group : tracks.getGroups()) {
                if (group.getType() != C.TRACK_TYPE_TEXT) continue;
                for (int i = 0; i < group.length; i++) {
                    Format format = group.getTrackFormat(i);
                    boolean selected = group.isTrackSelected(i);
                    total++;
                    dump.append(" [").append(format.label).append('|').append(format.language).append('|')
                            .append(format.sampleMimeType).append(selected ? "|SEL" : "|-").append(']');
                    if (matchedGroup == null && matches(sub, wantedId, format)) {
                        matchedGroup = group;
                        matchedIndex = i;
                        matchedSelected = selected;
                    }
                }
            }
            ModDebugLog.i(TAG, "tracks @" + delay + " src=" + source + " text=" + total
                    + " match=" + (matchedGroup != null) + " selected=" + matchedSelected + dump);
            if (matchedGroup != null && !matchedSelected) {
                Track track = TrackUtil.fromSelection(tracks,
                        new TrackSelectionOverride(matchedGroup.getMediaTrackGroup(), matchedIndex), Track.ROLE_PRIMARY);
                if (track != null) {
                    track.setSelected(true);
                    track.setRole(Track.ROLE_PRIMARY);
                    player.setTrack(track);
                    ModDebugLog.i(TAG, "select external @" + delay + " name=" + track.getName());
                }
            }
        } catch (Throwable e) {
            ModDebugLog.w(TAG, "select err @" + delay + " src=" + source + " err=" + e);
        }
    }

    private static boolean matches(Sub sub, String wantedId, Format format) {
        String id = format.id == null ? "" : format.id;
        if (id.startsWith("external:") && id.equals(wantedId)) return true;
        String name = sub.getName();
        String label = format.label == null ? "" : format.label;
        if (TextUtils.isEmpty(name) || TextUtils.isEmpty(label)) return false;
        return name.equals(label) || name.equalsIgnoreCase(label);
    }
}
