#!/usr/bin/env python3
"""Apply display-aware MPV HDR and decoder defaults through the 5.8.9 API."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = ROOT / "app/src/main/java/com/fongmi/android/tv/player/mpv/MpvUtil.java"
MARKER = "FENGMI_MPV_DEFAULTS_V2"

OPTIONS = (
    # Hardware decode is opt-in-safe: MPV falls back to software when the
    # device decoder cannot safely handle the stream.
    ("hwdec", "auto-safe"),
    # Let MPV select the display/output color space. Do not force BT.709:
    # that would unnecessarily tone-map HDR content on HDR-capable displays.
    ("tone-mapping", "auto"),
    ("target-prim", "auto"),
    ("target-trc", "auto"),
    ("target-peak", "auto"),
    ("hdr-compute-peak", "yes"),
    ("gamut-mapping-mode", "perceptual"),
    ("video-sync", "audio"),
    ("cache", "yes"),
    ("cache-secs", "10"),
    ("demuxer-max-bytes", "52428800"),
    ("demuxer-max-back-bytes", "20971520"),
    ("demuxer-thread", "yes"),
    ("ffmpeg-threads", "3"),
)


def main() -> None:
    if not TARGET.is_file():
        raise SystemExit(f"[mpv-defaults] missing target: {TARGET}")
    text = TARGET.read_text(encoding="utf-8")
    if MARKER in text:
        print("[mpv-defaults] already applied")
        return

    anchor = '        builder.addPreInitStringOption("proxy-url", "http://127.0.0.1:" + Proxy.getPort() + "/proxy?");'
    if text.count(anchor) != 1:
        raise SystemExit(f"[mpv-defaults] proxy anchor count={text.count(anchor)}")

    lines = [
        "",
        f"        // {MARKER}: EXO remains the default engine; these apply only when MPV is selected.",
        "        addFengmiMpvDefaults(builder);",
    ]
    text = text.replace(anchor, anchor + "\n".join(lines), 1)

    method_anchor = "    public static List<MpvScripts.Item> readScripts() {"
    if text.count(method_anchor) != 1:
        raise SystemExit(f"[mpv-defaults] method anchor count={text.count(method_anchor)}")
    method = [
        "    private static void addFengmiMpvDefaults(MpvPlayerConfig.Builder builder) {",
        "        // Honor the per-engine audio decoder preference; keep hardware as the default order.",
        "        String audioDecoderOrder = PlayerSetting.getDecoderMode(PlayerSetting.ENGINE_MPV, C.TRACK_TYPE_AUDIO) == androidx.media3.common.DecoderMode.SOFTWARE",
        '                ? "lavc,aac_mediacodec,mp3_mediacodec,amrnb_mediacodec,amrwb_mediacodec"',
        '                : "aac_mediacodec,mp3_mediacodec,amrnb_mediacodec,amrwb_mediacodec";',
        '        builder.addPreInitStringOption("ad", audioDecoderOrder);',
        "        // Pre-init defaults; mpv.conf remains available for user overrides.",
    ]
    for key, value in OPTIONS:
        method.append(f'        builder.addPreInitStringOption("{key}", "{value}");')
    method.extend(["    }", ""])
    text = text.replace(method_anchor, "\n".join(method) + method_anchor, 1)

    TARGET.write_text(text, encoding="utf-8")
    check = TARGET.read_text(encoding="utf-8")
    if check.count(MARKER) != 1 or "addFengmiMpvDefaults(builder);" not in check:
        raise SystemExit("[mpv-defaults] post-write verification failed")
    print(f"[mpv-defaults] applied {len(OPTIONS)} MPV defaults; EXO default unchanged")


if __name__ == "__main__":
    main()
