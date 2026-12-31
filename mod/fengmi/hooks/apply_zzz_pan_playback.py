#!/usr/bin/env python3
"""Repair pan-first search and direct-source selection for FongMi/TV 5.8.9."""
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.pan-playback-priority"


def get(rel):
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit("[pan-playback] missing " + rel)
    return path, path.read_text(encoding="utf-8")


def once(text, old, new, label):
    count = text.count(old)
    if count != 1:
        raise SystemExit("[pan-playback] " + label + " anchor count=" + str(count))
    return text.replace(old, new, 1)


def patch_search_runner():
    rel = "app/src/main/java/com/fongmi/android/tv/model/ViewModelSearchRunner.java"
    path, text = get(rel)
    if MARK in text:
        return
    anchor = """    void stop() {
        nextEpoch();
        cancelFutures();
    }"""
    addition = """    // fengmi.pan-playback-priority: probe sites in priority order and stop at the first match.
    void startFirstMatch(List<Site> sites, Function<Site, Callable<Result>> taskFactory, java.util.function.Predicate<com.fongmi.android.tv.bean.Vod> accept, Consumer<Result> onResult, Consumer<SearchProgress> onProgress) {
        int current = nextEpoch();
        cancelFutures();
        int total = sites.size();
        AtomicInteger completed = new AtomicInteger();
        onProgress.accept(SearchProgress.start(total));
        Future<?> future = Task.largeExecutor().submit(() -> {
            for (Site site : sites) {
                if (epoch.get() != current || Thread.currentThread().isInterrupted()) return;
                long startedAt = System.currentTimeMillis();
                try {
                    Result result = taskFactory.apply(site).call();
                    int count = result == null || result.getList() == null ? 0 : result.getList().size();
                    SiteHealthStore.recordSearch(site, true, count, System.currentTimeMillis() - startedAt, "");
                    if (result != null && result.getList() != null) result.getList().removeIf(item -> !accept.test(item));
                    onProgress.accept(SearchProgress.of(completed.incrementAndGet(), total));
                    if (result != null && !result.getList().isEmpty()) {
                        if (epoch.get() == current) onResult.accept(result);
                        return;
                    }
                } catch (Exception error) {
                    SiteHealthStore.recordSearch(site, false, 0, System.currentTimeMillis() - startedAt, error.getMessage());
                    onProgress.accept(SearchProgress.of(completed.incrementAndGet(), total));
                }
            }
            if (epoch.get() == current) onResult.accept(Result.empty());
        });
        futures.add(future);
    }

""" + anchor
    text = once(text, anchor, addition, "ViewModelSearchRunner")
    text = text.replace("final class ViewModelSearchRunner {", "final class ViewModelSearchRunner { // " + MARK, 1)
    path.write_text(text, encoding="utf-8")


def patch_site_view_model():
    rel = "app/src/main/java/com/fongmi/android/tv/model/SiteViewModel.java"
    path, text = get(rel)
    if MARK in text:
        return
    anchor = """    public void searchContent(List<Site> sites, String keyword, boolean quick) {
        List<Site> targets = sites.stream().filter(site -> !quick || site.isQuickSearch()).toList();
        searches.start(targets, site -> new SearchTask(site, keyword, quick, "1"), search::postValue, searchProgress::postValue);
    }

    // fengmi.pan-playback-priority: use ordered search only for automatic pan fallback.
    public void searchContentFirstMatch(List<Site> sites, String keyword, boolean quick, java.util.function.Predicate<com.fongmi.android.tv.bean.Vod> accept) {
        List<Site> targets = sites.stream().filter(site -> !quick || site.isQuickSearch()).toList();
        searches.startFirstMatch(targets, site -> new SearchTask(site, keyword, quick, "1"), accept, search::postValue, searchProgress::postValue);
    }"""
    replacement = anchor + """

    // fengmi.pan-playback-priority: ordered source probing is used only by automatic fallback.
    public void searchContentFirstMatch(List<Site> sites, String keyword, boolean quick, java.util.function.Predicate<com.fongmi.android.tv.bean.Vod> accept) {
        List<Site> targets = sites.stream().filter(site -> !quick || site.isQuickSearch()).toList();
        searches.startFirstMatch(targets, site -> new SearchTask(site, keyword, quick, "1"), accept, search::postValue, searchProgress::postValue);
    }"""
    text = once(text, anchor, replacement, "SiteViewModel")
    text = text.replace("public class SiteViewModel extends ViewModel {", "public class SiteViewModel extends ViewModel { // " + MARK, 1)
    path.write_text(text, encoding="utf-8")


def patch_data_source():
    rel = "app/src/main/java/com/fongmi/android/tv/playback/vod/VodDataSource.java"
    path, text = get(rel)
    if MARK in text:
        return
    anchor = """    void searchContent(List<Site> sites, String keyword, boolean quick);
}"""
    replacement = """    void searchContent(List<Site> sites, String keyword, boolean quick);

    // fengmi.pan-playback-priority
    default void searchContentFirstMatch(List<Site> sites, String keyword, boolean quick, java.util.function.Predicate<com.fongmi.android.tv.bean.Vod> accept) {
        searchContent(sites, keyword, quick);
    }
}"""
    text = once(text, anchor, replacement, "VodDataSource")
    text = text.replace("public interface VodDataSource {", "public interface VodDataSource { // " + MARK, 1)
    path.write_text(text, encoding="utf-8")


def patch_fallback_policy():
    rel = "app/src/main/java/com/fongmi/android/tv/playback/vod/VodFallbackPolicy.java"
    path, text = get(rel)
    if MARK in text:
        return

    old = """        host.onSearchStarted(keyword);
        dataSource.searchContent(getSearchableSites(), keyword, true);"""
    new = """        host.onSearchStarted(keyword);
        List<Site> sites = getSearchableSites();
        if (autoFallback && com.fongmi.android.tv.setting.Setting.isPlayDirectPanPrefer()) {
            dataSource.searchContentFirstMatch(sites, keyword, true, item -> !mismatch(item));
        } else {
            dataSource.searchContent(sites, keyword, true);
        }"""
    text = once(text, old, new, "VodFallbackPolicy search")

    old = """        List<Vod> items = new ArrayList<>(result.getList());
        items.removeIf(this::mismatch);
        state.setSources(items);"""
    new = """        List<Vod> items = new ArrayList<>(result.getList());
        items.removeIf(this::mismatch);
        items = com.fongmi.android.tv.utils.PanSiteHelper.sortPlaybackVods(items);
        state.setSources(items);"""
    text = once(text, old, new, "VodFallbackPolicy onSearchResult")

    old = """    private List<Site> getSearchableSites() {
        List<Site> sites = new ArrayList<>();
        for (Site site : VodConfig.get().getSites()) if (isPass(site)) sites.add(site);
        return sites;
    }"""
    new = """    private List<Site> getSearchableSites() {
        List<Site> sites = new ArrayList<>();
        for (Site site : VodConfig.get().getSites()) if (isPass(site)) sites.add(site);
        if (com.fongmi.android.tv.setting.Setting.isPlayDirectPanPrefer()) {
            com.fongmi.android.tv.setting.SiteHealthStore.sortSites(sites);
            List<Site> pan = new ArrayList<>();
            List<Site> other = new ArrayList<>();
            for (Site site : sites) {
                (com.fongmi.android.tv.utils.PanSiteHelper.isPanSite(site) ? pan : other).add(site);
            }
            sites.clear();
            sites.addAll(pan);
            sites.addAll(other);
        }
        return sites;
    }"""
    text = once(text, old, new, "VodFallbackPolicy getSearchableSites")

    old = """    private boolean isPass(Site item) {
        if (state.isAutoFallback() && !item.isChangeable()) return false;
        return item.isSearchable();
    }"""
    new = """    private boolean isPass(Site item) {
        if (state.isAutoFallback() && !item.isChangeable()) {
            return com.fongmi.android.tv.setting.Setting.isPlayDirectPanPrefer()
                    && item.isSearchable()
                    && com.fongmi.android.tv.utils.PanSiteHelper.isPanSite(item);
        }
        return item.isSearchable();
    }"""
    text = once(text, old, new, "VodFallbackPolicy isPass")
    text = text.replace("class VodFallbackPolicy {", "class VodFallbackPolicy { // " + MARK, 1)
    path.write_text(text, encoding="utf-8")


def patch_playback_controller():
    rel = "app/src/main/java/com/fongmi/android/tv/playback/vod/VodPlaybackController.java"
    path, text = get(rel)
    if MARK in text:
        return
    anchor = "    private boolean manualEndingTriggered;"
    text = once(text, anchor, anchor + "\n    private boolean panPreferSearchStarted;", "VodPlaybackController field")

    old = """        state.reset();
        clearSkipState();"""
    new = """        state.reset();
        clearSkipState();
        panPreferSearchStarted = false;"""
    text = once(text, old, new, "VodPlaybackController reset")

    old = """        if (result.getList().isEmpty()) detailEmpty(result.hasMsg());
        else detailLoaded(result.getVod());
        host.showDetailMessage(result.getMsg());"""
    new = """        if (result.getList().isEmpty()) detailEmpty(result.hasMsg());
        else {
            detailLoaded(result.getVod());
            if (state.hasFlags()) maybeStartPanPreferSearch(result.getVod());
        }
        host.showDetailMessage(result.getMsg());"""
    text = once(text, old, new, "VodPlaybackController onDetailResult")

    anchor = """    private void updateVod(Vod item) {"""
    method = """    // fengmi.pan-playback-priority: mirror MPV's proactive pan-source search after detail loads.
    private void maybeStartPanPreferSearch(Vod item) {
        if (panPreferSearchStarted || !com.fongmi.android.tv.setting.Setting.isPlayDirectPanPrefer()) return;
        com.fongmi.android.tv.bean.Site current = VodConfig.get().getSite(host.getVodKey());
        if (current.getKey().isEmpty() || com.fongmi.android.tv.utils.PanSiteHelper.isPanSite(current)) return;
        String keyword = host.getVodName();
        if (keyword == null || keyword.trim().isEmpty()) keyword = item == null ? "" : item.getName();
        if (keyword == null || keyword.trim().isEmpty()) return;
        panPreferSearchStarted = true;
        fallbackPolicy.search(keyword.trim(), true);
    }

""" + anchor
    text = once(text, anchor, method, "VodPlaybackController proactive pan search")
    text = text.replace("public class VodPlaybackController {", "public class VodPlaybackController { // " + MARK, 1)
    path.write_text(text, encoding="utf-8")


def patch_tv_collect_fragment():
    rel = "app/src/leanback/java/com/fongmi/android/tv/ui/fragment/CollectFragment.java"
    path, text = get(rel)
    if MARK in text:
        return
    anchor = "    private Collect mCollect;"
    text = once(text, anchor, anchor + "\n    private final List<Vod> mAllVideos = new ArrayList<>();", "TV CollectFragment buffer")

    old = """    public void addVideo(List<Vod> items) {
        items = new java.util.ArrayList<>(items);
        com.fongmi.android.tv.utils.PanSiteHelper.sortPreferredVods(items);
        if (checkLastSize(items) || getActivity() == null || getActivity().isFinishing()) return;
        List<ListRow> rows = new ArrayList<>();
        VodPresenter presenter = new VodPresenter(this);
        for (List<Vod> part : Lists.partition(items, Product.getColumn())) rows.add(createVideoRow(part, presenter));
        mAdapter.addAll(mAdapter.size(), rows);
    }"""
    new = """    public void addVideo(List<Vod> items) {
        if (items == null || items.isEmpty() || getActivity() == null || getActivity().isFinishing()) return;
        int selected = mBinding.recycler.getSelectedPosition();
        mAllVideos.addAll(items);
        com.fongmi.android.tv.utils.PanSiteHelper.sortPreferredVods(mAllVideos);
        mAdapter.clear();
        mLast = null;
        List<ListRow> rows = new ArrayList<>();
        VodPresenter presenter = new VodPresenter(this);
        for (List<Vod> part : Lists.partition(mAllVideos, Product.getColumn())) {
            rows.add(createVideoRow(new ArrayList<>(part), presenter));
        }
        mAdapter.addAll(mAdapter.size(), rows);
        if (mAdapter.size() > 0) mBinding.recycler.setSelectedPosition(Math.min(selected, mAdapter.size() - 1));
    }"""
    text = once(text, old, new, "TV CollectFragment addVideo")
    text = text.replace("public class CollectFragment extends BaseFragment implements CustomScroller.Callback, VodPresenter.OnClickListener {",
                        "public class CollectFragment extends BaseFragment implements CustomScroller.Callback, VodPresenter.OnClickListener { // " + MARK, 1)
    path.write_text(text, encoding="utf-8")


def main():
    patch_search_runner()
    patch_site_view_model()
    patch_data_source()
    patch_fallback_policy()
    patch_playback_controller()
    patch_tv_collect_fragment()
    print("[pan-playback] priority search and accumulated TV results patched")


if __name__ == "__main__":
    main()
