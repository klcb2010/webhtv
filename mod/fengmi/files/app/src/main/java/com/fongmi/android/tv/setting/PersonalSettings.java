package com.fongmi.android.tv.setting;

import android.content.Context;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.github.catvod.utils.Prefers;

/**
 * fengmi: 个性设置 —— 列表页（项目名 + 当前值，点击切换；布尔项 开/关）。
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
            "站点健康排序",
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

    private static String label(boolean value) {
        return value ? "开" : "关";
    }

    private static int dp(Context context, int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics());
    }

    public static void show(Context context) {
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(context, 20), dp(context, 4), dp(context, 20), dp(context, 4));

        ScrollView scroll = new ScrollView(context);
        scroll.addView(list);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle("个性设置")
                .setView(scroll)
                .setPositiveButton("关闭", null)
                .create();

        final TextView[] values = new TextView[KEYS.length];
        for (int i = 0; i < KEYS.length; i++) {
            final int index = i;
            boolean current = Prefers.getBoolean(KEYS[i], DEFAULTS[i]);

            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(context, 14), 0, dp(context, 14));

            TextView title = new TextView(context);
            title.setText(TITLES[i]);
            title.setTextColor(Color.WHITE);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            title.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(title);

            TextView value = new TextView(context);
            value.setText(label(current));
            value.setTextColor(Color.parseColor("#CCFFFFFF"));
            value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            row.addView(value);
            values[i] = value;

            View divider = new View(context);
            divider.setBackgroundColor(Color.parseColor("#33FFFFFF"));
            divider.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 1)));

            row.setOnClickListener(v -> {
                boolean next = !Prefers.getBoolean(KEYS[index], DEFAULTS[index]);
                Prefers.put(KEYS[index], next);
                values[index].setText(label(next));
            });

            list.addView(row);
            list.addView(divider);
        }

        dialog.show();
    }
}
