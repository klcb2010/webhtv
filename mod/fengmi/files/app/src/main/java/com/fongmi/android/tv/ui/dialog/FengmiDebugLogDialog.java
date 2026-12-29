package com.fongmi.android.tv.ui.dialog;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.fongmi.android.tv.server.Server;
import com.fongmi.android.tv.utils.Notify;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * fengmi: 调试日志弹窗（对应鱼壳 DebugLogDialog）。
 * 显示服务器地址（局域网 / 本机），可复制地址或打开浏览器查看日志页。
 */
public final class FengmiDebugLogDialog {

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

        TextView content = new TextView(activity);
        content.setTextSize(14);
        content.setTextColor(0xFF5F6368);
        content.setLineSpacing(dp(activity, 2), 1f);
        content.setText("调试日志服务已启动。\n"
                + "局域网地址：\n" + lan + "\n"
                + "本机地址：\n" + local + "\n"
                + "电视端没有浏览器也没关系，请在同一局域网的电脑或手机浏览器中打开局域网地址。");
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(content);
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 20);
        panel.setPadding(pad, dp(activity, 8), pad, 0);
        panel.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle("调试日志")
                .setView(panel)
                .setPositiveButton("打开浏览器", null)
                .setNeutralButton("复制地址", null)
                .setNegativeButton("取消", null)
                .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(local));
            try {
                activity.startActivity(intent);
            } catch (Throwable e) {
                Notify.show("没有可用的浏览器，请在电脑或手机浏览器打开：" + lan);
            }
        });
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("debug_logs", lan));
            Notify.show("已复制局域网地址");
        });
    }
}
