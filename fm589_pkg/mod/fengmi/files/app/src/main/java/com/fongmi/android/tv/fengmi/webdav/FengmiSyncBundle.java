package com.fongmi.android.tv.fengmi.webdav;

import com.fongmi.android.tv.bean.Backup;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.History;
import com.fongmi.android.tv.bean.Keep;
import com.fongmi.android.tv.bean.Live;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.db.AppDatabase;
import com.github.catvod.utils.Prefers;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.ToNumberPolicy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * WebDAV sync payload: re-uses the built-in Backup model (site / live / keep /
 * config / history / prefers) so the JSON stays compatible with the app's own
 * backup format.
 */
public final class FengmiSyncBundle {

    private static final Gson GSON = new GsonBuilder()
            .setObjectToNumberStrategy(ToNumberPolicy.LAZILY_PARSED_NUMBER)
            .disableHtmlEscaping()
            .create();

    private FengmiSyncBundle() {
    }

    public static String encode(Backup backup) {
        return GSON.toJson(backup);
    }

    public static Backup decode(String json) {
        try {
            Backup backup = GSON.fromJson(json, Backup.class);
            return backup == null ? new Backup() : backup;
        } catch (Exception e) {
            return null;
        }
    }

    public static Backup local() {
        return Backup.create();
    }

    /**
     * Merge remote into local: union by primary key, newer record wins
     * (History/Keep by createTime, Config by time), local wins on ties.
     */
    public static Backup merge(Backup local, Backup remote, Set<String> modules) {
        Backup merged = new Backup();
        boolean config = modules.contains(FengmiWebDavPrefs.MOD_CONFIG);
        boolean history = modules.contains(FengmiWebDavPrefs.MOD_HISTORY);
        boolean keep = modules.contains(FengmiWebDavPrefs.MOD_KEEP);
        boolean settings = modules.contains(FengmiWebDavPrefs.MOD_SETTINGS);

        merged.setSite(mergeSites(local.getSite(), remote.getSite()));
        merged.setLive(mergeLives(local.getLive(), remote.getLive()));
        merged.setConfig(config ? mergeConfigs(local.getConfig(), remote.getConfig()) : local.getConfig());
        merged.setHistory(history ? mergeHistories(local.getHistory(), remote.getHistory()) : local.getHistory());
        merged.setKeep(keep ? mergeKeeps(local.getKeep(), remote.getKeep()) : local.getKeep());
        merged.setPrefers(settings ? mergePrefers(local.getPrefers(), remote.getPrefers()) : local.getPrefers());
        return merged;
    }

    private static List<Site> mergeSites(List<Site> local, List<Site> remote) {
        Map<String, Site> map = new LinkedHashMap<>();
        for (Site item : remote) map.put(item.getKey(), item);
        for (Site item : local) map.put(item.getKey(), item);
        return new ArrayList<>(map.values());
    }

    private static List<Live> mergeLives(List<Live> local, List<Live> remote) {
        Map<String, Live> map = new LinkedHashMap<>();
        for (Live item : remote) map.put(item.getName(), item);
        for (Live item : local) map.put(item.getName(), item);
        return new ArrayList<>(map.values());
    }

    private static List<Config> mergeConfigs(List<Config> local, List<Config> remote) {
        Map<String, Config> map = new LinkedHashMap<>();
        for (Config item : remote) map.put(item.getType() + "|" + item.getUrl(), item);
        for (Config item : local) {
            String key = item.getType() + "|" + item.getUrl();
            Config other = map.get(key);
            if (other != null && other.getTime() > item.getTime()) continue;
            map.put(key, item);
        }
        return new ArrayList<>(map.values());
    }

    private static List<History> mergeHistories(List<History> local, List<History> remote) {
        Map<String, History> map = new LinkedHashMap<>();
        for (History item : remote) map.put(item.getKey(), item);
        for (History item : local) {
            History other = map.get(item.getKey());
            if (other != null && other.getCreateTime() > item.getCreateTime()) continue;
            map.put(item.getKey(), item);
        }
        return new ArrayList<>(map.values());
    }

    private static List<Keep> mergeKeeps(List<Keep> local, List<Keep> remote) {
        Map<String, Keep> map = new LinkedHashMap<>();
        for (Keep item : remote) map.put(item.getKey(), item);
        for (Keep item : local) {
            Keep other = map.get(item.getKey());
            if (other != null && other.getCreateTime() > item.getCreateTime()) continue;
            map.put(item.getKey(), item);
        }
        return new ArrayList<>(map.values());
    }

    private static Map<String, Object> mergePrefers(Map<String, ?> local, Map<String, ?> remote) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (Map.Entry<String, ?> entry : remote.entrySet()) {
            if (entry.getKey().startsWith(FengmiWebDavPrefs.PREFIX)) continue;
            map.put(entry.getKey(), entry.getValue());
        }
        for (Map.Entry<String, ?> entry : local.entrySet()) {
            if (entry.getKey().startsWith(FengmiWebDavPrefs.PREFIX)) continue;
            map.put(entry.getKey(), entry.getValue());
        }
        return map;
    }

    /** Write the merged bundle into the local database and preferences. */
    public static void apply(Backup merged) {
        AppDatabase db = AppDatabase.get();
        if (!merged.getSite().isEmpty()) db.getSiteDao().insertOrUpdate(merged.getSite());
        if (!merged.getLive().isEmpty()) db.getLiveDao().insertOrUpdate(merged.getLive());
        if (!merged.getKeep().isEmpty()) db.getKeepDao().insertOrUpdate(merged.getKeep());
        if (!merged.getHistory().isEmpty()) db.getHistoryDao().insertOrUpdate(merged.getHistory());
        Map<String, Config> existing = new LinkedHashMap<>();
        for (Config item : db.getConfigDao().findAll()) existing.put(item.getType() + "|" + item.getUrl(), item);
        for (Config config : merged.getConfig()) {
            Config local = existing.get(config.getType() + "|" + config.getUrl());
            if (local == null) {
                config.setId(0);
                db.getConfigDao().insertOrUpdate(config);
            } else if (config.getTime() > local.getTime()) {
                config.setId(local.getId());
                db.getConfigDao().insertOrUpdate(config);
            }
        }
        for (Map.Entry<String, ?> entry : merged.getPrefers().entrySet()) {
            if (entry.getKey().startsWith(FengmiWebDavPrefs.PREFIX)) continue;
            Prefers.put(entry.getKey(), entry.getValue());
        }
    }
}
