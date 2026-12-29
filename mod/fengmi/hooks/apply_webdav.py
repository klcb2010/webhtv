#!/usr/bin/env python3
"""fengmi WebDAV: 入口已迁移到「个性设置」（mod/fengmi/files 内的 PersonalSettingActivity 与布局）。

此 hook 保留为空操作：不再往设置页（activity_setting / fragment_setting）注入 WebDAV 入口。
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()


def main() -> None:
    print(f"[webdav] entry moved to personal settings, skip injection ({ROOT.name})")


if __name__ == "__main__":
    main()
