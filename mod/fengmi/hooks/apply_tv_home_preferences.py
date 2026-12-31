#!/usr/bin/env python3
"""Port TV-only home preferences and function-button ordering to FongMi/TV 5.8.9."""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.tv-home-preferences"


def read(rel: str) -> str:
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit(f"[tv-home] missing {rel}")
    return path.read_text(encoding="utf-8")


def write(rel: str, text: str) -> None:
    (ROOT / rel).write_text(text, encoding="utf-8")


def replace_once(text: str, old: str, new: str, label: str) -> str:
    if new in text:
        return text
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"[tv-home] {label}: expected one anchor, found {count}")
    return text.replace(old, new, 1)


def patch_setting() -> None:
    rel = "app/src/main/java/com/fongmi/android/tv/setting/Setting.java"
    t = read(rel)
    if "isHomeHistory()" not in t:
        anchor = "public class Setting {"
        methods = """
    public static boolean isHomeHistory() {
        return Prefers.getBoolean("home_history", true);
    }

    public static void putHomeHistory(boolean value) {
        Prefers.put("home_history", value);
    }

    public static boolean isHomeVodAutoLoad() {
        return Prefers.getBoolean("home_vod_auto_load", true);
    }

    public static void putHomeVodAutoLoad(boolean value) {
        Prefers.put("home_vod_auto_load", value);
    }

    public static boolean isHomeSiteLock() {
        return Prefers.getBoolean("home_site_lock", false);
    }

    public static void putHomeSiteLock(boolean value) {
        Prefers.put("home_site_lock", value);
    }

    public static boolean isYoutubeHomeFallbackEnabled() {
        return com.fongmi.android.tv.BuildConfig.FLAVOR.startsWith("leanback")
                && Prefers.getBoolean("youtube_home_fallback", false);
    }

    public static void putYoutubeHomeFallbackEnabled(boolean enabled) {
        Prefers.put("youtube_home_fallback", enabled);
    }

"""
        t = replace_once(t, anchor, anchor + methods, "Setting methods")
    write(rel, t)


def patch_home_activity() -> None:
    rel = "app/src/leanback/java/com/fongmi/android/tv/ui/activity/HomeActivity.java"
    t = read(rel)
    if "import com.fongmi.android.tv.bean.HomeButton;" not in t:
        t = replace_once(t,
            "import com.fongmi.android.tv.bean.Func;\n",
            "import com.fongmi.android.tv.bean.Func;\nimport com.fongmi.android.tv.bean.HomeButton;\n",
            "HomeButton import")
    if "import com.fongmi.android.tv.setting.Setting;" not in t:
        t = replace_once(t,
            "import com.fongmi.android.tv.server.Server;\n",
            "import com.fongmi.android.tv.server.Server;\nimport com.fongmi.android.tv.setting.Setting;\n",
            "Setting import")
    if "private boolean openVodAfterLoad;" not in t:
        t = replace_once(t, "    private Result mResult;\n",
                         "    private Result mResult;\n    private boolean openVodAfterLoad; // " + MARK + "\n",
                         "pending VOD field")

    t = replace_once(t,
        """    private void onResult(Result result) {
        clearRecommendations();
        addVideo(mResult = result);
        Cache.clear().put(result);
    }""",
        """    private void onResult(Result result) {
        clearRecommendations();
        addVideo(mResult = result);
        Cache.clear().put(result);
        if (openVodAfterLoad && result != null && !result.getTypes().isEmpty()) {
            openVodAfterLoad = false;
            VodActivity.start(this, result);
        }
    }""", "onResult")

    t = replace_once(t,
        """    private void setAdapter() {
        mHistoryAdapter = new ArrayObjectAdapter(mPresenter = new HistoryPresenter(this));
        mAdapter.add(new ListRow(mFuncAdapter = new ArrayObjectAdapter(new FuncPresenter(this))));
        mAdapter.add(R.string.home_history);
        mAdapter.add(R.string.home_recommend);
    }""",
        """    private void setAdapter() {
        mHistoryAdapter = new ArrayObjectAdapter(mPresenter = new HistoryPresenter(this));
        mAdapter.add(new ListRow(mFuncAdapter = new ArrayObjectAdapter(new FuncPresenter(this))));
        if (Setting.isHomeHistory()) mAdapter.add(R.string.home_history);
        mAdapter.add(R.string.home_recommend);
    }""", "setAdapter")

    t = replace_once(t,
        """    private void setTitle() {
        List<String> items = Arrays.asList(getHome().getName(), getConfig().getName(), getString(R.string.app_name));
        Optional<String> optional = items.stream().filter(s -> !TextUtils.isEmpty(s)).findFirst();
        optional.ifPresent(s -> mBinding.title.setText(s));
    }""",
        """    private void setTitle() {
        List<String> items = Arrays.asList(getHome().getName(), getConfig().getName(), getString(R.string.app_name));
        Optional<String> optional = items.stream().filter(s -> !TextUtils.isEmpty(s)).findFirst();
        optional.ifPresent(s -> mBinding.title.setText(s));
        mBinding.title.setSiteLocked(Setting.isHomeSiteLock());
    }""", "setTitle")

    t = replace_once(t,
        """    private void showContent() {
        mBinding.progressLayout.showContent();
        setFocus();
    }""",
        """    private void showContent() {
        mBinding.progressLayout.showContent();
        setFunc();
        getHistory();
        if (Setting.isHomeVodAutoLoad()) getVideo();
        setFocus();
    }""", "showContent")

    t = replace_once(t,
        """    private void getVideo() {
        mResult = Result.empty();
        if (mAdapter.indexOf("progress") == -1) {
            clearRecommendations();
            mAdapter.add("progress");
        }
        mViewModel.homeContent();
    }""",
        """    private void getVideo() {
        getVideo(false);
    }

    private void getVideo(boolean force) {
        if (!force && !Setting.isHomeVodAutoLoad()) {
            clearRecommendations();
            return;
        }
        mResult = Result.empty();
        if (mAdapter.indexOf("progress") == -1) {
            clearRecommendations();
            mAdapter.add("progress");
        }
        mViewModel.homeContent();
    }""", "getVideo")

    t = replace_once(t,
        """    private void setFunc() {
        List<Func> items = new ArrayList<>();
        items.add(Func.create(R.string.home_vod));
        if (LiveConfig.hasUrl()) items.add(Func.create(R.string.home_live));
        items.add(Func.create(R.string.home_search));
        items.add(Func.create(R.string.home_keep));
        items.add(Func.create(R.string.home_push));
        items.add(Func.create(R.string.home_setting));
        mFuncAdapter.setItems(items, new BaseDiffCallback<Func>());
    }""",
        """    private void setFunc() {
        List<Func> items = new ArrayList<>();
        for (HomeButton button : HomeButton.getVisibleButtons()) {
            items.add(Func.create(button.getResId()));
        }
        mFuncAdapter.setItems(items, new BaseDiffCallback<Func>());
    }""", "setFunc")

    t = replace_once(t,
        """    private void getHistory(boolean renew) {
        List<History> items = History.get();
        int historyIndex = getHistoryIndex();
        int recommendIndex = getRecommendIndex();
        boolean exist = recommendIndex - historyIndex == 2;
        if (renew) mHistoryAdapter = new ArrayObjectAdapter(mPresenter = new HistoryPresenter(this));
        if ((items.isEmpty() && exist) || (renew && exist)) mAdapter.removeItems(historyIndex, 1);
        if ((!items.isEmpty() && !exist) || (renew && exist)) mAdapter.add(historyIndex, new ListRow(mHistoryAdapter));
        mHistoryAdapter.setItems(items, new BaseDiffCallback<History>());
    }""",
        """    private void getHistory(boolean renew) {
        if (!Setting.isHomeHistory()) {
            removeHistoryRows();
            return;
        }
        int headerIndex = mAdapter.indexOf(R.string.home_history);
        if (headerIndex == -1) mAdapter.add(getRecommendHeaderIndex(), R.string.home_history);
        List<History> items = History.get();
        int historyIndex = getHistoryIndex();
        int recommendIndex = getRecommendIndex();
        boolean exist = recommendIndex - historyIndex == 2;
        if (renew) mHistoryAdapter = new ArrayObjectAdapter(mPresenter = new HistoryPresenter(this));
        if ((items.isEmpty() && exist) || (renew && exist)) mAdapter.removeItems(historyIndex, 1);
        if ((!items.isEmpty() && !exist) || (renew && exist)) mAdapter.add(historyIndex, new ListRow(mHistoryAdapter));
        mHistoryAdapter.setItems(items, new BaseDiffCallback<History>());
    }

    private void removeHistoryRows() {
        int headerIndex = mAdapter.indexOf(R.string.home_history);
        if (headerIndex == -1) return;
        int recommendIndex = mAdapter.indexOf(R.string.home_recommend);
        if (recommendIndex == -1) recommendIndex = mAdapter.size();
        mAdapter.removeItems(headerIndex, recommendIndex - headerIndex);
        mHistoryAdapter.clear();
        mPresenter.setDelete(false);
    }

    private int getRecommendHeaderIndex() {
        int index = mAdapter.indexOf(R.string.home_recommend);
        return index < 0 ? mAdapter.size() : index;
    }""", "getHistory")

    t = replace_once(t,
        """            case HOME:
                getVideo();
                setTitle();
                break;
            case HISTORY:
                getHistory();
                break;""",
        """            case HOME:
                setTitle();
                setFunc();
                getHistory();
                getVideo();
                break;
            case HISTORY:
                setFunc();
                getHistory();
                break;""", "refresh events")

    t = replace_once(t,
        """    public void onItemClick(Func item) {
        if (item.getResId() == R.string.home_vod) VodActivity.start(this, mResult);
        else if (item.getResId() == R.string.home_live) LiveActivity.start(this);
        else if (item.getResId() == R.string.home_keep) KeepActivity.start(this);
        else if (item.getResId() == R.string.home_push) LocalConnectDialog.show(this, "push");
        else if (item.getResId() == R.string.home_search) SearchActivity.start(this);
        else if (item.getResId() == R.string.home_setting) SettingActivity.start(this);
    }""",
        """    public void onItemClick(Func item) {
        int id = item.getResId();
        if (id == R.string.home_vod) {
            if (mResult != null && !mResult.getTypes().isEmpty()) VodActivity.start(this, mResult);
            else {
                openVodAfterLoad = true;
                getVideo(true);
            }
        } else if (id == R.string.home_history_button) {
            showHistoryPicker();
        } else if (id == R.string.home_live) LiveActivity.start(this);
        else if (id == R.string.home_keep) KeepActivity.start(this);
        else if (id == R.string.home_push) LocalConnectDialog.show(this, "push");
        else if (id == R.string.home_search) SearchActivity.start(this);
        else if (id == R.string.home_setting) SettingActivity.start(this);
    }

    private void showHistoryPicker() {
        List<History> items = History.get();
        if (items.isEmpty()) {
            android.widget.Toast.makeText(this, "暂无观看记录", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[items.size()];
        for (int i = 0; i < items.size(); i++) names[i] = items.get(i).getVodName();
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.home_history)
                .setItems(names, (dialog, which) -> {
                    if (which < 0 || which >= items.size()) return;
                    History history = items.get(which);
                    VideoActivity.start(this, history.getSiteKey(), history.getVodId(),
                            history.getVodName(), history.getVodPic());
                })
                .show();
    }""", "function click")

    write(rel, t)


def patch_title_view() -> None:
    rel = "app/src/leanback/java/com/fongmi/android/tv/ui/custom/CustomTitleView.java"
    t = read(rel)
    if "import com.fongmi.android.tv.setting.Setting;" not in t:
        t = replace_once(t,
            "import com.fongmi.android.tv.utils.KeyUtil;\n",
            "import com.fongmi.android.tv.setting.Setting;\nimport com.fongmi.android.tv.utils.KeyUtil;\n",
            "title Setting import")
    if "public void setSiteLocked(boolean locked)" not in t:
        anchor = "    private boolean hasEvent(KeyEvent event) {"
        method = """    public void setSiteLocked(boolean locked) {
        setCompoundDrawablesRelativeWithIntrinsicBounds(locked ? R.drawable.ic_home_lock : 0, 0, 0, 0);
    }

"""
        t = replace_once(t, anchor, method + anchor, "title lock indicator")
    if "if (Setting.isHomeSiteLock() &&" not in t:
        anchor = "    public boolean dispatchKeyEvent(KeyEvent event) {\n"
        t = replace_once(t, anchor,
            anchor + "        if (Setting.isHomeSiteLock() && (KeyUtil.isLeftKey(event) || KeyUtil.isRightKey(event))) return true;\n",
            "title lock key guard")
    write(rel, t)


def patch_personal_settings() -> None:
    rel = "app/src/main/java/com/fongmi/android/tv/ui/activity/PersonalSettingActivity.java"
    t = read(rel)
    call = "        addPlaybackRuntimeRows();\n"
    if "addTvHomeRows();" not in t:
        t = replace_once(t, call, call + "        addTvHomeRows();\n", "TV home settings call")
    if "private void addTvHomeRows()" not in t:
        addition = """
    private void addTvHomeRows() {
        if (!getPackageManager().hasSystemFeature("android.software.leanback")) return;
        android.view.ViewGroup root = (android.view.ViewGroup) binding.getRoot();
        android.view.ViewGroup content = (android.view.ViewGroup) root.getChildAt(0);
        addTvHomeSwitchRow(content, "首页最近观看", Setting.isHomeHistory(),
                () -> Setting.putHomeHistory(!Setting.isHomeHistory()), Setting::isHomeHistory, true);
        addTvHomeSwitchRow(content, "默认加载点播", Setting.isHomeVodAutoLoad(),
                () -> Setting.putHomeVodAutoLoad(!Setting.isHomeVodAutoLoad()), Setting::isHomeVodAutoLoad, false);
        addTvHomeSwitchRow(content, "锁定首页源", Setting.isHomeSiteLock(),
                () -> Setting.putHomeSiteLock(!Setting.isHomeSiteLock()), Setting::isHomeSiteLock, false);
        addTvHomeSwitchRow(content, "肥猫油管首页推荐兜底", Setting.isYoutubeHomeFallbackEnabled(),
                () -> Setting.putYoutubeHomeFallbackEnabled(!Setting.isYoutubeHomeFallbackEnabled()),
                Setting::isYoutubeHomeFallbackEnabled, false);
        addTvHomeActionRow(content, "首页功能按钮调序", "配置", view -> showHomeButtonDialog());
    }

    private void addTvHomeSwitchRow(android.view.ViewGroup parent, String title, boolean initial,
                                    Runnable action, java.util.function.BooleanSupplier current,
                                    boolean refreshHistory) {
        android.widget.LinearLayout row = new android.widget.LinearLayout(this);
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(8, 16, 8, 16);
        row.setBackgroundResource(android.R.drawable.list_selector_background);
        android.widget.TextView name = new android.widget.TextView(this);
        name.setText(title);
        name.setTextColor(android.graphics.Color.WHITE);
        name.setTextSize(18);
        name.setLayoutParams(new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        android.widget.TextView value = new android.widget.TextView(this);
        value.setText(PersonalSettings.label(initial));
        value.setTextColor(android.graphics.Color.WHITE);
        value.setTextSize(18);
        row.addView(name);
        row.addView(value);
        android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(-1, -2);
        params.topMargin = 16;
        row.setLayoutParams(params);
        row.setFocusable(true);
        row.setOnClickListener(v -> {
            action.run();
            value.setText(PersonalSettings.label(current.getAsBoolean()));
            if (refreshHistory) com.fongmi.android.tv.event.RefreshEvent.history();
            com.fongmi.android.tv.event.RefreshEvent.home();
        });
        parent.addView(row);
    }

    private void addTvHomeActionRow(android.view.ViewGroup parent, String title, String valueText,
                                    android.view.View.OnClickListener listener) {
        android.widget.LinearLayout row = new android.widget.LinearLayout(this);
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(8, 16, 8, 16);
        row.setBackgroundResource(android.R.drawable.list_selector_background);
        android.widget.TextView name = new android.widget.TextView(this);
        name.setText(title);
        name.setTextColor(android.graphics.Color.WHITE);
        name.setTextSize(18);
        name.setLayoutParams(new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        android.widget.TextView value = new android.widget.TextView(this);
        value.setText(valueText);
        value.setTextColor(android.graphics.Color.WHITE);
        value.setTextSize(18);
        row.addView(name);
        row.addView(value);
        android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(-1, -2);
        params.topMargin = 16;
        row.setLayoutParams(params);
        row.setFocusable(true);
        row.setOnClickListener(listener);
        parent.addView(row);
    }

    private void showHomeButtonDialog() {
        try {
            Class<?> dialog = Class.forName("com.fongmi.android.tv.ui.dialog.HomeButtonDialog");
            Class<?> activity = Class.forName("androidx.fragment.app.FragmentActivity");
            dialog.getMethod("show", activity, Runnable.class)
                    .invoke(null, this, (Runnable) com.fongmi.android.tv.event.RefreshEvent::home);
        } catch (Throwable error) {
            android.widget.Toast.makeText(this, "首页按钮设置暂不可用", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

"""
        pos = t.rfind("\n}")
        if pos < 0:
            raise SystemExit("[tv-home] PersonalSettingActivity class end missing")
        t = t[:pos] + addition + t[pos:]
    write(rel, t)


def main() -> None:
    patch_setting()
    patch_home_activity()
    patch_title_view()
    patch_personal_settings()
    print("[tv-home] TV home preferences and button ordering injected")


if __name__ == "__main__":
    main()
