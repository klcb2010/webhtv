package com.fongmi.android.tv.ui.dialog;

import android.app.Activity;
import android.widget.TextView;
import androidx.annotation.NonNull;
import com.fongmi.android.tv.utils.FengmiUpdateMirror;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public final class FengmiUpdateMirrorDialog {
    private static final String[] IDS = {"direct", "ghproxy", "ghfast", "gh_acmsz", "gh_monlor"};
    private static final String[] LABELS = {"GitHub 直连", "ghproxy.net", "ghfast.top", "gh.acmsz.top", "gh.monlor.com"};
    private FengmiUpdateMirrorDialog() {}
    public static void show(@NonNull Activity activity, @NonNull TextView summary) {
        String selected = FengmiUpdateMirror.get();
        int checked = 0;
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(selected)) checked = i;
        new MaterialAlertDialogBuilder(activity).setTitle("更新镜像加速")
            .setSingleChoiceItems(LABELS, checked, (dialog, which) -> {
                FengmiUpdateMirror.put(IDS[which]);
                summary.setText(FengmiUpdateMirror.label());
                dialog.dismiss();
            }).setNegativeButton(android.R.string.cancel, null).show();
    }
}
