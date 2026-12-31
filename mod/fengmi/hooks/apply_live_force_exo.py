#!/usr/bin/env python3
"""Temporarily force EXO for LiveActivity without changing the saved player choice."""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.live-force-exo"

def once(text, old, new, label):
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"[live-force-exo] {label} anchor count={count}")
    return text.replace(old, new, 1)

def patch_player_setting():
    path = ROOT / "app/src/main/java/com/fongmi/android/tv/setting/PlayerSetting.java"
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        return
    text = once(
        text,
        "public class PlayerSetting {",
        "public class PlayerSetting {\n\n    // " + MARK + ": in-memory override scoped to LiveActivity.\n    private static volatile int fengmiRuntimeEngineOverride = -1;",
        "class declaration",
    )
    text = once(
        text,
        """    public static int getEngine() {
        return Math.clamp(Prefers.getInt("player_engine", ENGINE_EXO), ENGINE_EXO, getEngineCount() - 1);
    }""",
        """    public static int getEngine() {
        int runtime = fengmiRuntimeEngineOverride;
        if (runtime == ENGINE_EXO || runtime == ENGINE_MPV) return runtime;
        return Math.clamp(Prefers.getInt("player_engine", ENGINE_EXO), ENGINE_EXO, getEngineCount() - 1);
    }""",
        "getEngine",
    )
    anchor = """    public static void putEngine(int engine) {
        Prefers.put("player_engine", Math.clamp(engine, ENGINE_EXO, ENGINE_MPV));
        if (isExo() && OutputSetting.isTunnel()) OutputSetting.putRender(OutputSetting.RENDER_SURFACE);
    }"""
    replacement = anchor + """

    public static void setRuntimeEngineOverride(int engine) {
        fengmiRuntimeEngineOverride = engine == ENGINE_EXO || engine == ENGINE_MPV ? engine : -1;
    }

    public static void clearRuntimeEngineOverride() {
        fengmiRuntimeEngineOverride = -1;
    }"""
    text = once(text, anchor, replacement, "putEngine")
    path.write_text(text, encoding="utf-8")

def patch_live_activity(path):
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        return
    init = """    protected void initView(Bundle savedInstanceState) {
        super.initView(savedInstanceState);"""
    init_new = """    protected void initView(Bundle savedInstanceState) {
        applyFengmiLiveForceExo();
        super.initView(savedInstanceState);"""
    text = once(text, init, init_new, f"{path.name} initView")
    method = """    // @MARK@: set before PlaybackActivity resolves the engine.
    private void applyFengmiLiveForceExo() {
        if (com.fongmi.android.tv.setting.Setting.isLiveForceExo()) {
            com.fongmi.android.tv.setting.PlayerSetting.setRuntimeEngineOverride(
                    com.fongmi.android.tv.setting.PlayerSetting.ENGINE_EXO);
        } else {
            com.fongmi.android.tv.setting.PlayerSetting.clearRuntimeEngineOverride();
        }
    }

""".replace("@MARK@", MARK)
    end = text.rfind("\n}")
    if end < 0:
        raise SystemExit(f"[live-force-exo] class end missing: {path}")
    text = text[:end] + "\n" + method + text[end:]
    start = text.find("protected void onDestroy()")
    if start < 0:
        raise SystemExit(f"[live-force-exo] onDestroy missing: {path}")
    close = text.find("        super.onDestroy();", start)
    if close < 0:
        raise SystemExit(f"[live-force-exo] super.onDestroy missing: {path}")
    end_call = close + len("        super.onDestroy();")
    text = text[:end_call] + f"""
        if (!isChangingConfigurations()) {{
            com.fongmi.android.tv.setting.PlayerSetting.clearRuntimeEngineOverride();
        }} // {MARK}: release the temporary live-only override.""" + text[end_call:]
    path.write_text(text, encoding="utf-8")

def main():
    patch_player_setting()
    for rel in (
        "app/src/mobile/java/com/fongmi/android/tv/ui/activity/LiveActivity.java",
        "app/src/leanback/java/com/fongmi/android/tv/ui/activity/LiveActivity.java",
    ):
        path = ROOT / rel
        if not path.is_file():
            raise SystemExit(f"[live-force-exo] missing {rel}")
        patch_live_activity(path)
    print("[live-force-exo] temporary EXO override installed for mobile and TV live playback")

if __name__ == "__main__":
    main()
