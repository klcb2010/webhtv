package com.fongmi.android.tv.utils;

import com.github.catvod.utils.Prefers;

public final class FengmiUpdateMirror {
    private static final String KEY = "fengmi_update_mirror";
    private static final String[] IDS = {"direct", "ghproxy", "ghfast", "gh_acmsz", "gh_monlor"};
    private static final String[] LABELS = {"GitHub 直连", "ghproxy.net", "ghfast.top", "gh.acmsz.top", "gh.monlor.com"};
    private static final String[] BASES = {"", "https://ghproxy.net/", "https://ghfast.top/", "https://gh.acmsz.top/", "https://gh.monlor.com/"};
    private FengmiUpdateMirror() {}
    public static String get() {
        String value = Prefers.getString(KEY);
        if (value == null || value.isEmpty()) return IDS[0];
        for (String id : IDS) if (id.equals(value)) return value;
        return IDS[0];
    }
    public static void put(String id) {
        for (String value : IDS) if (value.equals(id)) { Prefers.put(KEY, value); return; }
        Prefers.put(KEY, IDS[0]);
    }
    public static String label() {
        String id = get();
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return LABELS[i];
        return LABELS[0];
    }
    public static String[] candidates(String url) {
        java.util.LinkedHashSet<String> urls = new java.util.LinkedHashSet<>();
        String preferred = rewrite(url);
        if (preferred != null && !preferred.isEmpty()) urls.add(preferred);
        if (url != null && !url.isEmpty()) urls.add(url);
        String[] fallbacks = {
            "https://ghproxy.net/",
            "https://ghfast.top/",
            "https://gh.acmsz.top/",
            "https://gh.monlor.com/"
        };
        if (url != null && !url.isEmpty()) {
            for (String base : fallbacks) urls.add(base + url);
        }
        return urls.toArray(new String[0]);
    }
    public static String rewrite(String url) {
        if (url == null || url.isEmpty()) return url;
        String id = get();
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return BASES[i].isEmpty() ? url : BASES[i] + url;
        return url;
    }
}
