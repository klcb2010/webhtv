#!/usr/bin/env python3
"""TV-only YouTube home recommendation fallback using Jar category order."""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TARGET = ROOT / "app/src/main/java/com/fongmi/android/tv/api/SiteApi.java"
MARKER = "fengmi.youtube-home-fallback"


def main() -> None:
    if not TARGET.is_file():
        raise SystemExit(f"[youtube-home] missing {TARGET}")
    source = TARGET.read_text(encoding="utf-8")
    if MARKER in source:
        print("[youtube-home] fallback already injected")
        return

    anchor = """        setTypes(site, result);
        return result;"""
    if source.count(anchor) != 1:
        raise SystemExit(
            "[youtube-home] expected one homeContent result injection point, "
            f"found {source.count(anchor)}"
        )

    replacement = """        setTypes(site, result);
""" + """
            // fengmi.youtube-home-fallback: TV only; use the first real category
            // in the Jar-provided youtube_home.json order instead of Jar homeVideoContent.
            if ("YouTube".equals(site.getKey())
                    && "csp_Youtube".equals(site.getApi())
                    && com.fongmi.android.tv.setting.Setting.isYoutubeHomeFallbackEnabled()) {
                com.fongmi.android.tv.bean.Class firstCategory = null;
                for (com.fongmi.android.tv.bean.Class item : result.getTypes()) {
                    String id = item.getTypeId();
                    if (id != null && !id.isEmpty() && !item.isHome() && !item.isFolder()) {
                        firstCategory = item;
                        break;
                    }
                }
                if (firstCategory != null) {
                    String typeId = firstCategory.getTypeId();
                    try {
                        Result category = categoryContent(site.getKey(), typeId, "1", false, new HashMap<>());
                        result.setList(category.getList());
                        SpiderDebug.log("homeVideoFallback",
                                "YouTube first category=%s, count=%s", typeId, category.getList().size());
                    } catch (Exception e) {
                        // Enabled means the Jar default list is replaced, even if the category request fails.
                        result.setList(new ArrayList<>());
                        SpiderDebug.log("homeVideoFallback", "YouTube category %s failed: %s", typeId, e.getMessage());
                    }
                } else {
                    result.setList(new ArrayList<>());
                    SpiderDebug.log("homeVideoFallback", "YouTube has no configured category");
                }
            }
        return result;"""
    TARGET.write_text(source.replace(anchor, replacement, 1), encoding="utf-8")
    print("[youtube-home] injected TV-only first-category fallback")


if __name__ == "__main__":
    main()
