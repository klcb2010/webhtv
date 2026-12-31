#!/usr/bin/env python3
"""Route app updates to klcb2010/webhtv fengmi releases and expose mirror selection."""
from pathlib import Path
import sys
ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()

def patch(path, transform, label):
    if not path.is_file(): raise SystemExit(f"[update-source] missing {path}")
    source = path.read_text(encoding="utf-8")
    updated = transform(source)
    if updated == source: print(f"[update-source] already patched: {label}")
    else:
        path.write_text(updated, encoding="utf-8")
        print(f"[update-source] patched: {label}")

def github(source):
    source = source.replace('private static final String REPO = "FongMi/Release";', 'private static final String REPO = "klcb2010/webhtv";')
    source = source.replace('        return "https://api.github.com/repos/" + REPO + "/releases?per_page=100";',
        '        return FengmiUpdateMirror.rewrite("https://github.com/" + REPO + "/releases/latest/download/fengmi-update.json");')
    start = source.index("    public static JSONObject getUpdate(")
    end = source.index("    private static boolean isNewer(", start)
    method = '''    public static JSONObject getUpdate(JSONArray releases, String currentVersion, String filename, long installedAt) {
        String version = currentVersion == null ? "" : currentVersion;
        if (version.startsWith("fengmi-")) version = version.substring("fengmi-".length());
        int suffix = version.indexOf('-');
        if (suffix >= 0) version = version.substring(0, suffix);
        if (!version.matches("[0-9]+\\.[0-9]+\\.[0-9]+")) {
            throw new IllegalArgumentException("Invalid Fengmi app version: " + currentVersion);
        }
        String prefix = "fengmi-" + version + "-";
        JSONObject selected = null;
        long newest = installedAt;
        for (int i = 0; i < releases.length(); i++) {
            JSONObject release = releases.optJSONObject(i);
            if (release == null || release.optBoolean("draft") || release.optBoolean("prerelease")) continue;
            if (!release.optString("tag_name").startsWith(prefix) || getAsset(release, filename) == null) continue;
            long publishedAt;
            try {
                publishedAt = java.time.Instant.parse(release.optString("published_at")).toEpochMilli();
            } catch (Exception e) { continue; }
            if (publishedAt > newest) { newest = publishedAt; selected = release; }
        }
        return selected;
    }

'''
    return source[:start] + method + source[end:]

def updater(source):
    source = source.replace('String filename = BuildConfig.FLAVOR + "-" + abi + ".apk";',
                            'String filename = "fengmi-" + BuildConfig.FLAVOR + "-" + abi + ".apk";')
    source = source.replace(
        'JSONObject release = Github.getUpdate(new JSONArray(OkHttp.string(Github.getReleases())), BuildConfig.VERSION_NAME, filename);',
        '''long installedAt = App.get().getPackageManager().getPackageInfo(App.get().getPackageName(), 0).lastUpdateTime;
            JSONArray releases = new JSONArray(getReleaseMetadata());
            JSONObject release = Github.getUpdate(releases, BuildConfig.VERSION_NAME, filename, installedAt);''')
    source = source.replace(
        "App.post(() -> checking = false);" + chr(10) + "                return;",
        "App.post(() -> { checking = false; Notify.show(\"已是最新版本\"); });" + chr(10) + "                return;", 1)
    source = source.replace(
        "App.post(() -> checking = false);" + chr(10) + "        }",
        '''String reason = e.getMessage();
            if (reason == null || reason.trim().isEmpty()) reason = e.getClass().getSimpleName();
            final String detail = reason.length() > 72 ? reason.substring(0, 72) : reason;
            App.post(() -> { checking = false; Notify.show("检查更新失败：" + detail); });''' + chr(10) + "        }", 1)
    source = source.replace('new UpdatePackage(name, asset.optString("browser_download_url"), asset.optLong("size"),',
        'new UpdatePackage(name, FengmiUpdateMirror.rewrite(asset.optString("browser_download_url")), asset.optLong("size"),')
    imp = "import com.fongmi.android.tv.utils.FengmiUpdateMirror;\n"
    if imp not in source:
        anchor = "import com.fongmi.android.tv.utils.Github;\n"
        if anchor not in source: raise SystemExit("[update-source] Updater Github import anchor missing")
        source = source.replace(anchor, anchor + imp, 1)
    helper = """    private String getReleaseMetadata() throws IOException {
        IOException last = null;
        for (String url : FengmiUpdateMirror.candidates(Github.getReleases())) {
            try {
                String body = OkHttp.string(url);
                new JSONArray(body);
                return body;
            } catch (Exception e) {
                last = e instanceof IOException ? (IOException) e : new IOException(e);
            }
        }
        throw last == null ? new IOException("No GitHub release endpoint available") : last;
    }

"""
    anchor = "    private void checkRelease() {"
    if source.count(anchor) != 1:
        raise SystemExit("[update-source] Updater.checkRelease anchor mismatch")
    source = source.replace(anchor, helper + anchor, 1)
    return source

def add_mirror_row(layout):
    if 'android:id="@+id/updateMirror"' in layout: return layout
    anchor = '''        </androidx.appcompat.widget.LinearLayoutCompat>
    </androidx.core.widget.NestedScrollView>'''
    row = '''            <androidx.appcompat.widget.LinearLayoutCompat
                android:id="@+id/updateMirror"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginTop="16dp"
                android:background="@drawable/shape_item"
                android:orientation="horizontal">
                <com.google.android.material.textview.MaterialTextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginEnd="16dp"
                    android:text="更新镜像加速"
                    android:textColor="@color/white"
                    android:textSize="16sp" />
                <com.google.android.material.textview.MaterialTextView
                    android:id="@+id/updateMirrorText"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:gravity="end"
                    android:textColor="@color/white"
                    android:textSize="16sp" />
            </androidx.appcompat.widget.LinearLayoutCompat>

'''
    if anchor in layout:
        return layout.replace(anchor, row + anchor, 1)
    tv_anchor = '''        </androidx.appcompat.widget.LinearLayoutCompat>
    </androidx.appcompat.widget.LinearLayoutCompat>
</androidx.core.widget.NestedScrollView>'''
    tv_row = '''        <androidx.appcompat.widget.LinearLayoutCompat
            android:id="@+id/updateMirror"
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:layout_marginTop="16dp"
            android:background="@drawable/selector_item"
            android:focusable="true"
            android:focusableInTouchMode="true"
            android:nextFocusUp="@id/version"
            android:orientation="horizontal">
            <com.google.android.material.textview.MaterialTextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginEnd="16dp"
                android:text="更新镜像加速"
                android:textColor="@color/white"
                android:textSize="18sp" />
            <com.google.android.material.textview.MaterialTextView
                android:id="@+id/updateMirrorText"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:gravity="end"
                android:textColor="@color/white"
                android:textSize="18sp" />
        </androidx.appcompat.widget.LinearLayoutCompat>

'''
    if tv_anchor in layout:
        return layout.replace(tv_anchor, tv_row + tv_anchor, 1)
    raise SystemExit("[update-source] settings layout tail anchor missing")

def settings_java(source, flavor):
    imp = "import com.fongmi.android.tv.ui.dialog.FengmiUpdateMirrorDialog;\n"
    if imp not in source:
        anchor = "import com.fongmi.android.tv.ui.dialog."
        pos = source.find(anchor)
        if pos < 0: raise SystemExit(f"[update-source] {flavor} dialog import anchor missing")
        source = source[:pos] + imp + source[pos:]
    if "mBinding.updateMirror.setOnClickListener" not in source:
        anchor = "mBinding.version.setOnClickListener(this::onVersion);"
        if anchor not in source: raise SystemExit(f"[update-source] {flavor} version click anchor missing")
        activity = "this" if flavor == "leanback" else "requireActivity()"
        line = f'mBinding.updateMirror.setOnClickListener(view -> FengmiUpdateMirrorDialog.show({activity}, mBinding.updateMirrorText));'
        source = source.replace(anchor, anchor + "\n        " + line, 1)
    if "mBinding.updateMirrorText.setText(FengmiUpdateMirror.label())" not in source:
        imp2 = "import com.fongmi.android.tv.utils.FengmiUpdateMirror;\n"
        anchor = "import com.fongmi.android.tv.ui.dialog.FengmiUpdateMirrorDialog;\n"
        source = source.replace(anchor, anchor + imp2, 1)
        anchor2 = "        setCacheText();"
        if anchor2 not in source: raise SystemExit(f"[update-source] {flavor} initView anchor missing")
        source = source.replace(anchor2, anchor2 + "\n        mBinding.updateMirrorText.setText(FengmiUpdateMirror.label());", 1)
    return source

patch(ROOT / "app/src/main/java/com/fongmi/android/tv/utils/Github.java", github, "GitHub update repository")
patch(ROOT / "app/src/main/java/com/fongmi/android/tv/Updater.java", updater, "Updater release selection and asset URL")
patch(ROOT / "app/src/mobile/res/layout/fragment_setting.xml", add_mirror_row, "mobile mirror setting row")
patch(ROOT / "app/src/leanback/res/layout/activity_setting.xml", add_mirror_row, "TV mirror setting row")
patch(ROOT / "app/src/mobile/java/com/fongmi/android/tv/ui/fragment/SettingFragment.java", lambda s: settings_java(s, "mobile"), "mobile mirror setting action")
patch(ROOT / "app/src/leanback/java/com/fongmi/android/tv/ui/activity/SettingActivity.java", lambda s: settings_java(s, "leanback"), "TV mirror setting action")
