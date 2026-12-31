package com.fongmi.android.tv.bean;

import android.text.TextUtils;

import androidx.annotation.Nullable;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.LiveConfig;
import com.fongmi.android.tv.impl.Diffable;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.utils.ResUtil;
import com.github.catvod.utils.Prefers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** TV 首页功能按钮：支持显示/隐藏与排序，设置入口始终保留。 */
public class HomeButton implements Diffable<HomeButton> {

    public static final int ID_VOD = 0;
    public static final int ID_LIVE = 1;
    public static final int ID_SEARCH = 2;
    public static final int ID_KEEP = 3;
    public static final int ID_PUSH = 4;
    public static final int ID_HISTORY = 6;
    public static final int ID_SETTING = 7;

    private static final String KEY_BUTTON = "home_button";
    private static final String KEY_SORTED = "home_button_sorted";
    private static final String ALL = "6,0,1,2,3,4,7";
    private static List<HomeButton> buttons;

    private final int id;
    private final int resId;

    public static List<HomeButton> all() {
        if (buttons != null) return buttons;
        buttons = new ArrayList<>();
        buttons.add(new HomeButton(ID_VOD, R.string.home_vod));
        buttons.add(new HomeButton(ID_LIVE, R.string.home_live));
        buttons.add(new HomeButton(ID_SEARCH, R.string.home_search));
        buttons.add(new HomeButton(ID_KEEP, R.string.home_keep));
        buttons.add(new HomeButton(ID_PUSH, R.string.home_push));
        buttons.add(new HomeButton(ID_HISTORY, R.string.home_history_button));
        buttons.add(new HomeButton(ID_SETTING, R.string.home_setting));
        return buttons;
    }

    public static List<HomeButton> getButtons() {
        List<HomeButton> items = parse(Prefers.getString(KEY_BUTTON, getDefaultButtons()));
        // When the home history row is hidden, keep a direct History entry in the function bar.
        if (!Setting.isHomeHistory()) {
            boolean hasHistory = false;
            for (HomeButton button : items) {
                if (button.getId() == ID_HISTORY) {
                    hasHistory = true;
                    break;
                }
            }
            if (!hasHistory) {
                HomeButton history = null;
                for (HomeButton button : all()) {
                    if (button.getId() == ID_HISTORY) {
                        history = button;
                        break;
                    }
                }
                if (history != null) {
                    int settingIndex = items.size();
                    for (int i = 0; i < items.size(); i++) {
                        if (isSetting(items.get(i))) {
                            settingIndex = i;
                            break;
                        }
                    }
                    items.add(settingIndex, history);
                    save(KEY_BUTTON, getMap(items));
                }
            }
        }
        return ensureSetting(items);
    }

    public static List<HomeButton> getVisibleButtons() {
        List<HomeButton> items = new ArrayList<>();
        for (HomeButton button : getButtons()) {
            if (button.getId() == ID_LIVE && !LiveConfig.hasUrl()) continue;
            items.add(button);
        }
        return items;
    }

    public static List<HomeButton> sortedAll() {
        List<HomeButton> items = parse(Prefers.getString(KEY_SORTED, ALL));
        if (items.size() == all().size()) return items;
        Map<Integer, HomeButton> map = getMap(items);
        for (HomeButton button : all()) if (!map.containsKey(button.getId())) items.add(button);
        return items;
    }

    public static Map<Integer, HomeButton> getButtonsMap() {
        return getMap(getButtons());
    }

    public static Map<Integer, HomeButton> getMap(List<HomeButton> list) {
        Map<Integer, HomeButton> map = new LinkedHashMap<>();
        for (HomeButton button : list) map.put(button.getId(), button);
        return map;
    }

    public static void save(Map<Integer, HomeButton> map) {
        if (!map.containsKey(ID_SETTING)) {
            for (HomeButton button : all()) {
                if (button.getId() == ID_SETTING) {
                    map.put(ID_SETTING, button);
                    break;
                }
            }
        }
        save(KEY_BUTTON, map);
    }

    public static void saveSorted(Map<Integer, HomeButton> map) {
        save(KEY_SORTED, map);
    }

    public static void reset() {
        Prefers.remove(KEY_BUTTON);
        Prefers.remove(KEY_SORTED);
    }

    public static boolean isSetting(HomeButton button) {
        return button != null && button.getId() == ID_SETTING;
    }

    private static List<HomeButton> ensureSetting(List<HomeButton> items) {
        for (HomeButton button : items) if (isSetting(button)) return items;
        for (HomeButton button : all()) {
            if (isSetting(button)) {
                items.add(button);
                break;
            }
        }
        return items;
    }

    private static void save(String key, Map<Integer, HomeButton> map) {
        List<String> ids = new ArrayList<>();
        for (Integer id : map.keySet()) ids.add(String.valueOf(id));
        Prefers.put(key, TextUtils.join(",", ids));
    }

    private static String getDefaultButtons() {
        List<String> ids = new ArrayList<>();
        if (!Setting.isHomeHistory()) ids.add(String.valueOf(ID_HISTORY));
        if (!Setting.isHomeVodAutoLoad()) ids.add(String.valueOf(ID_VOD));
        ids.add(String.valueOf(ID_LIVE));
        ids.add(String.valueOf(ID_SEARCH));
        ids.add(String.valueOf(ID_KEEP));
        ids.add(String.valueOf(ID_PUSH));
        ids.add(String.valueOf(ID_SETTING));
        return TextUtils.join(",", ids);
    }

    private static List<HomeButton> parse(String value) {
        List<HomeButton> items = new ArrayList<>();
        Map<Integer, HomeButton> map = getMap(all());
        if (TextUtils.isEmpty(value)) return items;
        for (String part : value.split(",")) {
            try {
                HomeButton button = map.get(Integer.parseInt(part.trim()));
                if (button != null && !items.contains(button)) items.add(button);
            } catch (NumberFormatException ignored) {
            }
        }
        return items;
    }

    public HomeButton(int id, int resId) {
        this.id = id;
        this.resId = resId;
    }

    public int getId() { return id; }
    public int getResId() { return resId; }
    public String getName() { return ResUtil.getString(resId); }

    @Override
    public boolean equals(@Nullable Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof HomeButton)) return false;
        return getId() == ((HomeButton) obj).getId();
    }

    @Override
    public boolean isSameItem(HomeButton other) { return equals(other); }

    @Override
    public boolean isSameContent(HomeButton other) { return equals(other); }
}
