package com.fongmi.android.tv.fengmi.webdav;

import android.app.Activity;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.fongmi.android.tv.R;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * WebDAV sync dialog (works on phone and TV): edit endpoint, pick modules and
 * run the two-way sync.
 */
public final class FengmiWebDavDialog {

    private FengmiWebDavDialog() {
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static EditText edit(Activity activity, int hint, String value, int inputType) {
        EditText edit = new EditText(activity);
        edit.setHint(hint);
        edit.setText(value);
        edit.setInputType(inputType);
        edit.setSingleLine(true);
        return edit;
    }

    private static CheckBox check(Activity activity, int text, boolean checked) {
        CheckBox box = new CheckBox(activity);
        box.setText(text);
        box.setChecked(checked);
        return box;
    }

    public static void show(final Activity activity) {
        if (activity == null || activity.isFinishing()) return;

        final LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        final int pad = dp(activity, 20);
        root.setPadding(pad, dp(activity, 8), pad, 0);

        final EditText url = edit(activity, R.string.fengmi_webdav_url_hint, FengmiWebDavPrefs.url(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        final EditText user = edit(activity, R.string.fengmi_webdav_user_hint, FengmiWebDavPrefs.user(),
                InputType.TYPE_CLASS_TEXT);
        final EditText pass = edit(activity, R.string.fengmi_webdav_pass_hint, FengmiWebDavPrefs.pass(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText path = edit(activity, R.string.fengmi_webdav_path_hint, FengmiWebDavPrefs.path(),
                InputType.TYPE_CLASS_TEXT);

        final Set<String> current = FengmiWebDavPrefs.modules();
        final CheckBox config = check(activity, R.string.fengmi_webdav_mod_config, current.contains(FengmiWebDavPrefs.MOD_CONFIG));
        final CheckBox history = check(activity, R.string.fengmi_webdav_mod_history, current.contains(FengmiWebDavPrefs.MOD_HISTORY));
        final CheckBox keep = check(activity, R.string.fengmi_webdav_mod_keep, current.contains(FengmiWebDavPrefs.MOD_KEEP));
        final CheckBox settings = check(activity, R.string.fengmi_webdav_mod_settings, current.contains(FengmiWebDavPrefs.MOD_SETTINGS));
        final CheckBox login = check(activity, R.string.fengmi_webdav_mod_login, current.contains(FengmiWebDavPrefs.MOD_LOGIN));

        final TextView status = new TextView(activity);
        status.setPadding(0, dp(activity, 8), 0, 0);
        long last = FengmiWebDavPrefs.lastSync();
        status.setText(last > 0
                ? activity.getString(R.string.fengmi_webdav_last_sync,
                new SimpleDateFormat("MM-dd HH:mm", Locale.ROOT).format(new Date(last)))
                : "");

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        for (View view : new View[]{url, user, pass, path, config, history, keep, settings, login, status}) {
            root.addView(view, params);
        }

        final AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.fengmi_webdav_title)
                .setView(root)
                .setPositiveButton(R.string.fengmi_webdav_sync, null)
                .setNegativeButton(R.string.fengmi_webdav_close, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            FengmiWebDavPrefs.setUrl(url.getText().toString());
            FengmiWebDavPrefs.setUser(user.getText().toString());
            FengmiWebDavPrefs.setPass(pass.getText().toString());
            FengmiWebDavPrefs.setPath(path.getText().toString());
            Set<String> modules = new LinkedHashSet<>();
            if (config.isChecked()) modules.add(FengmiWebDavPrefs.MOD_CONFIG);
            if (history.isChecked()) modules.add(FengmiWebDavPrefs.MOD_HISTORY);
            if (keep.isChecked()) modules.add(FengmiWebDavPrefs.MOD_KEEP);
            if (settings.isChecked()) modules.add(FengmiWebDavPrefs.MOD_SETTINGS);
            if (login.isChecked()) modules.add(FengmiWebDavPrefs.MOD_LOGIN);
            FengmiWebDavPrefs.setModules(modules);
            if (FengmiWebDavPrefs.url().isEmpty()) {
                status.setText(R.string.fengmi_webdav_need_url);
                return;
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            status.setText(R.string.fengmi_webdav_syncing);
            FengmiWebDavEngine.sync((success, message) -> {
                if (dialog.isShowing()) dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                status.setText(message);
            });
        }));
        dialog.show();
    }
}
