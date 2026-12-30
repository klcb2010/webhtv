#!/usr/bin/env python3
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
HOOK = r"""
    private int mAiRecommendGen = 0;
    private com.fongmi.android.tv.bean.Vod mAiRecommendVod;
    private String mAiRecommendTitle = "";

    private void scheduleAiForDetail(com.fongmi.android.tv.bean.Vod item) {
        if (item == null) return;
        final String rawName = item.getName() == null ? "" : item.getName().trim();
        if (rawName.isEmpty()) return;
        final int gen = ++mAiRecommendGen;
        mAiRecommendVod = item;
        mAiRecommendTitle = rawName;
        int recommendSource = com.fongmi.android.tv.setting.Setting.getRecommendSource();
        boolean needTitleExtract = com.fongmi.android.tv.setting.Setting.isAiTitleExtractionEnabled();
        if (recommendSource == com.fongmi.android.tv.setting.Setting.RECOMMEND_OFF && !needTitleExtract) {
            hideAiRecommendPanel();
            return;
        }
        // 稍晚再请求，避免详情 UI 尚未完成导致 panel 绑定失败
        com.fongmi.android.tv.App.post(() -> {
            if (gen != mAiRecommendGen || isFinishing()) return;
            if (com.fongmi.android.tv.setting.Setting.isAiTitleExtractionEnabled()) {
                com.fongmi.android.tv.utils.Task.execute(() -> {
                    String title = com.fongmi.android.tv.service.AiTitleExtractService.extract(rawName);
                    com.fongmi.android.tv.App.post(() -> {
                        if (gen != mAiRecommendGen || isFinishing()) return;
                        if (title != null && !title.isEmpty() && !title.equals(rawName)) {
                            try { mBinding.name.setText(title); } catch (Throwable ignored) {}
                            mAiRecommendTitle = title;
                        }
                        maybeLoadPersonalRecommend(gen, item, mAiRecommendTitle, 0);
                    });
                });
            } else {
                maybeLoadPersonalRecommend(gen, item, rawName, 0);
            }
        }, 400);
    }


    private void maybeLoadPersonalRecommend(int gen, com.fongmi.android.tv.bean.Vod vod, String title, int attempt) {
        int src = com.fongmi.android.tv.setting.Setting.getRecommendSource();
        if (src == com.fongmi.android.tv.setting.Setting.RECOMMEND_OFF) {
            hideAiRecommendPanel();
            return;
        }
        if (src == com.fongmi.android.tv.setting.Setting.RECOMMEND_DOUBAN
                || src == com.fongmi.android.tv.setting.Setting.RECOMMEND_AUTO) {
            // 豆瓣 或 自动(先豆瓣)；自动模式在豆瓣空结果时再走 AI
            loadDoubanRecommendations(gen, vod, title, attempt);
        } else {
            loadAiRecommendations(gen, vod, title, attempt);
        }
    }

    private void loadDoubanRecommendations(int gen, com.fongmi.android.tv.bean.Vod vod, String title, int attempt) {
        int src0 = com.fongmi.android.tv.setting.Setting.getRecommendSource();
        if (src0 != com.fongmi.android.tv.setting.Setting.RECOMMEND_DOUBAN
                && src0 != com.fongmi.android.tv.setting.Setting.RECOMMEND_AUTO) {
            hideAiRecommendPanel();
            return;
        }
        try {
            if (mBinding.aiRecommendPanel == null) return;
            mBinding.aiRecommendPanel.setVisibility(android.view.View.VISIBLE);
            mBinding.aiRecommendLabel.setText(getString(R.string.personal_recommend_section) + " · " + getString(R.string.ai_recommend_loading_short));
            mBinding.aiRecommendList.removeAllViews();
        } catch (Throwable e) {
            if (attempt < 2) {
                com.fongmi.android.tv.App.post(() -> {
                    if (gen != mAiRecommendGen) return;
                    loadDoubanRecommendations(gen, vod, title, attempt + 1);
                }, 500);
            }
            return;
        }
        final String reqTitle = title == null ? "" : title;
        final com.fongmi.android.tv.bean.Vod reqVod = vod;
        com.fongmi.android.tv.utils.Task.execute(() -> {
            java.util.List<com.fongmi.android.tv.service.AiRecommendService.Item> items = null;
            boolean directorTried = false;
            boolean episodeTried = false;
            for (int i = 0; i < 2; i++) {
                if (gen != mAiRecommendGen) return;
                try {
                    items = com.fongmi.android.tv.service.DoubanRecommendService.load(reqTitle);
                    if (items != null && !items.isEmpty()) break;
                    // MPV-ADD: 豆瓣查不到条目（推送 / 网盘资源）→ 按导演推荐该导演的其它作品
                    if (!directorTried && reqVod != null) {
                        directorTried = true;
                        String dir = "";
                        try { dir = reqVod.getDirector(); } catch (Throwable ignored) {}
                        if (dir != null && !dir.trim().isEmpty()) {
                            items = com.fongmi.android.tv.service.DoubanRecommendService.loadByDirector(dir, reqTitle);
                            com.fongmi.android.tv.utils.ModDebugLog.w("DoubanRecommend", "director fallback " + dir + " -> " + (items == null ? 0 : items.size()));
                            if (items != null && !items.isEmpty()) break;
                        }
                    }
                    // MPV-ADD: 导演字段为空时，用分集标题反查导演（如「01~4K [美人首(一)]」→「美人首」→ 豆瓣 → 导演 → 该导演其它作品）
                    if ((items == null || items.isEmpty()) && !episodeTried && reqVod != null) {
                        episodeTried = true;
                        try {
                            java.util.List<String> kws = com.fongmi.android.tv.service.DoubanRecommendService.episodeKeywords(reqVod);
                            if (kws != null && !kws.isEmpty()) {
                                items = com.fongmi.android.tv.service.DoubanRecommendService.loadByEpisodeKeywords(kws, reqTitle);
                                com.fongmi.android.tv.utils.ModDebugLog.w("DoubanRecommend", "episode fallback " + kws + " -> " + (items == null ? 0 : items.size()));
                                if (items != null && !items.isEmpty()) break;
                            }
                        } catch (Throwable ignored) {}
                    }
                } catch (Exception e) {
                    try { Thread.sleep(500L * (i + 1)); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); return; }
                }
            }
            final java.util.List<com.fongmi.android.tv.service.AiRecommendService.Item> result = items;
            com.fongmi.android.tv.App.post(() -> {
                if (gen != mAiRecommendGen || isFinishing()) return;
                if (result != null && !result.isEmpty()) {
                    bindAiRecommendList(gen, result);
                } else if (com.fongmi.android.tv.setting.Setting.getRecommendSource()
                        == com.fongmi.android.tv.setting.Setting.RECOMMEND_AUTO
                        && com.fongmi.android.tv.setting.Setting.isAiRecommendReady()
                        && isPushTitle(reqTitle)) {
                    // 自动：AI 大模型只给「推送视频且没有片名」兜底，优先级低于豆瓣/导演/分集
                    loadAiRecommendations(gen, vod, title, 0);
                } else {
                    // MPV-ADD: 豆瓣、导演都没有更多作品 → 显示「暂无推荐」，不再报「加载失败」
                    showAiRecommendEmpty(gen);
                }
            });
        });
    }

    private void loadAiRecommendations(int gen, com.fongmi.android.tv.bean.Vod vod, String title, int attempt) {
        int srcAi = com.fongmi.android.tv.setting.Setting.getRecommendSource();
        if (srcAi != com.fongmi.android.tv.setting.Setting.RECOMMEND_AI
                && srcAi != com.fongmi.android.tv.setting.Setting.RECOMMEND_AUTO) {
            hideAiRecommendPanel();
            return;
        }
        // AI 未配置就绪时静默结束，避免空请求/异常干扰播放
        if (!com.fongmi.android.tv.setting.Setting.isAiRecommendReady()) {
            hideAiRecommendPanel();
            return;
        }
        try {
            if (mBinding.aiRecommendPanel == null) return;
            mBinding.aiRecommendPanel.setVisibility(android.view.View.VISIBLE);
            mBinding.aiRecommendLabel.setText(getString(R.string.personal_recommend_section) + " · " + getString(R.string.ai_recommend_loading_short));
            mBinding.aiRecommendList.removeAllViews();
        } catch (Throwable e) {
            // binding 偶发未就绪，延迟再试一次
            if (attempt < 2) {
                com.fongmi.android.tv.App.post(() -> {
                    if (gen != mAiRecommendGen) return;
                    loadAiRecommendations(gen, vod, title, attempt + 1);
                }, 500);
            }
            return;
        }
        final String reqTitle = title == null ? "" : title;
        final com.fongmi.android.tv.bean.Vod reqVod = vod;
        com.fongmi.android.tv.utils.Task.execute(() -> {
            Exception last = null;
            java.util.List<com.fongmi.android.tv.service.AiRecommendService.Item> items = null;
            for (int i = 0; i < 3; i++) {
                if (gen != mAiRecommendGen) return;
                try {
                    items = com.fongmi.android.tv.service.AiRecommendService.load(reqVod, reqTitle);
                    if (items != null && !items.isEmpty()) break;
                } catch (Exception e) {
                    last = e;
                    try { Thread.sleep(600L * (i + 1)); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); return; }
                }
            }
            final java.util.List<com.fongmi.android.tv.service.AiRecommendService.Item> result = items;
            final Exception error = last;
            com.fongmi.android.tv.App.post(() -> {
                if (gen != mAiRecommendGen || isFinishing()) return;
                if (result != null && !result.isEmpty()) {
                    bindAiRecommendList(gen, result);
                } else {
                    // MPV-ADD: AI 也拿不到结果时显示「暂无推荐」，不再显示「加载失败」
                    showAiRecommendEmpty(gen);
                }
            });
        });
    }

    private static boolean isPushTitle(String title) {
        if (title == null) return true;
        String s = title.trim();
        if (s.isEmpty()) return true;
        String low = s.toLowerCase(java.util.Locale.ROOT);
        if (low.startsWith("http") || low.contains("://") || low.contains("pan.") || low.contains("www.")) return true;
        boolean zh = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x4e00 && c <= 0x9fff) { zh = true; break; }
        }
        return !zh && (s.contains(".") || s.contains("/"));
    }

    private void showAiRecommendEmpty(int gen) {
        if (gen != mAiRecommendGen || isFinishing()) return;
        try {
            if (mBinding.aiRecommendPanel == null) return;
            mBinding.aiRecommendPanel.setVisibility(android.view.View.VISIBLE);
            mBinding.aiRecommendLabel.setText(getString(R.string.personal_recommend_section));
            mBinding.aiRecommendList.removeAllViews();
            com.google.android.material.textview.MaterialTextView tv = new com.google.android.material.textview.MaterialTextView(this);
            tv.setText(R.string.ai_recommend_empty);
            styleAiRecommendChip(tv);
            tv.setFocusable(false);
            tv.setClickable(false);
            mBinding.aiRecommendList.addView(tv);
        } catch (Throwable ignored) {
        }
    }

    private void showAiRecommendRetry(int gen, com.fongmi.android.tv.bean.Vod vod, String title, Exception error) {
        try {
            if (mBinding.aiRecommendPanel == null) return;
            mBinding.aiRecommendPanel.setVisibility(android.view.View.VISIBLE);
            mBinding.aiRecommendLabel.setText(getString(R.string.personal_recommend_section) + " · " + getString(R.string.ai_recommend_retry));
            mBinding.aiRecommendList.removeAllViews();
            com.google.android.material.textview.MaterialTextView tv = new com.google.android.material.textview.MaterialTextView(this);
            tv.setText(R.string.ai_recommend_retry_action);
            styleAiRecommendChip(tv);
            tv.setOnClickListener(v -> {
                if (gen != mAiRecommendGen) return;
                loadAiRecommendations(gen, vod, title, 0);
            });
            mBinding.aiRecommendList.addView(tv);
        } catch (Throwable ignored) {
            hideAiRecommendPanel();
        }
    }

    private void bindAiRecommendList(int gen, java.util.List<com.fongmi.android.tv.service.AiRecommendService.Item> items) {
        if (gen != mAiRecommendGen || isFinishing()) return;
        try {
            if (items == null || items.isEmpty()) {
                hideAiRecommendPanel();
                return;
            }
            mBinding.aiRecommendPanel.setVisibility(android.view.View.VISIBLE);
            mBinding.aiRecommendLabel.setText(getString(R.string.personal_recommend_section));
            mBinding.aiRecommendList.removeAllViews();
            float density = getResources().getDisplayMetrics().density;
            int gap = (int) (8 * density);
            int maxW = (int) (200 * density);
            for (com.fongmi.android.tv.service.AiRecommendService.Item it : items) {
                final String clickTitle = it.title == null ? "" : it.title.trim();
                if (clickTitle.isEmpty()) continue;
                com.google.android.material.textview.MaterialTextView tv = new com.google.android.material.textview.MaterialTextView(this);
                String label = clickTitle;
                if (it.year > 0) label += " (" + it.year + ")";
                tv.setText(label);
                styleAiRecommendChip(tv);
                tv.setMaxWidth(maxW);
                tv.setMinWidth((int) (120 * density));
                android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMarginEnd(gap);
                tv.setLayoutParams(lp);
                tv.setOnFocusChangeListener((v, hasFocus) -> {
                    v.setSelected(hasFocus);
                    if (hasFocus && v.getParent() instanceof android.view.View) {
                        android.view.ViewParent parent = v.getParent();
                        while (parent != null && !(parent instanceof android.widget.HorizontalScrollView)) parent = parent.getParent();
                        if (parent instanceof android.widget.HorizontalScrollView) {
                            ((android.widget.HorizontalScrollView) parent).smoothScrollTo(Math.max(0, v.getLeft() - (int)(40 * density)), 0);
                        }
                    }
                });
                tv.setOnClickListener(v -> {
                    try { saveHistory(); } catch (Throwable ignored) {}
                    try { player().stop(); } catch (Throwable ignored) {}
                    try { player().clear(); } catch (Throwable ignored) {}
                    com.fongmi.android.tv.ui.activity.SearchActivity.start(VideoActivity.this, clickTitle);
                });
                mBinding.aiRecommendList.addView(tv);
            }
            if (mBinding.aiRecommendList.getChildCount() == 0) {
                showAiRecommendEmpty(gen);
                return;
            }
            mBinding.aiRecommendPanel.setFocusable(false);
            mBinding.aiRecommendScroll.setFocusable(true);
            mBinding.aiRecommendScroll.setDescendantFocusability(android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS);
            mBinding.aiRecommendList.setFocusable(false);
            mBinding.aiRecommendList.setDescendantFocusability(android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS);
            wireFlagToAiFocus();
            com.fongmi.android.tv.App.post(this::wireFlagToAiFocus, 300);
            com.fongmi.android.tv.App.post(this::wireFlagToAiFocus, 800);
        } catch (Throwable ignored) {
            hideAiRecommendPanel();
        }
    }

    private void styleAiRecommendChip(com.google.android.material.textview.MaterialTextView tv) {
        try {
            int margin = com.fongmi.android.tv.utils.ResUtil.dp2px(8);
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, margin, 0);
            tv.setLayoutParams(lp);
            tv.setGravity(android.view.Gravity.CENTER);
            tv.setSingleLine(true);
            tv.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
            tv.setMarqueeRepeatLimit(-1);
            tv.setClickable(true);
            tv.setFocusable(true);
            boolean leanback = false;
            try { leanback = com.fongmi.android.tv.utils.Util.isLeanback(); } catch (Throwable ignored) {}
            // 用 getIdentifier，避免 mobile/leanback 资源 ID 在编译期互相不存在
            String pkg = getPackageName();
            if (leanback) {
                tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
                tv.setFocusableInTouchMode(true);
                int bg = getResources().getIdentifier("selector_video_item", "drawable", pkg);
                if (bg == 0) bg = getResources().getIdentifier("selector_item", "drawable", pkg);
                if (bg != 0) tv.setBackgroundResource(bg);
                int colorId = getResources().getIdentifier("text", "color", pkg);
                if (colorId != 0) {
                    try { tv.setTextColor(getResources().getColorStateList(colorId, getTheme())); }
                    catch (Throwable e) { tv.setTextColor(0xFFFFFFFF); }
                } else {
                    tv.setTextColor(0xFFFFFFFF);
                }
            } else {
                tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
                int bg = getResources().getIdentifier("shape_video_item", "drawable", pkg);
                if (bg == 0) bg = getResources().getIdentifier("selector_video_item", "drawable", pkg);
                if (bg != 0) tv.setBackgroundResource(bg);
                int colorId = getResources().getIdentifier("selector_video_text", "color", pkg);
                if (colorId == 0) colorId = getResources().getIdentifier("text", "color", pkg);
                if (colorId != 0) {
                    try { tv.setTextColor(getResources().getColorStateList(colorId, getTheme())); }
                    catch (Throwable e) { tv.setTextColor(0xFFFFFFFF); }
                } else {
                    tv.setTextColor(0xFFFFFFFF);
                }
            }
        } catch (Throwable ignored) {}
    }

    private void wireFlagToAiFocus() {
        try {
            if (!com.fongmi.android.tv.utils.Util.isLeanback()) return;
            if (mBinding.aiRecommendPanel == null
                    || mBinding.aiRecommendPanel.getVisibility() != android.view.View.VISIBLE
                    || mBinding.aiRecommendList == null
                    || mBinding.aiRecommendList.getChildCount() == 0
                    || mBinding.aiRecommendScroll == null) return;
            int aiId = mBinding.aiRecommendScroll.getId();
            android.view.View firstAi = mBinding.aiRecommendList.getChildAt(0);

            // 上游顺序：flag → quality → array(集数分组) → episode
            // AI 插在线路下方：flag ↓ → AI；集数 ↑ 先到分组，分组 ↑ 再到 AI
            android.view.View flagView = mBinding.getRoot().findViewById(R.id.flag);
            if (flagView != null) {
                flagView.setNextFocusDownId(aiId);
                firstAi.setNextFocusUpId(flagView.getId());
                mBinding.aiRecommendScroll.setNextFocusUpId(flagView.getId());
                installKeyToAi(flagView, android.view.KeyEvent.KEYCODE_DPAD_DOWN);
            }

            android.view.View arrayView = null;
            try {
                int arrayId = getResources().getIdentifier("array", "id", getPackageName());
                if (arrayId != 0) arrayView = mBinding.getRoot().findViewById(arrayId);
            } catch (Throwable ignored) {}
            boolean arrayVisible = arrayView != null
                    && arrayView.getVisibility() == android.view.View.VISIBLE
                    && arrayView.getWidth() > 0;

            java.util.List<android.view.View> episodeViews = new java.util.ArrayList<>();
            try {
                android.view.View ep = mBinding.getRoot().findViewById(R.id.episode);
                if (ep != null) episodeViews.add(ep);
            } catch (Throwable ignored) {}
            try {
                int gridId = getResources().getIdentifier("episodeGrid", "id", getPackageName());
                if (gridId != 0) {
                    android.view.View ep2 = mBinding.getRoot().findViewById(gridId);
                    if (ep2 != null) episodeViews.add(ep2);
                }
            } catch (Throwable ignored) {}

            if (arrayVisible) {
                // 集数「上」→ 分组；分组「上」→ AI；不拦截集数上键，避免回不去 1-20
                for (android.view.View ep : episodeViews) {
                    if (ep.getVisibility() != android.view.View.VISIBLE) continue;
                    ep.setNextFocusUpId(arrayView.getId());
                    // 明确不装 UP 拦截
                }
                arrayView.setNextFocusUpId(aiId);
                arrayView.setNextFocusDownId(episodeViews.isEmpty() ? aiId : episodeViews.get(0).getId());
                firstAi.setNextFocusDownId(arrayView.getId());
                mBinding.aiRecommendScroll.setNextFocusDownId(arrayView.getId());
                installKeyToAi(arrayView, android.view.KeyEvent.KEYCODE_DPAD_UP);
            } else {
                // 无分组时：集数「上」→ AI
                for (android.view.View ep : episodeViews) {
                    if (ep.getVisibility() != android.view.View.VISIBLE) continue;
                    ep.setNextFocusUpId(aiId);
                    firstAi.setNextFocusDownId(ep.getId());
                    mBinding.aiRecommendScroll.setNextFocusDownId(ep.getId());
                    installKeyToAi(ep, android.view.KeyEvent.KEYCODE_DPAD_UP);
                }
            }

            mBinding.aiRecommendScroll.setFocusable(true);
            mBinding.aiRecommendScroll.setDescendantFocusability(android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS);
            mBinding.aiRecommendList.setDescendantFocusability(android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS);
        } catch (Throwable ignored) {}
    }

    private void installKeyToAi(android.view.View host, int keyCodeWanted) {
        try {
            Class<?> bgvCls = Class.forName("androidx.leanback.widget.BaseGridView");
            if (bgvCls.isInstance(host)) {
                Class<?> keyCls = Class.forName("androidx.leanback.widget.BaseGridView$OnKeyInterceptListener");
                final int want = keyCodeWanted;
                Object keyListener = java.lang.reflect.Proxy.newProxyInstance(
                        keyCls.getClassLoader(),
                        new Class[]{keyCls},
                        (proxy, method, args) -> {
                            if (!"onInterceptKeyEvent".equals(method.getName())) return false;
                            android.view.KeyEvent event = (android.view.KeyEvent) args[0];
                            if (event.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
                            if (event.getKeyCode() != want) return false;
                            try {
                                if (mBinding.aiRecommendList != null && mBinding.aiRecommendList.getChildCount() > 0) {
                                    mBinding.aiRecommendList.getChildAt(0).requestFocus();
                                    return true;
                                }
                            } catch (Throwable ignored) {}
                            return false;
                        });
                bgvCls.getMethod("setOnKeyInterceptListener", keyCls).invoke(host, keyListener);
                return;
            }
        } catch (Throwable ignored) {}
        try {
            if (host instanceof androidx.recyclerview.widget.RecyclerView) {
                final int want = keyCodeWanted;
                host.setOnKeyListener((v, keyCode, event) -> {
                    if (event.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
                    if (keyCode != want) return false;
                    try {
                        if (mBinding.aiRecommendList != null && mBinding.aiRecommendList.getChildCount() > 0) {
                            mBinding.aiRecommendList.getChildAt(0).requestFocus();
                            return true;
                        }
                    } catch (Throwable ignored) {}
                    return false;
                });
            }
        } catch (Throwable ignored) {}
    }

    private void hideAiRecommendPanel() {
        try {
            if (mBinding.aiRecommendPanel != null) mBinding.aiRecommendPanel.setVisibility(android.view.View.GONE);
        } catch (Throwable ignored) {
        }
    }
"""

def patch(rel, transform):
    p = ROOT / rel
    if not p.is_file(): raise SystemExit("[recommend] missing " + rel)
    old = p.read_text(encoding="utf-8")
    new = transform(old)
    if new != old:
        p.write_text(new, encoding="utf-8")
        print("[recommend] patched", rel)

def patch_setting(text):
    if "getRecommendSource()" in text: return text
    anchor = "public class Setting {\n"
    if text.count(anchor) != 1: raise SystemExit("[recommend] Setting class anchor mismatch")
    code = """
    public static final int RECOMMEND_OFF = 0;
    public static final int RECOMMEND_AI = 1;
    public static final int RECOMMEND_DOUBAN = 2;
    public static final int RECOMMEND_AUTO = 3;

    public static com.fongmi.android.tv.bean.AiConfig getAiConfig() {
        return com.fongmi.android.tv.bean.AiConfig.objectFrom(com.github.catvod.utils.Prefers.getString("ai_config"));
    }

    public static void putAiConfig(com.fongmi.android.tv.bean.AiConfig config) {
        com.github.catvod.utils.Prefers.put("ai_config", config == null ? new com.fongmi.android.tv.bean.AiConfig().sanitize().toJson() : config.sanitize().toJson());
    }

    public static boolean isAiTitleExtractionEnabled() { return getAiConfig().isTitleExtractionEnabled(); }
    public static boolean isAiRecommendReady() { return getAiConfig().isReady(); }

    public static int getRecommendSource() {
        int value = com.github.catvod.utils.Prefers.getInt("recommend_source", RECOMMEND_OFF);
        return value >= RECOMMEND_OFF && value <= RECOMMEND_AUTO ? value : RECOMMEND_DOUBAN;
    }

    public static void putRecommendSource(int value) {
        if (value < RECOMMEND_OFF || value > RECOMMEND_AUTO) value = RECOMMEND_OFF;
        com.github.catvod.utils.Prefers.put("recommend_source", value);
        com.fongmi.android.tv.bean.AiConfig config = getAiConfig();
        config.setRecommendation(value == RECOMMEND_AI || value == RECOMMEND_AUTO);
        putAiConfig(config);
    }

"""
    return text.replace(anchor, anchor + code, 1)

patch("app/src/main/java/com/fongmi/android/tv/setting/Setting.java", patch_setting)

def patch_activity(rel):
    p = ROOT / rel
    if not p.is_file(): raise SystemExit("[recommend] missing " + rel)
    text = p.read_text(encoding="utf-8")
    if "scheduleAiForDetail" in text: return text
    start = text.find("public void renderDetail(Vod item, History history) {")
    if start < 0: raise SystemExit("[recommend] renderDetail anchor missing: " + rel)
    brace = text.find("{", start)
    depth = 0
    end = -1
    for i in range(brace, len(text)):
        if text[i] == "{": depth += 1
        elif text[i] == "}":
            depth -= 1
            if depth == 0:
                end = i
                break
    if end < 0: raise SystemExit("[recommend] renderDetail braces invalid: " + rel)
    text = text[:end] + "\n        scheduleAiForDetail(item);\n    " + text[end:]
    pos = text.rfind("}")
    if pos < 0: raise SystemExit("[recommend] class end missing: " + rel)
    text = text[:pos] + HOOK + "\n" + text[pos:]
    return text


PANEL = """            <androidx.appcompat.widget.LinearLayoutCompat
                android:id="@+id/aiRecommendPanel"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginBottom="16dp"
                android:orientation="vertical"
                android:visibility="gone">

                <com.google.android.material.textview.MaterialTextView
                    android:id="@+id/aiRecommendLabel"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginStart="24dp"
                    android:layout_marginBottom="8dp"
                    android:text="@string/personal_recommend_section"
                    android:textColor="@color/white"
                    android:textSize="16sp" />

                <HorizontalScrollView
                    android:id="@+id/aiRecommendScroll"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:clipChildren="false"
                    android:clipToPadding="false"
                    android:fillViewport="false"
                    android:overScrollMode="never"
                    android:paddingStart="24dp"
                    android:paddingEnd="24dp"
                    android:scrollbars="none">

                    <androidx.appcompat.widget.LinearLayoutCompat
                        android:id="@+id/aiRecommendList"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:orientation="horizontal" />
                </HorizontalScrollView>
            </androidx.appcompat.widget.LinearLayoutCompat>

"""

def patch_recommend_layout(rel, anchor):
    path = ROOT / rel
    text = path.read_text(encoding="utf-8")
    if "aiRecommendPanel" in text:
        print("[recommend] layout already patched", rel)
        return
    if text.count(anchor) != 1:
        raise SystemExit("[recommend] layout anchor mismatch: " + rel)
    path.write_text(text.replace(anchor, PANEL + anchor, 1), encoding="utf-8")
    print("[recommend] layout patched", rel)

patch_recommend_layout(
    "app/src/mobile/res/layout/activity_video.xml",
    '                    <com.google.android.material.textview.MaterialTextView\n                        android:id="@+id/quality_text"',
)
patch_recommend_layout(
    "app/src/leanback/res/layout/activity_video.xml",
    '            <androidx.leanback.widget.HorizontalGridView\n                android:id="@+id/quality"',
)

for rel in [
    "app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
    "app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java",
]:
    path = ROOT / rel
    old_text = path.read_text(encoding="utf-8")
    new_text = patch_activity(rel)
    if new_text != old_text:
        path.write_text(new_text, encoding="utf-8")
        print("[recommend] patched", rel)

print("[recommend] Douban/AI recommendation hook applied")
