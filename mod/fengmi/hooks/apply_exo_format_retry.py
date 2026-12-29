#!/usr/bin/env python3
"""fengmi: EXO 直播/点播播放失败（容器/清单解析不支持）时，按鱼壳做法换 MIME 重试。

鱼壳（webhtv 主分支）ExoUtil.getMimeType(errorCode)：
  ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED / CONTAINER_MALFORMED / IO_UNSPECIFIED -> application/x-mpegURL
  ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED / MANIFEST_MALFORMED -> application/octet-stream
本 hook 在 5.8.9 的 ExoPlayerEngine.handleError 里加同样逻辑：改 spec 的 format 后
setMediaItem + prepare，返回 ErrorAction.RECOVERED；同一个 PlaySpec 最多重试 3 次。
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = "app/src/main/java/com/fongmi/android/tv/player/exo/ExoPlayerEngine.java"
MARK = "// fengmi.exo.formatRetry"

OLD_FIELD = "    private PlaySpec spec;\n"
NEW_FIELD = ("    private PlaySpec spec;\n"
             "    private PlaySpec fengmiRetrySpec;\n"
             "    private int fengmiRetryCount;\n")

OLD_HANDLE = """    @Override
    public ErrorAction handleError(PlaybackException e) {
        return switch (e.errorCode) {
            case PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> seekToDefaultPosition();
            case PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> ErrorAction.REFRESH;
            default -> ErrorAction.FATAL;
        };
    }
"""

NEW_HANDLE = """    @Override
    public ErrorAction handleError(PlaybackException e) {
        // fengmi.exo.formatRetry: 容器/清单解析失败 → 换 MIME（m3u8 / octet-stream）重试
        if (spec != null) {
            if (spec != fengmiRetrySpec) {
                fengmiRetrySpec = spec;
                fengmiRetryCount = 0;
            }
            String mime = null;
            switch (e.errorCode) {
                case PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED:
                case PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED:
                case PlaybackException.ERROR_CODE_IO_UNSPECIFIED:
                    mime = androidx.media3.common.MimeTypes.APPLICATION_M3U8;
                    break;
                case PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED:
                case PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED:
                    mime = androidx.media3.common.MimeTypes.APPLICATION_OCTET_STREAM;
                    break;
                default:
                    break;
            }
            if (mime != null && !mime.equals(spec.getFormat()) && fengmiRetryCount < 3) {
                fengmiRetryCount++;
                spec.setFormat(mime);
                if (setMediaItem(spec, player.getCurrentPosition())) {
                    player.prepare();
                    return ErrorAction.RECOVERED;
                }
            }
        }
        return switch (e.errorCode) {
            case PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> seekToDefaultPosition();
            case PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> ErrorAction.REFRESH;
            default -> ErrorAction.FATAL;
        };
    }
"""


def main() -> None:
    path = ROOT / TARGET
    if not path.is_file():
        print(f"[fengmi] WARN exo format retry: missing {TARGET}")
        return
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print("[fengmi] exo format retry: already patched")
        return
    if OLD_FIELD not in text or OLD_HANDLE not in text:
        print("[fengmi] WARN exo format retry: anchor not found")
        return
    text = text.replace(OLD_FIELD, NEW_FIELD, 1)
    text = text.replace(OLD_HANDLE, NEW_HANDLE, 1)
    path.write_text(text, encoding="utf-8")
    print("[fengmi] exo format retry: patched ExoPlayerEngine")


if __name__ == "__main__":
    main()
