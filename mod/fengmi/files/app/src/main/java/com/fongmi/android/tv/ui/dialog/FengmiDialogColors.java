package com.fongmi.android.tv.ui.dialog;

import android.content.Context;
import android.util.TypedValue;

/**
 * fengmi: 对话框文字颜色助手。解析当前主题的 textColorPrimary / textColorSecondary，
 * 避免在深色主题（蜂蜜默认主题）里硬编码深灰导致文字几乎看不见。
 */
public final class FengmiDialogColors {

    public static final int LIGHT_PRIMARY = 0xFFFFFFFF;
    public static final int LIGHT_SECONDARY = 0xFFD0D0D0;
    public static final int DARK_PRIMARY = 0xFF202124;
    public static final int DARK_SECONDARY = 0xFF5F6368;

    private FengmiDialogColors() {
    }

    public static int primary(Context context) {
        int color = resolve(context, android.R.attr.textColorPrimary);
        return color != 0 ? color : LIGHT_PRIMARY;
    }

    public static int secondary(Context context) {
        int color = resolve(context, android.R.attr.textColorSecondary);
        return color != 0 ? color : LIGHT_SECONDARY;
    }

    private static int resolve(Context context, int attr) {
        if (context == null) return 0;
        try {
            TypedValue value = new TypedValue();
            if (!context.getTheme().resolveAttribute(attr, value, true)) return 0;
            if (value.resourceId != 0) return context.getColor(value.resourceId);
            return value.data;
        } catch (Throwable e) {
            return 0;
        }
    }
}
