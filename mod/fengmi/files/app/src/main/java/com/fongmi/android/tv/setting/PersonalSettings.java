package com.fongmi.android.tv.setting;

import com.github.catvod.utils.Prefers;

/**
 * fengmi: 个性设置（PersonalSettingActivity）的数据定义。
 * 后续移植的鱼壳特征开关：在 layout 里加一行，在 Activity.initView 里加一行 bind。
 */
public final class PersonalSettings {

    public static final String SITE_HEALTH_SORT = "site_health_sort";
    public static final String SITE_HEALTH_DIALOG_SORT = "site_health_dialog_sort";
    public static final String DRIVE_CHECK = "drive_check";
    public static final String DEBUG_LOG = "debug_log";
    public static final String LOGIN_STATE_SYNC = "login_state_sync";
    public static final String EPISODE_HISTORY = "episode_history";
    public static final String PLAY_BACK_TO_DETAIL = "play_back_to_detail";
    public static final String AUTO_CHECK_UPDATE = "auto_check_update";
    public static final String HOME_ENTER_LIVE = "home_enter_live";

    private PersonalSettings() {
    }

    public static boolean get(String key, boolean def) {
        return Prefers.getBoolean(key, def);
    }

    public static String label(boolean value) {
        return value ? "开" : "关";
    }
}
