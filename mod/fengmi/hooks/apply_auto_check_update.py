#!/usr/bin/env python3
"""Port the optional automatic release check to FongMi/TV 5.8.9."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.auto-check-update"


def patch(path: Path, transform) -> None:
    if not path.is_file():
        raise SystemExit(f"[auto-check-update] missing {path}")
    source = path.read_text(encoding="utf-8")
    if MARK in source:
        print(f"[auto-check-update] already patched: {path}")
        return
    updated = transform(source)
    if updated == source:
        raise SystemExit(f"[auto-check-update] no change made: {path}")
    path.write_text(updated, encoding="utf-8")
    print(f"[auto-check-update] patched: {path}")


def add_updater(source: str) -> str:
    anchor = """    public void start(FragmentActivity activity, boolean force) {
        if (!force && !modulesChecked) {
            modulesChecked = true;
            Task.execute(this::checkModules);
        }
        if (force) {
            Notify.show(R.string.update_check);
            Setting.putUpdate(true);
        }
        if (!Setting.getUpdate()) return;
        if (downloading || paused || ready != null) {
            if (force) show(activity);
            return;
        }
        this.activity = new WeakReference<>(activity);
        if (checking || dialog.get() != null || activity.getSupportFragmentManager().findFragmentByTag(UpdateDialog.TAG) != null) return;
        checking = true;
        Task.execute(this::checkRelease);
    }
"""
    addition = anchor + """
    /** Optional check when the standard automatic update check is disabled. */
    public void startAuto(FragmentActivity activity) {
        if (!Setting.isAutoCheckUpdate() || Setting.getUpdate()) return;
        if (downloading || paused) return;
        if (ready != null) {
            show(activity);
            return;
        }
        this.activity = new WeakReference<>(activity);
        if (checking || dialog.get() != null || activity.getSupportFragmentManager().findFragmentByTag(UpdateDialog.TAG) != null) return;
        checking = true;
        Task.execute(this::checkRelease);
    } // """ + MARK + """
"""
    if source.count(anchor) != 1:
        raise SystemExit("[auto-check-update] Updater.start anchor mismatch")
    return source.replace(anchor, addition, 1)


def add_home(source: str, flavor: str) -> str:
    import_anchor = "import com.fongmi.android.tv.Updater;\\n"
    setting_import = "import com.fongmi.android.tv.setting.Setting;\\n"
    if setting_import not in source:
        if source.count(import_anchor) != 1:
            raise SystemExit(f"[auto-check-update] {flavor} import anchor mismatch")
        source = source.replace(import_anchor, import_anchor + setting_import, 1)
    if flavor == "leanback":
        anchor = """        setAdapter();
        checkPermission();
"""
    else:
        anchor = """        Updater.get().start(this, false);
        checkPermission();
"""
    if source.count(anchor) != 1:
        raise SystemExit(f"[auto-check-update] {flavor} startup anchor mismatch")
    source = source.replace(anchor, anchor + "        scheduleAutoCheckUpdate(); // " + MARK + "\n", 1)
    method = """
    private void scheduleAutoCheckUpdate() {
        try {
            if (!Setting.isAutoCheckUpdate() || Setting.getUpdate()) return;
            App.post(() -> {
                try {
                    if (isFinishing()) return;
                    Updater.get().startAuto(this);
                } catch (Throwable ignored) {
                }
            }, 5000);
        } catch (Throwable ignored) {
        }
    } // """ + MARK + """

"""
    event_anchor = """    @Override
    protected void initEvent() {
"""
    if source.count(event_anchor) != 1:
        raise SystemExit(f"[auto-check-update] {flavor} initEvent anchor mismatch")
    return source.replace(event_anchor, method + event_anchor, 1)


patch(ROOT / "app/src/main/java/com/fongmi/android/tv/Updater.java", add_updater)
patch(ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/activity/HomeActivity.java",
      lambda source: add_home(source, "leanback"))
patch(ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/activity/HomeActivity.java",
      lambda source: add_home(source, "mobile"))
