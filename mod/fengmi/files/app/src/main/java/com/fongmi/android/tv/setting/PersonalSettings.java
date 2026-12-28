package com.fongmi.android.tv.setting;

import android.content.Context;
import android.content.DialogInterface;

import androidx.appcompat.app.AlertDialog;

import com.github.catvod.utils.Prefers;

/**
 * fengmi: 个性设置（移植项开关列表，默认开）。
 * 后续移植的鱼壳特征开关都加在这里：KEYS / TITLES / DEFAULTS 各加一项。
 */
public final class PersonalSettings {

    public static final String SITE_HEALTH_SORT = "site_health_sort";
    public static final String SITE_HEALTH_DIALOG_SORT = "site_health_dialog_sort";

    private static final String[] KEYS = {
            SITE_HEALTH_SORT,
            SITE_HEALTH_DIALOG_SORT,
    };

    private static final String[] TITLES = {
            "站点健康排序（搜索/换源优先可用站点）",
            "站点弹窗按健康度排序",
    };

    private static final boolean[] DEFAULTS = {
            true,
            true,
    };

    private PersonalSettings() {
    }

    public static boolean get(String key, boolean def) {
        return Prefers.getBoolean(key, def);
    }

    public static void show(Context context) {
        final boolean[] checked = new boolean[KEYS.length];
        for (int i = 0; i < KEYS.length; i++) checked[i] = Prefers.getBoolean(KEYS[i], DEFAULTS[i]);
        new AlertDialog.Builder(context)
                .setTitle("个性设置")
                .setMultiChoiceItems(TITLES, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                        checked[which] = isChecked;
                        Prefers.put(KEYS[which], isChecked);
                    }
                })
                .setPositiveButton("确定", null)
                .show();
    }
}
