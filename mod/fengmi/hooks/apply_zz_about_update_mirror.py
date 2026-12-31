#!/usr/bin/env python3
"""Correct update mirror scope and restore the fish-style About dialog entry."""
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
    imp = "import com.fongmi.android.tv.ui.dialog.FengmiAboutDialog;\n"
    if imp not in s:
        anchor = "import com.fongmi.android.tv.ui.dialog."
        pos = s.find(anchor)
        if pos < 0:
            raise SystemExit(f"[fengmi-about] dialog import anchor missing: {flavor}")
        s = s[:pos] + imp + s[pos:]
    old = "private void onVersion(View view) {\n        Updater.get().start(" + ("requireActivity()" if flavor == "mobile" else "this") + ", true);\n    }"
    activity = "requireActivity()" if flavor == "mobile" else "this"
    new = "private void onVersion(View view) {\n        FengmiAboutDialog.show(" + activity + ");\n    }"
    if old in s:
        return s.replace(old, new, 1)
    if new in s:
        return s
    raise SystemExit(f"[fengmi-about] onVersion anchor missing: {flavor}")

def github_api(s):
    return s.replace('return FengmiUpdateMirror.rewrite("https://api.github.com/repos/" + REPO + "/releases?per_page=100");',
                     'return "https://api.github.com/repos/" + REPO + "/releases?per_page=100";')

ABOUT_SOURCE = r'''package com.fongmi.android.tv.ui.dialog;

import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentActivity;
import com.fongmi.android.tv.Updater;
import com.fongmi.android.tv.utils.FengmiUpdateMirror;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public final class FengmiAboutDialog {
    private FengmiAboutDialog() {}

    public static void show(@NonNull FragmentActivity activity) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = ResUtil.dp2px(22);
        root.setPadding(pad, pad, pad, ResUtil.dp2px(16));

        TextView title = new TextView(activity);
        title.setText("关于蜂蜜测试");
        title.setTextSize(20);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView version = new TextView(activity);
        version.setText("版本 " + com.fongmi.android.tv.BuildConfig.VERSION_NAME);
        version.setTextSize(13);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, -2);
        vp.topMargin = ResUtil.dp2px(6);
        root.addView(version, vp);

        TextView note = new TextView(activity);
        note.setText("鱼壳为骨，蜂蜜 5.8.9 为基础。此版本由 klcb2010/webhtv 的 fengmi 分支维护。");
        note.setTextSize(14);
        note.setLineSpacing(ResUtil.dp2px(4), 1f);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.topMargin = ResUtil.dp2px(18);
        root.addView(note, np);

        LinearLayout actions = new LinearLayout(activity);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, -2);
        ap.topMargin = ResUtil.dp2px(20);
        root.addView(actions, ap);

        Button check = new Button(activity);
        check.setText("查找更新");
        actions.addView(check, new LinearLayout.LayoutParams(0, ResUtil.dp2px(44), 1f));

        Button acknowledge = new Button(activity);
        acknowledge.setText("我已悉知");
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ResUtil.dp2px(44), 1f);
        cp.leftMargin = ResUtil.dp2px(8);
        actions.addView(acknowledge, cp);

        ImageButton gear = new ImageButton(activity);
        gear.setImageResource(com.fongmi.android.tv.R.drawable.ic_remote_settings);
        gear.setContentDescription("更新镜像设置");
        gear.setBackgroundResource(android.R.drawable.btn_default);\n        gear.setColorFilter(android.graphics.Color.WHITE);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(ResUtil.dp2px(44), ResUtil.dp2px(44));
        gp.leftMargin = ResUtil.dp2px(8);
        actions.addView(gear, gp);

        TextView mirrorSummary = new TextView(activity);
        mirrorSummary.setText(FengmiUpdateMirror.label());

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setView(root).create();
        check.setOnClickListener(v -> {
            dialog.dismiss();
            Updater.get().start(activity, true);
        });
        acknowledge.setOnClickListener(v -> dialog.dismiss());
        gear.setOnClickListener(v -> FengmiUpdateMirrorDialog.show(activity, mirrorSummary));
        dialog.show();
    }
}
'''

def main():
    # API metadata must always use GitHub directly; only APK asset URLs use a mirror.
    patch(PKG / "utils/Github.java", github_api, "direct GitHub release metadata")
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
