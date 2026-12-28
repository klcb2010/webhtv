package com.fongmi.android.tv.ui.activity;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.fongmi.android.tv.setting.PersonalSettings;

/**
 * fengmi: 个性设置（独立完整页面，透明窗口沉浸于系统壁纸，移植项开关列表）。
 */
public class PersonalSettingActivity extends AppCompatActivity {

    public static void start(Context context) {
        context.startActivity(new Intent(context, PersonalSettingActivity.class));
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(28), dp(20), dp(20));

        TextView title = new TextView(this);
        title.setText("个性设置");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.getPaint().setFakeBoldText(true);
        title.setShadowLayer(dp(3), 0, dp(1), Color.parseColor("#80000000"));
        root.addView(title);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        PersonalSettings.bind(this, list);
        root.addView(list);

        scroll.addView(root);
        setContentView(scroll);
    }
}
