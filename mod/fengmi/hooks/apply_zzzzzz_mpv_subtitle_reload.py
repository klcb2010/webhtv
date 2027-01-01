#!/usr/bin/env python3
"""fengmi: MPV 字幕字体/字体目录在运行期改动后必须 sub-reload 才生效；
并在 EXO 的 libass 字幕链路上补诊断日志（ModDebugLog），便于实机定位。"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.mpv-subtitle-reload"


def patch(rel: str, old: str, new: str, label: str, mark: str) -> None:
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit(f"[mpv-subtitle-reload] missing {rel}")
    text = path.read_text(encoding="utf-8")
    if mark in text:
        print(f"[mpv-subtitle-reload] already patched {label}")
        return
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"[mpv-subtitle-reload] {label}: anchor count={count}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")
    print(f"[mpv-subtitle-reload] patched {label}")


def patch_mpv() -> None:
    patch(
        "app/src/main/java/com/fongmi/android/tv/player/mpv/MpvUtil.java",
        "    public static void applySubtitleStyle(MpvPlayer player) {\n"
        "        player.setSubtitleOptions(buildSubtitleOptions(SubtitleSetting.getFont()));\n"
        "    }",
        "    public static void applySubtitleStyle(MpvPlayer player) {\n"
        "        player.setSubtitleOptions(buildSubtitleOptions(SubtitleSetting.getFont()));\n"
        "        com.fongmi.android.tv.player.mpv.MpvCommand.reloadSubtitles(player, 350L); // " + MARK + "\n"
        "    }",
        "MpvUtil.applySubtitleStyle",
        MARK,
    )
    patch(
        "app/src/main/java/com/fongmi/android/tv/player/mpv/MpvPlayerEngine.java",
        "    public void onTracksChanged(@NonNull Tracks tracks) {\n"
        "        effect.applyVideoEffect();\n"
        "    }",
        "    public void onTracksChanged(@NonNull Tracks tracks) {\n"
        "        effect.applyVideoEffect();\n"
        "        com.fongmi.android.tv.player.mpv.MpvCommand.reloadSubtitles(player, 450L); // " + MARK + "\n"
        "    }",
        "MpvPlayerEngine.onTracksChanged",
        MARK,
    )


def patch_exo_diag() -> None:
    patch(
        "app/src/main/java/androidx/media3/exoplayer/libass/LibassPlaybackSession.java",
        "    this.available = LibassLibrary.isEnabled() && LibassLibrary.isNativeAvailable();\n",
        "    this.available = LibassLibrary.isEnabled() && LibassLibrary.isNativeAvailable();\n"
        "    com.fongmi.android.tv.utils.ModDebugLog.i(\"ExoSubtitle\", \"session available=\" + this.available"
        " + \" enabled=\" + LibassLibrary.isEnabled() + \" native=\" + LibassLibrary.isNativeAvailable()"
        " + \" fontFamily=\" + defaultFontFamily + \" fontsDir=\" + fontsDirectory); // fengmi.exo-subtitle-diag\n",
        "LibassPlaybackSession.available",
        "fengmi.exo-subtitle-diag",
    )
    patch(
        "app/src/main/java/androidx/media3/exoplayer/libass/LibassPlaybackSession.java",
        "  @Nullable\n  private static Format findSelectedAssFormat(Tracks tracks) {\n",
        "  @Nullable\n  private static Format findSelectedAssFormat(Tracks tracks) {\n"
        "    Format fengmiFound = findSelectedAssFormat0(tracks);\n"
        "    com.fongmi.android.tv.utils.ModDebugLog.i(\"ExoSubtitle\", \"activeTracks ass=\" + (fengmiFound == null"
        " ? \"none\" : fengmiFound.sampleMimeType + \"/\" + fengmiFound.language));\n"
        "    return fengmiFound;\n"
        "  }\n\n"
        "  private static Format findSelectedAssFormat0(Tracks tracks) {\n",
        "LibassPlaybackSession.findSelectedAssFormat",
        "fengmiFound",
    )
    patch(
        "app/src/main/java/androidx/media3/ui/libass/LibassPlayerViewController.java",
        "  private void attachOverlay(PlayerView playerView) {\n"
        "    if (subtitleOverlay != null) {\n"
        "      return;\n"
        "    }\n"
        "    try {\n"
        "      if (!playbackSession.isAvailable()) {\n"
        "        return;\n"
        "      }\n"
        "      View view = playbackSession.attachSubtitleView(playerView.getContext());\n"
        "      playerView.addView(view, new FrameLayout.LayoutParams(-1, -1));\n"
        "      subtitleOverlay = view;\n"
        "    } catch (Throwable ignored) {\n"
        "      subtitleOverlay = null;\n"
        "    }\n"
        "  }",
        "  private void attachOverlay(PlayerView playerView) {\n"
        "    if (subtitleOverlay != null) {\n"
        "      return;\n"
        "    }\n"
        "    try {\n"
        "      if (!playbackSession.isAvailable()) {\n"
        "        com.fongmi.android.tv.utils.ModDebugLog.i(\"ExoSubtitle\", \"overlay skipped: session unavailable\");\n"
        "        return;\n"
        "      }\n"
        "      View view = playbackSession.attachSubtitleView(playerView.getContext());\n"
        "      playerView.addView(view, new FrameLayout.LayoutParams(-1, -1));\n"
        "      view.bringToFront();\n"
        "      subtitleOverlay = view;\n"
        "      com.fongmi.android.tv.utils.ModDebugLog.i(\"ExoSubtitle\", \"overlay attached \" + view.getClass().getName());\n"
        "    } catch (Throwable e) {\n"
        "      com.fongmi.android.tv.utils.ModDebugLog.w(\"ExoSubtitle\", \"overlay attach failed: \" + e);\n"
        "      subtitleOverlay = null;\n"
        "    }\n"
        "  }",
        "LibassPlayerViewController.attachOverlay",
        "overlay attach failed",
    )

    patch(
        "app/src/main/java/com/fongmi/android/tv/ui/dialog/ExternalFontSelector.java",
        "    private void onLoaded(List<ExternalFont.Entry> entries) {\n"
        "        loading = false;\n"
        "        if (group == null) return;\n",
        "    private void onLoaded(List<ExternalFont.Entry> entries) {\n"
        "        loading = false;\n"
        "        try { java.io.File fengmiDir = ExternalFont.getDirectory(); java.io.File[] fengmiFiles = fengmiDir.listFiles();"
        " com.fongmi.android.tv.utils.ModDebugLog.i(\"ExoSubtitle\", \"font entries=\" + entries.size() + \" selected=\""
        " + (selected == null ? \"null\" : selected.familyName()) + \" dir=\" + fengmiDir + \" files=\""
        " + (fengmiFiles == null ? -1 : fengmiFiles.length)); } catch (Throwable ignored) { }\n"
        "        if (group == null) return;\n",
        "ExternalFontSelector.onLoaded",
        "fengmiDir",
    )


def main() -> None:
    patch_mpv()
    patch_exo_diag()


if __name__ == "__main__":
    main()
