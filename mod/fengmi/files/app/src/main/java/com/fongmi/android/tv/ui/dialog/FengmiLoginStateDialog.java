package com.fongmi.android.tv.ui.dialog;

import android.app.Activity;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.utils.LoginStateSync;
import com.fongmi.android.tv.utils.Notify;
import com.github.catvod.utils.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/**
 * fengmi: 登录态学习/管理对话框（对应鱼壳 LoginStateLearnDialog + LoginStatePathDialog 的核心流程）。
 * 1) 点「开始学习」记录当前文件快照；
 * 2) 去各网盘 App 登录/刷新登录态；
 * 3) 回来点「完成学习」，自动识别新增/变化的登录态文件并保存。
 */
public final class FengmiLoginStateDialog {

    private static final int MAX_SHOW = 30;

    private FengmiLoginStateDialog() {
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    public static void show(final Activity activity) {
        if (activity == null || activity.isFinishing()) return;

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 20);
        root.setPadding(pad, dp(activity, 8), pad, 0);

        final CheckBox sync = new CheckBox(activity);
        sync.setText("参与 WebDAV 同步");
        sync.setChecked(Setting.isLoginStateSync());
        sync.setOnCheckedChangeListener((button, checked) -> Setting.putLoginStateSync(checked));
        root.addView(sync, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final TextView info = new TextView(activity);
        info.setTextSize(12);
        info.setTextColor(0xFF5F6368);
        root.addView(info, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final TextView list = new TextView(activity);
        list.setTextSize(11);
        list.setTextColor(FengmiDialogColors.primary(activity));
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(list);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 260));
        slp.topMargin = dp(activity, 8);
        root.addView(scroll, slp);

        final AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle("登录态同步")
                .setView(root)
                .setPositiveButton("完成学习", null)
                .setNeutralButton("开始学习", null)
                .setNegativeButton("关闭", null)
                .create();
        dialog.show();

        final Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> {
            List<String> learned = LoginStateSync.learnedPaths();
            List<String> pending = LoginStateSync.pendingPaths();
            info.setText("已选 " + learned.size() + " 条，待确认 " + pending.size() + " 条"
                    + (LoginStateSync.hasLearningSnapshot() ? "（已有快照，等待完成学习）" : "")
                    + "\n用法：点「开始学习」记录快照 → 去网盘登录 → 回来点「完成学习」。");
            StringBuilder lb = new StringBuilder();
            int i = 0;
            for (String path : learned) {
                if (i++ >= MAX_SHOW) break;
                lb.append(LoginStateSync.displayPath(path)).append('\n');
            }
            if (learned.size() > MAX_SHOW) lb.append("… 共 ").append(learned.size()).append(" 条");
            if (lb.length() == 0) lb.append("暂无已选登录态文件");
            list.setText(lb.toString());
        };
        refresh[0].run();

        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> Task.execute(() -> {
            LoginStateSync.beginLearning();
            App.post(() -> {
                refresh[0].run();
                Notify.show("已记录快照，请登录网盘后再点「完成学习」");
            });
        }));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> Task.execute(() -> {
            LoginStateSync.LearnResult result = LoginStateSync.finishLearning();
            if (result != null && result.isLearned()) LoginStateSync.confirmPending();
            App.post(() -> {
                refresh[0].run();
                Notify.show("已识别并保存 " + LoginStateSync.learnedCount() + " 条登录态文件");
            });
        }));
    }
}
