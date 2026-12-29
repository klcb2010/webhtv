package com.fongmi.android.tv.ui.dialog;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.server.Server;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;
import com.github.catvod.crawler.DebugLogStore;
import com.github.catvod.crawler.SpiderDebug;
import com.github.catvod.crawler.diagnostics.DiagnosticCategories;

/**
 * fengmi: fish 调试日志弹窗（6 个类别开关 + 标记此刻故障 + 深度统计 60 秒 + 停止深度统计 + 复制地址/取消/打开浏览器）。
 */
public final class DebugLogDialog {

    private static final String TITLE = "调试日志";
    private static final String MESSAGE = "调试日志服务已启动。\n\n局域网地址：\n%1$s\n\n本机地址：\n%2$s\n\n电视端没有浏览器也没关系，请在同一局域网的电脑或手机浏览器中打开局域网地址。";
    private static final String CAPTURE_NOTE = "标准日志按容量轮转；深度统计只保留数值，不保存画面或声音。";
    private static final String OPEN_BROWSER = "打开浏览器";
    private static final String COPY_URL = "复制地址";
    private static final String NEGATIVE = "取消";
    private static final String NO_BROWSER = "未找到可打开网页的应用，请使用局域网地址访问";
    private static final String URL_COPIED = "调试日志地址已复制";

    private DebugLogDialog() {
    }

    public static void show(Fragment fragment) {
        show(fragment.requireActivity());
    }

    public static void show(FragmentActivity activity) {
        Server.get().start();
        String localUrl = Server.get().getAddress("/debug/logs");
        String lanUrl = Server.get().getAddress(false) + "/debug/logs";
        SpiderDebug.log("debug", "logs service ready url=%s lan=%s", localUrl, lanUrl);
        String message = String.format(MESSAGE, lanUrl, localUrl);

        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = ResUtil.dp2px(activity, 20);
        panel.setPadding(pad, ResUtil.dp2px(activity, 8), pad, ResUtil.dp2px(activity, 8));

        android.widget.TextView content = new android.widget.TextView(activity);
        content.setText(message);
        content.setTextColor(FengmiDialogColors.secondary(activity));
        content.setTextSize(14);
        content.setLineSpacing(ResUtil.dp2px(activity, 2), 1f);
        panel.addView(content);

        for (DiagnosticCategories.Category category : DiagnosticCategories.Category.values()) {
            SwitchCompat toggle = new SwitchCompat(activity);
            toggle.setText(category.title);
            toggle.setTextColor(Color.parseColor("#202124"));
            toggle.setPadding(0, ResUtil.dp2px(activity, 8), 0, ResUtil.dp2px(activity, 8));
            toggle.setFocusable(true);
            toggle.setChecked(DiagnosticCategories.accepts(DebugLogStore.categories(), category));
            toggle.setOnCheckedChangeListener((button, checked) -> DebugLogStore.setCategory(category, checked));
            panel.addView(toggle);
        }

        android.widget.TextView captureNote = new android.widget.TextView(activity);
        captureNote.setText(CAPTURE_NOTE);
        captureNote.setTextSize(14);
        captureNote.setTextColor(Color.parseColor("#5F6368"));
        captureNote.setPadding(0, ResUtil.dp2px(activity, 8), 0, 0);
        panel.addView(captureNote);

        Button mark = new Button(activity);
        mark.setText("标记此刻故障");
        mark.setFocusable(true);
        panel.addView(mark);
        mark.setOnClickListener(v -> new AlertDialog.Builder(activity).setTitle("选择当前现象")
                .setItems(com.fongmi.android.tv.player.DiagnosticControls.SYMPTOMS, (d, which) -> {
                    try {
                        com.fongmi.android.tv.player.DiagnosticControls.mark(com.fongmi.android.tv.player.DiagnosticControls.SYMPTOMS[which]);
                        Notify.show("已标记，继续记录后 15 秒");
                    } catch (RuntimeException error) {
                        Notify.show(error.getMessage());
                    }
                }).show());

        Button depth = new Button(activity);
        depth.setText("深度统计 60 秒");
        depth.setFocusable(true);
        panel.addView(depth);
        depth.setOnClickListener(v -> new AlertDialog.Builder(activity).setTitle("限时深度统计")
                .setMessage("对当前播放做少量低分辨率画面和 PCM 数值统计，不保存图像或声音。到期、切换播放或关闭诊断自动停止。")
                .setNegativeButton("取消", null)
                .setPositiveButton("开启 60 秒", (d, which) -> {
                    try {
                        com.fongmi.android.tv.player.DiagnosticControls.startDepth(60);
                        Notify.show("限时统计已开启");
                    } catch (RuntimeException error) {
                        Notify.show(error.getMessage());
                    }
                }).show());

        Button stop = new Button(activity);
        stop.setText("停止深度统计");
        stop.setFocusable(true);
        panel.addView(stop);
        stop.setOnClickListener(v -> {
            com.github.catvod.crawler.diagnostics.DiagnosticCapture.stop("user-stopped");
            Notify.show("深度统计已停止");
        });

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(panel, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(TITLE)
                .setView(scroll)
                .setPositiveButton(OPEN_BROWSER, (d, which) -> open(activity, localUrl))
                .setNegativeButton(NEGATIVE, null)
                .setNeutralButton(COPY_URL, (d, which) -> copy(activity, lanUrl))
                .create();
        dialog.show();
    }

    private static void open(FragmentActivity activity, String url) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Notify.show(NO_BROWSER);
        }
    }

    private static void copy(FragmentActivity activity, String url) {
        ClipboardManager manager = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager == null) return;
        manager.setPrimaryClip(ClipData.newPlainText(TITLE, url));
        Notify.show(URL_COPIED);
    }
}
