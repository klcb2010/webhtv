package com.fongmi.android.tv.setting;

import com.github.catvod.utils.Prefers;

/** Fish-shell preload controls adapted to the 5.8.9 preload engine. */
public final class FengmiPreloadSetting {
    public static final int MIN_THREADS = 1;
    public static final int MAX_THREADS = 4;
    public static final int MIN_SIZE_MB = 128;
    public static final int MAX_SIZE_MB = 4096;
    public static final int MIN_TIME_SECONDS = 20;
    public static final int MAX_TIME_SECONDS = 120;
    public static final int DEFAULT_TIME_SECONDS = 120;
    public static final int STEP_TIME_SECONDS = 10;
    public static final int WHOLE_MEDIA_AHEAD_SECONDS = 0;
    public static final int DEFAULT_AHEAD_SECONDS = 300;
    public static final int PAUSE_PRELOAD_WIFI = 1;
    public static final int PAUSE_PRELOAD_ALWAYS = 2;
    private static final int[] SIZE_OPTIONS_MB = {128, 256, 512, 1024, 2048, 4096};
    private static final int[] AHEAD_OPTIONS_SECONDS = {60, 180, 300, 600, 1800, 3600, WHOLE_MEDIA_AHEAD_SECONDS};
    private static final int[] PAUSE_OPTIONS = {PAUSE_PRELOAD_ALWAYS, PAUSE_PRELOAD_WIFI};
    private FengmiPreloadSetting() {}

    public static boolean isPreload() { return PreloadSetting.isEnabled(); }
    public static void putPreload(boolean value) { PreloadSetting.putEnabled(value); }
    public static int getPreloadThreads() { return Math.min(MAX_THREADS, PreloadSetting.getThreads()); }
    public static void putPreloadThreads(int value) { PreloadSetting.putThreads(Math.max(MIN_THREADS, Math.min(MAX_THREADS, value))); }
    public static int getPreloadSizeMb() { return PreloadSetting.getSizeMb(); }
    public static void putPreloadSizeMb(int value) { PreloadSetting.putSizeMb(value); }
    public static int getPreloadSizeOptionCount() { return SIZE_OPTIONS_MB.length; }
    public static int getPreloadSizeMbAt(int index) { return SIZE_OPTIONS_MB[Math.max(0, Math.min(SIZE_OPTIONS_MB.length - 1, index))]; }
    public static int getPreloadSizeIndex() {
        int current = getPreloadSizeMb(), best = 0, distance = Integer.MAX_VALUE;
        for (int i = 0; i < SIZE_OPTIONS_MB.length; i++) {
            int d = Math.abs(SIZE_OPTIONS_MB[i] - current);
            if (d < distance) { best = i; distance = d; }
        }
        return best;
    }
    public static int getNextPreloadSizeMb() { return getPreloadSizeMbAt((getPreloadSizeIndex() + 1) % SIZE_OPTIONS_MB.length); }
    public static long getPreloadSizeBytes() { return PreloadSetting.getSizeBytes(); }
    public static int getPreloadTimeSeconds() { return PreloadSetting.getTimeSeconds(); }
    public static void putPreloadTimeSeconds(int value) { PreloadSetting.putTimeSeconds(value); }

    public static int getPreloadAheadSeconds() { return normalizeAhead(Prefers.getInt("player_preload_ahead", DEFAULT_AHEAD_SECONDS)); }
    public static void putPreloadAheadSeconds(int value) { Prefers.put("player_preload_ahead", normalizeAhead(value)); }
    public static int getPreloadAheadOptionCount() { return AHEAD_OPTIONS_SECONDS.length; }
    public static int getPreloadAheadSecondsAt(int index) { return AHEAD_OPTIONS_SECONDS[Math.max(0, Math.min(AHEAD_OPTIONS_SECONDS.length - 1, index))]; }
    public static int getPreloadAheadIndex() {
        int current = getPreloadAheadSeconds();
        for (int i = 0; i < AHEAD_OPTIONS_SECONDS.length; i++) if (AHEAD_OPTIONS_SECONDS[i] == current) return i;
        return 2;
    }
    public static int getNextPreloadAheadSeconds() { return getPreloadAheadSecondsAt((getPreloadAheadIndex() + 1) % AHEAD_OPTIONS_SECONDS.length); }
    public static long getPreloadAheadDurationMs() { int value = getPreloadAheadSeconds(); return value == WHOLE_MEDIA_AHEAD_SECONDS ? Long.MAX_VALUE : value * 1000L; }

    public static int getPausePreloadPolicy() { return Prefers.getInt("player_preload_pause", PAUSE_PRELOAD_ALWAYS) == PAUSE_PRELOAD_WIFI ? PAUSE_PRELOAD_WIFI : PAUSE_PRELOAD_ALWAYS; }
    public static void putPausePreloadPolicy(int value) { Prefers.put("player_preload_pause", value == PAUSE_PRELOAD_WIFI ? PAUSE_PRELOAD_WIFI : PAUSE_PRELOAD_ALWAYS); }
    public static int getPausePreloadOptionCount() { return PAUSE_OPTIONS.length; }
    public static int getPausePreloadPolicyAt(int index) { return PAUSE_OPTIONS[Math.max(0, Math.min(PAUSE_OPTIONS.length - 1, index))]; }
    public static int getPausePreloadPolicyIndex() { return getPausePreloadPolicy() == PAUSE_PRELOAD_ALWAYS ? 0 : 1; }
    public static int getNextPausePreloadPolicy() { return getPausePreloadPolicyAt((getPausePreloadPolicyIndex() + 1) % PAUSE_OPTIONS.length); }

    private static int normalizeAhead(int value) {
        for (int option : AHEAD_OPTIONS_SECONDS) if (option == value) return value;
        return DEFAULT_AHEAD_SECONDS;
    }
}