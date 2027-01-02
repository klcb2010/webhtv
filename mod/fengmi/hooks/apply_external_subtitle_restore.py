#!/usr/bin/env python3
"""Wire durable external-subtitle restore into the 5.8.9 playback flow."""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.external-subtitle-restore"

def patch(path: Path, anchor: str, before: str, after: str, label: str) -> None:
    if not path.is_file():
        raise SystemExit(f"[fengmi] missing {label}: {path}")
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print(f"[fengmi] {label} already patched")
        return
    if text.count(anchor) != 1:
        raise SystemExit(f"[fengmi] {label} anchor mismatch")
    path.write_text(text.replace(anchor, before + anchor + after, 1), encoding="utf-8")
    print(f"[fengmi] {label} patched")

def main() -> None:
    manager = ROOT / "app/src/main/java/com/fongmi/android/tv/player/PlayerManager.java"
    manager_anchor = "        if (sub == null || sub.isEmpty()) return;\n"
    manager_insert = """        // fengmi.external-subtitle-restore: persist explicit user selection
        try {
            com.fongmi.android.tv.bean.History history = com.fongmi.android.tv.bean.History.find(getKey());
            com.fongmi.android.tv.playback.SubtitleRestoreCoordinator.remember(history, sub);
        } catch (Throwable ignored) {
        }
"""
    patch(manager, manager_anchor, manager_insert, "", "PlayerManager.setSub")

    before = """        com.fongmi.android.tv.bean.Sub fengmiRestoreSub = null;
        // fengmi.external-subtitle-restore: restore the last external subtitle for this episode
        // 必须在 startPlayer 之前加进 result，播放器起播时才会带上这条外挂字幕
        try {
            fengmiRestoreSub = com.fongmi.android.tv.playback.SubtitleRestoreCoordinator.restore(mHistory, result);
        } catch (Throwable ignored) {
        }
"""
    after = """        // fengmi.external-subtitle-restore: keep the restored external subtitle selected (EXO/MPV)
        try {
            if (fengmiRestoreSub != null) {
                com.fongmi.android.tv.player.subtitle.ExternalSubtitleApplier.selectLater(player(), fengmiRestoreSub, "restore");
            }
        } catch (Throwable ignored) {
        }
"""
    for flavor in ("mobile", "leanback"):
        activity = ROOT / f"app/src/{flavor}/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"
        anchor = "        startPlayer(getHistoryKey(), result, useParse, getSite().getTimeout(), startPositionMs, metadata);\n"
        patch(activity, anchor, before, after, f"{flavor} VideoActivity")
    print("[fengmi] external subtitle restore hook done")

if __name__ == "__main__":
    main()
