#!/usr/bin/env python3
"""Wire the selected preload quota into the live Media3 disk cache."""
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
        "import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor;\n",
        "import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor;\n",
        "evictor import",
    ) if "import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor;" in source else replace_once(
        source,
        "import androidx.media3.datasource.cache.CacheDataSource;\n",
        "import androidx.media3.datasource.cache.CacheDataSource;\nimport androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor;\n",
        "evictor import",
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
        cacheLimit = PreloadSetting.getSizeBytes();
        evictor = new LeastRecentlyUsedCacheEvictor(getMaxCacheSize(dir, cacheLimit));
        return cache = new SimpleCache(dir, evictor, getDatabaseProvider());
    }

    public static synchronized void updateCacheLimit() {
        long limit = PreloadSetting.getSizeBytes();
        if (cache == null || evictor == null || limit == cacheLimit) return;
        evictor.setMaxBytes(getMaxCacheSize(Path.exoCache(), limit));
        cacheLimit = limit;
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
    print("[fengmi] runtime cache quota now updates the active Media3 cache evictor")

if __name__ == "__main__":
    main()
