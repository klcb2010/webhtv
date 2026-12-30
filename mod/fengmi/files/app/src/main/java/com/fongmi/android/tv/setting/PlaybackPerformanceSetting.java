package com.fongmi.android.tv.setting;

import com.github.catvod.utils.Prefers;

/** Playback profile controller for the fish-shell playback settings page. */
public final class PlaybackPerformanceSetting {
    public static final int PROFILE_RECOMMENDED = 0;
    public static final int PROFILE_COMPATIBLE = 1;
    public static final int PROFILE_LIGHTWEIGHT = 2;
    public static final int PROFILE_CUSTOM = 3;
    private static final String KEY_PROFILE = "fengmi_playback_profile";
    private PlaybackPerformanceSetting() {}

    public static void ensureInitialized() {
        int profile = Prefers.getInt(KEY_PROFILE, PROFILE_RECOMMENDED);
        if (profile < PROFILE_RECOMMENDED || profile > PROFILE_CUSTOM) Prefers.put(KEY_PROFILE, PROFILE_RECOMMENDED);
    }
    public static int getProfile() { ensureInitialized(); return Prefers.getInt(KEY_PROFILE, PROFILE_RECOMMENDED); }
    public static void markCustom() { Prefers.put(KEY_PROFILE, PROFILE_CUSTOM); }
    public static String getSummary() {
        switch (getProfile()) {
            case PROFILE_COMPATIBLE: return "兼容";
            case PROFILE_LIGHTWEIGHT: return "轻量";
            case PROFILE_CUSTOM: return "自定义";
            default: return "推荐";
        }
    }
    public static void applyProfile(int profile) {
        int value = Math.max(PROFILE_RECOMMENDED, Math.min(PROFILE_CUSTOM, profile));
        if (value == PROFILE_CUSTOM) {
            markCustom();
            return;
        }
        int engine = FengmiPlayerSetting.getPlayer();
        KernelPerformanceSetting.applyPreset(engine, value);
        FengmiPlayerSetting.putBuffer(KernelPerformanceSetting.getBuffer(engine));
        FengmiPreloadSetting.applyCurrentEngineToRuntime();
        Prefers.put(KEY_PROFILE, value);
    }
}