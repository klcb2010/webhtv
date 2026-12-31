package com.fongmi.android.tv.player.track;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Simplified-Chinese-first subtitle language policy shared by ExoPlayer track selection. */
public final class LangUtil {

    private static final int SCORE_SUBTAG = 300;
    private static final int SCORE_PRIMARY = 200;
    private static final int SCORE_RELATED = 100;
    private static final String LANGUAGE_CHINESE = "zh";
    private static final String SCRIPT_HANS = "Hans";
    private static final String SCRIPT_HANT = "Hant";
    private static final String TAG_HANS = "zh-Hans";
    private static final String TAG_HANT = "zh-Hant";

    private LangUtil() {
    }

    public static String[] getPreferredTextLanguages() {
        // Fixed order: Simplified Chinese always precedes Traditional Chinese,
        // independent of the device locale.
        return unique("zh-Hans", "zh-CN", "chs", "sc", "zh", "zh-Hant", "zh-TW", "cht");
    }

    public static int getPreferredTextLanguageScore(String languageTag) {
        String language = normalize(languageTag);
        if (language.isEmpty()) return 0;
        if (language.startsWith("zh-hans") || language.equals("zh-cn")
                || language.equals("zh-sg") || language.equals("chs") || language.equals("sc")) return 400;
        if (language.equals("zh")) return SCORE_PRIMARY;
        if (language.startsWith("zh-hant") || language.equals("zh-tw")
                || language.equals("zh-hk") || language.equals("zh-mo") || language.equals("cht")) return SCORE_RELATED;
        return 0;
    }

    private static boolean isTraditionalChinese(Locale locale) {
        String script = locale.getScript();
        if (SCRIPT_HANT.equalsIgnoreCase(script)) return true;
        if (SCRIPT_HANS.equalsIgnoreCase(script)) return false;
        String country = locale.getCountry();
        return "TW".equalsIgnoreCase(country) || "HK".equalsIgnoreCase(country) || "MO".equalsIgnoreCase(country);
    }

    private static String normalize(String language) {
        return language == null ? "" : language.trim().replace('_', '-').toLowerCase(Locale.ROOT);
    }

    private static String[] unique(String... languages) {
        List<String> result = new ArrayList<>();
        for (String language : languages) if (!result.contains(language)) result.add(language);
        return result.toArray(new String[0]);
    }
}
