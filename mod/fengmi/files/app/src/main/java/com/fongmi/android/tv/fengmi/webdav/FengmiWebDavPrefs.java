package com.fongmi.android.tv.fengmi.webdav;

import com.github.catvod.utils.Prefers;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Fengmi WebDAV sync preferences (stored in the regular Prefers store).
 */
public final class FengmiWebDavPrefs {

    static final String PREFIX = "fengmi_webdav_";
    private static final String KEY_URL = PREFIX + "url";
    private static final String KEY_USER = PREFIX + "user";
    private static final String KEY_PASS = PREFIX + "pass";
    private static final String KEY_PATH = PREFIX + "path";
    private static final String KEY_MODULES = PREFIX + "modules";
    private static final String KEY_LAST = PREFIX + "last_sync";
    private static final String KEY_DEVICE = PREFIX + "device";

    public static final String MOD_CONFIG = "config";
    public static final String MOD_HISTORY = "history";
    public static final String MOD_KEEP = "keep";
    public static final String MOD_SETTINGS = "settings";
    public static final String MOD_LOGIN = "login";

    private static final String DEFAULT_MODULES = MOD_CONFIG + "," + MOD_HISTORY + "," + MOD_KEEP + "," + MOD_SETTINGS + "," + MOD_LOGIN;

    private FengmiWebDavPrefs() {
    }

    public static String url() {
        return Prefers.getString(KEY_URL, "");
    }

    public static void setUrl(String value) {
        Prefers.put(KEY_URL, value == null ? "" : value.trim());
    }

    public static String user() {
        return Prefers.getString(KEY_USER, "");
    }

    public static void setUser(String value) {
        Prefers.put(KEY_USER, value == null ? "" : value.trim());
    }

    public static String pass() {
        return Prefers.getString(KEY_PASS, "");
    }

    public static void setPass(String value) {
        Prefers.put(KEY_PASS, value == null ? "" : value.trim());
    }

    public static String path() {
        return Prefers.getString(KEY_PATH, "");
    }

    public static void setPath(String value) {
        Prefers.put(KEY_PATH, value == null ? "" : value.trim());
    }

    public static Set<String> modules() {
        Set<String> result = new LinkedHashSet<>();
        String raw = Prefers.getString(KEY_MODULES, DEFAULT_MODULES);
        for (String item : raw.split(",")) {
            String value = item.trim();
            if (!value.isEmpty()) result.add(value);
        }
        return result;
    }

    public static void setModules(Set<String> modules) {
        Prefers.put(KEY_MODULES, String.join(",", modules));
    }

    public static long lastSync() {
        return Prefers.getLong(KEY_LAST, 0L);
    }

    public static void setLastSync(long value) {
        Prefers.put(KEY_LAST, value);
    }

    public static String device() {
        String value = Prefers.getString(KEY_DEVICE, "");
        if (value.isEmpty()) {
            value = java.util.UUID.randomUUID().toString();
            Prefers.put(KEY_DEVICE, value);
        }
        return value;
    }
}
