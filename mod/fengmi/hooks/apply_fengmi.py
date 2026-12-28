#!/usr/bin/env python3
"""Fengmi mod base patch: rebrand the pure FongMi release tree.

- applicationId: com.fongmi.android.tv -> com.fongmi.android.test
- app name: 蜂蜜测试 (zh-rCN/默认) / 蜂蜜測試 (zh-rTW)
- copy mod/fengmi/files/** onto the tree (new sources, layouts, strings...)
"""
from __future__ import annotations

import re
import shutil
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MOD = Path(__file__).resolve().parent.parent  # mod/fengmi

APP_ID = "com.fongmi.android.test"
APP_NAME = "蜂蜜测试"
APP_NAME_TW = "蜂蜜測試"


def patch_application_id() -> None:
    gradle = ROOT / "app" / "build.gradle"
    text = gradle.read_text(encoding="utf-8")
    new = re.sub(r'(applicationId\s+)"[^"]+"', rf'\1"{APP_ID}"', text, count=1)
    if new == text:
        if f'applicationId "{APP_ID}"' in text:
            print(f"[fengmi] applicationId already {APP_ID}")
            return
        raise SystemExit("[fengmi] ERROR: applicationId anchor not found in app/build.gradle")
    gradle.write_text(new, encoding="utf-8")
    print(f"[fengmi] applicationId -> {APP_ID}")


def patch_app_name() -> None:
    targets = (
        ("app/src/main/res/values/strings.xml", APP_NAME),
        ("app/src/main/res/values-zh-rCN/strings.xml", APP_NAME),
        ("app/src/main/res/values-zh-rTW/strings.xml", APP_NAME_TW),
    )
    for rel, value in targets:
        path = ROOT / rel
        if not path.exists():
            continue
        text = path.read_text(encoding="utf-8")
        new, count = re.subn(
            r'(<string name="app_name">)([^<]*)(</string>)',
            lambda m: m.group(1) + value + m.group(3),
            text,
            count=1,
        )
        if count:
            path.write_text(new, encoding="utf-8")
            print(f"[fengmi] app_name -> {value} ({rel})")
        else:
            print(f"[fengmi] WARN: app_name not found in {rel}")


def copy_files() -> None:
    src = MOD / "files"
    if not src.is_dir():
        return
    count = 0
    for item in src.rglob("*"):
        if not item.is_file():
            continue
        rel = item.relative_to(src)
        dst = ROOT / rel
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(item, dst)
        count += 1
    print(f"[fengmi] copied {count} files from mod/fengmi/files")


def main() -> None:
    patch_application_id()
    patch_app_name()
    copy_files()


if __name__ == "__main__":
    main()
