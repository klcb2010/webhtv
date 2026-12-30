#!/usr/bin/env python3
"""Wire the selected per-engine playback-cache quota into the Media3 disk cache."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = ROOT / "app/src/main/java/com/fongmi/android/tv/player/exo/ExoMediaSourceFactory.java"

def replace_once(source: str, old: str, new: str, label: str) -> str:
    count = source.count(old)
    if count == 0:
        if new in source:
            print(f"[fengmi] runtime cache: {label} already patched")
            return source
        raise SystemExit(f"[fengmi] ERROR runtime cache: anchor missing: {label}")
    if count != 1:
        raise SystemExit(f"[fengmi] ERROR runtime cache: ambiguous anchor {label}: {count}")
    return source.replace(old, new, 1)

def main() -> None:
    if not TARGET.is_file():
        raise SystemExit(f"[fengmi] ERROR runtime cache: missing {TARGET}")
    source = TARGET.read_text(encoding="utf-8")
    source = replace_once(
        source,
        "import com.fongmi.android.tv.setting.PreloadSetting;\n",
        "import com.fongmi.android.tv.setting.KernelPerformanceSetting;\nimport com.fongmi.android.tv.setting.PlayerSetting;\nimport com.fongmi.android.tv.setting.PreloadSetting;\n",
        "playback cache setting imports",
    )
    source = replace_once(
        source,
        "    private static Cache cache;\n",
        "    private static Cache cache;\n    private static LeastRecentlyUsedCacheEvictor evictor;\n    private static long cacheLimit;\n",
        "cache state",
    )
    source = replace_once(
        source,
        """    public static synchronized Cache getCache() {
        if (cache != null) return cache;
        File dir = Path.exoCache();
        return cache = new SimpleCache(dir, new LeastRecentlyUsedCacheEvictor(getMaxCacheSize(dir)), getDatabaseProvider());
    }
""",
        """    public static synchronized Cache getCache() {
        if (cache != null) return cache;
        File dir = Path.exoCache();
        cacheLimit = switch (KernelPerformanceSetting.getPlayCacheOption(PlayerSetting.ENGINE_EXO)) {
            case 1 -> 256L * 1024 * 1024;
            case 2 -> 512L * 1024 * 1024;
            case 3 -> 1024L * 1024 * 1024;
            case 4 -> 2L * 1024 * 1024 * 1024;
            default -> 128L * 1024 * 1024;
        };
        evictor = new LeastRecentlyUsedCacheEvictor(getMaxCacheSize(dir, cacheLimit));
        return cache = new SimpleCache(dir, evictor, getDatabaseProvider());
    }

""",
        "live cache limit",
    )
    source = replace_once(
        source,
        """    private static long getMaxCacheSize(File dir) {
        long availableBytes = Math.max(0, Path.available(dir));
        long maxCacheBytes = PreloadSetting.getSizeBytes();
""",
        """    private static long getMaxCacheSize(File dir, long maxCacheBytes) {
        long availableBytes = Math.max(0, Path.available(dir));
""",
        "cache size parameter",
    )
    TARGET.write_text(source, encoding="utf-8")
    print("[fengmi] per-engine playback-cache quota is wired into Media3 cache creation")

if __name__ == "__main__":
    main()
