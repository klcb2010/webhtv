package com.fongmi.android.tv.ui.dialog;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.setting.PlaybackPerformanceSetting;

public final class PlaybackPerformanceDialog {
    private static final String[] PROFILES = {"推荐", "兼容", "轻量", "自定义"};
    private PlaybackPerformanceDialog() {}

    public static void show(Fragment fragment, Runnable callback) {
        ChoiceDialog.showSingle(fragment, R.string.player_exo_4k_compat, PROFILES, PlaybackPerformanceSetting.getProfile(), which -> {
            PlaybackPerformanceSetting.applyProfile(which);
            if (callback != null) callback.run();
        });
    }

    public static void show(FragmentActivity activity, Runnable callback) {
        ChoiceDialog.showSingle(activity, R.string.player_exo_4k_compat, PROFILES, PlaybackPerformanceSetting.getProfile(), which -> {
            PlaybackPerformanceSetting.applyProfile(which);
            if (callback != null) callback.run();
        });
    }
}