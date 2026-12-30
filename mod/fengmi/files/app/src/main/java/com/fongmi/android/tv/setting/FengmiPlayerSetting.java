package com.fongmi.android.tv.setting;

import androidx.media3.common.C;
import androidx.media3.common.DecoderMode;

import com.github.catvod.utils.Prefers;

/** Compatibility facade that brings the fish-shell player preferences to FongMi 5.8.9 APIs. */
public final class FengmiPlayerSetting {
    public static final int EXO = PlayerSetting.ENGINE_EXO;
    public static final int MPV = PlayerSetting.ENGINE_MPV;
    public static final int IJK = 2;
    private FengmiPlayerSetting() {}

    public static int getPlayer() { return PlayerSetting.getEngine(); }
    public static int getEngineCount() { return PlayerSetting.getEngineCount(); }
    public static void putPlayer(int value) { PlayerSetting.putEngine(sanitizePlayer(value)); applyCurrentEngineToRuntime(); }

    public static void applyCurrentEngineToRuntime() {
        PlayerSetting.putBuffer(KernelPerformanceSetting.getBuffer(getPlayer()));
        OutputSetting.putAudioPassThrough(KernelPerformanceSetting.isAudioPassThrough(getPlayer()));
        OutputSetting.putPreferAAC(KernelPerformanceSetting.isPreferAac(getPlayer()));
        FengmiPreloadSetting.applyCurrentEngineToRuntime();
    }
    public static int sanitizePlayer(int value) { return Math.max(0, Math.min(value, PlayerSetting.getEngineCount() - 1)); }
    public static boolean isPlayer(int value) { return value >= 0 && value < PlayerSetting.getEngineCount(); }

    public static int getScale() { return PlayerSetting.getScale(); }
    public static void putScale(int value) { PlayerSetting.putScale(value); }
    public static int getBackground() { return PlayerSetting.getBackground(); }
    public static void putBackground(int value) { PlayerSetting.putBackground(value); }
    public static boolean isBackgroundOn() { return PlayerSetting.isBackgroundOn(); }
    public static int getBuffer() { return KernelPerformanceSetting.getBuffer(getPlayer()); }
    public static void putBuffer(int value) { KernelPerformanceSetting.putBuffer(getPlayer(), value); PlayerSetting.putBuffer(value); }

    private static String engineKey(String key) { return key + "_" + getPlayer(); }
    public static int getBufferBytesOption() { return KernelPerformanceSetting.getBufferBytesOption(getPlayer()); }
    public static void putBufferBytesOption(int value) { KernelPerformanceSetting.putBufferBytesOption(getPlayer(), value); }
    public static int getBackBufferOption() { return KernelPerformanceSetting.getBackBufferOption(getPlayer()); }
    public static void putBackBufferOption(int value) { KernelPerformanceSetting.putBackBufferOption(getPlayer(), value); }
    public static int getPlayCacheOption() { return KernelPerformanceSetting.getPlayCacheOption(getPlayer()); }
    public static void putPlayCacheOption(int value) { KernelPerformanceSetting.putPlayCacheOption(getPlayer(), value); }

    public static boolean isAutoPlay() { return Prefers.getBoolean("player_auto_play", true); }
    public static void putAutoPlay(boolean value) { Prefers.put("player_auto_play", value); }
    public static boolean isAutoChange() { return Prefers.getBoolean("player_auto_change", true); }
    public static void putAutoChange(boolean value) { Prefers.put("player_auto_change", value); }
    public static boolean isBlurayMenu() { return Prefers.getBoolean("playback_bluray_menu", false); }
    public static void putBlurayMenu(boolean value) { Prefers.put("playback_bluray_menu", value); }

    public static float getSpeed() { return Math.max(0.5f, Math.min(5f, Prefers.getFloat("speed", 3f))); }
    public static void putSpeed(float value) { Prefers.put("speed", Math.max(0.5f, Math.min(5f, value))); }

    public static boolean isCaption() { return Prefers.getBoolean("caption", false); }
    public static void putCaption(boolean value) { Prefers.put("caption", value); }
    public static boolean hasCaption() {
        try {
            return new android.content.Intent(android.provider.Settings.ACTION_CAPTIONING_SETTINGS)
                    .resolveActivity(com.fongmi.android.tv.App.get().getPackageManager()) != null;
        } catch (Throwable ignored) { return true; }
    }

    public static int getRender() { return OutputSetting.getRender(); }
    public static void putRender(int value) { OutputSetting.putRender(value); }
    public static boolean isTunnel() { return OutputSetting.isTunnel(); }
    public static void putTunnel(boolean value) { OutputSetting.putTunnel(value); }
    public static boolean isAudioPassThrough() { return KernelPerformanceSetting.isAudioPassThrough(getPlayer()); }
    public static void putAudioPassThrough(boolean value) { KernelPerformanceSetting.putAudioPassThrough(getPlayer(), value); OutputSetting.putAudioPassThrough(value); }
    public static boolean isPreferAAC() { return KernelPerformanceSetting.isPreferAac(getPlayer()); }
    public static void putPreferAAC(boolean value) { KernelPerformanceSetting.putPreferAac(getPlayer(), value); OutputSetting.putPreferAAC(value); }

    public static boolean isAudioPrefer() { return PlayerSetting.getDecoderMode(getPlayer(), C.TRACK_TYPE_AUDIO) == DecoderMode.SOFTWARE; }
    public static void putAudioPrefer(boolean value) { PlayerSetting.putDecoderMode(getPlayer(), C.TRACK_TYPE_AUDIO, value ? DecoderMode.SOFTWARE : DecoderMode.AUTO); }
    public static boolean isVideoPrefer() { return PlayerSetting.getDecoderMode(getPlayer(), C.TRACK_TYPE_VIDEO) == DecoderMode.SOFTWARE; }
    public static void putVideoPrefer(boolean value) { PlayerSetting.putDecoderMode(getPlayer(), C.TRACK_TYPE_VIDEO, value ? DecoderMode.SOFTWARE : DecoderMode.AUTO); }

    public static int getPadLiveMode() { return Math.max(0, Math.min(1, Prefers.getInt("pad_live_mode", 0))); }
    public static void putPadLiveMode(int value) { Prefers.put("pad_live_mode", Math.max(0, Math.min(1, value))); }

    public static boolean isOsdTitle() { return Prefers.getBoolean("player_osd_title", true); }
    public static void putOsdTitle(boolean value) { Prefers.put("player_osd_title", value); }
    public static boolean isOsdResolution() { return Prefers.getBoolean("player_osd_resolution", isOsdTitle()); }
    public static void putOsdResolution(boolean value) { Prefers.put("player_osd_resolution", value); }
    public static boolean isOsdTime() { return Prefers.getBoolean("player_osd_time", true); }
    public static void putOsdTime(boolean value) { Prefers.put("player_osd_time", value); }
    public static boolean isOsdProgress() { return Prefers.getBoolean("player_osd_progress", true); }
    public static void putOsdProgress(boolean value) { Prefers.put("player_osd_progress", value); }
    public static boolean isOsdTraffic() { return Prefers.getBoolean("player_osd_traffic", false); }
    public static void putOsdTraffic(boolean value) { Prefers.put("player_osd_traffic", value); }
    public static boolean isOsdMini() { return Prefers.getBoolean("player_osd_mini", false); }
    public static void putOsdMini(boolean value) { Prefers.put("player_osd_mini", value); }
    public static boolean isOsdDiagnostics() { return Prefers.getBoolean("player_osd_diagnostics", false); }
    public static void putOsdDiagnostics(boolean value) { Prefers.put("player_osd_diagnostics", value); }
}