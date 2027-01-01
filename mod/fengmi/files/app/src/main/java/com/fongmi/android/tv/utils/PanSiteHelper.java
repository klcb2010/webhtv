package com.fongmi.android.tv.utils;

import android.text.TextUtils;

import com.fongmi.android.tv.bean.Collect;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.setting.Setting;

import java.util.Locale;

/** Heuristic classifiers for search-result sort preference (speed / pan / music / short). */
public final class PanSiteHelper {

    private static final String[] PAN_KEYS = {
            "网盘", "云盘", "阿里", "夸克", "百度", "迅雷", "uc盘", "uc网盘", "uc浏览器",
            "天翼", "115网盘", "123盘", "123云", "pikpak", "alist", "openlist",
            "pansou", "alipan", "aliyun", "quark", "baidu", "xunlei", "thunder",
            "觅盘", "盘搜", "seed", "推送", "magnet", "磁力", "网盘搜", "云盘搜",
            "九七", "soai", "csp_soai", "yiso", "易搜", "盘搜搜"
    };

    /** 只在 API/JAR/KEY 这种英文串上匹配的窄词表；ext/json 等大字段不参与判定（会大量误命中）。 */
    private static final String[] PAN_API_KEYS = {
            "pansou", "mipan", "pikpak", "aliyundrive", "alipan", "quark", "uc.cn",
            "115.com", "pan.baidu", "pan.quark", "xunlei", "thunder", "cloud.189",
            "alist", "openlist", "seedhub", "yiso", "soai", "csp_seed", "csp_soai"
    };

    private static final String[] MUSIC_KEYS = {
            "音乐", "歌手", "歌单", "专辑", "歌词", "mv", "flac", "ape",
            "网易云", "qq音乐", "酷狗", "酷我", "咪咕", "spotify", "music",
            "audio", "有声", "电台", "播客"
    };

    private static final String[] SHORT_KEYS = {
            "短剧", "短篇", "微剧", "竖屏", "小剧场", "mini剧", "短视频剧",
            "shortdrama", "short_drama", "short-drama", "tiktok剧", "抖音剧"
    };

    private static final String[] VOD_KEYS = {
            "影视", "电影", "电视剧", "剧集", "连续剧", "美剧", "韩剧", "日剧",
            "港剧", "台剧", "国产剧", "欧美剧", "动漫", "动画", "国漫", "日漫",
            "综艺", "纪录片", "影院", "片库", "vod", "movie", "cinema", "tvbox"
    };

    private PanSiteHelper() {}

    public static boolean isPanSite(Site site) {
        if (site == null) return false;
        // 只看名称/KEY/API：ext、jar、playUrl、分类名里常有 pan/uc 等子串，之前会让所有站点都判成网盘。
        if (containsAny(site.getName(), PAN_KEYS)) return true;
        if (containsAny(site.getKey(), PAN_KEYS)) return true;
        if (containsAny(site.getKey(), PAN_API_KEYS)) return true;
        if (containsAny(site.getApi(), PAN_API_KEYS)) return true;
        return false;
    }

    public static boolean isPanVod(Vod vod) {
        if (vod == null) return false;
        if (isPanSite(vod.getSite())) return true;
        return containsAny(vod.getSiteName(), PAN_KEYS) || containsAny(vod.getSiteKey(), PAN_KEYS);
    }

    public static boolean isPanCollect(Collect collect) {
        if (collect == null || collect.getSite() == null) return false;
        return isPanSite(collect.getSite());
    }

    public static boolean isMusicSite(Site site) {
        if (site == null) return false;
        return containsAny(site.getName(), MUSIC_KEYS)
                || containsAny(site.getKey(), MUSIC_KEYS)
                || containsAny(site.getApi(), MUSIC_KEYS);
    }

    public static boolean isMusicVod(Vod vod) {
        if (vod == null) return false;
        if (isMusicSite(vod.getSite())) return true;
        return containsAny(vod.getSiteName(), MUSIC_KEYS)
                || containsAny(vod.getSiteKey(), MUSIC_KEYS)
                || containsAny(vod.getName(), MUSIC_KEYS)
                || containsAny(vod.getTypeName(), MUSIC_KEYS);
    }

    public static boolean isMusicCollect(Collect collect) {
        if (collect == null || collect.getSite() == null) return false;
        return isMusicSite(collect.getSite());
    }

    public static boolean isShortSite(Site site) {
        if (site == null) return false;
        return containsAny(site.getName(), SHORT_KEYS)
                || containsAny(site.getKey(), SHORT_KEYS)
                || containsAny(site.getApi(), SHORT_KEYS);
    }

    public static boolean isShortVod(Vod vod) {
        if (vod == null) return false;
        if (isShortSite(vod.getSite())) return true;
        return containsAny(vod.getSiteName(), SHORT_KEYS)
                || containsAny(vod.getSiteKey(), SHORT_KEYS)
                || containsAny(vod.getName(), SHORT_KEYS)
                || containsAny(vod.getTypeName(), SHORT_KEYS)
                || containsAny(vod.getRemarks(), SHORT_KEYS);
    }

    public static boolean isShortCollect(Collect collect) {
        if (collect == null || collect.getSite() == null) return false;
        return isShortSite(collect.getSite());
    }


    public static boolean isVodSite(Site site) {
        if (site == null) return false;
        if (isPanSite(site) || isMusicSite(site) || isShortSite(site)) return false;
        return containsAny(site.getName(), VOD_KEYS)
                || containsAny(site.getKey(), VOD_KEYS)
                || containsAny(site.getApi(), VOD_KEYS);
    }

    public static boolean isVodVod(Vod vod) {
        if (vod == null) return false;
        if (isPanVod(vod) || isMusicVod(vod) || isShortVod(vod)) return false;
        if (isVodSite(vod.getSite())) return true;
        return containsAny(vod.getSiteName(), VOD_KEYS)
                || containsAny(vod.getSiteKey(), VOD_KEYS)
                || containsAny(vod.getName(), VOD_KEYS)
                || containsAny(vod.getTypeName(), VOD_KEYS)
                || containsAny(vod.getRemarks(), VOD_KEYS);
    }

    public static boolean isVodCollect(Collect collect) {
        if (collect == null || collect.getSite() == null) return false;
        return isVodSite(collect.getSite());
    }

    /** Match current search-result prefer mode. Speed mode always false. */
    public static boolean matchesSearchPrefer(Vod vod) {
        int mode = Setting.getSearchResultPrefer();
        if (mode == Setting.SEARCH_PREFER_PAN) return isPanVod(vod);
        if (mode == Setting.SEARCH_PREFER_MUSIC) return isMusicVod(vod);
        if (mode == Setting.SEARCH_PREFER_SHORT) return isShortVod(vod);
        if (mode == Setting.SEARCH_PREFER_VOD) return isVodVod(vod);
        return false;
    }

    public static boolean matchesSearchPreferSite(Site site) {
        int mode = Setting.getSearchResultPrefer();
        if (mode == Setting.SEARCH_PREFER_PAN) return isPanSite(site);
        if (mode == Setting.SEARCH_PREFER_MUSIC) return isMusicSite(site);
        if (mode == Setting.SEARCH_PREFER_SHORT) return isShortSite(site);
        if (mode == Setting.SEARCH_PREFER_VOD) return isVodSite(site);
        return false;
    }

    public static boolean matchesSearchPreferCollect(Collect collect) {
        int mode = Setting.getSearchResultPrefer();
        if (mode == Setting.SEARCH_PREFER_PAN) return isPanCollect(collect);
        if (mode == Setting.SEARCH_PREFER_MUSIC) return isMusicCollect(collect);
        if (mode == Setting.SEARCH_PREFER_SHORT) return isShortCollect(collect);
        if (mode == Setting.SEARCH_PREFER_VOD) return isVodCollect(collect);
        return false;
    }

    /** @deprecated use containsAny with PAN_KEYS */
    public static boolean isPanText(String text) {
        return containsAny(text, PAN_KEYS);
    }

    private static boolean containsAny(String text, String[] keys) {
        if (TextUtils.isEmpty(text)) return false;
        String t = text.toLowerCase(Locale.ROOT);
        for (String k : keys) {
            if (t.contains(k.toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    /** Stable preference ordering; unmatched items retain their original order. */
    public static void sortPreferredSites(java.util.List<Site> items) {
        if (items != null && Setting.isSearchPreferActive()) {
            items.sort((a, b) -> Boolean.compare(matchesSearchPreferSite(b), matchesSearchPreferSite(a)));
        }
    }

    public static void sortPreferredVods(java.util.List<Vod> items) {
        if (items != null && Setting.isSearchPreferActive()) {
            items.sort((a, b) -> Boolean.compare(matchesSearchPrefer(b), matchesSearchPrefer(a)));
        }
    }

    public static void sortPreferredCollects(java.util.List<Collect> items) {
        if (items == null || items.size() < 3 || !Setting.isSearchPreferActive()) return;
        Collect all = items.get(0);
        java.util.List<Collect> preferred = new java.util.ArrayList<>();
        java.util.List<Collect> rest = new java.util.ArrayList<>();
        for (int i = 1; i < items.size(); i++) {
            Collect item = items.get(i);
            (matchesSearchPreferCollect(item) ? preferred : rest).add(item);
        }
        items.clear();
        items.add(all);
        items.addAll(preferred);
        items.addAll(rest);
    }

    public static java.util.List<Vod> sortPlaybackVods(java.util.List<Vod> source) {
        java.util.List<Vod> items = new java.util.ArrayList<>(source == null ? java.util.Collections.emptyList() : source);
        if (Setting.isPlayDirectPanPrefer()) {
            items.sort((a, b) -> Boolean.compare(isPanVod(b), isPanVod(a)));
        } else {
            sortPreferredVods(items);
        }
        return items;
    }

    /** 站点分类列表重排：命中的排前面，其余保持到达顺序。 */
    public static java.util.List<Collect> orderPreferredCollects(java.util.List<Collect> source) {
        java.util.List<Collect> items = new java.util.ArrayList<>();
        if (source == null) return items;
        if (!Setting.isSearchPreferActive()) {
            items.addAll(source);
            return items;
        }
        java.util.List<Collect> preferred = new java.util.ArrayList<>();
        java.util.List<Collect> rest = new java.util.ArrayList<>();
        for (Collect item : source) (matchesSearchPreferCollect(item) ? preferred : rest).add(item);
        items.addAll(preferred);
        items.addAll(rest);
        return items;
    }

}
