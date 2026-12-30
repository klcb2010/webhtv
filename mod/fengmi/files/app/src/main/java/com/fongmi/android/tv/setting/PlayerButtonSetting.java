package com.fongmi.android.tv.setting;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.R;
import com.github.catvod.utils.Prefers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Long-press the player-kernel button to arrange and hide playback actions. */
public final class PlayerButtonSetting {

    private static final String ORDER = "fengmi_player_button_order";
    private static final String HIDDEN = "fengmi_player_button_hidden";
    private static final List<Integer> IDS = Arrays.asList(
            R.id.next, R.id.prev, R.id.parse, R.id.player, R.id.decoder, R.id.reset,
            R.id.replay, R.id.repeat, R.id.speed, R.id.scale, R.id.text, R.id.audio,
            R.id.video, R.id.danmaku, R.id.edition, R.id.chapter, R.id.disc_menu,
            R.id.opening, R.id.ending, R.id.screenshot);

    private PlayerButtonSetting() {
    }

    public static void setup(View root) {
        applyOrder(root);
        applyHidden(root);
    }

    public static void applyHidden(View root) {
        if (!(root instanceof ViewGroup)) return;
        Set<Integer> hidden = getHidden();
        for (int id : ids(root)) {
            View view = root.findViewById(id);
            if (view != null && hidden.contains(id)) view.setVisibility(View.GONE);
        }
    }

    public static boolean show(FragmentActivity activity, View root) {
        if (activity == null || root == null) return false;
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("播放控制栏自定义")
                .setPositiveButton("完成", (d, which) -> applyOrder(root))
                .create();
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (12 * activity.getResources().getDisplayMetrics().density);
        list.setPadding(pad, pad, pad, pad);
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.addView(list, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setView(scroll);
        dialog.show();
        render(activity, root, list);
        return true;
    }

    private static void render(FragmentActivity activity, View root, LinearLayout list) {
        list.removeAllViews();
        List<Integer> order = getOrder(root);
        Set<Integer> hidden = getHidden();
        float density = activity.getResources().getDisplayMetrics().density;
        for (int id : order) {
            View target = root.findViewById(id);
            if (!(target instanceof TextView)) continue;
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setOrientation(LinearLayout.HORIZONTAL);
            CheckBox visible = new CheckBox(activity);
            visible.setText(((TextView) target).getText());
            visible.setTextSize(15);
            visible.setTextColor(0xFFFFFFFF);
            visible.setButtonTintList(android.content.res.ColorStateList.valueOf(0xFF80CBC4));
            visible.setChecked(!hidden.contains(id));
            visible.setOnCheckedChangeListener((button, checked) -> {
                Set<Integer> next = getHidden();
                if (checked) {
                    next.remove(id);
                    target.setVisibility(View.VISIBLE);
                } else {
                    next.add(id);
                    target.setVisibility(View.GONE);
                }
                Prefers.put(HIDDEN, join(next));
                applyHidden(root);
            });
            row.addView(visible, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            Button up = new Button(activity);
            up.setText("↑");
            up.setMinWidth((int) (40 * density));
            up.setOnClickListener(v -> move(activity, root, list, id, -1));
            row.addView(up);
            Button down = new Button(activity);
            down.setText("↓");
            down.setMinWidth((int) (40 * density));
            down.setOnClickListener(v -> move(activity, root, list, id, 1));
            row.addView(down);
            list.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private static void move(FragmentActivity activity, View root, LinearLayout list, int id, int offset) {
        List<Integer> next = getOrder(root);
        int at = next.indexOf(id);
        int to = at + offset;
        if (at < 0 || to < 0 || to >= next.size()) return;
        Integer value = next.remove(at);
        next.add(to, value);
        Prefers.put(ORDER, join(next));
        applyOrder(root);
        render(activity, root, list);
    }

    private static void applyOrder(View root) {
        if (!(root instanceof ViewGroup)) return;
        ViewGroup outer = (ViewGroup) root;
        if (outer.getChildCount() == 0 || !(outer.getChildAt(0) instanceof ViewGroup)) return;
        ViewGroup container = (ViewGroup) outer.getChildAt(0);
        List<Integer> order = getOrder(root);
        Map<Integer, View> views = new LinkedHashMap<>();
        int insertAt = container.getChildCount();
        View spacer = null;

        for (int i = 0; i < container.getChildCount(); i++) {
            View child = container.getChildAt(i);
            if (child.getLayoutParams() instanceof androidx.appcompat.widget.LinearLayoutCompat.LayoutParams) {
                androidx.appcompat.widget.LinearLayoutCompat.LayoutParams lp =
                        (androidx.appcompat.widget.LinearLayoutCompat.LayoutParams) child.getLayoutParams();
                if (lp.width == 0 && lp.weight > 0) {
                    spacer = child;
                    insertAt = Math.min(insertAt, i);
                }
            }
        }
        for (int id : ids(root)) {
            View view = root.findViewById(id);
            if (view != null && view.getParent() == container) {
                insertAt = Math.min(insertAt, container.indexOfChild(view));
                views.put(id, view);
            }
        }
        if (views.size() < 2) return;

        for (View view : views.values()) container.removeView(view);
        if (spacer != null && spacer.getParent() == container) container.removeView(spacer);

        int index = Math.min(insertAt, container.getChildCount());
        boolean spacerPlaced = false;
        for (int id : order) {
            View view = views.get(id);
            if (view != null) {
                container.addView(view, Math.min(index++, container.getChildCount()));
            }
            if (id == R.id.scale && spacer != null) {
                container.addView(spacer, Math.min(index++, container.getChildCount()));
                spacerPlaced = true;
            }
        }
        if (spacer != null && !spacerPlaced) {
            container.addView(spacer, Math.min(index, container.getChildCount()));
        }
    }

    private static List<Integer> ids(View root) {
        List<Integer> result = new ArrayList<>();
        int episodes = root.getResources().getIdentifier("episodes", "id", null);
        if (episodes != 0 && root.findViewById(episodes) != null) result.add(episodes);
        for (int id : IDS) if (root.findViewById(id) != null) result.add(id);
        return result;
    }

    private static List<Integer> getOrder(View root) {
        LinkedHashSet<Integer> result = new LinkedHashSet<>();
        List<Integer> available = ids(root);
        String saved = Prefers.getString(ORDER);
        if (saved != null && !saved.isEmpty()) {
            for (String value : saved.split(",")) {
                try {
                    int id = Integer.parseInt(value);
                    if (available.contains(id)) result.add(id);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        result.addAll(available);
        return new ArrayList<>(result);
    }

    private static Set<Integer> getHidden() {
        Set<Integer> result = new LinkedHashSet<>();
        String saved = Prefers.getString(HIDDEN);
        if (saved == null || saved.isEmpty()) return result;
        for (String value : saved.split(",")) {
            try {
                result.add(Integer.parseInt(value));
            } catch (NumberFormatException ignored) {
            }
        }
        return result;
    }

    private static String join(Iterable<Integer> values) {
        StringBuilder out = new StringBuilder();
        for (int value : values) {
            if (out.length() > 0) out.append(',');
            out.append(value);
        }
        return out.toString();
    }
}
