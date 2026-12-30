#!/usr/bin/env python3
"""fengmi: CSP 预热（鱼壳 CspWarmup）接入 5.8.9 的 VodConfig。

- VodConfig.clear() 末尾 CspWarmup.reset()
- VodConfig.load(Config) 成功后 CspWarmup.schedule("vod-config-loaded")
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

VOD = "app/src/main/java/com/fongmi/android/tv/api/config/VodConfig.java"
MARK = "// fengmi.cspwarmup"

CLEAR_ANCHOR = "        RuleConfig.get().invalidate();\n        return this;"
CLEAR_NEW = "        RuleConfig.get().invalidate();\n        com.fongmi.android.tv.api.CspWarmup.reset(); " + MARK + "\n        return this;"

LOAD_ANCHOR = (
    "            if (node) runtime.fail(loaded);\n"
    "            throw e;\n"
    "        }\n"
    "    }\n"
)
LOAD_NEW = (
    "            if (node) runtime.fail(loaded);\n"
    "            throw e;\n"
    "        }\n"
    "        com.fongmi.android.tv.api.CspWarmup.schedule(\"vod-config-loaded\"); " + MARK + "\n"
    "    }\n"
)


def main() -> None:
    path = ROOT / VOD
    if not path.is_file():
        print(f"[fengmi] WARN csp-warmup: missing {VOD}")
        return
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print("[fengmi] csp-warmup: already patched")
        return
    if CLEAR_ANCHOR not in text:
        print("[fengmi] WARN csp-warmup: clear anchor not found")
        return
    if text.count(LOAD_ANCHOR) != 1:
        print(f"[fengmi] WARN csp-warmup: load anchor count={text.count(LOAD_ANCHOR)}")
        return
    text = text.replace(CLEAR_ANCHOR, CLEAR_NEW, 1)
    text = text.replace(LOAD_ANCHOR, LOAD_NEW, 1)
    path.write_text(text, encoding="utf-8")
    print("[fengmi] csp-warmup: VodConfig patched (reset + schedule)")


if __name__ == "__main__":
    main()
