#!/usr/bin/env python3
"""Pan-preference playback ordering for FongMi/TV 5.8.9 (fish-style: sorting only).

The previous port also probed sites "first match only", restricted automatic
fallback to pan sites and started a fallback search right after every detail
load. That made a normal play/history resume jump into the search list and
switch to the first pan source. Fish only sorts the result/source lists, so
this hook now does the same: no extra search, no site filtering.
"""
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


def patch_fallback_policy():
    rel = "app/src/main/java/com/fongmi/android/tv/playback/vod/VodFallbackPolicy.java"
    path, text = get(rel)
    if "sortPlaybackVods(items)" in text:
        return
    old = """        List<Vod> items = new ArrayList<>(result.getList());
        items.removeIf(this::mismatch);
        state.setSources(items);"""
    new = """        List<Vod> items = new ArrayList<>(result.getList());
        items.removeIf(this::mismatch);
        items = com.fongmi.android.tv.utils.PanSiteHelper.sortPlaybackVods(items); // fengmi.pan-playback-priority
        state.setSources(items);"""
    text = once(text, old, new, "VodFallbackPolicy onSearchResult")
    path.write_text(text, encoding="utf-8")


def patch_tv_collect_fragment():
    rel = "app/src/leanback/java/com/fongmi/android/tv/ui/fragment/CollectFragment.java"
    path, text = get(rel)
    if MARK in text:
        return
    anchor = "    private Collect mCollect;"
    if anchor not in text:
        return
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
        int selected = Math.max(0, mBinding.recycler.getSelectedPosition());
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
    if old in text:
        text = once(text, old, new, "TV CollectFragment addVideo")
        text = text.replace("public class CollectFragment extends BaseFragment implements CustomScroller.Callback, VodPresenter.OnClickListener {",
                            "public class CollectFragment extends BaseFragment implements CustomScroller.Callback, VodPresenter.OnClickListener { // " + MARK, 1)
        path.write_text(text, encoding="utf-8")


def main():
    patch_fallback_policy()
    patch_tv_collect_fragment()
    print("[pan-playback] source ordering only (no first-match search / no proactive fallback)")


if __name__ == "__main__":
    main()
