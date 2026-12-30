package com.fongmi.android.tv.setting;

import com.github.catvod.utils.Prefers;

/** Playback profile controller for the fish-shell playback settings page. */
public final class PlaybackPerformanceSetting {
    public static final int PROFILE_RECOMMENDED = 0;
    public static final int PROFILE_COMPATIBLE = 1;
    public static final int PROFILE_LIGHTWEIGHT = 2;
    public static final int PROFILE_CUSTOM = 3;
    private static final String KEY_PROFILE = "fengmi_playback_profile";
    private static final String KEY_PROFILE_MIGRATED = "fengmi_playback_profile_per_engine_v1";
    private static final String KEY_PROFILE_EXO = "perf_exo_profile";
    private static final String KEY_PROFILE_MPV = "perf_mpv_profile";
    private PlaybackPerformanceSetting() {}

    public static void ensureInitialized() {
        int profile = Prefers.getInt(KEY_PROFILE, PROFILE_RECOMMENDED);
        if (profile < PROFILE_RECOMMENDED || profile > PROFILE_CUSTOM) profile = PROFILE_RECOMMENDED;
        if (!Prefers.getBoolean(KEY_PROFILE_MIGRATED)) {
            for (int engine = 0; engine < PlayerSetting.getEngineCount(); engine++) {
                String key = profileKey(engine);
                if (!Prefers.getPrefers().contains(key)) Prefers.put(key, profile);
            }
            Prefers.put(KEY_PROFILE_MIGRATED, true);
        }
    }
    public static int getProfile() {
        ensureInitialized();
        return Prefers.getInt(profileKey(FengmiPlayerSetting.getPlayer()), PROFILE_RECOMMENDED);
    }
    public static void markCustom() {
        ensureInitialized();
        putProfile(FengmiPlayerSetting.getPlayer(), PROFILE_CUSTOM);
    }
    private static String profileKey(int engine) {
        return engine == PlayerSetting.ENGINE_MPV ? KEY_PROFILE_MPV : KEY_PROFILE_EXO;
    }
    private static void putProfile(int engine, int profile) {
        Prefers.put(profileKey(engine), profile);
        Prefers.put(KEY_PROFILE, profile);
    }
    public static String getSummary() {
        switch (getProfile()) {
            case PROFILE_COMPATIBLE: return "兼容";
            case PROFILE_LIGHTWEIGHT: return "轻量";
            case PROFILE_CUSTOM: return "自定义";
            default: return "推荐";
        }
    }
    public static void applyProfile(int profile) {
        ensureInitialized();
        int value = Math.max(PROFILE_RECOMMENDED, Math.min(PROFILE_CUSTOM, profile));
        if (value == PROFILE_CUSTOM) {
            markCustom();
            return;
        }
        int engine = FengmiPlayerSetting.getPlayer();
        KernelPerformanceSetting.applyPreset(engine, value);
        FengmiPlayerSetting.putBuffer(KernelPerformanceSetting.getBuffer(engine));
        FengmiPlayerSetting.applyCurrentEngineToRuntime();
        putProfile(engine, value);
    }
}