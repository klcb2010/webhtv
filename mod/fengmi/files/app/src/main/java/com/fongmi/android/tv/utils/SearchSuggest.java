package com.fongmi.android.tv.utils;

import android.net.Uri;
import android.text.TextUtils;

import com.fongmi.android.tv.bean.Word;
import com.github.catvod.utils.Json;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * fengmi: 搜索联想（爱奇艺 + 腾讯合并去重），移植自 webhtv 主分支。
 */
public class SearchSuggest {

    private static final int LIMIT = 20;

    public static String iqiyiUrl(String keyword) {
        return "https://suggest.video.iqiyi.com/?if=mobile&key=" + Uri.encode(keyword);
    }

    public static String tencentUrl(String keyword) {
        return "https://tv.aiseet.atianqi.com/i-tvbin/qtv_video/search/get_search_smart_box?format=json&page_num=0&page_size=10&key=" + Uri.encode(keyword);
    }

    public static List<Word.Data> parseIqiyi(String result) {
        return Word.objectFrom(result).getData();
    }

    public static List<Word.Data> parseTencent(String result) {
        List<String> titles = new ArrayList<>();
        try {
            JsonObject root = Json.parse(result).getAsJsonObject();
            JsonObject data = root.getAsJsonObject("data");
            JsonObject search = data.getAsJsonObject("search_data");
            JsonArray groups = search.getAsJsonArray("vecGroupData");
            for (JsonElement groupElement : groups) {
                JsonArray groupData = groupElement.getAsJsonObject().getAsJsonArray("group_data");
                for (JsonElement itemElement : groupData) {
                    String title = getTencentTitle(itemElement.getAsJsonObject());
                    if (!TextUtils.isEmpty(title)) titles.add(title);
                }
            }
        } catch (Exception ignored) {
        }
        return toData(titles);
    }

    public static List<Word.Data> merge(List<Word.Data> first, List<Word.Data> second) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        addAll(set, first);
        addAll(set, second);
        List<String> titles = new ArrayList<>();
        for (String title : set) {
            if (titles.size() >= LIMIT) break;
            titles.add(title);
        }
        return toData(titles);
    }

    private static List<Word.Data> toData(List<String> titles) {
        if (titles == null || titles.isEmpty()) return new ArrayList<>();
        JsonObject root = new JsonObject();
        JsonArray data = new JsonArray();
        for (String title : titles) {
            JsonObject item = new JsonObject();
            item.addProperty("title", title);
            data.add(item);
        }
        root.add("data", data);
        return Word.objectFrom(root.toString()).getData();
    }

    private static void addAll(LinkedHashSet<String> set, List<Word.Data> items) {
        if (items == null) return;
        for (Word.Data item : items) {
            String title = clean(item.getTitle());
            if (!TextUtils.isEmpty(title)) set.add(title);
        }
    }

    private static String getTencentTitle(JsonObject item) {
        String title = "";
        try {
            JsonObject args = item.getAsJsonObject("action").getAsJsonObject("actionArgs");
            title = args.getAsJsonObject("search_keyword").getAsJsonPrimitive("strVal").getAsString();
        } catch (Exception ignored) {
        }
        if (!TextUtils.isEmpty(title)) return clean(title);
        try {
            title = item.getAsJsonObject("cell_info").getAsJsonPrimitive("title").getAsString();
        } catch (Exception ignored) {
        }
        return clean(title);
    }

    private static String clean(String title) {
        if (TextUtils.isEmpty(title)) return "";
        return title.replaceAll("(?i)</?hl>", "").replaceAll("\\s+", " ").trim();
    }
}
