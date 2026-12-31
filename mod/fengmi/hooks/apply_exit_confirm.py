#!/usr/bin/env python3
"""Adapt the back-to-background behavior into confirm + real exit on 5.8.9."""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MOBILE = ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/activity/HomeActivity.java"
TV = ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/activity/HomeActivity.java"
MARK = "// fengmi.exit-confirm"

CONFIRM = """    private void confirmExitHome() {
        try {
            com.fongmi.android.tv.player.extractor.Source.get().exit();
        } catch (Throwable ignored) {
        }
        try {
            stopService(new android.content.Intent(this, com.fongmi.android.tv.service.PlaybackService.class));
        } catch (Throwable ignored) {
        }
        try {
            finishAffinity();
        } catch (Throwable ignored) {
            finish();
        }
        try {
            android.os.Process.killProcess(android.os.Process.myPid());
        } catch (Throwable ignored) {
        }
    }

"""

def patch_mobile():
    text = MOBILE.read_text(encoding="utf-8")
    if MARK in text:
        return
    old = """            if (PlaybackService.isRunning()) Util.moveToBackground(this);
            else super.onBackInvoked();"""
    if text.count(old) != 1:
        raise SystemExit(f"[exit-confirm] mobile back anchor mismatch: {text.count(old)}")
    replacement = """            showExitConfirm();"""
    text = text.replace(old, replacement, 1)
    anchor = "    @Override\n    protected void onDestroy()"
    if text.count(anchor) != 1:
        raise SystemExit("[exit-confirm] mobile onDestroy anchor mismatch")
    method = """    private void showExitConfirm() {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("退出应用？")
                .setMessage("确定要退出当前应用吗？")
                .setNegativeButton("取消", null)
                .setPositiveButton("退出", (dialog, which) -> confirmExitHome())
                .show();
    }

""" + CONFIRM.replace("    private void confirmExitHome() {", "    private void confirmExitHome() { // " + MARK)
    text = text.replace(anchor, method + anchor, 1)
    MOBILE.write_text(text, encoding="utf-8")
    print("[exit-confirm] patched", MOBILE.name)

def patch_tv():
    text = TV.read_text(encoding="utf-8")
    if MARK in text:
        return
    old = """            if (PlaybackService.isRunning()) Util.moveToBackground(this);
            else super.onBackInvoked();"""
    if text.count(old) != 1:
        raise SystemExit(f"[exit-confirm] TV back anchor mismatch: {text.count(old)}")
    text = text.replace(old, "            exitHome();", 1)
    anchor = "    @Override\n    protected void onDestroy()"
    if text.count(anchor) != 1:
        raise SystemExit("[exit-confirm] TV onDestroy anchor mismatch")
    method = """    private void exitHome() {
        com.fongmi.android.tv.ui.dialog.ExitConfirmDialog.create(this::confirmExitHome).show(this);
    }

""" + CONFIRM.replace("    private void confirmExitHome() {", "    private void confirmExitHome() { // " + MARK)
    text = text.replace(anchor, method + anchor, 1)
    TV.write_text(text, encoding="utf-8")
    print("[exit-confirm] patched", TV.name)

def main():
    for path in (MOBILE, TV):
        if not path.is_file():
            raise SystemExit(f"[exit-confirm] missing {path}")
    patch_mobile()
    patch_tv()

if __name__ == "__main__":
    main()
