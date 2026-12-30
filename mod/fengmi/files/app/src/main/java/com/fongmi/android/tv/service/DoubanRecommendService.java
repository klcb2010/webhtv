package com.fongmi.android.tv.service;

import android.text.TextUtils;
import android.util.Log;

import com.github.catvod.net.OkHttp;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 豆瓣相关推荐（无官方 Key）：suggest 取条目，再拉推荐列表。
 * 失败返回空列表，由上层隐藏面板，不抛到主线程。
 */
public final class DoubanRecommendService {

    private static final String TAG = "DoubanRecommend";
    private static final int MAX = 8;
    private static final int REC_COUNT = 30;   // 拉取候选数（需逐条过滤「在哪儿看」）
    private static final int PROBE_MAX = 12;   // 单次推荐最多探测多少条详情
    private static final java.util.concurrent.ConcurrentHashMap<String, Boolean> AVAIL_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final Pattern SUBJECT_ID = Pattern.compile("/subject/(\\d+)/");
    private static final Pattern REC_BLOCK = Pattern.compile(
            "recommendations-bd[\\s\\S]*?</div>", Pattern.CASE_INSENSITIVE);
    private static final Pattern REC_ITEM = Pattern.compile(
            "<a[^>]*href=\"[^\"]*/subject/(\\d+)/[^\"]*\"[^>]*>([^<]{1,40})</a>",
            Pattern.CASE_INSENSITIVE);

    private DoubanRecommendService() {}

    public static List<AiRecommendService.Item> load(String title) throws Exception {
        List<AiRecommendService.Item> out = new ArrayList<>();
        if (TextUtils.isEmpty(title)) return out;
        String q = title.trim();
        // 去掉常见集数后缀，提高命中
        q = q.replaceAll("(?i)[\\s\\-_]*第?[0-9一二三四五六七八九十百]+[集期话].*$", "").trim();
        q = q.replaceAll("(?i)[\\s\\-_]*S\\d{1,2}E\\d{1,3}.*$", "").trim();
        if (q.isEmpty()) q = title.trim();

        String subjectId = resolveSubjectId(q);
        if (TextUtils.isEmpty(subjectId)) {
            com.fongmi.android.tv.utils.ModDebugLog.w(TAG, "no subject for " + q);
            return out;
        }

        // 1) rexxar 接口（轻量 JSON）
        try {
            out.addAll(loadRexxar(subjectId, q));
        } catch (Throwable e) {
            com.fongmi.android.tv.utils.ModDebugLog.w(TAG, "rexxar fail: " + e.getMessage());
        }
        if (!out.isEmpty()) return limit(out);

        // 2) 网页「喜欢这部的人也喜欢」
        try {
            out.addAll(loadHtml(subjectId, q));
        } catch (Throwable e) {
            com.fongmi.android.tv.utils.ModDebugLog.w(TAG, "html fail: " + e.getMessage());
        }
        return limit(out);
    }

    private static List<AiRecommendService.Item> limit(List<AiRecommendService.Item> list) {
        if (list.size() <= MAX) return list;
        return new ArrayList<>(list.subList(0, MAX));
    }

    /**
     * 按导演推荐（MPV-ADD）：推送 / 网盘资源在豆瓣查不到条目时，
     * 用导演名解析豆瓣影人，再取该影人的「导演」作品（排除当前片）。
     * 没有其它作品（导演只有这一部）时返回空列表，由上层显示「暂无推荐」。
     */
    public static List<AiRecommendService.Item> loadByDirector(String director, String exclude) {
        List<AiRecommendService.Item> out = new ArrayList<>();
        String name = firstDirectorName(director);
        if (TextUtils.isEmpty(name)) return out;
        try {
            String celebrityId = resolveCelebrityId(name);
            if (TextUtils.isEmpty(celebrityId)) {
                com.fongmi.android.tv.utils.ModDebugLog.w(TAG, "no celebrity for " + name);
                return out;
            }
            out.addAll(loadCelebrityWorks(celebrityId, exclude));
        } catch (Throwable e) {
            com.fongmi.android.tv.utils.ModDebugLog.w(TAG, "director fail: " + e.getMessage());
        }
        return limit(out);
    }

    // ---------------- 分集名反查（如「01~4K [美人首(一)]」→「美人首」） ----------------

    /** 从剧集的分集标题里提取候选关键词，按出现次数排序（同单元的多集标题会重复）。 */
    public static List<String> episodeKeywords(com.fongmi.android.tv.bean.Vod vod) {
        List<String> out = new ArrayList<>();
        if (vod == null) return out;
        try {
            List<com.fongmi.android.tv.bean.Flag> flags = vod.getFlags();
            if (flags == null) return out;
            LinkedHashMap<String, Integer> counts = new LinkedHashMap<>();
            int seen = 0;
            for (com.fongmi.android.tv.bean.Flag flag : flags) {
                if (flag == null) continue;
                List<com.fongmi.android.tv.bean.Episode> episodes = flag.getEpisodes();
                if (episodes == null) continue;
                for (com.fongmi.android.tv.bean.Episode episode : episodes) {
                    if (seen++ > 200) break;
                    String keyword = keywordFromEpisode(episode == null ? "" : episode.getName());
                    if (keyword.isEmpty()) continue;
                    Integer old = counts.get(keyword);
                    counts.put(keyword, old == null ? 1 : old + 1);
                }
            }
            List<Map.Entry<String, Integer>> list = new ArrayList<>(counts.entrySet());
            list.sort((a, b) -> b.getValue() - a.getValue());
            for (Map.Entry<String, Integer> entry : list) {
                if (out.size() >= 3) break;
                out.add(entry.getKey());
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static String keywordFromEpisode(String name) {
        if (name == null) return "";
        String s = name.trim();
        if (s.isEmpty()) return "";
        // 去掉目录与扩展名（如「聊.宅/01-08/S01E01.mkv」）
        int slash = Math.max(s.lastIndexOf('/'), s.lastIndexOf('\\'));
        if (slash >= 0) s = s.substring(slash + 1);
        s = s.replaceAll("(?i)\\.(mkv|mp4|avi|ts|rmvb|flv|mov|m4v|wmv|mk3d)\\s*$", "").trim();
        Matcher m = Pattern.compile("[\\[【]([^\\]】]+)[\\]】]").matcher(s);
        if (m.find()) s = m.group(1);
        s = s.replaceAll("[（(][^）)]*[）)]", "");
        s = s.replaceAll("第?\\s*[0-9一二三四五六七八九十百]+\\s*[集期话回].*$", "").trim();
        s = s.replaceAll("^[0-9\\s~\\-_.]+", "").trim();
        if (s.length() < 2 || s.length() > 20) return "";
        if (s.matches("[0-9a-zA-Z\\s~\\-_.]+")) return "";
        // 排除网址/站名水印（如「最新电影www.dyg7.com」）与文件路径
        if (s.matches(".*(www|http|://|\\.com|\\.cn|\\.net|\\.org|/|\\\\)[\\s\\S]*")) return "";
        if (s.matches(".*(预告|花絮|特辑|彩蛋|片花|完整版|抢先看|全集|最新电影|高清|更新).*")) return "";
        // 只接受纯中文关键词，避免把「S01E01」「聊.宅」之类当片名去搜
        if (!isChinese(s)) return "";
        return s;
    }

    /** 分集名 → 豆瓣条目 → 导演 → 该导演其它作品；命中不到时再借豆瓣讨论区的高频词反查剧名。 */
    public static List<AiRecommendService.Item> loadByEpisodeKeywords(List<String> keywords, String exclude) {
        List<AiRecommendService.Item> out = new ArrayList<>();
        if (keywords == null || keywords.isEmpty()) return out;
        for (String keyword : keywords) {
            if (TextUtils.isEmpty(keyword)) continue;
            out = bySubjectWord(keyword, exclude);
            if (!out.isEmpty()) return limit(out);
            for (String related : discussionKeywords(keyword)) {
                out = bySubjectWord(related, exclude);
                if (!out.isEmpty()) return limit(out);
            }
        }
        return limit(out);
    }

    private static List<AiRecommendService.Item> bySubjectWord(String word, String exclude) {
        List<AiRecommendService.Item> out = new ArrayList<>();
        try {
            for (String id : searchSubjectIds(word)) {
                String directors = fetchDirectors(id);
                if (TextUtils.isEmpty(directors)) continue;
                out = loadByDirector(directors, exclude);
                if (!out.isEmpty()) return out;
            }
        } catch (Throwable e) {
            com.fongmi.android.tv.utils.ModDebugLog.w(TAG, "episode word fail " + word + ": " + e.getMessage());
        }
        return out;
    }

    private static List<String> searchSubjectIds(String word) throws Exception {
        List<String> ids = new ArrayList<>();
        String url = "https://m.douban.com/rexxar/api/v2/search/subjects?q="
                + URLEncoder.encode(word, StandardCharsets.UTF_8.name());
        Map<String, String> headers = baseHeaders("https://m.douban.com/search/");
        headers.put("Accept", "application/json, text/plain, */*");
        String body = OkHttp.string(url, headers);
        if (TextUtils.isEmpty(body)) return ids;
        JsonElement root = JsonParser.parseString(body);
        if (!root.isJsonObject()) return ids;
        JsonObject o = root.getAsJsonObject();
        if (!o.has("subjects")) return ids;
        JsonElement subjects = o.get("subjects");
        if (subjects == null || !subjects.isJsonObject()) return ids;
        JsonElement items = subjects.getAsJsonObject().get("items");
        if (items == null || !items.isJsonArray()) return ids;
        for (JsonElement el : items.getAsJsonArray()) {
            if (el == null || !el.isJsonObject()) continue;
            JsonObject it = el.getAsJsonObject();
            String id = "";
            String title = "";
            if (it.has("target") && it.get("target").isJsonObject()) {
                id = firstString(it.getAsJsonObject("target"), "id");
                title = firstString(it.getAsJsonObject("target"), "title");
            }
            if (TextUtils.isEmpty(id)) id = firstString(it, "target_id");
            // 只认片名里包含关键词的搜索结果，避免水印/文件名搜到无关条目后按别的导演推荐
            if (TextUtils.isEmpty(title) || !title.contains(word)) continue;
            if (!TextUtils.isEmpty(id) && !ids.contains(id)) ids.add(id);
            if (ids.size() >= 3) break;
        }
        return ids;
    }

    private static String fetchDirectors(String subjectId) {
        String[] paths = {
                "https://m.douban.com/rexxar/api/v2/tv/" + subjectId + "?ck=&for_mobile=1",
                "https://m.douban.com/rexxar/api/v2/movie/" + subjectId + "?ck=&for_mobile=1"
        };
        Map<String, String> headers = baseHeaders("https://m.douban.com/movie/subject/" + subjectId + "/");
        headers.put("Accept", "application/json, text/plain, */*");
        for (String url : paths) {
            try {
                String body = OkHttp.string(url, headers);
                if (TextUtils.isEmpty(body) || body.trim().startsWith("<")) continue;
                JsonElement root = JsonParser.parseString(body);
                if (!root.isJsonObject()) continue;
                JsonObject o = root.getAsJsonObject();
                if (!o.has("directors") || !o.get("directors").isJsonArray()) continue;
                StringBuilder sb = new StringBuilder();
                for (JsonElement el : o.getAsJsonArray("directors")) {
                    if (el == null || !el.isJsonObject()) continue;
                    String name = firstString(el.getAsJsonObject(), "name");
                    if (TextUtils.isEmpty(name)) continue;
                    if (sb.length() > 0) sb.append(" / ");
                    sb.append(name.trim());
                }
                if (sb.length() > 0) return sb.toString();
            } catch (Throwable ignored) {
            }
        }
        return "";
    }

    /** 豆瓣讨论区搜索该词 → 标题里反复出现的 2~4 字词（如「美人首」的讨论里高频出现「聊斋」）。 */
    private static List<String> discussionKeywords(String word) {
        List<String> out = new ArrayList<>();
        try {
            String url = "https://m.douban.com/rexxar/api/v2/search?q="
                    + URLEncoder.encode(word, StandardCharsets.UTF_8.name());
            Map<String, String> headers = baseHeaders("https://m.douban.com/search/");
            headers.put("Accept", "application/json, text/plain, */*");
            String body = OkHttp.string(url, headers);
            if (TextUtils.isEmpty(body)) return out;
            JsonElement root = JsonParser.parseString(body);
            if (!root.isJsonObject()) return out;
            JsonObject o = root.getAsJsonObject();
            if (!o.has("contents")) return out;
            JsonElement contents = o.get("contents");
            if (contents == null || !contents.isJsonObject()) return out;
            JsonElement items = contents.getAsJsonObject().get("items");
            if (items == null || !items.isJsonArray()) return out;
            LinkedHashMap<String, Integer> counts = new LinkedHashMap<>();
            int seen = 0;
            for (JsonElement el : items.getAsJsonArray()) {
                if (seen++ >= 20) break;
                if (el == null || !el.isJsonObject()) continue;
                JsonObject it = el.getAsJsonObject();
                String title = "";
                if (it.has("target") && it.get("target").isJsonObject()) {
                    title = firstString(it.getAsJsonObject("target"), "title");
                }
                if (TextUtils.isEmpty(title)) continue;
                String rest = title.replace(word, "");
                for (int size = 2; size <= 4; size++) {
                    for (int i = 0; i + size <= rest.length(); i++) {
                        String gram = rest.substring(i, i + size);
                        if (!isChinese(gram)) continue;
                        Integer old = counts.get(gram);
                        counts.put(gram, old == null ? 1 : old + 1);
                    }
                }
            }
            List<Map.Entry<String, Integer>> list = new ArrayList<>(counts.entrySet());
            list.sort((a, b) -> b.getValue() - a.getValue());
            for (Map.Entry<String, Integer> entry : list) {
                if (entry.getValue() < 3) break;
                if (out.size() >= 3) break;
                out.add(entry.getKey());
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static boolean isChinese(String value) {
        if (value == null || value.isEmpty()) return false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x4e00 || c > 0x9fff) return false;
        }
        return true;
    }

    private static String firstDirectorName(String director) {
        if (director == null) return "";
        String[] parts = director.split("[/,，、|;；]+");
        for (String part : parts) {
            String s = part == null ? "" : part.trim();
            if (!s.isEmpty()) return s;
        }
        return "";
    }

    private static String resolveCelebrityId(String name) throws Exception {
        String url = "https://movie.douban.com/j/subject_suggest?q="
                + URLEncoder.encode(name, StandardCharsets.UTF_8.name());
        String body = OkHttp.string(url, baseHeaders("https://movie.douban.com/"));
        if (TextUtils.isEmpty(body) || !body.trim().startsWith("[")) return null;
        JsonArray arr = JsonParser.parseString(body).getAsJsonArray();
        for (JsonElement el : arr) {
            if (el == null || !el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            String type = o.has("type") && !o.get("type").isJsonNull() ? o.get("type").getAsString() : "";
            String link = o.has("url") && !o.get("url").isJsonNull() ? o.get("url").getAsString() : "";
            if (!"celebrity".equalsIgnoreCase(type) && !link.contains("/celebrity/")) continue;
            if (o.has("id") && !o.get("id").isJsonNull()) {
                try {
                    String id = o.get("id").getAsString();
                    if (!TextUtils.isEmpty(id)) return id;
                } catch (Throwable ignored) {}
            }
            Matcher m = Pattern.compile("/celebrity/(\\d+)").matcher(link);
            if (m.find()) return m.group(1);
        }
        return null;
    }

    private static List<AiRecommendService.Item> loadCelebrityWorks(String celebrityId, String exclude) throws Exception {
        List<AiRecommendService.Item> out = new ArrayList<>();
        String page = "https://m.douban.com/movie/celebrity/" + celebrityId;
        String url = "https://m.douban.com/rexxar/api/v2/celebrity/" + celebrityId + "/works?count=50";
        Map<String, String> headers = baseHeaders(page);
        headers.put("Referer", page);
        headers.put("Accept", "application/json, text/plain, */*");
        String body = OkHttp.string(url, headers);
        if (TextUtils.isEmpty(body)) return out;
        JsonElement root = JsonParser.parseString(body);
        if (!root.isJsonObject()) return out;
        JsonObject rootObj = root.getAsJsonObject();
        if (!rootObj.has("works") || !rootObj.get("works").isJsonArray()) return out;
        JsonArray arr = rootObj.getAsJsonArray("works");
        String excludeBase = baseTitle(exclude);
        LinkedHashMap<String, AiRecommendService.Item> map = new LinkedHashMap<>();
        for (JsonElement el : arr) {
            if (el == null || !el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            if (!isDirectorRole(o)) continue;
            if (!o.has("work") || !o.get("work").isJsonObject()) continue;
            JsonObject work = o.getAsJsonObject("work");
            String title = firstString(work, "title");
            if (TextUtils.isEmpty(title)) continue;
            title = title.trim();
            if (!excludeBase.isEmpty() && baseTitle(title).equals(excludeBase)) continue;
            // MPV-ADD: 只推荐豆瓣有「在哪儿看」的作品（未上映/刚立项的过滤掉）
            if (work.has("has_linewatch") && !work.get("has_linewatch").isJsonNull()) {
                boolean has = false;
                try { has = work.get("has_linewatch").getAsBoolean(); } catch (Throwable ignored) {}
                if (!has) continue;
            } else if (!probeWatchable(firstString(work, "id"), new int[]{1})) {
                continue;
            }
            int year = 0;
            try {
                String ys = firstString(work, "year").replaceAll("\\D", "");
                if (!ys.isEmpty()) year = Integer.parseInt(ys.substring(0, Math.min(4, ys.length())));
            } catch (Throwable ignored) {}
            map.put(title, new AiRecommendService.Item(title, year, firstString(work, "type"), ""));
            if (map.size() >= MAX) break;
        }
        out.addAll(map.values());
        return out;
    }

    private static boolean isDirectorRole(JsonObject item) {
        if (item == null || !item.has("roles") || !item.get("roles").isJsonArray()) return false;
        for (JsonElement r : item.getAsJsonArray("roles")) {
            if (r == null || r.isJsonNull()) continue;
            try {
                String role = r.getAsString();
                if (role != null && role.contains("导演")) return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }

    /** 去掉括号补充（如「（臻彩）」）与符号，用于比较当前片与导演作品名。 */
    private static String baseTitle(String title) {
        if (title == null) return "";
        String s = title.replaceAll("[（(][^）)]*[）)]", "");
        s = s.replaceAll("[\\s\\-_·:：,，.。!！?？]+", "");
        return s.toLowerCase(java.util.Locale.ROOT);
    }

    private static String resolveSubjectId(String q) throws Exception {
        String url = "https://movie.douban.com/j/subject_suggest?q="
                + URLEncoder.encode(q, StandardCharsets.UTF_8.name());
        Map<String, String> headers = baseHeaders("https://movie.douban.com/");
        String body = OkHttp.string(url, headers);
        if (TextUtils.isEmpty(body) || !body.trim().startsWith("[")) return null;
        JsonArray arr = JsonParser.parseString(body).getAsJsonArray();
        for (JsonElement el : arr) {
            if (el == null || !el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            if (o.has("id") && !o.get("id").isJsonNull()) {
                return o.get("id").getAsString();
            }
            if (o.has("url") && !o.get("url").isJsonNull()) {
                Matcher m = SUBJECT_ID.matcher(o.get("url").getAsString());
                if (m.find()) return m.group(1);
            }
        }
        return null;
    }

    private static List<AiRecommendService.Item> loadRexxar(String subjectId, String exclude) throws Exception {
        List<AiRecommendService.Item> out = new ArrayList<>();
        // movie / tv 都试
        String[] paths = {
                "https://m.douban.com/rexxar/api/v2/movie/" + subjectId + "/recommendations?count=" + REC_COUNT,
                "https://m.douban.com/rexxar/api/v2/tv/" + subjectId + "/recommendations?count=" + REC_COUNT,
                "https://m.douban.com/rexxar/api/v2/subject/" + subjectId + "/recommendations?count=" + REC_COUNT
        };
        Map<String, String> headers = baseHeaders("https://m.douban.com/movie/subject/" + subjectId + "/");
        headers.put("Accept", "application/json, text/plain, */*");
        for (String url : paths) {
            try {
                String body = OkHttp.string(url, headers);
                if (TextUtils.isEmpty(body)) continue;
                JsonElement root = JsonParser.parseString(body);
                JsonArray arr = null;
                if (root.isJsonArray()) arr = root.getAsJsonArray();
                else if (root.isJsonObject()) {
                    JsonObject o = root.getAsJsonObject();
                    if (o.has("subjects") && o.get("subjects").isJsonArray()) arr = o.getAsJsonArray("subjects");
                    else if (o.has("items") && o.get("items").isJsonArray()) arr = o.getAsJsonArray("items");
                    else if (o.has("data") && o.get("data").isJsonArray()) arr = o.getAsJsonArray("data");
                }
                if (arr == null) continue;
                LinkedHashMap<String, AiRecommendService.Item> map = new LinkedHashMap<>();
                int[] budget = new int[]{PROBE_MAX};
                for (JsonElement el : arr) {
                    if (el == null || !el.isJsonObject()) continue;
                    JsonObject o = el.getAsJsonObject();
                    String title = firstString(o, "title", "name", "orginal_title", "original_title");
                    if (TextUtils.isEmpty(title)) continue;
                    title = title.trim();
                    if (title.equals(exclude) || title.equals(exclude.trim())) continue;
                    // MPV-ADD: 只推荐豆瓣有「在哪儿看」的条目（未上映/刚立项的过滤掉）
                    String sid = firstString(o, "id");
                    if (!TextUtils.isEmpty(sid)) {
                        if (budget[0] <= 0) break;
                        if (!probeWatchable(sid, budget)) continue;
                    }
                    int year = 0;
                    try {
                        if (o.has("year") && !o.get("year").isJsonNull()) {
                            String ys = o.get("year").getAsString().replaceAll("\\D", "");
                            if (!ys.isEmpty()) year = Integer.parseInt(ys.substring(0, Math.min(4, ys.length())));
                        }
                    } catch (Throwable ignored) {}
                    map.put(title, new AiRecommendService.Item(title, year, "", ""));
                    if (map.size() >= MAX) break;
                }
                if (!map.isEmpty()) {
                    out.addAll(map.values());
                    return out;
                }
            } catch (Throwable e) {
                com.fongmi.android.tv.utils.ModDebugLog.w(TAG, "rexxar path fail " + url + " " + e.getMessage());
            }
        }
        return out;
    }

    private static List<AiRecommendService.Item> loadHtml(String subjectId, String exclude) throws Exception {
        List<AiRecommendService.Item> out = new ArrayList<>();
        String url = "https://movie.douban.com/subject/" + subjectId + "/";
        Map<String, String> headers = baseHeaders(url);
        String html = OkHttp.string(url, headers);
        if (TextUtils.isEmpty(html)) return out;
        Matcher block = REC_BLOCK.matcher(html);
        String section = html;
        if (block.find()) section = block.group();
        Matcher m = REC_ITEM.matcher(section);
        LinkedHashMap<String, AiRecommendService.Item> map = new LinkedHashMap<>();
        int[] budget = new int[]{PROBE_MAX};
        while (m.find()) {
            String title = m.group(2) == null ? "" : m.group(2).trim();
            if (title.isEmpty() || title.equals(exclude)) continue;
            if (title.contains("的图片") || title.length() > 30) continue;
            String sid = m.group(1);
            if (!TextUtils.isEmpty(sid)) {
                if (budget[0] <= 0) break;
                if (!probeWatchable(sid, budget)) continue;
            }
            map.put(title, new AiRecommendService.Item(title, 0, "", ""));
            if (map.size() >= MAX) break;
        }
        out.addAll(map.values());
        return out;
    }

    /** 豆瓣条目是否有「在哪儿看」标记（vendors / linewatches 非空，或 has_linewatch=true）。 */
    private static boolean probeWatchable(String subjectId, int[] budget) {
        if (TextUtils.isEmpty(subjectId)) return true;
        Boolean cached = AVAIL_CACHE.get(subjectId);
        if (cached != null) return cached;
        if (budget != null) {
            if (budget[0] <= 0) return false;
            budget[0]--;
        }
        boolean ok = false;
        try {
            ok = fetchWatchable(subjectId);
        } catch (Throwable ignored) {}
        if (AVAIL_CACHE.size() > 256) AVAIL_CACHE.clear();
        AVAIL_CACHE.put(subjectId, ok);
        return ok;
    }

    private static boolean fetchWatchable(String subjectId) {
        String[] paths = {
                "https://m.douban.com/rexxar/api/v2/tv/" + subjectId + "?ck=&for_mobile=1",
                "https://m.douban.com/rexxar/api/v2/movie/" + subjectId + "?ck=&for_mobile=1"
        };
        Map<String, String> headers = baseHeaders("https://m.douban.com/movie/subject/" + subjectId + "/");
        headers.put("Accept", "application/json, text/plain, */*");
        for (String url : paths) {
            try {
                String body = OkHttp.string(url, headers);
                if (TextUtils.isEmpty(body) || body.trim().startsWith("<")) continue;
                JsonElement root = JsonParser.parseString(body);
                if (!root.isJsonObject()) continue;
                JsonObject o = root.getAsJsonObject();
                if (!o.has("title") || TextUtils.isEmpty(firstString(o, "title"))) continue;
                if (o.has("vendors") && o.get("vendors").isJsonArray()
                        && o.getAsJsonArray("vendors").size() > 0) return true;
                if (o.has("linewatches") && o.get("linewatches").isJsonArray()
                        && o.getAsJsonArray("linewatches").size() > 0) return true;
                if (o.has("has_linewatch") && !o.get("has_linewatch").isJsonNull()) {
                    try { return o.get("has_linewatch").getAsBoolean(); } catch (Throwable ignored) {}
                }
                return false;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private static String firstString(JsonObject o, String... keys) {
        for (String k : keys) {
            if (o.has(k) && !o.get(k).isJsonNull()) {
                try {
                    String s = o.get(k).getAsString();
                    if (!TextUtils.isEmpty(s)) return s;
                } catch (Throwable ignored) {}
            }
        }
        return "";
    }

    private static Map<String, String> baseHeaders(String referer) {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("User-Agent", "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");
        h.put("Referer", referer);
        h.put("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8");
        return h;
    }
}
