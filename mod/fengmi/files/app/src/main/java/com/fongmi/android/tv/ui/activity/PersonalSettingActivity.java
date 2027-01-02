package com.fongmi.android.tv.ui.activity;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivityPersonalSettingBinding;
import com.fongmi.android.tv.fengmi.webdav.FengmiWebDavDialog;
import com.fongmi.android.tv.setting.PersonalSettings;
import com.fongmi.android.tv.ui.dialog.ChildLockSetupDialog;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.player.subtitle.AndroidFontConfig;
import com.fongmi.android.tv.setting.SubtitleSetting;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.ui.dialog.CspWarmupDialog;
import com.fongmi.android.tv.ui.dialog.FengmiDriveCheckDialog;
import com.fongmi.android.tv.ui.dialog.FengmiLoginStateDialog;
import com.fongmi.android.tv.ui.dialog.ManagePageDialog;
import com.fongmi.android.tv.ui.dialog.AiConfigDialog;
import com.fongmi.android.tv.ui.dialog.OneKeySyncDialog;
import com.fongmi.android.tv.utils.LoginStateSync;
import com.fongmi.android.tv.utils.ModDebugLog;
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
        android.view.ViewGroup personalContent = (android.view.ViewGroup) ((android.view.ViewGroup) binding.getRoot()).getChildAt(0);
        addAppearanceRow(personalContent, "调试日志", PersonalSettings.label(Setting.isDebugLog()), v -> {
            Setting.putDebugLog(!Setting.isDebugLog());
            updateAppearanceRow("调试日志", PersonalSettings.label(Setting.isDebugLog()));
        });
        bind(binding.siteHealthSort, binding.siteHealthSortText, PersonalSettings.SITE_HEALTH_SORT, true);
        bind(binding.dialogSort, binding.dialogSortText, PersonalSettings.SITE_HEALTH_DIALOG_SORT, true);
        bind(binding.driveCheck, binding.driveCheckText, PersonalSettings.DRIVE_CHECK, true);
        bind(binding.episodeHistory, binding.episodeHistoryText, PersonalSettings.EPISODE_HISTORY, true);
        bind(binding.playBackToDetail, binding.playBackToDetailText, PersonalSettings.PLAY_BACK_TO_DETAIL, true);
        bind(binding.autoCheckUpdate, binding.autoCheckUpdateText, PersonalSettings.AUTO_CHECK_UPDATE, false);
        bind(binding.homeEnterLive, binding.homeEnterLiveText, PersonalSettings.HOME_ENTER_LIVE, false);
        binding.homePush.setOnClickListener(v -> {
            Setting.putHomePush(!Setting.isHomePush());
            com.fongmi.android.tv.event.RefreshEvent.homePush();
            refreshState();
        });
        binding.recommendSource.setOnClickListener(v -> showRecommendSource());
        binding.aiConfig.setOnClickListener(v -> AiConfigDialog.show(this, config -> refreshState()));
        binding.globalHistory.setOnClickListener(v -> showGlobalHistory());
        // 播放器临时调试日志：仅当前进程有效，重启后自动关闭。
        binding.debugLog.setOnClickListener(v -> {
            boolean next = !ModDebugLog.isRuntimeOverrideOn();
            ModDebugLog.setRuntimeOverride(next);
            binding.debugLogText.setText(PersonalSettings.label(next));
        });
        // 登录态：点击整行打开学习/管理对话框（是否参与 WebDAV 同步在对话框里控制）
        binding.loginStateSync.setOnClickListener(v -> FengmiLoginStateDialog.show(this));
        binding.driveCheckAction.setOnClickListener(v -> FengmiDriveCheckDialog.show(this));
        binding.fengmiWebdav.setOnClickListener(v -> FengmiWebDavDialog.show(this));
        binding.oneKeySync.setOnClickListener(v -> OneKeySyncDialog.create().show(this));
        binding.cspWarmup.setOnClickListener(v -> CspWarmupDialog.show(this, this::refreshState));
        binding.managePage.setOnClickListener(v -> ManagePageDialog.show(this));
        binding.globalToast.setOnClickListener(v -> {
            Setting.putGlobalToast(!Setting.isGlobalToast());
            refreshState();
        });
        binding.liveForceExo.setOnClickListener(v -> {
            Setting.putLiveForceExo(!Setting.isLiveForceExo());
            refreshState();
        });
        addSubtitleAppearanceRows();

        addPlaybackRuntimeRows();
        addAppearanceRow(personalContent, "自动备份", PersonalSettings.label(Setting.isAutoBackup()), v -> {
            Setting.putAutoBackup(!Setting.isAutoBackup());
            updateAppearanceRow("自动备份", PersonalSettings.label(Setting.isAutoBackup()));
        });
        addAppearanceRow(personalContent, "家长控制", PersonalSettings.label(Setting.isChildLockEnabled()), v ->
                ChildLockSetupDialog.show(this, () -> updateAppearanceRow("家长控制", PersonalSettings.label(Setting.isChildLockEnabled()))));

        sortSettingRows(personalContent);
        refreshState();
    }


    /** Keep the page title first, then sort every setting row by its visible name length. */
    private void sortSettingRows(android.view.ViewGroup content) {
        if (content == null || content.getChildCount() < 3) return;
        java.util.List<android.view.View> rows = new java.util.ArrayList<>();
        for (int i = 1; i < content.getChildCount(); i++) rows.add(content.getChildAt(i));
        rows.sort((left, right) -> {
            String a = getSettingRowTitle(left);
            String b = getSettingRowTitle(right);
            if ("调试日志".equals(a)) return "调试日志".equals(b) ? 0 : -1;
            if ("调试日志".equals(b)) return 1;
            return compareSettingRows(a, b);
        });
        for (int i = content.getChildCount() - 1; i >= 1; i--) content.removeViewAt(i);
        for (android.view.View row : rows) content.addView(row);
    }

    /** 菜单名长度（码点数）升序；截图亮度、对比度及 WebDAV 同步保持指定相邻顺序。 */
    private static int compareSettingRows(String a, String b) {
        int byLength = Integer.compare(settingRowSortLength(a), settingRowSortLength(b));
        if (byLength != 0) return byLength;
        int rank = Integer.compare(settingRowRank(a), settingRowRank(b));
        if (rank != 0) return rank;
        return a.compareTo(b);
    }

    private static int settingRowSortLength(String title) {
        // WebDAV 同步紧跟 MPV截图对比度，不受其自身字母长度影响。
        if ("WebDAV 同步".equals(title)) return "MPV截图对比度".codePointCount(0, "MPV截图对比度".length());
        return title.codePointCount(0, title.length());
    }

    private static int settingRowRank(String title) {
        if ("MPV截图亮度值".equals(title)) return 0;
        if ("MPV截图对比度".equals(title)) return 1;
        if ("WebDAV 同步".equals(title)) return 2;
        return 3;
    }

    private String getSettingRowTitle(android.view.View row) {
        if (row instanceof android.widget.TextView) return ((android.widget.TextView) row).getText().toString().trim();
        if (row instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) row;
            for (int i = 0; i < group.getChildCount(); i++) {
                String value = getSettingRowTitle(group.getChildAt(i));
                if (!value.isEmpty()) return value;
            }
        }
        return "";
    }

    private void addSubtitleAppearanceRows() {
        android.view.ViewGroup root = (android.view.ViewGroup) binding.getRoot();
        android.view.ViewGroup content = (android.view.ViewGroup) root.getChildAt(0);
        addAppearanceRow(content, "字幕字体", Setting.getSubtitleFontLabel(), v -> showSubtitleFontDialog());
        addAppearanceRow(content, "字幕颜色", Setting.getSubtitleColorLabel(), v -> showSubtitleColorDialog());
        addAppearanceRow(content, "EXO字体放大", Setting.getKaiTiScaleLabel(), v -> cycleKaiTiScale());
    }


    private void addPlaybackRuntimeRows() {
        android.view.ViewGroup root = (android.view.ViewGroup) binding.getRoot();
        android.view.ViewGroup content = (android.view.ViewGroup) root.getChildAt(0);
        addAppearanceRow(content, "退出清理缓存", exitClearCacheLabel(), v -> cycleExitClearCache());
        addAppearanceRow(content, "搜索线程", String.valueOf(Setting.getSearchThread()), v -> cycleSearchThread());
        addAppearanceRow(content, "显示当前视频大小", PersonalSettings.label(Setting.isShowVideoSize()), v ->
                Setting.putShowVideoSize(!Setting.isShowVideoSize()));
        addAppearanceRow(content, "MPV截图", PersonalSettings.label(Setting.isMpvScreenshotEnabled()), v ->
                Setting.putMpvScreenshotEnabled(!Setting.isMpvScreenshotEnabled()));
    }

    private String exitClearCacheLabel() {
        int gb = Setting.getExitClearCacheGb();
        return gb <= 0 ? "关闭" : gb + "G";
    }

    private void cycleExitClearCache() {
        int[] options = {0, 6, 8, 10};
        int current = Setting.getExitClearCacheGb();
        int index = 0;
        for (int i = 0; i < options.length; i++) if (options[i] == current) index = i;
        Setting.putExitClearCacheGb(options[(index + 1) % options.length]);
    }

    private void cycleSearchThread() {
        int[] options = {8, 16, 20, 32, 48, 64};
        int current = Setting.getSearchThread();
        int index = 0;
        for (int i = 0; i < options.length; i++) if (options[i] == current) index = i;
        int next = options[(index + 1) % options.length];
        Setting.putSearchThread(next);
        com.fongmi.android.tv.utils.Task.newSearchExecutor(next);
    }

    private void addAppearanceRow(android.view.ViewGroup parent, String title, String value,
                                  android.view.View.OnClickListener listener) {
        android.widget.LinearLayout row = new android.widget.LinearLayout(this);
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(8, 16, 8, 16);
        android.graphics.drawable.Drawable rowBackground = binding.homePush.getBackground();
        if (rowBackground != null && rowBackground.getConstantState() != null) {
            row.setBackground(rowBackground.getConstantState().newDrawable().mutate());
        } else if (rowBackground != null) {
            row.setBackground(rowBackground.mutate().getConstantState() == null ? rowBackground : rowBackground.getConstantState().newDrawable().mutate());
        }
        android.widget.TextView name = new android.widget.TextView(this);
        name.setText(title);
        name.setTextColor(android.graphics.Color.WHITE);
        name.setTextSize(16);
        name.setLayoutParams(new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        android.widget.TextView selected = new android.widget.TextView(this);
        selected.setText(value);
        selected.setTextColor(android.graphics.Color.WHITE);
        selected.setTextSize(16);
        selected.setTag(title);
        row.addView(name);
        row.addView(selected);
        android.widget.LinearLayout.LayoutParams params =
                new android.widget.LinearLayout.LayoutParams(-1, -2);
        params.topMargin = 16;
        row.setLayoutParams(params);
        row.setFocusable(true);
        row.setTag(title);
        row.setOnClickListener(v -> {
            listener.onClick(v);
            selected.setText(getAppearanceValue(title));
        });
        parent.addView(row);
    }

    private void updateAppearanceRow(String title, String value) {
        try {
            android.view.ViewGroup root = (android.view.ViewGroup) binding.getRoot().getChildAt(0);
            for (int i = 0; i < root.getChildCount(); i++) {
                android.view.View child = root.getChildAt(i);
                if (title.equals(child.getTag()) && child instanceof android.view.ViewGroup) {
                    android.view.ViewGroup row = (android.view.ViewGroup) child;
                    android.view.View valueView = row.getChildAt(1);
                    if (valueView instanceof android.widget.TextView) {
                        ((android.widget.TextView) valueView).setText(value);
                    }
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private String getAppearanceValue(String title) {
        switch (title) {
            case "字幕字体": return Setting.getSubtitleFontLabel();
            case "字幕颜色": return Setting.getSubtitleColorLabel();
            case "EXO字体放大": return Setting.getKaiTiScaleLabel();
            case "退出清理缓存": return exitClearCacheLabel();
            case "搜索线程": return String.valueOf(Setting.getSearchThread());
            case "显示当前视频大小": return PersonalSettings.label(Setting.isShowVideoSize());
            case "MPV截图": return PersonalSettings.label(Setting.isMpvScreenshotEnabled());
            case "调试日志": return PersonalSettings.label(Setting.isDebugLog());
            case "自动备份": return PersonalSettings.label(Setting.isAutoBackup());
            case "家长控制": return PersonalSettings.label(Setting.isChildLockEnabled());
            default: return "";
        }
    }

    private void cycleKaiTiScale() {
        int count = Math.max(1, Setting.getKaiTiScaleCount());
        int next = (Setting.getKaiTiScaleIndex() + 1) % count;
        Setting.putKaiTiScaleIndex(next);
        updateAppearanceRow("EXO字体放大", Setting.getKaiTiScaleLabel());
    }

    private void showSubtitleFontDialog() {
        int next = (Setting.getSubtitleFontIndex() + 1) % 5;
        Setting.putSubtitleFontIndex(next);
        SubtitleSetting.putFont(AndroidFontConfig.getSelectedFont());
        RefreshEvent.subtitleStyle();
        updateAppearanceRow("字幕字体", Setting.getSubtitleFontLabel());
    }

    private void showSubtitleColorDialog() {
        int next = (Setting.getSubtitleColorIndex() + 1) % 7;
        Setting.putSubtitleColorIndex(next);
        SubtitleSetting.putStyleMode(SubtitleSetting.STYLE_CUSTOM);
        SubtitleSetting.putTextColor(Setting.getSubtitleColorArgb());
        RefreshEvent.subtitleStyle();
        updateAppearanceRow("字幕颜色", Setting.getSubtitleColorLabel());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshState();
    }

    private void refreshState() {
        if (binding == null) return;
        binding.debugLogText.setText(PersonalSettings.label(ModDebugLog.isRuntimeOverrideOn()));
        binding.globalHistoryText.setText(getGlobalHistoryText());
        binding.recommendSourceText.setText(getRecommendSourceText());
        binding.aiConfigText.setText(Setting.isAiRecommendReady() ? "已配置" : "未配置");
        boolean on = Prefers.getBoolean(PersonalSettings.LOGIN_STATE_SYNC, true);
        int learned = 0;
        try {
            learned = LoginStateSync.learnedCount();
        } catch (Throwable ignored) {
        }
        binding.loginStateSyncText.setText(on ? ("已选 " + learned + " 条") : "已关闭");
        binding.cspWarmupText.setText(getCspWarmupText());
        binding.homePushText.setText(PersonalSettings.label(Setting.isHomePush()));
        binding.globalToastText.setText(PersonalSettings.label(Setting.isGlobalToast()));
        binding.liveForceExoText.setText(PersonalSettings.label(Setting.isLiveForceExo()));
        updateAppearanceRow("调试日志", PersonalSettings.label(Setting.isDebugLog()));
        updateAppearanceRow("退出清理缓存", exitClearCacheLabel());
        updateAppearanceRow("搜索线程", String.valueOf(Setting.getSearchThread()));
        updateAppearanceRow("显示当前视频大小", PersonalSettings.label(Setting.isShowVideoSize()));
        updateAppearanceRow("MPV截图", PersonalSettings.label(Setting.isMpvScreenshotEnabled()));
        updateAppearanceRow("自动备份", PersonalSettings.label(Setting.isAutoBackup()));
        updateAppearanceRow("家长控制", PersonalSettings.label(Setting.isChildLockEnabled()));
        updateAppearanceRow("字幕字体", Setting.getSubtitleFontLabel());
        updateAppearanceRow("字幕颜色", Setting.getSubtitleColorLabel());
        updateAppearanceRow("EXO字体放大", Setting.getKaiTiScaleLabel());
    }

    private void showRecommendSource() {
        int next = (Setting.getRecommendSource() + 1) % 4;
        Setting.putRecommendSource(next);
        refreshState();
    }

    private String getRecommendSourceText() {
        switch (Setting.getRecommendSource()) {
            case Setting.RECOMMEND_AI: return "AI";
            case Setting.RECOMMEND_DOUBAN: return "豆瓣";
            case Setting.RECOMMEND_AUTO: return "自动";
            default: return "关闭";
        }
    }

    private void showGlobalHistory() {
        int next = (Setting.getGlobalHistoryMode() + 1) % 3;
        Setting.putGlobalHistoryMode(next);
        refreshState();
    }

    private String getGlobalHistoryText() {
        switch (Setting.getGlobalHistoryMode()) {
            case Setting.GLOBAL_HISTORY_AUTO: return "自动切换配置";
            case Setting.GLOBAL_HISTORY_SEARCH: return "始终搜索";
            default: return "关闭";
        }
    }

    private String getCspWarmupText() {
        int mode = Setting.getCspWarmupMode();
        if (mode == Setting.CSP_WARMUP_CUSTOM) return getString(R.string.setting_csp_warmup_custom_count, Setting.getCspWarmupSites().size());
        return getString(mode == Setting.CSP_WARMUP_DEFAULT ? R.string.setting_csp_warmup_default : R.string.setting_disable);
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
