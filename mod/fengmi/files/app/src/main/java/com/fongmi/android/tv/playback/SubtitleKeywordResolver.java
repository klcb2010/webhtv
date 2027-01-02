package com.fongmi.android.tv.playback;

import android.text.TextUtils;

import androidx.media3.common.MediaMetadata;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * fengmi: 外挂字幕搜索的关键词预填。
 *
 * <p>盘搜/分享类结果（九七搜索、快映夸克…）的剧名常常是站点占位名，如「夸克分享」，
 * 真正的影片名在视频标题（集名 / 文件名）里：
 * 「夸克分享：2026恐怖片《奥德赛》/奥德赛.Odyssey.2025.1080p中英字幕.mp4」。
 * 预填时不能拿「夸克分享」去搜，要抽出片名：优先中文片名（《…》或第一段中文），
 * 其次其它语言片名（如 Odyssey）。逻辑对齐 main 分支的 cleanTitleForSearch。</p>
 */
public final class SubtitleKeywordResolver {

    private static final Pattern BOOK = Pattern.compile("《([^》]{1,40})》");
    private static final Pattern SHARE_ONLY = Pattern.compile(
            "(?i)^(夸克|百度|迅雷|阿里|uc|115|天翼|移动|彩云|网盘|云盘|磁力|迅雷云盘|夸克网盘|百度网盘|阿里云盘|123|pikpak|ed2k)?[\\u4e00-\\u9fff]{0,4}分享$");
    private static final Pattern NOISE = Pattern.compile(
            "(?i)^(\\d{4}|\\d{1,2}|\\d{3,4}p|4k|8k|hdr|hdr10|dv|sdr|10bit|8bit|"
                    + "web-?dl|webrip|bluray|bdrip|hdtv|remux|hmax|x264|x265|h264|h265|hevc|avc|aac|ac3|eac3|dts|atmos|ddp\\d?(\\.\\d)?|dd\\d?(\\.\\d)?|"
                    + "mp4|mkv|ts|avi|mov|flv|wmv|rmvb|m2ts|mka|m4v|webm|mp3|flac)$");
    private static final Pattern NOISE_CJK = Pattern.compile(
            "(中英字幕|中文字幕|中英双字|双语字幕|中英双语|中字|双字|字幕|国语|粤语|英语|中英|简繁|简中|繁中|合集|全集|高清|超清|蓝光|未删减|导演剪辑版|加长版)");
    private static final Pattern EPISODE = Pattern.compile("(?i)^(s\\d{1,2}e\\d{1,3}|e\\d{1,3}|ep\\d{1,3}|第\\d{1,4}集|第\\d{1,4}话)$");
    private static final Pattern YEAR_PREFIX = Pattern.compile("^(19|20)\\d{2}\\s*");
    private static final Pattern KIND_PREFIX = Pattern.compile(
            "^(恐怖片|剧情片|喜剧片|动作片|爱情片|科幻片|悬疑片|惊悚片|犯罪片|战争片|灾难片|奇幻片|动画片|纪录片|动画|动漫|综艺|电影|电视剧|美剧|韩剧|日剧|港剧|台剧|短剧)[\\s:：]*");
    private static final Pattern CJK_NAME = Pattern.compile("[\\u4e00-\\u9fff][\\u4e00-\\u9fff0-9·]*");
    private static final Pattern RES_PREFIX = Pattern.compile("(?i)^(\\d{3,4}p|4k|8k).*");
    private static final Pattern BRACKET_PREFIX = Pattern.compile("^[\\[【（(][^\\]】）)]{0,12}[\\]】）)]\\s*");
    private static final Pattern YEAR_SUFFIX = Pattern.compile("\\s*[\\[【（(]?(19|20)\\d{2}[\\]】）)]?\\s*$");
    private static final Pattern LATIN = Pattern.compile("[A-Za-z]");

    private SubtitleKeywordResolver() {
    }

    public static String resolve(MediaMetadata metadata) {
        if (metadata == null) return "";
        try {
            return fromText(str(metadata.title), str(metadata.artist));
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** title = 剧名（可能是「夸克分享」这种占位名），artist = 集名 / 文件名。 */
    public static String fromText(String title, String artist) {
        String rawTitle = title == null ? "" : title.trim();
        String rawArtist = artist == null ? "" : artist.trim();
        String combined = rawTitle.isEmpty() ? rawArtist : (rawArtist.isEmpty() || rawArtist.equals(rawTitle) ? rawTitle : rawTitle + "：" + rawArtist);
        if (combined.isEmpty()) return "";

        // 1) 书名号里的片名（中文片名优先，如 2026恐怖片《奥德赛》 → 奥德赛）
        Matcher book = BOOK.matcher(combined);
        if (book.find()) {
            String inside = NOISE_CJK.matcher(book.group(1)).replaceAll("").trim();
            if (!inside.isEmpty()) return inside;
        }

        // 2) 候选文本：文件名样式的集名 → 剧名（非占位名）→ 集名 → 合并串
        List<String> texts = new ArrayList<>();
        if (!rawArtist.isEmpty() && !isSharePlaceholder(rawArtist) && looksLikeFileName(rawArtist)) texts.add(rawArtist);
        if (!rawTitle.isEmpty() && !isSharePlaceholder(rawTitle)) texts.add(rawTitle);
        if (!rawArtist.isEmpty() && (texts.isEmpty() || isSharePlaceholder(rawTitle))) texts.add(rawArtist);
        if (!rawTitle.isEmpty()) texts.add(rawTitle);
        if (!combined.isEmpty()) texts.add(combined);

        String firstOther = "";
        for (String text : texts) {
            String cleaned = prepare(text);
            if (cleaned.isEmpty()) continue;
            String picked = pickName(cleaned);
            if (picked.isEmpty() || isSharePlaceholder(picked)) {
                if (firstOther.isEmpty() && !isSharePlaceholder(cleaned)) firstOther = cleaned.replaceAll("^[.\\s]+", "");
                continue;
            }
            if (CJK_NAME.matcher(picked).find()) return picked; // 中文片名优先
            if (firstOther.isEmpty()) firstOther = picked;
        }
        return firstOther;
    }

    private static String prepare(String value) {
        String t = stripSharePrefix(value == null ? "" : value.trim());
        t = cutPath(t);
        // 去掉开头的 [电影] / 【xxx】 / (xxx) 这类标记
        for (int i = 0; i < 3; i++) {
            String next = BRACKET_PREFIX.matcher(t).replaceFirst("").trim();
            if (next.equals(t)) break;
            t = next;
        }
        t = YEAR_PREFIX.matcher(t).replaceFirst("");
        t = KIND_PREFIX.matcher(t).replaceFirst("");
        t = YEAR_SUFFIX.matcher(t).replaceFirst("");
        t = t.replace("《", "").replace("》", "").trim();
        return t;
    }

    /** 中文片名 → 其它语言片名（按分隔符切词并去掉年份/分辨率/编码/字幕标记等噪声）。 */
    private static String pickName(String text) {
        String stripped = NOISE_CJK.matcher(text).replaceAll(" ").trim();
        String source = stripped.isEmpty() ? text : stripped;
        // 纯中文的干净标题（不含拉丁字母）直接返回，避免被「：」等截断
        if (!source.isEmpty() && source.length() <= 30 && !LATIN.matcher(source).find()) return source;
        if (!source.isEmpty()) {
            Matcher m = CJK_NAME.matcher(source);
            while (m.find()) {
                String run = m.group().trim();
                if (run.isEmpty() || EPISODE.matcher(run).matches()) continue;
                if (run.endsWith("分享") || run.endsWith("网盘") || run.endsWith("云盘")) continue;
                return run;
            }
        }
        List<String> words = new ArrayList<>();
        for (String token : text.split("[.。_\\s|]+")) {
            String t = token.trim();
            if (t.isEmpty()) continue;
            if (NOISE.matcher(t).matches() || EPISODE.matcher(t).matches()) continue;
            if (RES_PREFIX.matcher(t).matches()) continue;
            words.add(t);
            if (words.size() >= 8) break;
        }
        return words.isEmpty() ? "" : String.join(" ", words);
    }

    private static boolean isSharePlaceholder(String value) {
        if (TextUtils.isEmpty(value)) return false;
        String v = value.trim();
        if (v.length() > 10) return false;
        return SHARE_ONLY.matcher(v).matches() || v.endsWith("分享");
    }

    private static boolean looksLikeFileName(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.matches(".*\\.(mp4|mkv|ts|avi|mov|flv|wmv|rmvb|m2ts|webm)$")) return true;
        if (lower.contains("1080p") || lower.contains("2160p") || lower.contains("720p") || lower.startsWith("4k") || lower.contains(" 4k")) return true;
        if (lower.contains("web-dl") || lower.contains("webdl") || lower.contains("bluray") || lower.contains("bdrip") || lower.contains("hdtv")) return true;
        return NOISE_CJK.matcher(value).find();
    }

    private static String stripSharePrefix(String value) {
        if (value == null || value.isEmpty()) return "";
        int idx = Math.max(value.indexOf('：'), value.indexOf(':'));
        if (idx > 0 && idx <= 20) {
            String head = value.substring(0, idx).trim();
            if (head.endsWith("分享") || head.endsWith("网盘") || head.endsWith("云盘")) {
                String rest = value.substring(idx + 1).trim();
                if (!rest.isEmpty()) return rest;
            }
        }
        return value;
    }

    private static String cutPath(String value) {
        int cut = -1;
        for (char c : new char[]{'/', '\\', '|'}) {
            int i = value.indexOf(c);
            if (i > 0 && (cut < 0 || i < cut)) cut = i;
        }
        return cut > 0 ? value.substring(0, cut).trim() : value;
    }

    private static String str(CharSequence value) {
        return value == null ? "" : value.toString().trim();
    }
}
