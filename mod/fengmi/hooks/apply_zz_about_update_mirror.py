#!/usr/bin/env python3
"""Use the release manifest for update checks and restore the fish-style About dialog entry."""
from pathlib import Path
import re, sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
PKG = ROOT / "app/src/main/java/com/fongmi/android/tv"
ABOUT = PKG / "ui/dialog/FengmiAboutDialog.java"

def patch(path, fn, label):
    if not path.is_file():
        raise SystemExit(f"[fengmi-about] missing {path}")
    old = path.read_text(encoding="utf-8")
    new = fn(old)
    if old != new:
        path.write_text(new, encoding="utf-8")
        print(f"[fengmi-about] patched {label}")
    else:
        print(f"[fengmi-about] already patched {label}")

def remove_mirror_row(s):
    # The mirror selector belongs in About, not as an ordinary Settings row.
    s = re.sub(r'\s*<androidx\.appcompat\.widget\.LinearLayoutCompat\s+android:id="@\+id/updateMirror"(?:(?!</androidx\.appcompat\.widget\.LinearLayoutCompat>).)*?</androidx\.appcompat\.widget\.LinearLayoutCompat>\s*', '\n', s, flags=re.S)
    return s

def clean_settings_java(s):
    s = re.sub(r'^import com\.fongmi\.android\.tv\.ui\.dialog\.FengmiUpdateMirrorDialog;\n', '', s, flags=re.M)
    s = re.sub(r'^import com\.fongmi\.android\.tv\.utils\.FengmiUpdateMirror;\n', '', s, flags=re.M)
    s = re.sub(r'^\s*mBinding\.updateMirror\.setOnClickListener\([^\n]*\);\s*\n', '', s, flags=re.M)
    s = re.sub(r'^\s*mBinding\.updateMirrorText\.setText\(FengmiUpdateMirror\.label\(\)\);\s*\n', '', s, flags=re.M)
    return s

def about_action(s, flavor):
    imp = "import com.fongmi.android.tv.ui.dialog.AboutDialog;\n"
    if imp not in s:
        anchor = "import com.fongmi.android.tv.ui.dialog."
        pos = s.find(anchor)
        if pos < 0:
            raise SystemExit(f"[fengmi-about] dialog import anchor missing: {flavor}")
        s = s[:pos] + imp + s[pos:]
    old = "private void onVersion(View view) {\n        Updater.get().start(" + ("requireActivity()" if flavor == "mobile" else "this") + ", true);\n    }"
    activity = "requireActivity()" if flavor == "mobile" else "this"
    new = "private void onVersion(View view) {\n        AboutDialog.show(" + activity + ", () -> Updater.get().start(" + activity + ", true));\n    }"
    if old in s:
        return s.replace(old, new, 1)
    if new in s:
        return s
    raise SystemExit(f"[fengmi-about] onVersion anchor missing: {flavor}")

def github_api(s):
    return s.replace('return FengmiUpdateMirror.rewrite("https://api.github.com/repos/" + REPO + "/releases?per_page=100");',
                     'return "https://api.github.com/repos/" + REPO + "/releases?per_page=100";')

ABOUT_SOURCE = r'''package com.fongmi.android.tv.ui.dialog;

import android.os.Build;
import android.app.Dialog;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentActivity;
import com.fongmi.android.tv.Updater;
import com.fongmi.android.tv.utils.FengmiUpdateMirror;
import com.fongmi.android.tv.utils.ResUtil;

public final class FengmiAboutDialog {
    private FengmiAboutDialog() {}

    private static TextView text(FragmentActivity activity, String value, float size) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(0xFF333333);
        return view;
    }

    public static void show(@NonNull FragmentActivity activity) {
        int pad = ResUtil.dp2px(22);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(com.fongmi.android.tv.R.drawable.shape_shell_proxy_dialog);
        root.setPadding(pad, pad, pad, ResUtil.dp2px(16));

        LinearLayout heading = new LinearLayout(activity);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(heading, new LinearLayout.LayoutParams(-1, -2));

        TextView title = text(activity, "关于 WebHomeTV", 20);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView free = text(activity, "完全免费", 12);
        free.setTextColor(0xFF388E3C);
        free.setPadding(ResUtil.dp2px(9), ResUtil.dp2px(4), ResUtil.dp2px(9), ResUtil.dp2px(4));
        android.graphics.drawable.GradientDrawable freeBg = new android.graphics.drawable.GradientDrawable();
        freeBg.setColor(0xFFE8F5E9);
        freeBg.setCornerRadius(ResUtil.dp2px(12));
        free.setBackground(freeBg);
        heading.addView(free, new LinearLayout.LayoutParams(-2, -2));

        String abi = Build.SUPPORTED_ABIS.length == 0 ? "unknown" : Build.SUPPORTED_ABIS[0];
        TextView version = text(activity, "版本 " + com.fongmi.android.tv.BuildConfig.VERSION_NAME
                + " · " + com.fongmi.android.tv.BuildConfig.FLAVOR + "/" + abi, 13);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, -2);
        vp.topMargin = ResUtil.dp2px(10);
        root.addView(version, vp);

        ViewDivider divider = new ViewDivider(activity);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, ResUtil.dp2px(1));
        dp.topMargin = ResUtil.dp2px(14);
        dp.bottomMargin = ResUtil.dp2px(14);
        root.addView(divider, dp);

        TextView disclaimer = text(activity,
                "本项目为技术学习研究项目，完全免费，不提供任何付费服务。\n\n"
                + "本项目不提供影视内容、直播源、接口源、资源存储或内容分发，仅供技术学习研究及个人测试使用。"
                + "请在下载安装后 24 小时内自行卸载。使用本软件产生的行为及后果由使用者自行承担。\n\n"
                + "本项目不内置、不售卖、不传播任何影视资源；对于用户自行添加的接口、站源、插件、脚本、链接、"
                + "网盘资源或第三方服务，本项目及维护者不承担相关责任。",
                13);
        disclaimer.setLineSpacing(ResUtil.dp2px(4), 1f);
        root.addView(disclaimer, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout actions = new LinearLayout(activity);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, -2);
        ap.topMargin = ResUtil.dp2px(18);
        root.addView(actions, ap);

        Button check = new Button(activity);
        check.setText("查更新");
        actions.addView(check, new LinearLayout.LayoutParams(0, ResUtil.dp2px(44), 1f));

        Button acknowledge = new Button(activity);
        acknowledge.setText("已悉知");
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ResUtil.dp2px(44), 1f);
        cp.leftMargin = ResUtil.dp2px(8);
        actions.addView(acknowledge, cp);

        ImageButton gear = new ImageButton(activity);
        gear.setImageResource(com.fongmi.android.tv.R.drawable.ic_remote_settings);
        gear.setContentDescription("更新设置");
        gear.setBackgroundResource(android.R.drawable.btn_default);
        gear.setColorFilter(0xFF555555);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(ResUtil.dp2px(44), ResUtil.dp2px(44));
        gp.leftMargin = ResUtil.dp2px(8);
        actions.addView(gear, gp);

        TextView mirrorSummary = text(activity, FengmiUpdateMirror.label(), 13);
        Dialog dialog = LightDialog.create(activity, null, root, 0.62f, 0.92f, 640);
        check.setOnClickListener(v -> {
            dialog.dismiss();
            Updater.get().start(activity, true);
        });
        acknowledge.setOnClickListener(v -> dialog.dismiss());
        gear.setOnClickListener(v -> FengmiUpdateMirrorDialog.show(activity, mirrorSummary));
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
    }

    private static final class ViewDivider extends android.view.View {
        ViewDivider(FragmentActivity activity) {
            super(activity);
            setBackgroundColor(0xFFE0E0E0);
        }
    }
}
'''

def main():
    # Update metadata is a small Release asset, so the configured download mirrors can serve it.
    patch(PKG / "utils/Github.java", github_api, "release manifest metadata")
    patch(ROOT / "app/src/mobile/res/layout/fragment_setting.xml", remove_mirror_row, "remove misplaced mobile mirror row")
    patch(ROOT / "app/src/leanback/res/layout/activity_setting.xml", remove_mirror_row, "remove misplaced TV mirror row")
    patch(ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/fragment/SettingFragment.java",
          lambda s: about_action(clean_settings_java(s), "mobile"), "mobile About entry")
    patch(ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/activity/SettingActivity.java",
          lambda s: about_action(clean_settings_java(s), "leanback"), "TV About entry")
    ABOUT.parent.mkdir(parents=True, exist_ok=True)
    ABOUT.write_text(ABOUT_SOURCE, encoding="utf-8")
    print("[fengmi-about] About dialog installed; mirror selection is opened from its gear button")

if __name__ == "__main__":
    main()
