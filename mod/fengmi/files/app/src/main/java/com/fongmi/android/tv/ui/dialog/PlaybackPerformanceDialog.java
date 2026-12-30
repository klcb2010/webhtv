package com.fongmi.android.tv.ui.dialog;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.setting.FengmiPlayerSetting;
import com.fongmi.android.tv.setting.FengmiPreloadSetting;
import com.fongmi.android.tv.setting.KernelPerformanceSetting;
import com.fongmi.android.tv.setting.PlaybackPerformanceSetting;

import java.util.function.IntConsumer;

/** Advanced per-engine playback tuning panel. */
public final class PlaybackPerformanceDialog {
    private static final String[] PROFILES = {"推荐", "兼容", "轻量", "自定义"};
    private static final String[] BUFFER_BYTES = {"自动", "64MB", "128MB", "256MB"};
    private static final String[] BACK_BUFFER = {"关闭", "15秒", "30秒", "60秒"};
    private static final String[] PLAY_CACHE = {"128MB", "256MB", "512MB", "1GB", "2GB"};
    private static final String[] SWITCH = {"关闭", "开启"};
    private static final String[] PAUSE_POLICY = {"始终", "仅 WiFi"};

    private PlaybackPerformanceDialog() {}

    public static void show(Fragment fragment, Runnable callback) {
        show(fragment.requireActivity(), callback);
    }

    public static void show(FragmentActivity activity, Runnable callback) {
        showMenu(activity, callback);
    }

    private static void showMenu(FragmentActivity activity, Runnable callback) {
        if (activity.isFinishing()) return;
        int engine = FengmiPlayerSetting.getPlayer();
        String[] rows = {
                "性能预设：" + PlaybackPerformanceSetting.getSummary(),
                "前向缓冲参数：" + KernelPerformanceSetting.getBuffer(engine),
                "内存缓冲上限：" + BUFFER_BYTES[KernelPerformanceSetting.getBufferBytesOption(engine)],
                "已播放数据保留：" + BACK_BUFFER[KernelPerformanceSetting.getBackBufferOption(engine)],
                "HLS 磁盘缓存：" + PLAY_CACHE[KernelPerformanceSetting.getPlayCacheOption(engine)],
                "磁盘预载：" + onOff(KernelPerformanceSetting.isPreload(engine)),
                "预载并发：" + FengmiPreloadSetting.getPreloadThreads() + " 条",
                "磁盘预载配额：" + FengmiPreloadSetting.getPreloadSizeMb() + "MB",
                "单次预载时长：" + FengmiPreloadSetting.getPreloadTimeSeconds() + "秒",
                "向前预载目标：" + aheadText(),
                "暂停时继续预载：" + pauseText(),
                "音频直通：" + onOff(FengmiPlayerSetting.isAudioPassThrough()),
                "AAC 优先：" + onOff(FengmiPlayerSetting.isPreferAAC()),
                "音频软解优先：" + onOff(FengmiPlayerSetting.isAudioPrefer()),
                "视频软解优先：" + onOff(FengmiPlayerSetting.isVideoPrefer())
        };
        ChoiceDialog.showSingle(activity, R.string.player_exo_4k_compat, rows, -1, which -> {
            switch (which) {
                case 0:
                    choose(activity, PROFILES, PlaybackPerformanceSetting.getProfile(), value -> {
                        PlaybackPerformanceSetting.applyProfile(value);
                        refresh(activity, callback);
                    });
                    break;
                case 1:
                    choose(activity, numberOptions(1, 10), KernelPerformanceSetting.getBuffer(engine) - 1, value -> {
                        KernelPerformanceSetting.putBuffer(engine, value + 1);
                        FengmiPlayerSetting.putBuffer(value + 1);
                        PlaybackPerformanceSetting.markCustom();
                        refresh(activity, callback);
                    });
                    break;
                case 2:
                    choose(activity, BUFFER_BYTES, KernelPerformanceSetting.getBufferBytesOption(engine), value -> {
                        KernelPerformanceSetting.putBufferBytesOption(engine, value);
                        FengmiPlayerSetting.putBufferBytesOption(value);
                        PlaybackPerformanceSetting.markCustom();
                        refresh(activity, callback);
                    });
                    break;
                case 3:
                    choose(activity, BACK_BUFFER, KernelPerformanceSetting.getBackBufferOption(engine), value -> {
                        KernelPerformanceSetting.putBackBufferOption(engine, value);
                        FengmiPlayerSetting.putBackBufferOption(value);
                        PlaybackPerformanceSetting.markCustom();
                        refresh(activity, callback);
                    });
                    break;
                case 4:
                    choose(activity, PLAY_CACHE, KernelPerformanceSetting.getPlayCacheOption(engine), value -> {
                        KernelPerformanceSetting.putPlayCacheOption(engine, value);
                        FengmiPlayerSetting.putPlayCacheOption(value);
                        PlaybackPerformanceSetting.markCustom();
                        refresh(activity, callback);
                    });
                    break;
                case 5:
                    choose(activity, SWITCH, KernelPerformanceSetting.isPreload(engine) ? 1 : 0, value -> {
                        FengmiPreloadSetting.putPreload(value == 1);
                        PlaybackPerformanceSetting.markCustom();
                        refresh(activity, callback);
                    });
                    break;
                case 6:
                    choose(activity, numberOptions(FengmiPreloadSetting.MIN_THREADS, FengmiPreloadSetting.MAX_THREADS),
                            FengmiPreloadSetting.getPreloadThreads() - FengmiPreloadSetting.MIN_THREADS, value -> {
                        FengmiPreloadSetting.putPreloadThreads(value + FengmiPreloadSetting.MIN_THREADS);
                        PlaybackPerformanceSetting.markCustom();
                        refresh(activity, callback);
                    });
                    break;
                case 7:
                    choose(activity, sizeOptions(), FengmiPreloadSetting.getPreloadSizeIndex(), value -> {
                        FengmiPreloadSetting.putPreloadSizeMb(FengmiPreloadSetting.getPreloadSizeMbAt(value));
                        PlaybackPerformanceSetting.markCustom();
                        refresh(activity, callback);
                    });
                    break;
                case 8:
                    choose(activity, numberOptions(2, 12), (FengmiPreloadSetting.getPreloadTimeSeconds() - 20) / 10, value -> {
                        FengmiPreloadSetting.putPreloadTimeSeconds(20 + value * 10);
                        PlaybackPerformanceSetting.markCustom();
                        refresh(activity, callback);
                    });
                    break;
                case 9:
                    choose(activity, aheadOptions(), FengmiPreloadSetting.getPreloadAheadIndex(), value -> {
                        FengmiPreloadSetting.putPreloadAheadSeconds(FengmiPreloadSetting.getPreloadAheadSecondsAt(value));
                        PlaybackPerformanceSetting.markCustom();
                        refresh(activity, callback);
                    });
                    break;
                case 10:
                    choose(activity, PAUSE_POLICY, FengmiPreloadSetting.getPausePreloadPolicyIndex(), value -> {
                        FengmiPreloadSetting.putPausePreloadPolicy(FengmiPreloadSetting.getPausePreloadPolicyAt(value));
                        PlaybackPerformanceSetting.markCustom();
                        refresh(activity, callback);
                    });
                    break;
                case 11:
                    choose(activity, SWITCH, FengmiPlayerSetting.isAudioPassThrough() ? 1 : 0, value -> {
                        FengmiPlayerSetting.putAudioPassThrough(value == 1);
                        PlaybackPerformanceSetting.markCustom();
                        refresh(activity, callback);
                    });
                    break;
                case 12:
                    choose(activity, SWITCH, FengmiPlayerSetting.isPreferAAC() ? 1 : 0, value -> {
                        FengmiPlayerSetting.putPreferAAC(value == 1);
                        PlaybackPerformanceSetting.markCustom();
                        refresh(activity, callback);
                    });
                    break;
                case 13:
                    choose(activity, SWITCH, FengmiPlayerSetting.isAudioPrefer() ? 1 : 0, value -> {
                        FengmiPlayerSetting.putAudioPrefer(value == 1);
                        PlaybackPerformanceSetting.markCustom();
                        refresh(activity, callback);
                    });
                    break;
                case 14:
                    choose(activity, SWITCH, FengmiPlayerSetting.isVideoPrefer() ? 1 : 0, value -> {
                        FengmiPlayerSetting.putVideoPrefer(value == 1);
                        PlaybackPerformanceSetting.markCustom();
                        refresh(activity, callback);
                    });
                    break;
                default:
                    if (callback != null) callback.run();
                    break;
            }
        });
    }

    private static void choose(FragmentActivity activity, CharSequence[] items, int selected, IntConsumer action) {
        ChoiceDialog.showSingle(activity, R.string.player_exo_4k_compat, items, selected, action::accept);
    }

    private static void refresh(FragmentActivity activity, Runnable callback) {
        if (callback != null) callback.run();
        activity.getWindow().getDecorView().post(() -> showMenu(activity, callback));
    }

    private static String[] numberOptions(int min, int max) {
        String[] values = new String[max - min + 1];
        for (int i = 0; i < values.length; i++) values[i] = String.valueOf(min + i);
        return values;
    }

    private static String[] sizeOptions() {
        String[] values = new String[FengmiPreloadSetting.getPreloadSizeOptionCount()];
        for (int i = 0; i < values.length; i++) {
            int size = FengmiPreloadSetting.getPreloadSizeMbAt(i);
            values[i] = size >= 1024 ? (size / 1024) + "GB" : size + "MB";
        }
        return values;
    }

    private static String[] aheadOptions() {
        String[] values = new String[FengmiPreloadSetting.getPreloadAheadOptionCount()];
        for (int i = 0; i < values.length; i++) {
            int seconds = FengmiPreloadSetting.getPreloadAheadSecondsAt(i);
            values[i] = seconds == FengmiPreloadSetting.WHOLE_MEDIA_AHEAD_SECONDS
                    ? "整部影片" : (seconds / 60) + "分钟";
        }
        return values;
    }

    private static String aheadText() {
        int seconds = FengmiPreloadSetting.getPreloadAheadSeconds();
        return seconds == FengmiPreloadSetting.WHOLE_MEDIA_AHEAD_SECONDS
                ? "整部影片" : (seconds / 60) + "分钟";
    }

    private static String pauseText() {
        return FengmiPreloadSetting.getPausePreloadPolicy() == FengmiPreloadSetting.PAUSE_PRELOAD_ALWAYS
                ? "始终" : "仅 WiFi";
    }

    private static String onOff(boolean value) {
        return value ? "开启" : "关闭";
    }
}