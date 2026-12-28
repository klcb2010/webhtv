#!/usr/bin/env python3
"""Fengmi: allow FongMi-signed runtime modules (MPV/Python/QuickJS/...) in the
renamed + re-signed "蜂蜜测试" build.

RuntimeModule.verifyPackage() compares the host app signature with the
module APK signature; because this build uses a different package name and
our own release key, every module download fails with
"Invalid runtime signer". Skip the equality check (package name and the
metadata compatibility id are still validated).
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = ROOT / "catvod/src/main/java/com/github/catvod/utils/RuntimeModule.java"

OLD = ('            if (expected == null || actual == null || expected.length == 0 '
       '|| expected.length != actual.length || !Arrays.asList(expected)'
       '.containsAll(Arrays.asList(actual))) throw new IOException("Invalid runtime signer");')
NEW = ('            // fengmi: runtime modules ship with FongMi\'s signer, which differs\n'
       '            // from this build\'s own signing key; only require both sides to exist.\n'
       '            if (expected == null || actual == null) throw new IOException("Invalid runtime signer");')


def main() -> None:
    text = TARGET.read_text(encoding="utf-8")
    if "fengmi: runtime modules ship with FongMi" in text:
        print("[runtime-signer] already patched")
        return
    if OLD not in text:
        raise SystemExit("[runtime-signer] ERROR: verifyPackage signer line not found")
    text = text.replace(OLD, NEW, 1)
    TARGET.write_text(text, encoding="utf-8")
    print("[runtime-signer] skipped host/module signer equality check in RuntimeModule.verifyPackage")


if __name__ == "__main__":
    main()
