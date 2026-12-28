package com.fongmi.android.tv.ui.activity;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.setting.PersonalSettings;
import com.fongmi.android.tv.ui.base.BaseActivity;

/**
 * fengmi: 个性设置（独立完整页面）。
 * 继承 BaseActivity 以获得 APP 壁纸（CustomWallView）背景，内容半透明卡片浮在壁纸上。
 */
public class PersonalSettingActivity extends BaseActivity {

    private ViewBinding binding;

    public static void start(Context context) {
        context.startActivity(new Intent(context, PersonalSettingActivity.class));
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    @Override
    protected ViewBinding getBinding() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);

        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(24), dp(24), dp(24));

        ViewCompat.setOnApplyWindowInsetsListener(scroll, new androidx.core.view.OnApplyWindowInsetsListener() {
            @Override
            public android.view.WindowInsets onApplyWindowInsets(View v, WindowInsetsCompat insets) {
                int top = insets.getInsets(WindowInsetsCompat.Type.systemBars()).top;
                v.setPadding(0, top, 0, 0);
                return insets;
            }
        });

        TextView title = new TextView(this);
        title.setText("个性设置");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, 0, 0, dp(8));
        root.addView(title);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        PersonalSettings.bind(this, list);
        root.addView(list);

        scroll.addView(root);
        return binding = new RootBinding(scroll);
    }

    private static final class RootBinding implements ViewBinding {

        private final View root;

        private RootBinding(View root) {
            this.root = root;
        }

        @NonNull
        @Override
        public View getRoot() {
            return root;
        }
    }
}
