package com.fongmi.android.tv.diag;

import androidx.media3.common.Format;
import androidx.media3.common.PlaybackException;

import com.github.catvod.crawler.SpiderDebug;

/**
 * 创维诊断探针（chuangweitest 分支专用）。
 *
 * 只记录，不参与任何播放决策；任何异常都在内部吞掉，不影响原有逻辑。
 *
 * 事件：
 *   START        播放请求发起（key / 域名 / 是否解析）
 *   FIRST-FRAME  真正出画
 *   PLAYER-ERROR ExoPlayer 的 PlaybackException（errorCode / 视频格式 / 原因链）
 *   PLAYBACK-ERROR 业务层错误（URL 空、DRM、解析失败、超时）
 *   FINISH       finish() 的完整调用栈
 *
 * 关闭：把 LOG_ACTIVE 改成 false。
 */
public final class ChuangweiProbe {

    private static final boolean LOG_ACTIVE = true;

    private ChuangweiProbe() {
    }

    public static boolean enabled() {
        try {
            return LOG_ACTIVE && SpiderDebug.isEnabled();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void startPlayer(String key, String url, boolean parse) {
        if (!enabled()) return;
        try {
            SpiderDebug.log("cw-start", "START key=%s host=%s parse=%s", key, host(url), parse);
        } catch (Throwable ignored) {
        }
    }

    public static void firstFrame(String detail) {
        if (!enabled()) return;
        try {
            SpiderDebug.log("cw-first-frame", new Signal("FIRST-FRAME " + detail));
        } catch (Throwable ignored) {
        }
    }

    public static void event(String name, String detail) {
        if (!enabled()) return;
        try {
            SpiderDebug.log("cw-probe", new Signal(name + " " + detail));
        } catch (Throwable ignored) {
        }
    }

    public static void playbackError(String msg) {
        if (!enabled()) return;
        try {
            SpiderDebug.log("cw-player-error", new Signal("PLAYBACK-ERROR " + msg));
        } catch (Throwable ignored) {
        }
    }

    public static void playerError(PlaybackException error, Format format) {
        if (!enabled() || error == null) return;
        try {
            StringBuilder sb = new StringBuilder(160);
            sb.append("PLAYER-ERROR code=").append(error.errorCode)
                    .append(" name=").append(name(error.errorCode))
                    .append(" video=").append(describe(format))
                    .append(" msg=").append(error.getMessage());
            SpiderDebug.log("cw-player-error", new Signal(sb.toString(), error));
        } catch (Throwable ignored) {
        }
    }

    public static void finishTrace(String where) {
        if (!enabled()) return;
        try {
            SpiderDebug.log("cw-finish", new Signal("FINISH " + where, new Throwable("finish-from-" + where)));
        } catch (Throwable ignored) {
        }
    }

    private static String describe(Format format) {
        if (format == null) return "none";
        try {
            return "codecs=" + format.codecs
                    + " " + format.width + "x" + format.height
                    + "@" + format.frameRate
                    + " bitrate=" + format.bitrate
                    + " color=" + format.colorInfo
                    + " mime=" + format.sampleMimeType;
        } catch (Throwable t) {
            return "unreadable";
        }
    }

    private static String host(String url) {
        if (url == null || url.isEmpty()) return "none";
        try {
            java.net.URI uri = java.net.URI.create(url);
            String host = uri.getHost();
            return host == null ? "?" : host;
        } catch (Throwable t) {
            return "?";
        }
    }

    private static String name(int code) {
        if (code == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED) return "DECODER_INIT_FAILED";
        if (code == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED) return "DECODER_QUERY_FAILED";
        if (code == PlaybackException.ERROR_CODE_DECODING_FAILED) return "DECODING_FAILED";
        if (code == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED) return "DECODING_FORMAT_UNSUPPORTED";
        if (code == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES) return "DECODING_FORMAT_EXCEEDS_CAPABILITIES";
        if (code == PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED) return "DECODING_RESOURCES_RECLAIMED";
        if (code == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED) return "VIDEO_FRAME_PROCESSING_FAILED";
        if (code == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED) return "VIDEO_FRAME_PROCESSOR_INIT_FAILED";
        if (code == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED) return "AUDIO_TRACK_INIT_FAILED";
        if (code == PlaybackException.ERROR_CODE_TIMEOUT) return "TIMEOUT";
        if (code == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED) return "IO_NETWORK_CONNECTION_FAILED";
        if (code == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT) return "IO_NETWORK_CONNECTION_TIMEOUT";
        if (code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) return "IO_BAD_HTTP_STATUS";
        if (code == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND) return "IO_FILE_NOT_FOUND";
        if (code == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED) return "PARSING_CONTAINER_MALFORMED";
        if (code == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED) return "PARSING_MANIFEST_MALFORMED";
        return "EC" + code;
    }

    /** 作为 Throwable 传给 SpiderDebug，走 critical 通道（队列紧张时优先保留），并附带调用栈。 */
    private static final class Signal extends RuntimeException {
        Signal(String message) {
            super(message);
        }

        Signal(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
