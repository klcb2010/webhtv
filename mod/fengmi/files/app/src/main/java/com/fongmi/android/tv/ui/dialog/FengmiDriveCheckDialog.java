package com.fongmi.android.tv.ui.dialog;

import android.app.Activity;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.bean.drive.DriveCheckItem;
import com.fongmi.android.tv.bean.drive.DriveCheckResult;
import com.fongmi.android.tv.service.DriveCheckService;
import com.github.catvod.utils.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * fengmi: 网盘链接检测小工具（对应鱼壳的网盘链接检测能力）。
 * 粘贴分享链接（一行一个）→ 调 DriveCheckService 检测可用性。
 * 支持：夸克 / UC / 百度 / 阿里 / 天翼 / 123 / 迅雷 / 115 / 移动云盘。
 */
public final class FengmiDriveCheckDialog {

    private FengmiDriveCheckDialog() {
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

        final EditText input = new EditText(activity);
        input.setHint("粘贴分享链接，一行一个");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(3);
        input.setMaxLines(6);
        input.setTextSize(13);
        root.addView(input, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final TextView result = new TextView(activity);
        result.setTextSize(12);
        result.setTextColor(FengmiDialogColors.primary(activity));
        result.setText("支持：夸克 / UC / 百度 / 阿里 / 天翼 / 123 / 迅雷 / 115 / 移动云盘");
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(result);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 220));
        slp.topMargin = dp(activity, 8);
        root.addView(scroll, slp);

        final AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle("网盘链接检测")
                .setView(root)
                .setPositiveButton("检测", null)
                .setNegativeButton("关闭", null)
                .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            final List<String> links = lines(input.getText() == null ? "" : input.getText().toString());
            if (links.isEmpty()) {
                result.setText("请先粘贴分享链接");
                return;
            }
            result.setText("检测中…");
            Task.execute(() -> {
                List<DriveCheckItem> items = new ArrayList<>();
                List<String> unknown = new ArrayList<>();
                for (String link : links) {
                    String type = guessType(link);
                    if (type.isEmpty()) {
                        unknown.add(link);
                        continue;
                    }
                    JsonObject object = new JsonObject();
                    object.addProperty("type", type);
                    object.addProperty("url", link);
                    DriveCheckItem item = App.gson().fromJson(object.toString(), DriveCheckItem.class);
                    if (item != null) items.add(item);
                }
                StringBuilder sb = new StringBuilder();
                if (!items.isEmpty()) {
                    try {
                        for (DriveCheckResult r : DriveCheckService.get().check(items).getResults()) {
                            sb.append(stateText(r.getState())).append(" [").append(r.getDiskType()).append("] ")
                                    .append(r.getSummary() == null ? "" : r.getSummary()).append('\n')
                                    .append(r.getUrl()).append("\n\n");
                        }
                    } catch (Throwable e) {
                        sb.append("检测失败：").append(e).append('\n');
                    }
                }
                for (String link : unknown) sb.append("不支持的链接：").append(link).append('\n');
                final String text = sb.toString().trim();
                App.post(() -> {
                    if (activity.isFinishing()) return;
                    result.setText(text.isEmpty() ? "无结果" : text);
                });
            });
        });
    }

    private static List<String> lines(String text) {
        List<String> list = new ArrayList<>();
        for (String line : text.split("\\r?\\n")) {
            String value = line.trim();
            if (!value.isEmpty()) list.add(value);
        }
        return list;
    }

    private static String stateText(String state) {
        if (DriveCheckService.STATE_OK.equals(state)) return "可用";
        if (DriveCheckService.STATE_BAD.equals(state)) return "失效";
        if (DriveCheckService.STATE_LOCKED.equals(state)) return "需提取码";
        if (DriveCheckService.STATE_UNSUPPORTED.equals(state)) return "不支持";
        return "未知";
    }

    public static String guessType(String url) {
        String u = url == null ? "" : url.toLowerCase(Locale.ROOT);
        if (u.contains("pan.quark.cn")) return "quark";
        if (u.contains("drive.uc.cn") || u.contains("fast.uc.cn")) return "uc";
        if (u.contains("pan.baidu.com") || u.contains("yun.baidu.com") || u.contains("eyun.baidu.com")) return "baidu";
        if (u.contains("alipan.com") || u.contains("aliyundrive.com")) return "aliyun";
        if (u.contains("cloud.189.cn")) return "tianyi";
        if (u.contains("123pan.com") || u.contains("123pan.cn") || u.contains("123684.com")
                || u.contains("123865.com") || u.contains("123912.com")) return "123";
        if (u.contains("pan.xunlei.com")) return "xunlei";
        if (u.contains("115.com") || u.contains("115cdn.com")) return "115";
        if (u.contains("yun.139.com") || u.contains("caiyun.139.com")) return "mobile";
        return "";
    }
}
