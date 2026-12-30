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
        if (value == PROFILE_CUSTOM) { markCustom(); return; }
        if (value == PROFILE_RECOMMENDED) {
            FengmiPlayerSetting.putBuffer(3);
            FengmiPlayerSetting.putBufferBytesOption(1);
            FengmiPlayerSetting.putBackBufferOption(1);
            FengmiPlayerSetting.putPlayCacheOption(2);
            FengmiPreloadSetting.putPreload(true);
            FengmiPreloadSetting.putPreloadThreads(2);
            FengmiPreloadSetting.putPreloadSizeMb(512);
            FengmiPreloadSetting.putPreloadTimeSeconds(60);
            FengmiPreloadSetting.putPreloadAheadSeconds(300);
            FengmiPreloadSetting.putPausePreloadPolicy(FengmiPreloadSetting.PAUSE_PRELOAD_ALWAYS);
        } else if (value == PROFILE_COMPATIBLE) {
            FengmiPlayerSetting.putBuffer(4);
            FengmiPlayerSetting.putBufferBytesOption(0);
            FengmiPlayerSetting.putBackBufferOption(0);
            FengmiPlayerSetting.putPlayCacheOption(0);
            FengmiPreloadSetting.putPreload(false);
            FengmiPreloadSetting.putPreloadThreads(1);
            FengmiPreloadSetting.putPreloadSizeMb(128);
            FengmiPreloadSetting.putPreloadTimeSeconds(20);
            FengmiPreloadSetting.putPreloadAheadSeconds(60);
            FengmiPreloadSetting.putPausePreloadPolicy(FengmiPreloadSetting.PAUSE_PRELOAD_WIFI);
        } else {
            FengmiPlayerSetting.putBuffer(2);
            FengmiPlayerSetting.putBufferBytesOption(0);
            FengmiPlayerSetting.putBackBufferOption(0);
            FengmiPlayerSetting.putPlayCacheOption(0);
            FengmiPreloadSetting.putPreload(false);
            FengmiPreloadSetting.putPreloadThreads(1);
            FengmiPreloadSetting.putPreloadSizeMb(128);
            FengmiPreloadSetting.putPreloadTimeSeconds(20);
            FengmiPreloadSetting.putPreloadAheadSeconds(60);
            FengmiPreloadSetting.putPausePreloadPolicy(FengmiPreloadSetting.PAUSE_PRELOAD_WIFI);
        }
        Prefers.put(KEY_PROFILE, value);
    }
}