#!/usr/bin/env python3
"""fengmi: MPV runtime module 的 hostLibraries(libc++_shared.so) 摘要校验放宽。

官方 module 1.2.2 的 metadata 记录了宿主 libc++_shared.so 的 sha256，
本构建（自编 media3 AAR / 换签名）的 libc++_shared.so 与官方 APK 不一致，
官方 5.8.9 用新模块同样报 "Incompatible MPV host library libc++_shared.so"。
这里把 verifyHostLibrary 的摘要比较短路掉（保留方法签名与其余校验）。
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = ROOT / "catvod/src/main/java/com/github/catvod/utils/RuntimeModule.java"

OLD = "        if (metadata.hostCppSha256 == null) return;\n"
NEW = "        if (true || metadata.hostCppSha256 == null) return; // fengmi.mpv.hostlib\n"


def main() -> None:
    text = TARGET.read_text(encoding="utf-8")
    if "fengmi.mpv.hostlib" in text:
        print("[mpv-hostlib] already patched")
        return
    if text.count(OLD) != 1:
        raise SystemExit(f"[mpv-hostlib] ERROR: anchor count {text.count(OLD)}")
    TARGET.write_text(text.replace(OLD, NEW, 1), encoding="utf-8")
    print("[mpv-hostlib] verifyHostLibrary digest check skipped")


if __name__ == "__main__":
    main()
