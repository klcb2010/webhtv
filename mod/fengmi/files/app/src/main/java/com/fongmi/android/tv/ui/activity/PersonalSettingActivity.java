package com.fongmi.android.tv.ui.activity;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityPersonalSettingBinding;
import com.fongmi.android.tv.setting.PersonalSettings;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.ui.dialog.FengmiDebugLogDialog;
import com.fongmi.android.tv.ui.dialog.FengmiDriveCheckDialog;
import com.fongmi.android.tv.ui.dialog.FengmiLoginStateDialog;
import com.github.catvod.utils.Prefers;

/**
 * fengmi: 个性设置（独立完整页面，写法与设置页一致：BaseActivity 壁纸 + shape_item 行）。
 */
public class PersonalSettingActivity extends BaseActivity {

    private ActivityPersonalSettingBinding binding;

    public static void start(Context context) {
        context.startActivity(new Intent(context, PersonalSettingActivity.class));
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = ActivityPersonalSettingBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            v.setPadding(0, insets.getInsets(WindowInsetsCompat.Type.systemBars()).top, 0, 0);
            return insets;
        });
        bind(binding.siteHealthSort, binding.siteHealthSortText, PersonalSettings.SITE_HEALTH_SORT, true);
        bind(binding.dialogSort, binding.dialogSortText, PersonalSettings.SITE_HEALTH_DIALOG_SORT, true);
        bind(binding.driveCheck, binding.driveCheckText, PersonalSettings.DRIVE_CHECK, true);
        bind(binding.debugLog, binding.debugLogText, PersonalSettings.DEBUG_LOG, true);
        bind(binding.loginStateSync, binding.loginStateSyncText, PersonalSettings.LOGIN_STATE_SYNC, true);
        binding.driveCheckAction.setOnClickListener(v -> FengmiDriveCheckDialog.show(this));
        binding.debugLogAction.setOnClickListener(v -> FengmiDebugLogDialog.show(this));
        binding.loginStateAction.setOnClickListener(v -> FengmiLoginStateDialog.show(this));
    }

    private void bind(View row, TextView value, String key, boolean def) {
        value.setText(PersonalSettings.label(Prefers.getBoolean(key, def)));
        row.setOnClickListener(v -> {
            boolean next = !Prefers.getBoolean(key, def);
            Prefers.put(key, next);
            value.setText(PersonalSettings.label(next));
        });
    }
}
