package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.LinearLayoutCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.LiveConfig;
import com.fongmi.android.tv.bean.Live;
import com.fongmi.android.tv.impl.LiveListener;
import com.fongmi.android.tv.ui.adapter.LiveAdapter;
import com.fongmi.android.tv.ui.custom.SpaceItemDecoration;
import com.fongmi.android.tv.utils.ResUtil;

/**
 * fengmi: 鱼壳风格「选择直播源」右侧抽屉（多直播源切换）。
 * 列表复用 LiveAdapter（选中项高亮），点选后回调 LiveListener.setLive(item)。
 */
public class LiveSourceDialog extends DialogFragment implements LiveAdapter.OnClickListener {

    public static void show(FragmentActivity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (activity.getSupportFragmentManager().isStateSaved()) return;
        new LiveSourceDialog().show(activity.getSupportFragmentManager(), null);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Context context = requireContext();
        int padding = ResUtil.dp2px(16);
        int width = (int) (context.getResources().getDisplayMetrics().widthPixels * 0.42f);
        int min = ResUtil.dp2px(200);
        if (width < min) width = min;

        LinearLayoutCompat panel = new LinearLayoutCompat(context);
        panel.setOrientation(LinearLayoutCompat.VERTICAL);
        panel.setBackgroundResource(R.drawable.shape_live_list);
        panel.setPadding(padding, padding, padding, padding);

        TextView title = new TextView(context);
        title.setText("选择直播源");
        title.setGravity(Gravity.CENTER);
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        title.getPaint().setFakeBoldText(true);
        title.setPadding(0, ResUtil.dp2px(4), 0, ResUtil.dp2px(16));
        panel.addView(title, new LinearLayoutCompat.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        RecyclerView recycler = new RecyclerView(context);
        recycler.setLayoutManager(new LinearLayoutManager(context));
        recycler.setItemAnimator(null);
        recycler.setHasFixedSize(true);
        recycler.addItemDecoration(new SpaceItemDecoration(1, 8));
        LiveAdapter adapter = new LiveAdapter(this);
        adapter.setAction(false);
        recycler.setAdapter(adapter);
        panel.addView(recycler, new LinearLayoutCompat.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Dialog dialog = new Dialog(context);
        dialog.setContentView(panel);
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.gravity = Gravity.END;
            lp.width = width;
            lp.height = WindowManager.LayoutParams.MATCH_PARENT;
            lp.dimAmount = 0.4f;
            window.setAttributes(lp);
        }
        recycler.post(() -> {
            try {
                recycler.scrollToPosition(Math.max(0, LiveConfig.getHomeIndex()));
            } catch (Throwable ignored) {
            }
        });
        return dialog;
    }

    private void select(Live item) {
        try {
            if (getActivity() instanceof LiveListener) ((LiveListener) getActivity()).setLive(item);
        } catch (Throwable ignored) {
        }
        dismissAllowingStateLoss();
    }

    @Override
    public void onItemClick(Live item) {
        select(item);
    }

    @Override
    public void onBootClick(int position, Live item) {
    }

    @Override
    public void onPassClick(int position, Live item) {
    }

    @Override
    public boolean onBootLongClick(Live item) {
        return false;
    }

    @Override
    public boolean onPassLongClick(Live item) {
        return false;
    }
}
