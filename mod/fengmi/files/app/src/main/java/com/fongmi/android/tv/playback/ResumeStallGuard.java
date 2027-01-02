package com.fongmi.android.tv.playback;

import com.fongmi.android.tv.player.media.PlaySpec;
import com.fongmi.android.tv.utils.ModDebugLog;

/**
 * fengmi: 起播（含历史续播位置 / 切换解码后的当前位置）诊断日志。
 *
 * <p>只在 PlayerManager.startMediaItem 入口记一行，方便对照「带位置起播是否卡住、是否超时」
 * （日志 tag=Play）。不做任何「超时后从头重来」之类的干预——续播卡住的根因是 EXO 对 HTTP MKV
 * 建不出可 seek 的 SeekMap（MatroskaExtractor 被设了 FLAG_DEFER_SEEK_FOR_CUES），
 * 已在 apply_zzzzzzzzzzzzzz_exo_seek_cues.py 里从 extractor flags 上修掉。</p>
 */
public final class ResumeStallGuard {

    private static final String TAG = "Play";

    private ResumeStallGuard() {
    }

    public static void onStart(PlaySpec spec, long positionMs, long timeout, boolean newMedia) {
        try {
            ModDebugLog.i(TAG, "start newMedia=" + newMedia + " pos=" + positionMs + " timeout=" + timeout
                    + " key=" + (spec == null ? "" : spec.getKey()) + " url=" + describeUrl(spec));
        } catch (Throwable ignored) {
        }
    }

    private static String describeUrl(PlaySpec spec) {
        if (spec == null) return "";
        String url = spec.getUrl();
        if (url == null) return "";
        int query = url.indexOf('?');
        String base = query > 0 ? url.substring(0, query) : url;
        return base.length() > 120 ? base.substring(0, 120) : base;
    }
}
