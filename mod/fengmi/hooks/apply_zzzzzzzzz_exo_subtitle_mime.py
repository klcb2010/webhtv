#!/usr/bin/env python3
"""fengmi: 让 EXO 认出外挂字幕的真实格式。

网盘 / 本地代理的字幕 URL 常常没有扩展名（http://127.0.0.1:1314/proxy?url=https%3A%2F%2F...ass），
有的站点还会把 ass 标成 subrip。结果是 EXO 用 SubRipParser 去解析 ASS 内容 → 一条 cue 都没有，
表现就是「EXO 完全不显示字幕」（而 MPV 侧 mpv 自己嗅探内容，正常）。
这里：
  1) TrackUtil.getSubtitleMimeType 支持在整串 URL（URL 解码后）里嗅探扩展名；
  2) 新增 TrackUtil.resolveSubtitleMimeType(format, url)：URL 明确是 ass/ssa 时优先，
     其次看 jar 给的 format 字段，再退回扩展名；
  3) MediaItemFactory.buildSubConfig 改用 resolveSubtitleMimeType。
"""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.exo-subtitle-mime"

OLD_MIME = """    public static String getSubtitleMimeType(String path) {
        if (TextUtils.isEmpty(path)) return "";
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".vtt")) return MimeTypes.TEXT_VTT;
        if (lower.endsWith(".ssa") || lower.endsWith(".ass")) return MimeTypes.TEXT_SSA;
        if (lower.endsWith(".ttml") || lower.endsWith(".xml") || lower.endsWith(".dfxp")) return MimeTypes.APPLICATION_TTML;
        return MimeTypes.APPLICATION_SUBRIP;
    }
"""

NEW_MIME = """    public static String getSubtitleMimeType(String path) {
        String detected = detectSubtitleMimeType(path);
        return detected.isEmpty() ? MimeTypes.APPLICATION_SUBRIP : detected;
    }

    // fengmi.exo-subtitle-mime: 优先看 URL 嗅探（ass/ssa），其次看 jar 给的 format 字段
    public static String resolveSubtitleMimeType(String format, String url) {
        String fromUrl = detectSubtitleMimeType(url);
        if (MimeTypes.TEXT_SSA.equals(fromUrl)) return fromUrl;
        String f = format == null ? "" : format.trim().toLowerCase(Locale.ROOT);
        if (!f.isEmpty()) {
            if (f.contains("ssa") || f.equals("ass") || f.contains("/ass") || f.contains("x-ass")) return MimeTypes.TEXT_SSA;
            if (f.contains("vtt")) return MimeTypes.TEXT_VTT;
            if (f.contains("ttml") || f.contains("dfxp")) return MimeTypes.APPLICATION_TTML;
            if (f.contains("subrip") || f.contains("srt")) return MimeTypes.APPLICATION_SUBRIP;
        }
        if (!fromUrl.isEmpty()) return fromUrl;
        return MimeTypes.APPLICATION_SUBRIP;
    }

    private static String detectSubtitleMimeType(String path) {
        if (TextUtils.isEmpty(path)) return "";
        String text = path.toLowerCase(Locale.ROOT);
        try {
            text = java.net.URLDecoder.decode(text, "UTF-8");
        } catch (Throwable ignored) {
        }
        if (hasSubtitleExtension(text, "ssa") || hasSubtitleExtension(text, "ass")) return MimeTypes.TEXT_SSA;
        if (hasSubtitleExtension(text, "vtt")) return MimeTypes.TEXT_VTT;
        if (hasSubtitleExtension(text, "ttml") || hasSubtitleExtension(text, "dfxp") || hasSubtitleExtension(text, "xml")) return MimeTypes.APPLICATION_TTML;
        if (hasSubtitleExtension(text, "srt")) return MimeTypes.APPLICATION_SUBRIP;
        return "";
    }

    private static boolean hasSubtitleExtension(String text, String ext) {
        String needle = "." + ext;
        int idx = text.indexOf(needle);
        while (idx >= 0) {
            int end = idx + needle.length();
            char c = end < text.length() ? text.charAt(end) : 0;
            if (c == 0 || !Character.isLetterOrDigit(c)) return true;
            idx = text.indexOf(needle, idx + 1);
        }
        return false;
    }
"""

OLD_SUBCONFIG = '        if (TextUtils.isEmpty(mimeType)) mimeType = TrackUtil.getSubtitleMimeType(sub.getUri().getPath());\n'
NEW_SUBCONFIG = '        mimeType = TrackUtil.resolveSubtitleMimeType(mimeType, sub.getUri().toString() + " " + sub.getUrl()); // ' + MARK + '\n'


def patch(rel: str, old: str, new: str, label: str) -> None:
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit(f"[exo-mime] missing {rel}")
    text = path.read_text(encoding="utf-8")
    if MARK in text and new.strip() in text:
        print(f"[exo-mime] {label} already patched")
        return
    if text.count(old) != 1:
        raise SystemExit(f"[exo-mime] {label} anchor count={text.count(old)}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")
    print(f"[exo-mime] {label} patched")


def main() -> None:
    patch(
        "app/src/main/java/com/fongmi/android/tv/player/track/TrackUtil.java",
        OLD_MIME,
        NEW_MIME,
        "TrackUtil.getSubtitleMimeType",
    )
    patch(
        "app/src/main/java/com/fongmi/android/tv/player/media/MediaItemFactory.java",
        OLD_SUBCONFIG,
        NEW_SUBCONFIG,
        "MediaItemFactory.buildSubConfig",
    )
    print("[exo-mime] done")


if __name__ == "__main__":
    main()
