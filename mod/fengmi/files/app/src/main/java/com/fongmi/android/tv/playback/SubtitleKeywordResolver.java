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
 * 其次其它语言片名（如 Odyssey）；中文是「拆字」（奥|白|勺|日|西 这种单字分隔）时不取中文、
 * 改取英文名（拆字搜不到结果）；英文名去掉年份/分辨率/片源/编码等噪声，只留前面的片名关键字。
 * 逻辑对齐 main 分支的 cleanTitleForSearch。</p>
 */
public final class SubtitleKeywordResolver {

    private static final Pattern BOOK = Pattern.compile("《([^》]{1,40})》");
    private static final Pattern SHARE_ONLY = Pattern.compile(
            "(?i)^(夸克|百度|迅雷|阿里|uc|115|天翼|移动|彩云|网盘|云盘|磁力|迅雷云盘|夸克网盘|百度网盘|阿里云盘|123|pikpak|ed2k)?[\\u4e00-\\u9fff]{0,4}分享$");
    private static final Pattern NOISE = Pattern.compile(
            "(?i)^(\\d{1,4}p?|4k|8k|hdr|hdr10|hdr10\\+|dv|dovi|sdr|hlg|10bit|8bit|"
                    + "web-?dl|webrip|web|bluray|bdrip|brrip|hdtv|hdrip|dvdrip|remux|hmax|openmatte|hybrid|"
                    + "x264|x265|h264|h265|xvid|divx|av1|hevc|avc|aac|ac3|eac3|dts|truehd|atmos|"
                    + "amzn|dsnp|nf|atvp|hulu|pcok|pmtp|max|cr|itunes|repack|proper|dubbed|subbed|multi|dual|"
                    + "ddp\\d?(\\.\\d)?|dd\\d?(\\.\\d)?|dd\\+|\\d+\\.\\d+|"
                    + "mp4|mkv|ts|avi|mov|flv|wmv|rmvb|m2ts|mka|m4v|webm|mp3|flac)$");
    private static final Pattern NOISE_CJK = Pattern.compile(
            "(中英字幕|中文字幕|中英双字|双语字幕|中英双语|中字|双字|字幕|国语|粤语|英语|中英|简繁|简中|繁中|合集|全集|高清|超清|蓝光|未删减|导演剪辑版|加长版)");
    private static final Pattern EPISODE = Pattern.compile("(?i)^(s\\d{1,2}e\\d{1,3}|e\\d{1,3}|ep\\d{1,3}|第\\d{1,4}集|第\\d{1,4}话)$");
    private static final Pattern YEAR_PREFIX = Pattern.compile("^(19|20)\\d{2}\\s*");
    private static final Pattern KIND_PREFIX = Pattern.compile(
            "^(恐怖片|剧情片|喜剧片|动作片|爱情片|科幻片|悬疑片|惊悚片|犯罪片|战争片|灾难片|奇幻片|动画片|纪录片|动画|动漫|综艺|电影|电视剧|美剧|韩剧|日剧|港剧|台剧|短剧)[\\s:：]*");
    private static final Pattern CJK_RUN = Pattern.compile("[\\u4e00-\\u9fff][\\u4e00-\\u9fff0-9·]*");
    private static final Pattern BRACKET_PREFIX = Pattern.compile("^[\\[【（(][^\\]】）)]{0,12}[\\]】）)]\\s*");
    private static final Pattern YEAR_SUFFIX = Pattern.compile("\\s*[\\[【（(]?(19|20)\\d{2}[\\]】）)]?\\s*$");
    private static final Pattern LATIN = Pattern.compile("[A-Za-z]");
    /** 拆字用的分隔符：半角/全角竖线、制表竖线、U+4E28「丨」等（拆字里当分隔符用） */
    private static final Pattern SPLIT_BAR = Pattern.compile("[|｜丨│┃∣¦]+");
    private static final Pattern PURE_YEAR = Pattern.compile("^(19|20)\\d{2}$");
    private static final Pattern URL_PREFIX = Pattern.compile(
            "(?i)^(https?://)?(?:[\\w-]+\\.)+[\\w-]{2,}(?::\\d+)?(/\\S*)?$");
    private static final int MAX_EN_WORDS = 6;
    private static final int MAX_EN_CHARS = 40;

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
        String rawTitle = stripUrlPrefix(title == null ? "" : title.trim());
        String rawArtist = stripUrlPrefix(artist == null ? "" : artist.trim());
        String combined = rawTitle.isEmpty() ? rawArtist : (rawArtist.isEmpty() || rawArtist.equals(rawTitle) ? rawTitle : rawTitle + "：" + rawArtist);
        if (combined.isEmpty()) return "";

        // 1) 书名号里的片名（中文片名优先，如 2026恐怖片《奥德赛》 → 奥德赛）
        Matcher book = BOOK.matcher(combined);
        if (book.find()) {
            String inside = NOISE_CJK.matcher(book.group(1)).replaceAll("").trim();
            if (!inside.isEmpty() && !looksSplitCjk(inside)) return inside;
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
            if (text.contains("://")) continue; // 纯网盘链接，没有片名信息
            for (String segment : text.split("[/\\\\|｜丨│┃∣¦]")) {
                String cleaned = prepare(segment);
                if (cleaned.isEmpty() || isSharePlaceholder(cleaned)) continue;
                String cjk = cjkName(cleaned);
                if (!cjk.isEmpty()) return cjk; // 中文片名优先（拆字/单字不算）
                String en = englishName(cleaned);
                if (!en.isEmpty() && firstOther.isEmpty()) firstOther = en;
            }
        }
        return firstOther;
    }

    /** 中文片名：去掉噪声词后的第一段中文；拆字（单字用 | 空格分隔）和单字不算。 */
    private static String cjkName(String text) {
        String source = NOISE_CJK.matcher(SPLIT_BAR.matcher(text).replaceAll(" ")).replaceAll(" ").trim();
        if (source.isEmpty()) return "";
        if (looksSplitCjk(source)) return "";
        // 纯中文的干净标题整串保留（如 蜘蛛侠：英雄无归），不要被「：」截断
        if (source.length() <= 30 && countCjk(source) >= 2 && !LATIN.matcher(source).find()
                && source.indexOf('.') < 0 && source.indexOf('_') < 0) return source;
        Matcher m = CJK_RUN.matcher(source);
        while (m.find()) {
            String run = m.group().trim();
            if (run.isEmpty() || EPISODE.matcher(run).matches()) continue;
            if (run.endsWith("分享") || run.endsWith("网盘") || run.endsWith("云盘")) continue;
            if (countCjk(run) < 2) continue; // 单字（拆字碎片）不要
            return run;
        }
        return "";
    }

    /**
     * 其它语言片名：按 . _ 空格 | - 切词，去掉年份/分辨率/片源/编码/字幕标记等噪声，
     * 遇到第一个噪声词就停（后面的都是片源参数，如「The Odyssey AMZN」→「The Odyssey」），
     * 太长时只留前面的关键字。
     */
    private static String englishName(String text) {
        List<String> words = new ArrayList<>();
        for (String token : text.split("[.。_\\s|｜丨│┃∣¦\\-–—]+")) {
            String t = token.replace("(", "").replace(")", "").replace("（", "").replace("）", "")
                    .replace("[", "").replace("]", "").replace("【", "").replace("】", "")
                    .replace(":", "").replace("：", "").trim();
            if (t.isEmpty()) continue;
            if (CJK_RUN.matcher(t).find()) continue;
            if (EPISODE.matcher(t).matches()) continue;
            boolean noise = NOISE.matcher(t).matches();
            if (noise) {
                // 纯 4 位年份：如果还没拿到任何片名关键字，可能是片名本身（如 1917），先收下
                if (words.isEmpty() && PURE_YEAR.matcher(t).matches()) {
                    words.add(t);
                    break;
                }
                if (!words.isEmpty()) break;
                continue;
            }
            if (t.length() < 2) continue;
            if (!LATIN.matcher(t).find()) continue;
            words.add(t);
            if (words.size() >= MAX_EN_WORDS) break;
        }
        if (words.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        for (String w : words) {
            int next = out.length() + (out.length() == 0 ? 0 : 1) + w.length();
            if (out.length() > 0 && next > MAX_EN_CHARS) break;
            if (out.length() > 0) out.append(' ');
            out.append(w);
        }
        return out.toString().trim();
    }

    private static String prepare(String value) {
        String t = stripSharePrefix(value == null ? "" : value.trim());
        // 去掉开头的 [电影] / 【xxx】 / (xxx) 这类标记
        for (int i = 0; i < 3; i++) {
            String next = BRACKET_PREFIX.matcher(t).replaceFirst("").trim();
            if (next.equals(t)) break;
            t = next;
        }
        Matcher year = YEAR_PREFIX.matcher(t);
        if (year.find()) {
            String rest = t.substring(year.end()).trim();
            if (!rest.isEmpty() && rest.charAt(0) != '.' && !Character.isDigit(rest.charAt(0))) t = rest;
        }
        t = KIND_PREFIX.matcher(t).replaceFirst("");
        t = YEAR_SUFFIX.matcher(t).replaceFirst("");
        t = t.replace("《", "").replace("》", "").trim();
        return t;
    }

    /** 拆字：中文是单个字用 | 或空格隔开（如 A|奥|白|勺|日|西(1)、奥 德 赛）。 */
    private static boolean looksSplitCjk(String value) {
        if (TextUtils.isEmpty(value)) return false;
        String[] parts = value.split("[|｜丨│┃∣¦\\s]+");
        int singles = 0;
        int multi = 0;
        for (String p : parts) {
            String t = p.replace("(", "").replace(")", "").replace("（", "").replace("）", "").trim();
            if (t.isEmpty()) continue;
            int cjk = countCjk(t);
            if (cjk == 0) continue;
            if (cjk == 1 && t.length() <= 3) singles++;
            else multi++;
        }
        return singles >= 2 && multi == 0;
    }

    private static int countCjk(String value) {
        int count = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= 0x4e00 && c <= 0x9fff) count++;
        }
        return count;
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
            if (head.endsWith("分享") || head.endsWith("网盘") || head.endsWith("云盘") || head.endsWith("链接")
                    || head.contains("网盘") || head.contains("云盘")) {
                String rest = value.substring(idx + 1).trim();
                if (!rest.isEmpty()) return rest;
            }
        }
        return value;
    }

    /** 去掉形如 "quark.cn/s/58dae118a442: " / "https://pan.baidu.com/s/xxx：" 的网盘链接前缀。 */
    private static String stripUrlPrefix(String value) {
        if (value == null || value.isEmpty()) return "";
        String t = value.trim();
        // https://pan.quark.cn/s/xxx：<标题> / https://pan.baidu.com/s/xxx?pwd= 这种
        if (t.startsWith("http://") || t.startsWith("https://")) {
            int end = t.length();
            for (char c : new char[]{'：', ' ', '\t', '\n', '，', '、'}) {
                int i = t.indexOf(c);
                if (i > 0 && i < end) end = i;
            }
            String rest = end < t.length() ? t.substring(end).trim() : "";
            while (!rest.isEmpty() && (rest.charAt(0) == '：' || rest.charAt(0) == ':')) rest = rest.substring(1).trim();
            return rest;
        }
        int idx = Math.max(t.indexOf('：'), t.indexOf(':'));
        if (idx > 0 && idx <= 90) {
            String head = t.substring(0, idx).trim();
            if (head.indexOf(' ') < 0 && URL_PREFIX.matcher(head).matches()) {
                String rest = t.substring(idx + 1).trim();
                if (!rest.isEmpty()) return rest;
            }
        }
        return t;
    }

    private static String str(CharSequence value) {
        return value == null ? "" : value.toString().trim();
    }
}
