#!/usr/bin/env python3
"""fengmi: 缓冲超时 / 详情失效时的自动兜底搜索要真的能找到网盘资源。

上游 VodFallbackPolicy 在 autoFallback 时只允许 changeable==1 的站点参与搜索，
而网盘类站点大多 changeable=0（或干脆没配），导致「历史链接失效 → 自动搜索」什么都搜不到，
10 秒后只剩「暂无播放数据」。这里：
  1) isPass 不再按 changeable 过滤，全部可搜索站点都参与（网盘站排在前面先搜）；
  2) mismatch 放宽为「归一化后互相包含」（原标题带·/空格/副标题也能命中）。
"""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.fallback-sites"
REL = "app/src/main/java/com/fongmi/android/tv/playback/vod/VodFallbackPolicy.java"

OLD_SITES = """    private List<Site> getSearchableSites() {
        List<Site> sites = new ArrayList<>();
        for (Site site : VodConfig.get().getSites()) if (isPass(site)) sites.add(site);
        return sites;
    }

    private boolean isPass(Site item) {
        if (state.isAutoFallback() && !item.isChangeable()) return false;
        return item.isSearchable();
    }

    private boolean mismatch(Vod item) {
        if (host.getVodId().equals(item.getId())) return true;
        if (state.hasFailedId(item.getId())) return true;
        if (state.isAutoFallback()) return !item.getName().equals(state.getSearchKeyword());
        return !item.getName().contains(state.getSearchKeyword());
    }
"""

NEW_SITES = """    private List<Site> getSearchableSites() {
        // fengmi.fallback-sites: 网盘站优先参与兜底搜索；不再按 changeable 过滤
        List<Site> pan = new ArrayList<>();
        List<Site> rest = new ArrayList<>();
        for (Site site : VodConfig.get().getSites()) {
            if (!isPass(site)) continue;
            if (com.fongmi.android.tv.utils.PanSiteHelper.isPanSite(site)) pan.add(site);
            else rest.add(site);
        }
        pan.addAll(rest);
        return pan;
    }

    private boolean isPass(Site item) {
        return item.isSearchable();
    }

    private boolean mismatch(Vod item) {
        if (host.getVodId().equals(item.getId())) return true;
        if (state.hasFailedId(item.getId())) return true;
        String keyword = state.getSearchKeyword() == null ? "" : state.getSearchKeyword();
        if (keyword.isEmpty()) return false;
        String name = item.getName() == null ? "" : item.getName();
        if (name.equals(keyword)) return false;
        String a = normalizeSearchKey(name);
        String b = normalizeSearchKey(keyword);
        if (a.isEmpty() || b.isEmpty()) return !name.contains(keyword);
        return !(a.contains(b) || b.contains(a));
    }

    private static String normalizeSearchKey(String text) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = Character.toLowerCase(text.charAt(i));
            if (Character.isLetterOrDigit(c)) sb.append(c);
        }
        return sb.toString();
    }
"""


def main() -> None:
    path = ROOT / REL
    if not path.is_file():
        raise SystemExit(f"[fallback-sites] missing {REL}")
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print("[fallback-sites] already patched")
        return
    if text.count(OLD_SITES) != 1:
        raise SystemExit(f"[fallback-sites] anchor count={text.count(OLD_SITES)}")
    path.write_text(text.replace(OLD_SITES, NEW_SITES, 1), encoding="utf-8")
    print("[fallback-sites] VodFallbackPolicy patched")


if __name__ == "__main__":
    main()
