#!/usr/bin/env python3
"""Port MPV search-thread safeguards to the pinned FongMi/TV 5.8.9 baseline.

Keeps upstream ViewModelSearchRunner and CatVod's shared largeExecutor; adds
per-site health accounting and observable aggregate progress without replacing
the search execution architecture.
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
JAVA = ROOT / "app/src/main/java/com/fongmi/android/tv/model"
RUNNER = JAVA / "ViewModelSearchRunner.java"
VIEW_MODEL = JAVA / "SiteViewModel.java"
PROGRESS = JAVA / "SearchProgress.java"
FRAGMENT = ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/fragment/CollectFragment.java"
ADAPTER = ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/adapter/CollectAdapter.java"

RUNNER_SOURCE = r'''package com.fongmi.android.tv.model;

import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.setting.SiteHealthStore;
import com.fongmi.android.tv.utils.Task;
import com.google.common.util.concurrent.FluentFuture;
import com.google.common.util.concurrent.MoreExecutors;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;

final class ViewModelSearchRunner {

    private final List<Future<?>> futures;
    private final AtomicInteger epoch;

    ViewModelSearchRunner() {
        futures = new CopyOnWriteArrayList<>();
        epoch = new AtomicInteger(0);
    }

    void start(List<Site> sites, Function<Site, Callable<Result>> taskFactory, Consumer<Result> onResult, Consumer<SearchProgress> onProgress) {
        int current = nextEpoch();
        cancelFutures();
        AtomicInteger completed = new AtomicInteger();
        int total = sites.size();
        onProgress.accept(SearchProgress.start(total));
        sites.forEach(site -> execute(site, taskFactory.apply(site), current, completed, total, onResult, onProgress));
    }

    void stop() {
        nextEpoch();
        cancelFutures();
    }

    private int nextEpoch() {
        return epoch.incrementAndGet();
    }

    private void cancelFutures() {
        futures.forEach(future -> future.cancel(true));
        futures.clear();
    }

    private void execute(Site site, Callable<Result> callable, int current, AtomicInteger completed, int total, Consumer<Result> onResult, Consumer<SearchProgress> onProgress) {
        long startedAt = System.currentTimeMillis();
        FluentFuture<Result> future = FluentFuture.from(Task.largeExecutor().submit(callable)).withTimeout(Constant.TIMEOUT_SEARCH, TimeUnit.MILLISECONDS, Task.scheduler());
        futures.add(future);
        future.addCallback(Task.callback(
                result -> {
                    if (epoch.get() != current) return;
                    int count = result == null || result.getList() == null ? 0 : result.getList().size();
                    SiteHealthStore.recordSearch(site, true, count, System.currentTimeMillis() - startedAt, "");
                    onResult.accept(result);
                    onProgress.accept(SearchProgress.of(completed.incrementAndGet(), total));
                },
                error -> {
                    if (epoch.get() != current) return;
                    if (!(error instanceof CancellationException)) {
                        SiteHealthStore.recordSearch(site, false, 0, System.currentTimeMillis() - startedAt, error.getMessage());
                    }
                    onProgress.accept(SearchProgress.of(completed.incrementAndGet(), total));
                }
        ), MoreExecutors.directExecutor());
    }
}
'''

PROGRESS_SOURCE = r'''package com.fongmi.android.tv.model;

public record SearchProgress(int current, int total, boolean finished) {

    public SearchProgress {
        total = Math.max(0, total);
        current = Math.max(0, Math.min(current, total));
        finished = finished || current >= total;
    }

    public static SearchProgress start(int total) {
        return new SearchProgress(0, total, total == 0);
    }

    public static SearchProgress of(int current, int total) {
        return new SearchProgress(current, total, current >= total);
    }
}
'''

def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"[search-thread] ERROR: {label} anchor count={count}")
    return text.replace(old, new, 1)

def patch_runner() -> None:
    text = RUNNER.read_text(encoding="utf-8")
    if "SiteHealthStore.recordSearch" in text and "Consumer<SearchProgress> onProgress" in text:
        print("[search-thread] ViewModelSearchRunner already patched")
        return
    if "final class ViewModelSearchRunner" not in text or "Task.largeExecutor()" not in text:
        raise SystemExit("[search-thread] ERROR: unexpected ViewModelSearchRunner baseline")
    RUNNER.write_text(RUNNER_SOURCE, encoding="utf-8")
    print("[search-thread] bounded parallel runner + timeout/cancel/health/progress installed")

def patch_view_model() -> None:
    text = VIEW_MODEL.read_text(encoding="utf-8")
    if "getSearchProgress()" in text and "searchProgress::postValue" in text:
        print("[search-thread] SiteViewModel already patched")
        return
    text = replace_once(
        text,
        "import com.fongmi.android.tv.event.RefreshEvent;\n",
        "import com.fongmi.android.tv.event.RefreshEvent;\nimport com.fongmi.android.tv.model.SearchProgress;\n",
        "SiteViewModel imports",
    )
    text = replace_once(
        text,
        "    private final MutableLiveData<Result> action;\n",
        "    private final MutableLiveData<Result> action;\n    private final MutableLiveData<SearchProgress> searchProgress;\n",
        "SiteViewModel fields",
    )
    text = replace_once(
        text,
        "        action = new MutableLiveData<>();\n",
        "        action = new MutableLiveData<>();\n        searchProgress = new MutableLiveData<>();\n",
        "SiteViewModel constructor",
    )
    text = replace_once(
        text,
        "    public LiveData<Result> getAction() {\n        return action;\n    }\n",
        "    public LiveData<Result> getAction() {\n        return action;\n    }\n\n    public LiveData<SearchProgress> getSearchProgress() {\n        return searchProgress;\n    }\n",
        "SiteViewModel accessors",
    )
    text = replace_once(
        text,
        "        action.setValue(null);\n",
        "        action.setValue(null);\n        searchProgress.setValue(null);\n",
        "SiteViewModel init",
    )
    text = replace_once(
        text,
        '        searches.start(sites, site -> new SearchTask(site, keyword, quick, "1"), search::postValue);\n',
        '        List<Site> targets = sites.stream().filter(site -> !quick || site.isQuickSearch()).toList();\n        searches.start(targets, site -> new SearchTask(site, keyword, quick, "1"), search::postValue, searchProgress::postValue);\n',
        "SiteViewModel multi-site search",
    )
    VIEW_MODEL.write_text(text, encoding="utf-8")
    print("[search-thread] SiteViewModel progress state wired")

def patch_fragment() -> None:
    text = FRAGMENT.read_text(encoding="utf-8")
    if "getSearchProgress().observe" in text:
        print("[search-thread] CollectFragment already patched")
        return
    text = replace_once(
        text,
        "import com.fongmi.android.tv.model.SiteViewModel;\n",
        "import com.fongmi.android.tv.model.SearchProgress;\nimport com.fongmi.android.tv.model.SiteViewModel;\n",
        "CollectFragment imports",
    )
    text = replace_once(
        text,
        "        mViewModel.getSearch().observe(this, this::setCollect);\n",
        "        mViewModel.getSearch().observe(this, this::setCollect);\n        mViewModel.getSearchProgress().observe(this, this::setSearchProgress);\n",
        "CollectFragment observers",
    )
    anchor = "    private void setSearch(Result result) {\n"
    method = '''    private void setSearchProgress(SearchProgress progress) {
        if (progress != null) mCollectAdapter.setProgress(progress.current(), progress.total());
    }

'''
    text = replace_once(text, anchor, method + anchor, "CollectFragment progress method")
    FRAGMENT.write_text(text, encoding="utf-8")
    print("[search-thread] mobile collection progress observer wired")

def patch_adapter() -> None:
    text = ADAPTER.read_text(encoding="utf-8")
    if "setProgress(int current, int total)" in text:
        print("[search-thread] CollectAdapter already patched")
        return
    text = replace_once(
        text,
        "    private final OnClickListener listener;\n",
        "    private final OnClickListener listener;\n    private int progressCurrent;\n    private int progressTotal;\n",
        "CollectAdapter fields",
    )
    text = replace_once(
        text,
        "    public int getPosition() {\n",
        '''    public void setProgress(int current, int total) {
        progressTotal = Math.max(0, total);
        progressCurrent = Math.max(0, Math.min(current, progressTotal));
        if (getItemCount() > 0) notifyItemChanged(0);
    }

    public int getPosition() {
''',
        "CollectAdapter progress method",
    )
    text = replace_once(
        text,
        "        holder.binding.text.setText(item.getSite().getName());\n",
        '        boolean all = "all".equals(item.getSite().getKey());\n        holder.binding.text.setText(all && progressTotal > 0 ? item.getSite().getName() + " " + progressCurrent + "/" + progressTotal : item.getSite().getName());\n',
        "CollectAdapter label",
    )
    ADAPTER.write_text(text, encoding="utf-8")
    print("[search-thread] mobile aggregate tab progress label wired")


def patch_app_search_threads() -> None:
    app = ROOT / "app/src/main/java/com/fongmi/android/tv/App.java"
    if not app.is_file():
        raise SystemExit("[search-thread] ERROR: missing App.java")
    text = app.read_text(encoding="utf-8")
    marker = "// fengmi.search-thread"
    if marker in text:
        print("[search-thread] startup thread count already initialized")
        return
    call = "        com.fongmi.android.tv.utils.Task.newSearchExecutor(com.fongmi.android.tv.setting.Setting.getSearchThread()); // fengmi.search-thread\n"
    anchor = "        com.fongmi.android.tv.utils.ModDebugLog.init(this); // fengmi.mod-debuglogs\n"
    if anchor not in text:
        anchor = "        initRuntime();\n"
    if text.count(anchor) != 1:
        raise SystemExit("[search-thread] ERROR: App startup anchor missing or ambiguous")
    app.write_text(text.replace(anchor, anchor + call, 1), encoding="utf-8")
    print("[search-thread] configured search executor restored at startup")

def main() -> None:
    for path in (RUNNER, VIEW_MODEL, FRAGMENT, ADAPTER):
        if not path.is_file():
            raise SystemExit(f"[search-thread] ERROR: missing expected source: {path}")
    patch_runner()
    PROGRESS.write_text(PROGRESS_SOURCE, encoding="utf-8")
    print("[search-thread] SearchProgress.java installed")
    patch_view_model()
    patch_fragment()
    patch_adapter()
    patch_app_search_threads()

if __name__ == "__main__":
    main()
