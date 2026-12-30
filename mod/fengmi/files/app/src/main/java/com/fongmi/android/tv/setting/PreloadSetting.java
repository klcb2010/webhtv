package com.fongmi.android.tv.setting;

import com.github.catvod.utils.Prefers;

/** FongMi preload runtime settings backed by per-engine fish-shell preferences. */
public class PreloadSetting {
    public static final int MIN_THREADS = 1;
    public static final int MAX_THREADS = 10;
    public static final int MIN_SIZE_MB = 128;
    public static final int MAX_SIZE_MB = 32768;
    public static final int STEP_SIZE_MB = 128;
    public static final int MIN_TIME_SECONDS = 20;
    public static final int MAX_TIME_SECONDS = 120;
    public static final int STEP_TIME_SECONDS = 10;

    private static int engine() { return FengmiPlayerSetting.getPlayer(); }

    public static boolean isEnabled() { return KernelPerformanceSetting.isPreload(engine()); }
    public static void putEnabled(boolean value) { KernelPerformanceSetting.putPreload(engine(), value); }
    public static boolean isNextEpisodeEnabled() { return Prefers.getBoolean("preload_next_episode"); }
    public static void putNextEpisodeEnabled(boolean value) { Prefers.put("preload_next_episode", value); }
    public static boolean shouldPreloadNextEpisode() { return isEnabled() && isNextEpisodeEnabled(); }
    public static boolean isDecoderPrewarmingEnabled() { return Prefers.getBoolean("preload_decoder_prewarming", true); }
    public static void putDecoderPrewarmingEnabled(boolean value) { Prefers.put("preload_decoder_prewarming", value); }
    public static boolean shouldPrewarmDecoder() { return shouldPreloadNextEpisode() && isDecoderPrewarmingEnabled(); }

    public static int getThreads() { return KernelPerformanceSetting.getPreloadThreads(engine()); }
    public static void putThreads(int value) { KernelPerformanceSetting.putPreloadThreads(engine(), value); }
    public static int getSizeMb() { return KernelPerformanceSetting.getPreloadSizeMb(engine()); }
    public static void putSizeMb(int value) { KernelPerformanceSetting.putPreloadSizeMb(engine(), value); }
    public static long getSizeBytes() { return getSizeMb() * 1024L * 1024L; }
    public static int getTimeSeconds() { return KernelPerformanceSetting.getPreloadTimeSeconds(engine()); }
    public static void putTimeSeconds(int value) { KernelPerformanceSetting.putPreloadTimeSeconds(engine(), value); }
    public static long getDurationMs() { return getTimeSeconds() * 1000L; }
    /**
     * Media3 DiskPreloadManager exposes one duration limit. Use the fish-shell
     * ahead window as that limit; zero means preload through the end of media.
     * The independent chunk-duration preference is retained for runtimes that
     * support separate chunk and ahead targets.
     */
    public static long getEffectiveDurationMs() {
        int aheadSeconds = getAheadSeconds();
        return aheadSeconds <= 0 ? Long.MAX_VALUE : aheadSeconds * 1000L;
    }
    public static int getAheadSeconds() { return KernelPerformanceSetting.getPreloadAheadSeconds(engine()); }
    public static int getPausePolicy() { return KernelPerformanceSetting.getPausePreloadPolicy(engine()); }
}
