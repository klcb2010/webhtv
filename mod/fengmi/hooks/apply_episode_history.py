#!/usr/bin/env python3
"""Port per-episode playback progress memory to the pinned FongMi/TV baseline."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MODEL = ROOT / "app/src/main/java/com/fongmi/android/tv/playback/vod/VodPlaybackController.java"
STORE = ROOT / "app/src/main/java/com/fongmi/android/tv/playback/EpisodeProgressStore.java"
MARKER = "fengmi.episode-history"

def once(source: str, old: str, new: str, label: str) -> str:
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"[episode-history] {label}: expected one anchor, got {count}")
    return source.replace(old, new, 1)

def main() -> None:
    STORE.parent.mkdir(parents=True, exist_ok=True)
    store_source = Path(__file__).resolve().parents[1] / "files/app/src/main/java/com/fongmi/android/tv/playback/EpisodeProgressStore.java"
    if not store_source.is_file():
        raise SystemExit("[episode-history] missing EpisodeProgressStore source")
    STORE.write_text(store_source.read_text(encoding="utf-8"), encoding="utf-8")

    source = MODEL.read_text(encoding="utf-8")
    if MARKER in source:
        print("[episode-history] already applied")
        return

    source = once(
        source,
        "import com.fongmi.android.tv.playback.PlaybackResult;\n",
        "import com.fongmi.android.tv.playback.PlaybackResult;\n"
        "import com.fongmi.android.tv.playback.EpisodeProgressStore;\n"
        "import com.fongmi.android.tv.setting.PersonalSettings;\n",
        "imports",
    )

    source = once(
        source,
        "        historyPolicy.updateEpisode(history, flag, episode);\n"
        "        history.setPosition(position);\n"
        "        history.setDuration(duration);\n",
        "        if (isEpisodeHistoryEnabled()) saveEpisodeProgress(history);\n"
        "        historyPolicy.updateEpisode(history, flag, episode);\n"
        "        history.setPosition(position);\n"
        "        history.setDuration(duration);\n"
        "        restoreEpisodeProgress(history, episode);\n",
        "resolved episode selection",
    )

    source = once(
        source,
        "        historyPolicy.updateEpisode(state.getHistory(), selected, item, explicit);\n",
        "        historyPolicy.updateEpisode(state.getHistory(), selected, item, explicit);\n"
        "        restoreEpisodeProgress(state.getHistory(), item);\n",
        "manual episode selection",
    )

    source = once(
        source,
        "        historyPolicy.updateEpisode(state.getHistory(), selected, episode);\n"
        "        host.renderEpisodeSelection(episode);\n",
        "        historyPolicy.updateEpisode(state.getHistory(), selected, episode);\n"
        "        restoreEpisodeProgress(state.getHistory(), episode);\n"
        "        host.renderEpisodeSelection(episode);\n",
        "preload episode transition",
    )

    source = once(
        source,
        "        historyPolicy.updateEpisode(state.getHistory(), flag, episode);\n"
        "        host.renderFlagSelection(flag);\n",
        "        historyPolicy.updateEpisode(state.getHistory(), flag, episode);\n"
        "        restoreEpisodeProgress(state.getHistory(), episode);\n"
        "        host.renderFlagSelection(flag);\n",
        "playback selection restore",
    )

    source = once(
        source,
        "        historyPolicy.updateEpisode(state.getHistory(), flag, episode);\n"
        "        VodPlayRequest request = VodPlayRequest.create",
        "        historyPolicy.updateEpisode(state.getHistory(), flag, episode);\n"
        "        restoreEpisodeProgress(state.getHistory(), episode);\n"
        "        VodPlayRequest request = VodPlayRequest.create",
        "player request",
    )

    source = once(
        source,
        "        else historyPolicy.saveProgress(history, exit, time, position, duration);\n",
        "        else {\n"
        "            historyPolicy.saveProgress(history, exit, time, position, duration);\n"
        "            saveEpisodeProgress(history);\n"
        "        }\n",
        "history progress save",
    )

    helper = """    private boolean isEpisodeHistoryEnabled() {
        return PersonalSettings.get(PersonalSettings.EPISODE_HISTORY, true);
    }

    private void saveEpisodeProgress(History history) {
        if (isEpisodeHistoryEnabled()) EpisodeProgressStore.saveCurrent(history);
    }

    private void restoreEpisodeProgress(History history, Episode episode) {
        if (isEpisodeHistoryEnabled()) EpisodeProgressStore.applyToHistory(history, episode);
    }

"""
    source = once(
        source,
        "    public void onPlayingChanged(boolean playing) {\n",
        helper + "    public void onPlayingChanged(boolean playing) {\n",
        "helper insertion",
    )

    source = source.replace(
        "    private boolean isEpisodeHistoryEnabled() {",
        "    // " + MARKER + "\n    private boolean isEpisodeHistoryEnabled() {",
        1,
    )
    MODEL.write_text(source, encoding="utf-8")
    print("[episode-history] per-episode save/restore wired into playback controller")

if __name__ == "__main__":
    main()
