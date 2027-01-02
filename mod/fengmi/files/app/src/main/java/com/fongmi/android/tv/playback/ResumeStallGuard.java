package com.fongmi.android.tv.playback;

import androidx.media3.common.C;

import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.player.PlayerManager;
import com.fongmi.android.tv.player.media.PlaySpec;
import com.fongmi.android.tv.utils.ModDebugLog;

/**
 * fengmi: 续播（历史记录带起播定位）卡住时的兜底。
 *
 * <p>从历史记录进播放会带着上次的播放位置起播；网盘线路在这个位置上 seek 时
 * 预读 + cues 探测可能超过 15 秒的起播超时，于是触发「播放超时 → 自动换源」。
 * 这里在超时时刻把「同一条线路、同一个 PlaySpec」从 0 重来一次（顺带清掉预读），
 * 能播就播，不再直接换源；再失败才照旧上报错误走换源。</p>
 */
public final class ResumeStallGuard {

    private static final String TAG = "Play";
    /** 小于这个起播位置都不算「续播」 */
    private static final long RESUME_THRESHOLD_MS = 5000L;

    private static volatile long startPositionMs = C.TIME_UNSET;
    private static volatile long timeoutMs = Constant.TIMEOUT_PLAY;
    private static volatile boolean retried;
    private static volatile boolean retrying;

    private ResumeStallGuard() {
    }

    public static void onStart(PlaySpec spec, long positionMs, long timeout, boolean newMedia) {
        try {
            if (!retrying) retried = false;
            retrying = false;
            startPositionMs = positionMs;
            timeoutMs = timeout;
            ModDebugLog.i(TAG, "start newMedia=" + newMedia + " pos=" + positionMs + " timeout=" + timeout
                    + " key=" + (spec == null ? "" : spec.getKey()) + " url=" + describeUrl(spec));
        } catch (Throwable ignored) {
        }
    }

    /** @return true 表示已自行同源重试，不再上报播放超时错误 */
    public static boolean handleTimeout(PlayerManager manager, PlaySpec spec) {
        try {
            long pos = startPositionMs;
            if (manager == null || spec == null || spec.getUrl() == null) {
                ModDebugLog.i(TAG, "timeout give up: no spec");
                return false;
            }
            if (retried || pos == C.TIME_UNSET || pos <= RESUME_THRESHOLD_MS) {
                ModDebugLog.i(TAG, "timeout give up pos=" + pos + " retried=" + retried);
                return false;
            }
            retried = true;
            retrying = true;
            ModDebugLog.i(TAG, "timeout at resume pos=" + pos + " -> retry same source from 0");
            manager.clearPreload();
            manager.start(spec, Math.max(timeoutMs, Constant.TIMEOUT_PLAY), 0);
            return true;
        } catch (Throwable e) {
            ModDebugLog.w(TAG, "resume retry failed: " + e);
            return false;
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
