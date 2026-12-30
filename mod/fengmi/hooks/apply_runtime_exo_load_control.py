#!/usr/bin/env python3
"""Apply engine-specific EXO buffer memory and back-buffer settings."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = ROOT / "app/src/main/java/com/fongmi/android/tv/player/exo/ExoUtil.java"

def replace_once(source: str, old: str, new: str, label: str) -> str:
    count = source.count(old)
    if count == 0:
        if new in source:
            print(f"[fengmi] EXO load control: {label} already patched")
            return source
        raise SystemExit(f"[fengmi] ERROR EXO load control: anchor missing: {label}")
    if count != 1:
        raise SystemExit(f"[fengmi] ERROR EXO load control: ambiguous {label}: {count}")
    return source.replace(old, new, 1)

def main() -> None:
    if not TARGET.is_file():
        raise SystemExit(f"[fengmi] ERROR EXO load control: missing {TARGET}")
    source = TARGET.read_text(encoding="utf-8")
    source = replace_once(
        source,
        "import com.fongmi.android.tv.setting.OutputSetting;\n",
        "import com.fongmi.android.tv.setting.KernelPerformanceSetting;\nimport com.fongmi.android.tv.setting.OutputSetting;\n",
        "setting import",
    )
    old = """    static LoadControl buildLoadControl(int maxPreloadBufferBytes) {
        int buffer = PlayerSetting.getBuffer();
        return new DefaultLoadControl.Builder()
                .setBufferDurationsMsForStreaming(DefaultLoadControl.DEFAULT_MIN_BUFFER_MS * buffer, DefaultLoadControl.DEFAULT_MAX_BUFFER_MS * buffer, DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS, DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS)
                .setBufferDurationsMsForLocalPlayback(DefaultLoadControl.DEFAULT_MIN_BUFFER_FOR_LOCAL_PLAYBACK_MS * buffer, DefaultLoadControl.DEFAULT_MAX_BUFFER_FOR_LOCAL_PLAYBACK_MS * buffer, DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_FOR_LOCAL_PLAYBACK_MS, DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_FOR_LOCAL_PLAYBACK_MS)
                .setPlayerTargetBufferBytes(PlayerId.PRELOAD.name, maxPreloadBufferBytes)
                .build();
    }
"""
    new = """    static LoadControl buildLoadControl(int maxPreloadBufferBytes) {
        int engine = PlayerSetting.ENGINE_EXO;
        int buffer = KernelPerformanceSetting.getBuffer(engine);
        int requestedTargetBytes = switch (KernelPerformanceSetting.getBufferBytesOption(engine)) {
            case 1 -> 64 * 1024 * 1024;
            case 2 -> 128 * 1024 * 1024;
            case 3 -> 256 * 1024 * 1024;
            default -> 0;
        };
        int effectiveTargetBytes = ExoBufferBudget.getEffectiveTargetBytes(App.get(), requestedTargetBytes);
        int backBufferMs = switch (KernelPerformanceSetting.getBackBufferOption(engine)) {
            case 1 -> 15_000;
            case 2 -> 30_000;
            case 3 -> 60_000;
            default -> 0;
        };
        return new DefaultLoadControl.Builder()
                .setBufferDurationsMsForStreaming(DefaultLoadControl.DEFAULT_MIN_BUFFER_MS * buffer, DefaultLoadControl.DEFAULT_MAX_BUFFER_MS * buffer, DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS, DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS)
                .setBufferDurationsMsForLocalPlayback(DefaultLoadControl.DEFAULT_MIN_BUFFER_FOR_LOCAL_PLAYBACK_MS * buffer, DefaultLoadControl.DEFAULT_MAX_BUFFER_FOR_LOCAL_PLAYBACK_MS * buffer, DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_FOR_LOCAL_PLAYBACK_MS, DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_FOR_LOCAL_PLAYBACK_MS)
                .setTargetBufferBytes(effectiveTargetBytes)
                .setBackBuffer(backBufferMs, true)
                .setPlayerTargetBufferBytes(PlayerId.PRELOAD.name, Math.min(maxPreloadBufferBytes, effectiveTargetBytes))
                .build();
    }
"""
    source = replace_once(source, old, new, "buildLoadControl")
    TARGET.write_text(source, encoding="utf-8")
    print("[fengmi] EXO memory target, safe heap cap and back-buffer settings are wired into Media3 LoadControl")

if __name__ == "__main__":
    main()
