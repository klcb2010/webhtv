package com.fongmi.android.tv.setting;

import com.github.catvod.utils.Prefers;

/** Per-engine playback preferences adapted from fish-shell for FongMi 5.8.9. */
public final class KernelPerformanceSetting {
    private static final String KEY_MIGRATED = "fengmi_kernel_performance_v1_migrated";
    private KernelPerformanceSetting() {}

    private static int kernel(int value) { return FengmiPlayerSetting.sanitizePlayer(value); }
    private static String prefix(int value) {
        switch (kernel(value)) {
            case PlayerSetting.ENGINE_MPV: return "perf_mpv_";
            case 2: return "perf_ijk_";
            default: return "perf_exo_";
        }
    }
    private static String key(int engine, String name) { return prefix(engine) + name; }
    private static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }

    private static synchronized void ensureMigrated() {
        if (Prefers.getBoolean(KEY_MIGRATED)) return;
        for (int i = 0; i < PlayerSetting.getEngineCount(); i++) {
            copyInt("buffer", key(i, "buffer"), PlayerSetting.getBuffer(), 1, 10);
            copyInt("player_buffer_bytes_" + i, key(i, "buffer_bytes"), 0, 0, 3);
            copyInt("player_back_buffer_" + i, key(i, "back_buffer"), 0, 0, 3);
            copyInt("player_cache_" + i, key(i, "play_cache"), 0, 0, 4);
            // Read legacy global values directly here. Calling PreloadSetting getters from
            // ensureMigrated() would re-enter this method before KEY_MIGRATED is set.
            copyBool(key(i, "preload"), Prefers.getBoolean("preload"));
            copyBool(key(i, "audio_pass_through"), Prefers.getBoolean("output_audio_pass_through", true));
            copyBool(key(i, "prefer_aac"), Prefers.getBoolean("output_prefer_aac", false));
            copyInt("preload_threads", key(i, "preload_threads"), Prefers.getInt("preload_threads", PreloadSetting.MIN_THREADS), 1, 4);
            copyInt("preload_size", key(i, "preload_size"), Prefers.getInt("preload_size", PreloadSetting.MIN_SIZE_MB), 128, 32768);
            copyInt("preload_time", key(i, "preload_time"), Prefers.getInt("preload_time", FengmiPreloadSetting.DEFAULT_TIME_SECONDS), 20, 120);
            copyInt("player_preload_ahead", key(i, "preload_ahead"), 300, 0, 3600);
            copyInt("player_preload_pause", key(i, "preload_pause"), 2, 1, 2);
        }
        Prefers.put(KEY_MIGRATED, true);
    }

    private static void copyBool(String key, boolean fallback) {
        if (!Prefers.getPrefers().contains(key)) Prefers.put(key, fallback);
    }

    private static void copyInt(String oldKey, String newKey, int fallback, int min, int max) {
        if (Prefers.getPrefers().contains(newKey)) return;
        int value = Prefers.getInt(oldKey, fallback);
        Prefers.put(newKey, clamp(value, min, max));
    }

    public static int getBuffer(int engine) {
        ensureMigrated();
        return clamp(Prefers.getInt(key(engine, "buffer"), 1), 1, 10);
    }
    public static void putBuffer(int engine, int value) {
        ensureMigrated();
        Prefers.put(key(engine, "buffer"), clamp(value, 1, 10));
    }
    public static int getBufferBytesOption(int engine) {
        ensureMigrated();
        return clamp(Prefers.getInt(key(engine, "buffer_bytes"), 0), 0, 3);
    }
    public static void putBufferBytesOption(int engine, int value) {
        ensureMigrated();
        Prefers.put(key(engine, "buffer_bytes"), clamp(value, 0, 3));
    }
    public static int getBackBufferOption(int engine) {
        ensureMigrated();
        return clamp(Prefers.getInt(key(engine, "back_buffer"), 0), 0, 3);
    }
    public static void putBackBufferOption(int engine, int value) {
        ensureMigrated();
        Prefers.put(key(engine, "back_buffer"), clamp(value, 0, 3));
    }
    public static int getPlayCacheOption(int engine) {
        ensureMigrated();
        return clamp(Prefers.getInt(key(engine, "play_cache"), 0), 0, 4);
    }
    public static void putPlayCacheOption(int engine, int value) {
        ensureMigrated();
        Prefers.put(key(engine, "play_cache"), clamp(value, 0, 4));
    }
    public static boolean isPreload(int engine) {
        ensureMigrated();
        return Prefers.getBoolean(key(engine, "preload"), PreloadSetting.isEnabled());
    }
    public static void putPreload(int engine, boolean value) {
        ensureMigrated();
        Prefers.put(key(engine, "preload"), value);
    }
    public static int getPreloadThreads(int engine) {
        ensureMigrated();
        return clamp(Prefers.getInt(key(engine, "preload_threads"), PreloadSetting.MIN_THREADS), 1, 4);
    }
    public static void putPreloadThreads(int engine, int value) {
        ensureMigrated();
        Prefers.put(key(engine, "preload_threads"), clamp(value, 1, 4));
    }
    public static int getPreloadSizeMb(int engine) {
        ensureMigrated();
        return closestSize(Prefers.getInt(key(engine, "preload_size"), PreloadSetting.MIN_SIZE_MB));
    }
    public static void putPreloadSizeMb(int engine, int value) {
        ensureMigrated();
        Prefers.put(key(engine, "preload_size"), closestSize(value));
    }
    public static int getPreloadTimeSeconds(int engine) {
        ensureMigrated();
        return clamp(Prefers.getInt(key(engine, "preload_time"), FengmiPreloadSetting.DEFAULT_TIME_SECONDS), 20, 120);
    }
    public static void putPreloadTimeSeconds(int engine, int value) {
        ensureMigrated();
        Prefers.put(key(engine, "preload_time"), clamp(value, 20, 120));
    }
    public static int getPreloadAheadSeconds(int engine) {
        ensureMigrated();
        return Prefers.getInt(key(engine, "preload_ahead"), 300);
    }
    public static void putPreloadAheadSeconds(int engine, int value) {
        ensureMigrated();
        Prefers.put(key(engine, "preload_ahead"), value);
    }
    public static int getPausePreloadPolicy(int engine) {
        ensureMigrated();
        int value = Prefers.getInt(key(engine, "preload_pause"), 2);
        return value == 1 ? 1 : 2;
    }
    public static void putPausePreloadPolicy(int engine, int value) {
        ensureMigrated();
        Prefers.put(key(engine, "preload_pause"), value == 1 ? 1 : 2);
    }
    public static boolean isAudioPassThrough(int engine) {
        ensureMigrated();
        return Prefers.getBoolean(key(engine, "audio_pass_through"), true);
    }
    public static void putAudioPassThrough(int engine, boolean value) {
        ensureMigrated();
        Prefers.put(key(engine, "audio_pass_through"), value);
    }
    public static boolean isPreferAac(int engine) {
        ensureMigrated();
        return Prefers.getBoolean(key(engine, "prefer_aac"), false);
    }
    public static void putPreferAac(int engine, boolean value) {
        ensureMigrated();
        Prefers.put(key(engine, "prefer_aac"), value);
    }
    public static boolean isAudioPrefer(int engine) {
        ensureMigrated();
        return Prefers.getBoolean(key(engine, "audio_prefer"), false);
    }
    public static void putAudioPrefer(int engine, boolean value) {
        ensureMigrated();
        Prefers.put(key(engine, "audio_prefer"), value);
    }
    public static boolean isVideoPrefer(int engine) {
        ensureMigrated();
        return Prefers.getBoolean(key(engine, "video_prefer"), false);
    }
    public static void putVideoPrefer(int engine, boolean value) {
        ensureMigrated();
        Prefers.put(key(engine, "video_prefer"), value);
    }

    public static void applyPreset(int engine, int profile) {
        boolean light = profile == PlaybackPerformanceSetting.PROFILE_COMPATIBLE
                || profile == PlaybackPerformanceSetting.PROFILE_LIGHTWEIGHT;
        putBuffer(engine, light ? (kernel(engine) == PlayerSetting.ENGINE_EXO ? 1 : 5) : 10);
        putBufferBytesOption(engine, light ? 1 : 2);
        putBackBufferOption(engine, light ? 0 : (kernel(engine) == PlayerSetting.ENGINE_MPV ? 2 : 0));
        putPlayCacheOption(engine, light ? 0 : 2);
        putPreload(engine, !light);
        putPreloadThreads(engine, 1);
        putPreloadSizeMb(engine, light ? 128 : 512);
        putPreloadTimeSeconds(engine, 20);
        putPreloadAheadSeconds(engine, 300);
        putPausePreloadPolicy(engine, 2);
        putAudioPassThrough(engine, kernel(engine) != 2);
        putPreferAac(engine, false);
        putAudioPrefer(engine, false);
        putVideoPrefer(engine, false);
    }

    private static int closestSize(int value) {
        int[] options = {128, 256, 512, 1024, 2048, 4096, 8192, 16384, 32768};
        int best = options[0], distance = Math.abs(value - best);
        for (int option : options) {
            int current = Math.abs(value - option);
            if (current < distance) { best = option; distance = current; }
        }
        return best;
    }
}