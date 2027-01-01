#!/usr/bin/env python3
"""Fengmi: compact single-action updater dialog with a real cancel-download action."""
from __future__ import annotations
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
PKG = ROOT / "app/src/main/java/com/fongmi/android/tv"
MARK = "fengmi.single-update-dialog"

def patch(path: Path, transform, label: str) -> None:
    if not path.is_file():
        raise SystemExit(f"[{label}] missing {path}")
    old = path.read_text(encoding="utf-8")
    new = transform(old)
    if old != new:
        path.write_text(new, encoding="utf-8")
        print(f"[{label}] patched {path}")
    else:
        print(f"[{label}] already patched {path}")

LAYOUT = """<?xml version="1.0" encoding="utf-8"?>
<androidx.appcompat.widget.LinearLayoutCompat xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:background="@drawable/shape_shell_proxy_dialog"
    android:orientation="vertical"
    android:paddingStart="24dp"
    android:paddingTop="18dp"
    android:paddingEnd="24dp"
    android:paddingBottom="20dp">

    <androidx.appcompat.widget.LinearLayoutCompat
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:gravity="center_vertical"
        android:orientation="horizontal">

        <com.google.android.material.textview.MaterialTextView
            android:id="@+id/version"
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_weight="1"
            android:textColor="#202124"
            android:textSize="19sp"
            android:textStyle="bold"
            tools:text="发现新版本" />

        <androidx.appcompat.widget.AppCompatImageButton
            android:id="@+id/close"
            android:layout_width="40dp"
            android:layout_height="40dp"
            android:background="@drawable/selector_dialog_step_button"
            android:contentDescription="@string/dialog_negative"
            android:padding="10dp"
            android:src="@drawable/ic_dialog_close"
            android:tint="#5F6368" />
    </androidx.appcompat.widget.LinearLayoutCompat>

    <View
        android:layout_width="match_parent"
        android:layout_height="1dp"
        android:layout_marginTop="12dp"
        android:layout_marginBottom="14dp"
        android:background="#E5E7EB" />

    <androidx.core.widget.NestedScrollView
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:fillViewport="true"
        android:overScrollMode="never">

        <com.google.android.material.textview.MaterialTextView
            android:id="@+id/desc"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:lineSpacingExtra="6dp"
            android:textColor="#202124"
            android:textSize="14sp"
            tools:text="更新内容" />
    </androidx.core.widget.NestedScrollView>

    <ProgressBar
        android:id="@+id/progress"
        style="?android:attr/progressBarStyleHorizontal"
        android:layout_width="match_parent"
        android:layout_height="6dp"
        android:layout_marginTop="16dp"
        android:max="100"
        android:progressTint="#0B57D0"
        android:indeterminateTint="#0B57D0"
        android:visibility="gone" />

    <com.google.android.material.textview.MaterialTextView
        android:id="@+id/progressText"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="8dp"
        android:gravity="center"
        android:textColor="#5F6368"
        android:textSize="13sp"
        android:visibility="gone" />

    <com.google.android.material.button.MaterialButton
        android:id="@+id/confirm"
        android:layout_width="180dp"
        android:layout_gravity="center_horizontal"
        android:layout_height="48dp"
        android:layout_marginTop="18dp"
        android:text="@string/update_confirm"
        android:textColor="#FFFFFF"
        android:textSize="15sp"
        android:gravity="center"
        android:textAllCaps="false"
        android:backgroundTint="#0B57D0" />
</androidx.appcompat.widget.LinearLayoutCompat>
"""

DIALOG = r'''package com.fongmi.android.tv.ui.dialog;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.Updater;
import com.fongmi.android.tv.databinding.DialogUpdateBinding;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.text.NumberFormat;

public class UpdateDialog extends BaseAlertDialog {
    public static final String TAG = "update";
    private DialogUpdateBinding binding;

    public static UpdateDialog create() {
        UpdateDialog dialog = new UpdateDialog();
        dialog.setArguments(new android.os.Bundle());
        return dialog;
    }

    public UpdateDialog title(String title) {
        requireArguments().putString("title", title);
        return this;
    }

    public UpdateDialog desc(String desc) {
        requireArguments().putString("desc", desc);
        return this;
    }

    public UpdateDialog show(FragmentActivity activity) {
        show(activity.getSupportFragmentManager(), TAG);
        return this;
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = DialogUpdateBinding.inflate(getLayoutInflater());
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        return builder().setView(getBinding().getRoot()).setCancelable(false);
    }

    @Override
    protected void initView() {
        binding.version.setText(requireArguments().getString("title"));
        binding.desc.setText(requireArguments().getString("desc"));
        binding.progress.setMax(100);
    }

    @Override
    protected void initEvent() {
        binding.close.setOnClickListener(Updater.get()::onCancel);
        binding.confirm.setOnClickListener(Updater.get()::onConfirm);
    }

    @Override
    public void onStart() {
        super.onStart();
        setCancelable(false);
        if (getDialog() != null) getDialog().setCanceledOnTouchOutside(false);
        configureWindow();
        Updater.get().attach(this);
        if (com.fongmi.android.tv.utils.Util.isLeanback()) {
            binding.close.setFocusable(true);
            binding.close.setFocusableInTouchMode(true);
            binding.confirm.setFocusable(true);
            binding.confirm.setFocusableInTouchMode(true);
            binding.confirm.requestFocus();
        } else {
            binding.close.setFocusable(false);
            binding.close.setFocusableInTouchMode(false);
        }
    }

    @Override
    public void onStop() {
        Updater.get().detach(this);
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }

    private void configureWindow() {
        Window window = getDialog() == null ? null : getDialog().getWindow();
        if (window == null) return;
        int width = (int) (ResUtil.getScreenWidth(requireActivity())
                * (ResUtil.isLand(requireActivity()) ? 0.62f : 0.92f));
        WindowManager.LayoutParams params = window.getAttributes();
        params.width = width;
        params.height = WindowManager.LayoutParams.WRAP_CONTENT;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setAttributes(params);
        window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
    }

    public void setState(boolean downloading, int progress, boolean ready) {
        if (binding == null) return;
        boolean verifying = downloading && (progress < 0 || progress >= 100);
        if (downloading) binding.confirm.setText("取消更新");
        else if (ready) binding.confirm.setText(R.string.update_install);
        else if (Updater.get().isPaused()) binding.confirm.setText(R.string.transfer_resume);
        else binding.confirm.setText(R.string.update_confirm);
        binding.confirm.setEnabled(true);
        binding.progress.setVisibility(downloading ? View.VISIBLE : View.GONE);
        binding.progressText.setVisibility(downloading ? View.VISIBLE : View.GONE);
        binding.progress.setIndeterminate(verifying);
        if (!verifying) binding.progress.setProgress(Math.max(0, Math.min(100, progress)));
        binding.progressText.setText(verifying ? "正在校验更新…"
                : NumberFormat.getPercentInstance().format(Math.max(0, Math.min(100, progress)) / 100.0));
    }
}
'''

def patch_updater(source: str) -> str:
    if MARK in source:
        return source
    old = """        if (downloading) {
            onPause(view);
            return;
        }"""
    new = """        if (downloading) {
            UpdateService.cancel();
            return;
        }"""
    if source.count(old) != 1:
        raise SystemExit("[single-update-dialog] Updater.onConfirm anchor mismatch")
    source = source.replace(old, new, 1)
    anchor = """    public void onPause(View view) {
        if (downloading && progress >= 0 && progress < 100) UpdateService.pause();
    }
"""
    addition = anchor + """
    /** User explicitly cancelled the in-app update download. */
    public void canceled() {
        downloading = false;
        paused = false;
        progress = 0;
        dismiss();
    } // """ + MARK + """
"""
    if source.count(anchor) != 1:
        raise SystemExit("[single-update-dialog] Updater.onPause anchor mismatch")
    return source.replace(anchor, addition, 1)

def patch_service(source: str) -> str:
    if MARK in source:
        return source
    anchor = """    public static void pause() {
        App.get().startService(new Intent(App.get(), UpdateService.class).setAction(PAUSE));
    }
"""
    addition = anchor + """
    public static void cancel() {
        App.get().startService(new Intent(App.get(), UpdateService.class).setAction(CANCEL));
    }
"""
    if source.count(anchor) != 1:
        raise SystemExit("[single-update-dialog] UpdateService.pause anchor mismatch")
    source = source.replace(anchor, addition, 1)
    old = """        if (intent == null || CANCEL.equals(intent.getAction())) {
            error(getString(R.string.update_interrupted));
            return START_NOT_STICKY;
        }"""
    new = """        if (intent != null && CANCEL.equals(intent.getAction())) {
            finished = true;
            cancelTasks();
            stopForeground(STOP_FOREGROUND_REMOVE);
            Updater.get().canceled();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent == null) {
            error(getString(R.string.update_interrupted));
            return START_NOT_STICKY;
        }"""
    if source.count(old) != 1:
        raise SystemExit("[single-update-dialog] UpdateService cancel branch mismatch")
    return source.replace(old, new, 1) + "\n// " + MARK + "\n"

def main() -> None:
    for flavor in ("mobile", "leanback"):
        layout = ROOT / f"app/src/{flavor}/res/layout/dialog_update.xml"
        dialog = ROOT / f"app/src/{flavor}/java/com/fongmi/android/tv/ui/dialog/UpdateDialog.java"
        layout.parent.mkdir(parents=True, exist_ok=True)
        layout.write_text(LAYOUT, encoding="utf-8")
        dialog.write_text(DIALOG, encoding="utf-8")
    patch(PKG / "Updater.java", patch_updater, "single-update-dialog")
    patch(PKG / "service/UpdateService.java", patch_service, "single-update-dialog")
    print("[single-update-dialog] installed for mobile and TV")

if __name__ == "__main__":
    main()
