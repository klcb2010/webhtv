#!/usr/bin/env python3
"""fengmi: 管理页面 /m —— Manifest 注册 ManageService + 权限，Nano 注册 Manage 进程。"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

MANIFEST = "app/src/main/AndroidManifest.xml"
NANO = "app/src/main/java/com/fongmi/android/tv/server/Nano.java"
MARK = "// fengmi.manage"

PERM_ANCHOR = '    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />\n'
PERM_ADD = (
    '    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE" />\n'
    '    <uses-permission android:name="android.permission.WAKE_LOCK" />\n'
    '    <uses-permission android:name="android.permission.CHANGE_WIFI_STATE" />\n'
    '    <uses-permission android:name="android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" />\n'
)

SVC_ANCHOR = (
    '        <service\n'
    '            android:name=".service.UpdateService"\n'
    '            android:exported="false"\n'
    '            android:foregroundServiceType="dataSync" />\n'
)
SVC_ADD = (
    '\n'
    '        <service\n'
    '            android:name=".service.ManageService"\n'
    '            android:exported="false"\n'
    '            android:foregroundServiceType="dataSync|connectedDevice"\n'
    '            android:stopWithTask="false" />\n'
)

NANO_ANCHOR = "        process.add(new Action());\n"
NANO_ASSETS_ANCHOR = "            if (path.isEmpty()) path = INDEX;\n"
NANO_ASSETS_LINE = "            if (\"m\".equals(path)) path = \"manage.html\"; " + MARK + "\n"
NANO_CALL = "        process.add(new Manage()); " + MARK + "\n"
NANO_IMPORT = "import com.fongmi.android.tv.server.process.Manage;"
NANO_IMPORT_ANCHOR = "import com.fongmi.android.tv.server.process.Action;"


def main() -> None:
    # --- manifest ---
    path = ROOT / MANIFEST
    if not path.is_file():
        print(f"[fengmi] WARN manage: missing {MANIFEST}")
    else:
        text = path.read_text(encoding="utf-8")
        if MARK in text:
            print("[fengmi] manage: manifest already patched")
        else:
            ok = True
            if "FOREGROUND_SERVICE_CONNECTED_DEVICE" not in text:
                if PERM_ANCHOR in text:
                    text = text.replace(PERM_ANCHOR, PERM_ANCHOR + PERM_ADD, 1)
                else:
                    print("[fengmi] WARN manage: permission anchor not found")
                    ok = False
            if ".service.ManageService" not in text:
                if SVC_ANCHOR in text:
                    text = text.replace(SVC_ANCHOR, SVC_ANCHOR + SVC_ADD, 1)
                else:
                    print("[fengmi] WARN manage: service anchor not found")
                    ok = False
            if ok:
                text = text.replace("<manifest", "<!-- " + MARK + " --><manifest", 1)
                path.write_text(text, encoding="utf-8")
                print("[fengmi] manage: manifest patched (ManageService + permissions)")

    # --- Nano ---
    path = ROOT / NANO
    if not path.is_file():
        print(f"[fengmi] WARN manage: missing {NANO}")
        return
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print("[fengmi] manage: nano already patched")
        return
    if NANO_IMPORT not in text:
        if NANO_IMPORT_ANCHOR in text:
            text = text.replace(NANO_IMPORT_ANCHOR, NANO_IMPORT + "\n" + NANO_IMPORT_ANCHOR, 1)
        else:
            print("[fengmi] WARN manage: nano import anchor not found")
    if NANO_ANCHOR in text:
        text = text.replace(NANO_ANCHOR, NANO_ANCHOR + NANO_CALL, 1)
    else:
        print("[fengmi] WARN manage: nano addProcess anchor not found")
    if NANO_ASSETS_ANCHOR in text:
        text = text.replace(NANO_ASSETS_ANCHOR, NANO_ASSETS_ANCHOR + NANO_ASSETS_LINE, 1)
    else:
        print("[fengmi] WARN manage: nano getAssets anchor not found")
    path.write_text(text, encoding="utf-8")
    print("[fengmi] manage: Nano patched (Manage process)")


if __name__ == "__main__":
    main()
