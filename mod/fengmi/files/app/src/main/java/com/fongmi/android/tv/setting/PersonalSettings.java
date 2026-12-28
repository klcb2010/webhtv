package com.fongmi.android.tv.setting;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.github.catvod.utils.Prefers;

/**
 * fengmi: 个性设置 —— 独立页面（PersonalSettingActivity）的列表内容。
 * 每项 = 项目名 + 当前值（开/关），半透明圆角卡片，点击切换。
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

    /** 把开关列表填进给定的竖向容器（Activity 页面用）。 */
    public static void bind(Context context, LinearLayout list) {
        for (int i = 0; i < KEYS.length; i++) {
            final int index = i;
            boolean current = Prefers.getBoolean(KEYS[i], DEFAULTS[i]);

            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8));

            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(context, 4));
            bg.setColor(Color.parseColor("#66000000"));
            row.setBackground(bg);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(context, 16);
            row.setLayoutParams(lp);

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

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean next = !Prefers.getBoolean(KEYS[index], DEFAULTS[index]);
                    Prefers.put(KEYS[index], next);
                    value.setText(label(next));
                }
            });

            list.addView(row);
        }
    }
}
