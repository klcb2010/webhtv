package com.fongmi.android.tv.setting;

/** Per-engine preload preferences with a bridge to the 5.8.9 preload runtime. */
public final class FengmiPreloadSetting {
    public static final int MIN_THREADS = 1;
    public static final int MAX_THREADS = 10;
    public static final int MIN_SIZE_MB = 128;
    public static final int MAX_SIZE_MB = 32768;
    public static final int MIN_TIME_SECONDS = 20;
    public static final int MAX_TIME_SECONDS = 120;
    public static final int DEFAULT_TIME_SECONDS = 20;
    public static final int STEP_TIME_SECONDS = 10;
    public static final int WHOLE_MEDIA_AHEAD_SECONDS = 0;
    public static final int DEFAULT_AHEAD_SECONDS = 300;
    public static final int PAUSE_PRELOAD_WIFI = 1;
    public static final int PAUSE_PRELOAD_ALWAYS = 2;
    private static final int[] SIZE_OPTIONS_MB = {128, 256, 512, 1024, 2048, 4096, 8192, 16384, 32768};
    private static final int[] AHEAD_OPTIONS_SECONDS = {60, 180, 300, 600, 1800, 3600, WHOLE_MEDIA_AHEAD_SECONDS};
    private static final int[] PAUSE_OPTIONS = {PAUSE_PRELOAD_ALWAYS, PAUSE_PRELOAD_WIFI};

    private FengmiPreloadSetting() {}

    public static boolean isPreload() { return KernelPerformanceSetting.isPreload(FengmiPlayerSetting.getPlayer()); }
    public static void putPreload(boolean value) {
        int engine = FengmiPlayerSetting.getPlayer();
        KernelPerformanceSetting.putPreload(engine, value);
        PreloadSetting.putEnabled(value);
    }
    public static int getPreloadThreads() { return KernelPerformanceSetting.getPreloadThreads(FengmiPlayerSetting.getPlayer()); }
    public static void putPreloadThreads(int value) {
        int safe = Math.max(MIN_THREADS, Math.min(MAX_THREADS, value));
        KernelPerformanceSetting.putPreloadThreads(FengmiPlayerSetting.getPlayer(), safe);
        PreloadSetting.putThreads(safe);
    }
    public static int getPreloadSizeMb() { return KernelPerformanceSetting.getPreloadSizeMb(FengmiPlayerSetting.getPlayer()); }
    public static void putPreloadSizeMb(int value) {
        int safe = closestSize(value);
        KernelPerformanceSetting.putPreloadSizeMb(FengmiPlayerSetting.getPlayer(), safe);
        PreloadSetting.putSizeMb(safe);
    }
    public static int getPreloadSizeOptionCount() { return SIZE_OPTIONS_MB.length; }
    public static int getPreloadSizeMbAt(int index) { return SIZE_OPTIONS_MB[clamp(index, 0, SIZE_OPTIONS_MB.length - 1)]; }
    public static int getPreloadSizeIndex() {
        int current = getPreloadSizeMb();
        for (int i = 0; i < SIZE_OPTIONS_MB.length; i++) if (SIZE_OPTIONS_MB[i] == current) return i;
        return 0;
    }
    public static int getNextPreloadSizeMb() { return getPreloadSizeMbAt((getPreloadSizeIndex() + 1) % SIZE_OPTIONS_MB.length); }
    public static long getPreloadSizeBytes() { return getPreloadSizeBytes(FengmiPlayerSetting.getPlayer()); }
    public static long getPreloadSizeBytes(int engine) { return KernelPerformanceSetting.getPreloadSizeMb(engine) * 1024L * 1024L; }
    public static int getPreloadTimeSeconds() { return KernelPerformanceSetting.getPreloadTimeSeconds(FengmiPlayerSetting.getPlayer()); }
    public static void putPreloadTimeSeconds(int value) {
        int safe = clamp(value, MIN_TIME_SECONDS, MAX_TIME_SECONDS);
        KernelPerformanceSetting.putPreloadTimeSeconds(FengmiPlayerSetting.getPlayer(), safe);
        PreloadSetting.putTimeSeconds(safe);
    }
    public static int getPreloadAheadSeconds() { return normalizeAhead(KernelPerformanceSetting.getPreloadAheadSeconds(FengmiPlayerSetting.getPlayer())); }
    public static void putPreloadAheadSeconds(int value) { KernelPerformanceSetting.putPreloadAheadSeconds(FengmiPlayerSetting.getPlayer(), normalizeAhead(value)); }
    public static int getPreloadAheadOptionCount() { return AHEAD_OPTIONS_SECONDS.length; }
    public static int getPreloadAheadSecondsAt(int index) { return AHEAD_OPTIONS_SECONDS[clamp(index, 0, AHEAD_OPTIONS_SECONDS.length - 1)]; }
    public static int getPreloadAheadIndex() {
        int current = getPreloadAheadSeconds();
        for (int i = 0; i < AHEAD_OPTIONS_SECONDS.length; i++) if (AHEAD_OPTIONS_SECONDS[i] == current) return i;
        return 2;
    }
    public static int getNextPreloadAheadSeconds() { return getPreloadAheadSecondsAt((getPreloadAheadIndex() + 1) % AHEAD_OPTIONS_SECONDS.length); }
    public static long getPreloadAheadDurationMs() {
        int value = getPreloadAheadSeconds();
        return value == WHOLE_MEDIA_AHEAD_SECONDS ? Long.MAX_VALUE : value * 1000L;
    }
    public static int getPausePreloadPolicy() { return KernelPerformanceSetting.getPausePreloadPolicy(FengmiPlayerSetting.getPlayer()); }
    public static void putPausePreloadPolicy(int value) { KernelPerformanceSetting.putPausePreloadPolicy(FengmiPlayerSetting.getPlayer(), value); }
    public static int getPausePreloadOptionCount() { return PAUSE_OPTIONS.length; }
    public static int getPausePreloadPolicyAt(int index) { return PAUSE_OPTIONS[clamp(index, 0, PAUSE_OPTIONS.length - 1)]; }
    public static int getPausePreloadPolicyIndex() { return getPausePreloadPolicy() == PAUSE_PRELOAD_ALWAYS ? 0 : 1; }
    public static int getNextPausePreloadPolicy() { return getPausePreloadPolicyAt((getPausePreloadPolicyIndex() + 1) % PAUSE_OPTIONS.length); }

    /** Rebinds the global 5.8.9 preloader to the selected engine's saved values. */
    public static void applyCurrentEngineToRuntime() {
        int engine = FengmiPlayerSetting.getPlayer();
        PreloadSetting.putEnabled(KernelPerformanceSetting.isPreload(engine));
        PreloadSetting.putThreads(KernelPerformanceSetting.getPreloadThreads(engine));
        PreloadSetting.putSizeMb(KernelPerformanceSetting.getPreloadSizeMb(engine));
        PreloadSetting.putTimeSeconds(KernelPerformanceSetting.getPreloadTimeSeconds(engine));
    }

    private static int normalizeAhead(int value) {
        for (int option : AHEAD_OPTIONS_SECONDS) if (option == value) return value;
        return DEFAULT_AHEAD_SECONDS;
    }
    private static int closestSize(int value) {
        int best = SIZE_OPTIONS_MB[0], distance = Math.abs(value - best);
        for (int option : SIZE_OPTIONS_MB) {
            int current = Math.abs(value - option);
            if (current < distance) { best = option; distance = current; }
        }
        return best;
    }
    private static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }
}