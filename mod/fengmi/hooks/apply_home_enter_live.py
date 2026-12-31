#!/usr/bin/env python3
"""Port the fish-shell home-enter-live preference to FongMi/TV 5.8.9."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.home-enter-live"


def patch(path: Path, transform) -> None:
    if not path.is_file():
        raise SystemExit(f"[home-enter-live] missing {path}")
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print(f"[home-enter-live] already patched: {path}")
        return
    updated = transform(text)
    if updated == text:
        raise SystemExit(f"[home-enter-live] no change made: {path}")
    path.write_text(updated, encoding="utf-8")
    print(f"[home-enter-live] patched: {path}")


def add_tv(text: str) -> str:
    field = "    private static final String STATE_ACTION_HANDLED = \"action_handled\";\n"
    if text.count(field) != 1:
        raise SystemExit("[home-enter-live] leanback field anchor mismatch")
    text = text.replace(field, "    private boolean homeLiveOpened; // " + MARK + "\n" + field, 1)
    old = """    protected void onResume() {
        super.onResume();
        mClock.start();
    }"""
    new = """    protected void onResume() {
        super.onResume();
        tryOpenDefaultLive(); // """ + MARK + """
        mClock.start();
    }

    private void tryOpenDefaultLive() {
        if (homeLiveOpened || isFinishing() || isDestroyed()) return;
        try {
            if (com.fongmi.android.tv.utils.ChildLock.needsGate()) return;
        } catch (Throwable ignored) {
        }
        homeLiveOpened = true;
        try {
            if (!com.fongmi.android.tv.setting.Setting.isHomeEnterLive()) return;
            if (!com.fongmi.android.tv.api.config.LiveConfig.hasUrl()) return;
            com.fongmi.android.tv.ui.activity.LiveActivity.start(this);
        } catch (Throwable ignored) {
        }
    }"""
    if text.count(old) != 1:
        raise SystemExit("[home-enter-live] leanback onResume anchor mismatch")
    return text.replace(old, new, 1)


def add_mobile(text: str) -> str:
    field = "    private static final String STATE_ACTION_HANDLED = \"action_handled\";\n"
    if text.count(field) != 1:
        raise SystemExit("[home-enter-live] mobile field anchor mismatch")
    text = text.replace(field, "    private boolean homeLiveOpened; // " + MARK + "\n" + field, 1)
    closing = text.rstrip()
    if not closing.endswith("}"):
        raise SystemExit("[home-enter-live] mobile class closing brace missing")
    addition = """

    @Override
    protected void onResume() {
        super.onResume();
        tryOpenDefaultLive(); // """ + MARK + """
    }

    private void tryOpenDefaultLive() {
        if (homeLiveOpened || isFinishing() || isDestroyed()) return;
        try {
            if (com.fongmi.android.tv.utils.ChildLock.needsGate()) return;
        } catch (Throwable ignored) {
        }
        homeLiveOpened = true;
        try {
            if (!com.fongmi.android.tv.setting.Setting.isHomeEnterLive()) return;
            if (!com.fongmi.android.tv.api.config.LiveConfig.hasUrl()) return;
            com.fongmi.android.tv.ui.activity.LiveActivity.start(this);
        } catch (Throwable ignored) {
        }
    }
"""
    return closing[:-1] + addition + "}\n"


patch(ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/activity/HomeActivity.java", add_tv)
patch(ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/activity/HomeActivity.java", add_mobile)
