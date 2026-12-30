#!/usr/bin/env python3
"""Honor the configured pause-preload policy in Media3 DiskPreloadManager."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = ROOT / "app/src/main/java/com/fongmi/android/tv/player/exo/ExoDiskPreload.java"

def replace_once(source: str, old: str, new: str, label: str) -> str:
    count = source.count(old)
    if count == 0:
        if new in source:
            return source
        raise SystemExit(f"[fengmi] ERROR pause preload: missing {label}")
    if count != 1:
        raise SystemExit(f"[fengmi] ERROR pause preload: ambiguous {label}: {count}")
    return source.replace(old, new, 1)

def main() -> None:
    if not TARGET.is_file():
        raise SystemExit(f"[fengmi] ERROR pause preload: missing {TARGET}")
    source = TARGET.read_text(encoding="utf-8")
    source = replace_once(
        source,
        "import androidx.media3.common.MediaItem;\n",
        "import android.content.Context;\nimport android.net.ConnectivityManager;\nimport android.net.Network;\nimport android.net.NetworkCapabilities;\n\nimport androidx.media3.common.MediaItem;\nimport androidx.media3.common.Player;\n",
        "Android network/player imports",
    )
    source = replace_once(
        source,
        "    private ExoPlayer player;\n",
        "    private ExoPlayer player;\n    private MediaItem currentMediaItem;\n    private boolean stoppedForPause;\n    private final Player.Listener pauseListener = new Player.Listener() {\n        @Override\n        public void onPlayWhenReadyChanged(boolean playWhenReady, int reason) {\n            if (manager == null || player == null || currentMediaItem == null) return;\n            if (playWhenReady && stoppedForPause) {\n                stoppedForPause = false;\n                manager.start(player, currentMediaItem, createOptions());\n            } else if (!playWhenReady && !canPreloadWhilePaused() && !stoppedForPause) {\n                manager.stop();\n                stoppedForPause = true;\n            }\n        }\n    };\n",
        "listener fields",
    )
    source = replace_once(
        source,
        "        this.player = player;\n        player.setPriorityTaskManager(priorityTaskManager);\n        manager.start(player, mediaItem, createOptions());\n",
        "        this.player = player;\n        this.currentMediaItem = mediaItem;\n        this.stoppedForPause = false;\n        player.setPriorityTaskManager(priorityTaskManager);\n        player.addListener(pauseListener);\n        manager.start(player, mediaItem, createOptions());\n",
        "listener registration",
    )
    source = replace_once(
        source,
        "    public void stop() {\n        if (manager != null) manager.stop();\n        if (player != null) player.setPriorityTaskManager(null);\n        player = null;\n    }\n",
        "    public void stop() {\n        if (manager != null) manager.stop();\n        if (player != null) {\n            player.removeListener(pauseListener);\n            player.setPriorityTaskManager(null);\n        }\n        player = null;\n        currentMediaItem = null;\n        stoppedForPause = false;\n    }\n\n    private boolean canPreloadWhilePaused() {\n        if (PreloadSetting.getPausePolicy() == 2) return true;\n        ConnectivityManager connectivity = (ConnectivityManager) com.fongmi.android.tv.App.get().getSystemService(Context.CONNECTIVITY_SERVICE);\n        if (connectivity == null) return false;\n        Network network = connectivity.getActiveNetwork();\n        if (network == null) return false;\n        NetworkCapabilities capabilities = connectivity.getNetworkCapabilities(network);\n        return capabilities != null\n                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)\n                && !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);\n    }\n",
        "pause listener lifecycle",
    )
    TARGET.write_text(source, encoding="utf-8")
    print("[fengmi] pause-preload policy wired to player readiness and active network")

if __name__ == "__main__":
    main()
