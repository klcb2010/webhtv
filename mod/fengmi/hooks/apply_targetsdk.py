#!/usr/bin/env python3
"""Fengmi mod: lower targetSdk to 28 so spider-jar Go accelerators can run.

FongMi/TV 5.8.9 ships targetSdk 37. Since Android 10 (API 29) SELinux blocks
exec() of binaries stored in writable app data dirs (/data/user/0/<pkg>/files)
for apps targeting API >= 29, so a spider jar that unpacks its Go accelerator
there (e.g. files/<name>-arm64-v8a) fails with:

    sh: /data/user/0/<pkg>/files/<name>-arm64-v8a: Permission denied

webhtv (fish shell) ships targetSdk 28 on the same code base, which is why the
same accelerator works there. Lowering targetSdk to 28 removes the exec block.
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = "28"


def main() -> None:
    toml = ROOT / "gradle" / "libs.versions.toml"
    if not toml.is_file():
        raise SystemExit(f"[fengmi] FATAL: missing {toml}")
    text = toml.read_text(encoding="utf-8")
    new, n = re.subn(
        r'(?m)^(\s*targetSdk\s*=\s*")[^"]+(")',
        lambda m: m.group(1) + TARGET + m.group(2),
        text,
    )
    if n == 0:
        raise SystemExit("[fengmi] FATAL: targetSdk anchor not found in gradle/libs.versions.toml")
    if new != text:
        toml.write_text(new, encoding="utf-8")
        print(f"[fengmi] gradle/libs.versions.toml targetSdk -> {TARGET}")
    else:
        print(f"[fengmi] gradle/libs.versions.toml targetSdk already {TARGET}")
    for line in toml.read_text(encoding="utf-8").splitlines():
        if "Sdk" in line:
            print(f"[fengmi]   {line.strip()}")


if __name__ == "__main__":
    main()
