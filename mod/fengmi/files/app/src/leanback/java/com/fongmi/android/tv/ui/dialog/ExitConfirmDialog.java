package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.utils.ResUtil;

public final class ExitConfirmDialog extends DialogFragment {

    private Runnable onConfirm;

    public static ExitConfirmDialog create(Runnable onConfirm) {
        ExitConfirmDialog dialog = new ExitConfirmDialog();
        dialog.onConfirm = onConfirm;
        return dialog;
    }

    public void show(FragmentActivity activity) {
        for (Fragment fragment : activity.getSupportFragmentManager().getFragments()) {
            if (fragment instanceof ExitConfirmDialog) return;
        }
        show(activity.getSupportFragmentManager(), ExitConfirmDialog.class.getSimpleName());
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        android.widget.LinearLayout root = new android.widget.LinearLayout(requireContext());
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.setPadding(ResUtil.dp2px(28), ResUtil.dp2px(24), ResUtil.dp2px(28), ResUtil.dp2px(18));
        root.setBackgroundColor(Color.WHITE);
        android.widget.TextView title = new android.widget.TextView(requireContext());
        title.setText("退出应用？");
        title.setTextColor(Color.BLACK);
        title.setTextSize(20);
        root.addView(title);
        android.widget.TextView message = new android.widget.TextView(requireContext());
        message.setText("确定要退出当前应用吗？");
        message.setTextColor(Color.DKGRAY);
        message.setTextSize(15);
        android.widget.LinearLayout.LayoutParams mp = new android.widget.LinearLayout.LayoutParams(-1, -2);
        mp.topMargin = ResUtil.dp2px(12);
        root.addView(message, mp);
        android.widget.LinearLayout actions = new android.widget.LinearLayout(requireContext());
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        android.widget.TextView negative = new android.widget.TextView(requireContext());
        negative.setText("取消");
        negative.setTextColor(Color.DKGRAY);
        negative.setPadding(ResUtil.dp2px(18), ResUtil.dp2px(12), ResUtil.dp2px(18), ResUtil.dp2px(12));
        android.widget.TextView positive = new android.widget.TextView(requireContext());
        positive.setText("退出");
        positive.setTextColor(Color.BLACK);
        positive.setPadding(ResUtil.dp2px(18), ResUtil.dp2px(12), ResUtil.dp2px(18), ResUtil.dp2px(12));
        actions.addView(negative);
        actions.addView(positive);
        android.widget.LinearLayout.LayoutParams ap = new android.widget.LinearLayout.LayoutParams(-1, -2);
        ap.topMargin = ResUtil.dp2px(16);
        root.addView(actions, ap);
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(root);
        dialog.setCanceledOnTouchOutside(false);
        negative.setOnClickListener(view -> dismiss());
        positive.setOnClickListener(view -> {
            Runnable confirm = onConfirm;
            dismissAllowingStateLoss();
            if (confirm != null) confirm.run();
        });
        dialog.setOnShowListener(view -> positive.requestFocus());
        return dialog;
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        Window window = dialog == null ? null : dialog.getWindow();
        if (window == null) return;
        int screenWidth = ResUtil.getScreenWidth(requireContext());
        int width = Math.max(ResUtil.dp2px(420), Math.min((int) (screenWidth * 0.42f), ResUtil.dp2px(560)));
        WindowManager.LayoutParams params = window.getAttributes();
        params.width = width;
        params.height = WindowManager.LayoutParams.WRAP_CONTENT;
        params.gravity = Gravity.CENTER;
        params.dimAmount = 0.58f;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setAttributes(params);
        window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
    }
}
