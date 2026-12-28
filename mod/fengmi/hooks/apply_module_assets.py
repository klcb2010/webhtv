#!/usr/bin/env python3
"""fengmi: 运行时模块优先用 APK assets 里打包的模块（MPV/QuickJS/Thunder ...），没有再走下载。"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = ROOT / "app/src/main/java/com/fongmi/android/tv/model/ModuleViewModel.java"

OLD = "            File file = RuntimeInstaller.download(module, directory, signal, getProgressListener(signal));\n"
NEW = ("            // fengmi.module.assets\n"
       "            File file = com.fongmi.android.tv.utils.FengmiModuleAssets.copy(getApplication(), module, directory);\n"
       "            if (file == null) file = RuntimeInstaller.download(module, directory, signal, getProgressListener(signal));\n")


def main() -> None:
    text = TARGET.read_text(encoding="utf-8")
    if "fengmi.module.assets" in text:
        print("[module-assets] already patched")
        return
    if text.count(OLD) != 1:
        raise SystemExit(f"[module-assets] ERROR: anchor count {text.count(OLD)}")
    TARGET.write_text(text.replace(OLD, NEW, 1), encoding="utf-8")
    print("[module-assets] ModuleViewModel.installRuntime prefers bundled asset")


if __name__ == "__main__":
    main()
