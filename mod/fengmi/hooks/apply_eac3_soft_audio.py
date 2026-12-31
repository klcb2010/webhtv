#!/usr/bin/env python3
"""Port E-AC3/AC3 FFmpeg soft decode to the FongMi 5.8.9 Exo renderer pipeline."""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.eac3-soft-decode"

def replace_once(text, old, new, label):
    n = text.count(old)
    if n != 1:
        raise SystemExit(f"[eac3-soft] {label} anchor count={n}")
    return text.replace(old, new, 1)

def patch_exo_util():
    path = ROOT / "app/src/main/java/com/fongmi/android/tv/player/exo/ExoUtil.java"
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        return
    text = replace_once(
        text,
        "            setAudioPassthroughEnabled(OutputSetting.isAudioPassThrough());",
        "            setAudioPassthroughEnabled(OutputSetting.isAudioPassThrough() && !com.fongmi.android.tv.setting.Setting.isEac3SoftDecode()); // " + MARK,
        "passthrough gate",
    )
    old = """            super.buildAudioRenderers(context, extensionRendererMode, mediaCodecSelector, false, audioSink, eventHandler, eventListener, out);"""
    new = """            // " + MARK + ": skip MediaCodec only for AC3/E-AC3 family; FFmpeg extension renderer handles PCM decode.
            androidx.media3.exoplayer.mediacodec.MediaCodecSelector selector = (mimeType, secure, tunneling) -> {
                if (com.fongmi.android.tv.setting.Setting.isEac3SoftDecode()
                        && (MimeTypes.AUDIO_E_AC3.equals(mimeType)
                        || MimeTypes.AUDIO_AC3.equals(mimeType)
                        || MimeTypes.AUDIO_E_AC3_JOC.equals(mimeType))) {
                    return java.util.List.of();
                }
                return mediaCodecSelector.getDecoderInfos(mimeType, secure, tunneling);
            };
            super.buildAudioRenderers(context, extensionRendererMode, selector, false, audioSink, eventHandler, eventListener, out);"""
    text = replace_once(text, old, new, "audio renderer selector")
    path.write_text(text, encoding="utf-8")

def patch_session():
    path = ROOT / "app/src/main/java/com/fongmi/android/tv/player/exo/ExoPlayerSession.java"
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        return
    text = replace_once(
        text,
        "        this.audioPassThrough = OutputSetting.isAudioPassThrough();",
        "        this.audioPassThrough = isEffectiveAudioPassThrough();",
        "initial passthrough state",
    )
    text = replace_once(
        text,
        "    boolean hasPlaybackSettingsChanged() {\n        boolean outputChanged = isTunnelingEnabled() != OutputSetting.isTunnelingEnabled() || audioPassThrough != OutputSetting.isAudioPassThrough() || dolbyVisionOutputPolicy != OutputSetting.getDolbyVisionOutputPolicy();",
        "    boolean hasPlaybackSettingsChanged() {\n        boolean outputChanged = isTunnelingEnabled() != OutputSetting.isTunnelingEnabled() || audioPassThrough != isEffectiveAudioPassThrough() || dolbyVisionOutputPolicy != OutputSetting.getDolbyVisionOutputPolicy();",
        "playback setting comparison",
    )
    text = replace_once(
        text,
        "    void setAudioPassThrough(boolean enabled) {\n        if (audioPassThrough == enabled) return;\n        preloadManager.setAudioPassthroughEnabled(enabled);\n        player.setAudioPassthroughEnabled(enabled);\n        audioPassThrough = enabled;\n    }",
        "    void setAudioPassThrough(boolean enabled) {\n        boolean effective = enabled && !com.fongmi.android.tv.setting.Setting.isEac3SoftDecode();\n        if (audioPassThrough == effective) return;\n        preloadManager.setAudioPassthroughEnabled(effective);\n        player.setAudioPassthroughEnabled(effective);\n        audioPassThrough = effective;\n    }",
        "runtime passthrough setter",
    )
    anchor = "    boolean hasSettingsChanged() {"
    method = """    private boolean isEffectiveAudioPassThrough() {
        return OutputSetting.isAudioPassThrough() && !com.fongmi.android.tv.setting.Setting.isEac3SoftDecode();
    }

"""
    text = replace_once(text, anchor, method + anchor, "effective passthrough helper")
    text = text.replace("final class ExoPlayerSession {", "final class ExoPlayerSession { // " + MARK, 1)
    path.write_text(text, encoding="utf-8")

def main():
    patch_exo_util()
    patch_session()
    print("[eac3-soft] EXO E-AC3/AC3 FFmpeg soft decode wired")
if __name__ == "__main__":
    main()
