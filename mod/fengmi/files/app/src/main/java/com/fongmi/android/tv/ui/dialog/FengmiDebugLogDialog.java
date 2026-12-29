package com.fongmi.android.tv.ui.dialog;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.server.Server;
import com.fongmi.android.tv.utils.FengmiLogcat;
import com.fongmi.android.tv.utils.Notify;
import com.github.catvod.utils.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * fengmi: 调试日志查看（对应鱼壳 DebugLogDialog）。
 * 显示本机/局域网访问地址 + 最近日志内容；支持复制地址、刷新、关闭。
 */
public final class FengmiDebugLogDialog {

    private static final int LINES = 400;

    private FengmiDebugLogDialog() {
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    public static void show(final Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        try {
            Server.get().start();
        } catch (Throwable ignored) {
        }
        final String local = Server.get().getAddress("/debug/logs");
        final String lan = Server.get().getAddress(false) + "/debug/logs";

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 20);
        root.setPadding(pad, dp(activity, 8), pad, 0);

        TextView info = new TextView(activity);
        info.setText("本机查看：" + local + "\n局域网查看：" + lan + "\n（同一 WiFi 下用浏览器打开局域网地址）");
        info.setTextSize(12);
        info.setTextColor(0xFF5F6368);
        root.addView(info, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final TextView log = new TextView(activity);
        log.setTextSize(11);
        log.setTextColor(0xFF202124);
        log.setText("加载日志中…");
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(log);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 320));
        slp.topMargin = dp(activity, 8);
        root.addView(scroll, slp);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle("调试日志")
                .setView(root)
                .setPositiveButton("刷新", null)
                .setNeutralButton("复制地址", null)
                .setNegativeButton("关闭", null)
                .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> load(activity, log));
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("debug_logs", lan));
            Notify.show("已复制局域网地址");
        });
        load(activity, log);
    }

    private static void load(final Activity activity, final TextView log) {
        log.setText("加载日志中…");
        Task.execute(() -> {
            final String text = FengmiLogcat.recent(LINES);
            App.post(() -> {
                if (activity.isFinishing()) return;
                log.setText(text == null || text.isEmpty() ? "暂无日志" : text);
            });
        });
    }
}
