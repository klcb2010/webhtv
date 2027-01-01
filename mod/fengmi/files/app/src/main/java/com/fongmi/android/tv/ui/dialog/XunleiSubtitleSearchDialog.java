package com.fongmi.android.tv.ui.dialog;

import android.app.Activity;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.fongmi.android.tv.bean.Sub;
import com.fongmi.android.tv.player.PlayerManager;
import com.fongmi.android.tv.player.track.TrackUtil;
import com.github.catvod.net.OkHttp;
import com.github.catvod.utils.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import okhttp3.Request;
import okhttp3.Response;

/** 独立的迅雷字幕搜索；不调用射手 API，也不依赖 MPV 专属播放器接口。 */
public final class XunleiSubtitleSearchDialog {

    private static final String API = "https://api-shoulei-ssl.xunlei.com/oracle/subtitle?name=";
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";

    private XunleiSubtitleSearchDialog() {
    }

    public static void show(Activity activity, PlayerManager player, String keyword) {
        if (activity == null || activity.isFinishing() || player == null || player.isEmpty()) return;
        EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setHint("输入影片名称或集数");
        if (!TextUtils.isEmpty(keyword)) {
            input.setText(keyword.trim());
            input.setSelection(input.length());
        }
        new MaterialAlertDialogBuilder(activity)
                .setTitle("迅雷字幕搜索")
                .setView(input)
                .setNegativeButton("取消", null)
                .setPositiveButton("搜索", (dialog, which) -> search(activity, player, input.getText().toString()))
                .show();
    }

    private static void search(Activity activity, PlayerManager player, String keyword) {
        String query = keyword == null ? "" : keyword.trim();
        if (query.isEmpty()) {
            Toast.makeText(activity, "请输入影片名称", Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(activity, "正在搜索迅雷字幕…", Toast.LENGTH_SHORT).show();
        Task.execute(() -> {
            try {
                List<Item> items = request(query);
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing()) return;
                    if (items.isEmpty()) {
                        Toast.makeText(activity, "没有找到迅雷字幕", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    com.fongmi.android.tv.utils.ModDebugLog.i("XunleiSub", "search q=" + query + " items=" + items.size());
                    showItems(activity, player, items);
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing()) Toast.makeText(activity, "迅雷字幕搜索失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private static List<Item> request(String query) throws Exception {
        String url = API + URLEncoder.encode(query, StandardCharsets.UTF_8.name());
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", UA)
                .header("Referer", "https://sl-m-ssl.xunlei.com/")
                .header("Connection", "close")
                .get()
                .build();
        try (Response response = OkHttp.client().newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) throw new IOException("HTTP " + response.code());
            JsonObject root = JsonParser.parseString(response.body().string()).getAsJsonObject();
            int code = root.has("code") && !root.get("code").isJsonNull() ? root.get("code").getAsInt() : 0;
            if (code != 0) throw new IOException("服务返回 " + code);
            String result = string(root, "result");
            if (!result.isEmpty() && !"ok".equalsIgnoreCase(result)) return new ArrayList<>();
            JsonArray data = root.has("data") && root.get("data").isJsonArray() ? root.getAsJsonArray("data") : new JsonArray();
            Map<String, Item> unique = new LinkedHashMap<>();
            for (JsonElement element : data) {
                if (!element.isJsonObject()) continue;
                JsonObject value = element.getAsJsonObject();
                String downloadUrl = string(value, "url");
                String id = first(value, "cid", "gcid");
                if (id.isEmpty()) id = downloadUrl;
                if (id.isEmpty() || downloadUrl.isEmpty()) continue;
                String name = string(value, "name");
                if (name.isEmpty()) name = id;
                String language = "";
                if (value.has("languages") && value.get("languages").isJsonArray()) {
                    for (JsonElement lang : value.getAsJsonArray("languages")) {
                        if (lang != null && !lang.isJsonNull()) {
                            language = lang.getAsString();
                            if (!language.isEmpty()) break;
                        }
                    }
                }
                if (!unique.containsKey(id)) unique.put(id, new Item(id, name, language, downloadUrl));
            }
            return new ArrayList<>(unique.values());
        }
    }

    private static void showItems(Activity activity, PlayerManager player, List<Item> items) {
        String[] labels = new String[items.size()];
        for (int i = 0; i < items.size(); i++) labels[i] = items.get(i).label();
        new MaterialAlertDialogBuilder(activity)
                .setTitle("选择迅雷字幕")
                .setItems(labels, (dialog, which) -> download(activity, player, items.get(which)))
                .setNegativeButton("取消", null)
                .show();
    }

    private static void download(Activity activity, PlayerManager player, Item item) {
        Toast.makeText(activity, "正在下载字幕…", Toast.LENGTH_SHORT).show();
        Task.execute(() -> {
            File target = null;
            try {
                File dir = new File(activity.getCacheDir(), "xunlei_sub");
                if (!dir.exists() && !dir.mkdirs()) throw new IOException("无法创建字幕缓存目录");
                target = File.createTempFile("xunlei_", extension(item.name), dir);
                Request request = new Request.Builder()
                        .url(item.url)
                        .header("User-Agent", UA)
                        .header("Referer", "https://sl-m-ssl.xunlei.com/")
                        .get()
                        .build();
                try (Response response = OkHttp.client().newCall(request).execute()) {
                    if (!response.isSuccessful() || response.body() == null) throw new IOException("HTTP " + response.code());
                    try (java.io.InputStream in = response.body().byteStream();
                         FileOutputStream out = new FileOutputStream(target)) {
                        byte[] buffer = new byte[16384];
                        int count;
                        while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                    }
                }
                if (!target.isFile() || target.length() == 0) throw new IOException("字幕文件为空");
                File subtitle = target;
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || player == null || player.isEmpty()) return;
                    String format = TrackUtil.getSubtitleMimeType(subtitle.getName());
                    Sub sub = Sub.from(item.name, subtitle.getAbsolutePath(), item.language, format);
                    com.fongmi.android.tv.utils.ModDebugLog.i("XunleiSub", "downloaded name=" + sub.getName()
                            + " size=" + subtitle.length() + " fmt=" + format + " lang=" + sub.getLang());
                    com.fongmi.android.tv.player.subtitle.ExternalSubtitleApplier.apply(player, sub, "xunlei");
                    Toast.makeText(activity, "已加载迅雷字幕：" + item.name, Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                if (target != null) target.delete();
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing()) Toast.makeText(activity, "迅雷字幕下载失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private static String extension(String name) {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        for (String ext : new String[]{".srt", ".ass", ".ssa", ".vtt", ".ttml"}) {
            if (lower.endsWith(ext)) return ext;
        }
        return ".srt";
    }

    private static String first(JsonObject object, String... keys) {
        for (String key : keys) {
            String value = string(object, key);
            if (!value.isEmpty()) return value;
        }
        return "";
    }

    private static String string(JsonObject object, String key) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) return "";
        try {
            return object.get(key).getAsString();
        } catch (Exception ignored) {
            return "";
        }
    }

    private record Item(String id, String name, String language, String url) {
        String label() {
            return TextUtils.isEmpty(language) ? name : name + "  (" + language + ")";
        }
    }
}
