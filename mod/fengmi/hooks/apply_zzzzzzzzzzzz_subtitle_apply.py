#!/usr/bin/env python3
"""fengmi: 外挂字幕（射手 assrt）挂载链路收尾。

问题：
  1) 射手字幕选中后一直转圈 —— 下载/详情回调丢失时界面永远停在进度圈；
  2) 字幕挂上去后轨列表里看不到（或没被选中）。

这里做三件事（只改这一条链路，不动其它逻辑）：
  a) SubtitleSearchDialog.applySub(Sub) 改为走 ExternalSubtitleApplier（挂载 + 之后多次
     扫描文本轨并主动选中外挂轨 + 写 mod.log），并在 not-current-player 时也收起进度圈；
  b) showProgress() 之后挂 20s 看门狗（progressWatchdog），到点仍停在进度圈就恢复结果列表并提示；
  c) SubtitleApi：加下载/详情日志，并把 assrt 文件下载地址 http://file0|file1.assrt.net 规范成 https。
"""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.subtitle-apply"


def patch(rel: str, replacements, label: str) -> None:
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit(f"[subtitle-apply] missing {rel}")
    text = path.read_text(encoding="utf-8")
    if MARK in text:
        print(f"[subtitle-apply] already patched {label}")
        return
    for old, new in replacements:
        count = text.count(old)
        if count != 1:
            raise SystemExit(f"[subtitle-apply] {label}: anchor count={count} :: {old[:60]!r}")
        text = text.replace(old, new, 1)
    path.write_text(text, encoding="utf-8")
    print(f"[subtitle-apply] patched {label}")


def patch_dialog() -> None:
    rel = "app/src/main/java/com/fongmi/android/tv/ui/dialog/SubtitleSearchDialog.java"
    field_old = "    private int nextPos;\n"
    field_new = """    private int nextPos;
    // fengmi.subtitle-apply: 进度圈看门狗（首次 showProgress 时惰性创建）
    private Runnable progressWatchdog;
"""

    progress_old = """    private void showProgress() {
        binding.recycler.setVisibility(GONE);
        binding.progress.setVisibility(VISIBLE);
    }
"""
    progress_new = """    private void showProgress() {
        binding.recycler.setVisibility(GONE);
        binding.progress.setVisibility(VISIBLE);
        // """ + MARK + """: 20s 看门狗，超过还没成功/失败回调就收尾，避免一直转圈
        if (progressWatchdog == null) progressWatchdog = () -> {
            try {
                if (binding == null || binding.progress.getVisibility() != VISIBLE) return;
                com.fongmi.android.tv.utils.ModDebugLog.w("SubtitleApply", "progress watchdog fired keyword=" + keyword + " items=" + adapter.getItemCount());
                showResults(adapter.getItemCount() == 0);
                com.fongmi.android.tv.utils.Notify.show("字幕加载超时，请重试");
            } catch (Throwable ignored) {
            }
        };
        com.fongmi.android.tv.App.post(progressWatchdog, 20000L);
    }
"""

    results_old = """    private void showResults(boolean empty) {
        binding.progress.setVisibility(GONE);
"""
    results_new = """    private void showResults(boolean empty) {
        if (progressWatchdog != null) com.fongmi.android.tv.App.removeCallbacks(progressWatchdog); // """ + MARK + """
        binding.progress.setVisibility(GONE);
"""

    detail_old = """        SubtitleApi.detail(item.getId(), this::showItems, this::onError);
"""
    detail_new = """        com.fongmi.android.tv.utils.ModDebugLog.i("SubtitleApply", "detail start id=" + item.getId() + " name=" + item.getName()); // """ + MARK + """
        SubtitleApi.detail(item.getId(), items -> {
            com.fongmi.android.tv.utils.ModDebugLog.i("SubtitleApply", "detail done items=" + (items == null ? -1 : items.size()));
            showItems(items);
        }, e -> {
            com.fongmi.android.tv.utils.ModDebugLog.w("SubtitleApply", "detail error: " + e);
            onError(e);
        });
"""

    apply_old = """    private void applySub(Sub sub) {
        if (!PlaybackDialog.isCurrentPlayer(this, player)) return;
        player.setSub(sub);
        dismiss();
    }
"""
    apply_new = """    private void applySub(Sub sub) {
        if (!PlaybackDialog.isCurrentPlayer(this, player)) {
            com.fongmi.android.tv.utils.ModDebugLog.w("SubtitleApply", "applySub skipped: player not current"); // """ + MARK + """
            showResults(adapter.getItemCount() == 0);
            return;
        }
        com.fongmi.android.tv.player.subtitle.ExternalSubtitleApplier.apply(player, sub, "assrt"); // """ + MARK + """
        dismiss();
    }
"""

    download_old = """        SubtitleApi.loadSubtitle(item, this::showDownloaded, this::onError);
"""
    download_new = """        com.fongmi.android.tv.utils.ModDebugLog.i("SubtitleApply", "download start name=" + item.getName() + " zip=" + item.isZip() + " url=" + item.getUrl()); // """ + MARK + """
        SubtitleApi.loadSubtitle(item, items -> {
            com.fongmi.android.tv.utils.ModDebugLog.i("SubtitleApply", "download done items=" + (items == null ? -1 : items.size()));
            showDownloaded(items);
        }, e -> {
            com.fongmi.android.tv.utils.ModDebugLog.w("SubtitleApply", "download error: " + e);
            onError(e);
        });
"""

    error_old = """    private void onError(Exception e) {
        showResults(adapter.getItemCount() == 0);
"""
    error_new = """    private void onError(Exception e) {
        com.fongmi.android.tv.utils.ModDebugLog.w("SubtitleApply", "onError: " + e); // """ + MARK + """
        showResults(adapter.getItemCount() == 0);
"""

    patch(rel, [
        (field_old, field_new),
        (progress_old, progress_new),
        (results_old, results_new),
        (detail_old, detail_new),
        (apply_old, apply_new),
        (download_old, download_new),
        (error_old, error_new),
    ], "SubtitleSearchDialog")


def patch_api() -> None:
    rel = "app/src/main/java/com/fongmi/android/tv/api/SubtitleApi.java"

    load_old = """        int requestId = begin();
        Download task = SubtitleArchive.createDownload(item.getName(), item.getUrl()).tag(TAG);
"""
    load_new = """        int requestId = begin();
        com.fongmi.android.tv.utils.ModDebugLog.i("SubtitleApi", "loadSubtitle id=" + item.getId() + " zip=" + item.isZip() + " name=" + item.getName() + " url=" + item.getUrl()); // """ + MARK + """
        Download task = SubtitleArchive.createDownload(item.getName(), item.getUrl()).tag(TAG);
"""

    add_old = """    private static void addDetailItem(List<SubtitleSearchItem> items, AssrtResponse.Subtitle subtitle, String name, String url) {
        if (!SubtitleArchive.isSupported(name, url)) return;
        items.add(SubtitleSearchItem.from(subtitle.getId(), name, url, subtitle.getLanguage()));
    }
"""
    add_new = """    private static void addDetailItem(List<SubtitleSearchItem> items, AssrtResponse.Subtitle subtitle, String name, String url) {
        if (!SubtitleArchive.isSupported(name, url)) return;
        url = normalizeAssrtDownloadUrl(url); // """ + MARK + """
        items.add(SubtitleSearchItem.from(subtitle.getId(), name, url, subtitle.getLanguage()));
    }

    // fengmi.subtitle-apply: assrt 文件宿主强制 https（http 直链常被拦截/卡住）
    private static String normalizeAssrtDownloadUrl(String url) {
        if (url == null) return "";
        String lower = url.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("http://file0.assrt.net") || lower.startsWith("http://file1.assrt.net")) return "https://" + url.substring(7);
        return url;
    }
"""

    cb_error_old = """        public void error(String msg) {
            if (download != task) return;
"""
    cb_error_new = """        public void error(String msg) {
            com.fongmi.android.tv.utils.ModDebugLog.w("SubtitleApi", "download error msg=" + msg + " current=" + (download == task) + " name=" + item.getName()); // """ + MARK + """
            if (download != task) return;
"""

    cb_success_old = """        public void success(File file) {
            if (download != task) return;
"""
    cb_success_new = """        public void success(File file) {
            com.fongmi.android.tv.utils.ModDebugLog.i("SubtitleApi", "download success file=" + file + " size=" + (file == null ? -1 : file.length()) + " zip=" + item.isZip() + " current=" + (download == task)); // """ + MARK + """
            if (download != task) return;
"""

    patch(rel, [
        (load_old, load_new),
        (add_old, add_new),
        (cb_error_old, cb_error_new),
        (cb_success_old, cb_success_new),
    ], "SubtitleApi")


def main() -> None:
    patch_dialog()
    patch_api()
    print("[subtitle-apply] done")


if __name__ == "__main__":
    main()
