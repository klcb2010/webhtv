#!/usr/bin/env python3
"""fengmi: port the complete SMB browser and navigation integration."""
from __future__ import annotations
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.smb.complete"

def read(rel: str) -> str:
    p = ROOT / rel
    if not p.is_file():
        raise SystemExit(f"[smb] missing {rel}")
    return p.read_text(encoding="utf-8")

def write(rel: str, value: str) -> None:
    (ROOT / rel).write_text(value, encoding="utf-8")

def replace_once(text: str, old: str, new: str, label: str) -> str:
    if new in text:
        return text
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"[smb] {label}: expected one anchor, found {count}")
    return text.replace(old, new, 1)

def patch_overlay_sources() -> None:
    # SMB availability is opt-in on mobile; TV visibility is managed by HomeButton.
    rel = "app/src/main/java/com/fongmi/android/tv/setting/Setting.java"
    t = read(rel)
    if "isSmbEntryEnabled()" not in t:
        t = t.replace("\n}", """
    /** Mobile SMB entry is disabled by default; TV uses home-button ordering. */
    public static boolean isSmbEntryEnabled() {
        return Prefers.getBoolean("smb_entry_enabled", false);
    }

    public static void putSmbEntryEnabled(boolean enabled) {
        Prefers.put("smb_entry_enabled", enabled);
    }
}
""")
    write(rel, t)

    rel = "app/src/leanback/java/com/fongmi/android/tv/bean/HomeButton.java"
    t = read(rel)
    if "ID_SMB = 5" not in t:
        t = replace_once(t, "    public static final int ID_SETTING = 7;",
                         "    public static final int ID_SMB = 5;\n    public static final int ID_SETTING = 7;",
                         "TV SMB button id")
        t = replace_once(t, 'private static final String ALL = "6,0,1,2,3,4,7";',
                         'private static final String ALL = "6,0,1,2,3,4,5,7";',
                         "TV SMB sorted list")
        t = replace_once(t, "        buttons.add(new HomeButton(ID_PUSH, R.string.home_push));",
                         "        buttons.add(new HomeButton(ID_PUSH, R.string.home_push));\n        buttons.add(new HomeButton(ID_SMB, R.string.home_smb));",
                         "TV SMB button item")
        t = replace_once(t, "    public String getName() { return ResUtil.getString(resId); }",
                         "    public String getName() { return getId() == ID_SMB ? ResUtil.getString(R.string.home_smb_order) : ResUtil.getString(resId); }",
                         "TV SMB button label")
    write(rel, t)

    rel = "app/src/main/java/com/fongmi/android/tv/ui/custom/CustomWallView.java"
    t = read(rel)
    if "setMotionEnabled(boolean enabled)" not in t:
        t = replace_once(t, "    private ExoPlayer player;",
                         "    private ExoPlayer player;\n    private boolean motionEnabled = true;",
                         "wallpaper motion field")
        t = replace_once(t, "    @Override\n    protected void onAttachedToWindow() {",
"""    public CustomWallView setMotionEnabled(boolean enabled) {
        motionEnabled = enabled;
        if (!enabled) {
            if (player != null) player.pause();
            if (drawable != null) drawable.stop();
        }
        return this;
    }

    @Override
    protected void onAttachedToWindow() {""", "wallpaper motion API")
        t = t.replace("else if (type == TYPE_VIDEO) loadVideo(Path.wall(wall));",
                      "else if (type == TYPE_VIDEO && motionEnabled) loadVideo(Path.wall(wall));")
        t = t.replace("else if (type == TYPE_GIF) loadGif(Path.wall(wall));",
                      "else if (type == TYPE_GIF && motionEnabled) loadGif(Path.wall(wall));")
    write(rel, t)

    rel = "app/src/main/java/com/fongmi/android/tv/ui/activity/PersonalSettingActivity.java"
    t = read(rel)
    if '"本地SMB播放入口"' not in t:
        child = '''        addAppearanceRow(personalContent, "家长控制", PersonalSettings.label(Setting.isChildLockEnabled()), v ->
                ChildLockSetupDialog.show(this, () -> updateAppearanceRow("家长控制", PersonalSettings.label(Setting.isChildLockEnabled()))));'''
        t = replace_once(t, child, child + '''
        addAppearanceRow(personalContent, "本地SMB播放入口", PersonalSettings.label(Setting.isSmbEntryEnabled()), v ->
                Setting.putSmbEntryEnabled(!Setting.isSmbEntryEnabled()));''', "mobile SMB setting row")
        t = replace_once(t, '            case "家长控制": return PersonalSettings.label(Setting.isChildLockEnabled());',
                         '            case "家长控制": return PersonalSettings.label(Setting.isChildLockEnabled());\n            case "本地SMB播放入口": return PersonalSettings.label(Setting.isSmbEntryEnabled());',
                         "mobile SMB setting label")
        t = replace_once(t, '        updateAppearanceRow("家长控制", PersonalSettings.label(Setting.isChildLockEnabled()));',
                         '        updateAppearanceRow("家长控制", PersonalSettings.label(Setting.isChildLockEnabled()));\n        updateAppearanceRow("本地SMB播放入口", PersonalSettings.label(Setting.isSmbEntryEnabled()));',
                         "mobile SMB setting refresh")
    write(rel, t)

    rel = "app/src/main/java/com/fongmi/android/tv/ui/activity/SmbBrowserActivity.java"
    t = read(rel)
    if "import com.fongmi.android.tv.setting.PlayerSetting;" not in t:
        t = replace_once(t, "import com.fongmi.android.tv.setting.Setting;",
                         "import com.fongmi.android.tv.setting.Setting;\nimport com.fongmi.android.tv.setting.PlayerSetting;",
                         "SMB runtime engine import")
    if "protected void onResume()" not in t:
        t = replace_once(t, "    private void buildUi() {",
"""    @Override
    protected void onResume() {
        super.onResume();
        PlayerSetting.clearRuntimeEngineOverride();
    }

    private void buildUi() {""", "clear temporary engine override on return")
    if "PlayerSetting.setRuntimeEngineOverride(PlayerSetting.ENGINE_EXO);" not in t:
        t = replace_once(t, "            VideoActivity.startSmb(this, SiteApi.PUSH, url, name);",
                         "            if (isTvDevice()) PlayerSetting.setRuntimeEngineOverride(PlayerSetting.ENGINE_EXO);\n            VideoActivity.startSmb(this, SiteApi.PUSH, url, name);",
                         "force EXO for TV SMB playback")
    if "PlayerSetting.clearRuntimeEngineOverride();" not in t[t.find("private void play("):t.find("private void showImage(")]:
        marker = '''        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.smb_connect_failed) + "：" + shortError(e), Toast.LENGTH_LONG).show();
        }
    }

    private void showImage(String remotePath)'''
        t = replace_once(t, marker, '''        } catch (Exception e) {
            PlayerSetting.clearRuntimeEngineOverride();
            Toast.makeText(this, getString(R.string.smb_connect_failed) + "：" + shortError(e), Toast.LENGTH_LONG).show();
        }
    }

    private void showImage(String remotePath)''', "restore engine on launch failure")
    if "PlayerSetting.clearRuntimeEngineOverride();" not in t[t.find("protected void onDestroy()"):]:
        t = replace_once(t, "    protected void onDestroy() {",
                         "    protected void onDestroy() {\n        PlayerSetting.clearRuntimeEngineOverride();",
                         "restore engine on SMB destroy")
    write(rel, t)

def patch_player_setting() -> None:
    rel = "app/src/main/java/com/fongmi/android/tv/setting/PlayerSetting.java"
    t = read(rel)
    if MARK not in t:
        t = replace_once(t, "public class PlayerSetting {",
            "public class PlayerSetting {\n\n    // " + MARK + "\n    private static volatile int runtimeEngineOverride = -1;\n",
            "runtime engine override field")
        anchor = "    public static int getEngine() {"
        methods = '''    public static void setRuntimeEngineOverride(int engine) {
        runtimeEngineOverride = engine == ENGINE_EXO ? ENGINE_EXO : -1;
    }

    public static void clearRuntimeEngineOverride() {
        runtimeEngineOverride = -1;
    }

'''
        t = replace_once(t, anchor, methods + anchor, "runtime engine override API")
        t = replace_once(t, anchor, anchor + "\n        if (runtimeEngineOverride == ENGINE_EXO) return ENGINE_EXO;",
                         "temporary EXO engine selection")
    write(rel, t)

def patch_manifest_and_dependencies() -> None:
    rel = "app/src/main/AndroidManifest.xml"
    t = read(rel)
    anchor = '''        <activity
            android:name=".ui.activity.WebActivity"'''
    activity = '''        <activity
            android:name=".ui.activity.SmbBrowserActivity"
            android:exported="false"
            android:configChanges="screenSize|smallestScreenSize|screenLayout|orientation|keyboard|keyboardHidden" />

'''
    t = replace_once(t, anchor, activity + anchor, "SMB activity manifest")
    write(rel, t)

    rel = "gradle/libs.versions.toml"
    t = read(rel)
    if 'dcerpc = "0.12.13"' not in t:
        t = replace_once(t, 'smbj = "0.15.0"\n',
                         'smbj = "0.15.0"\ndcerpc = "0.12.13"\n', "DCERPC version")
    if 'dcerpc = { group = "com.rapid7.client"' not in t:
        t = replace_once(t, 'smbj = { group = "com.hierynomus", name = "smbj", version.ref = "smbj" }\n',
                         'smbj = { group = "com.hierynomus", name = "smbj", version.ref = "smbj" }\ndcerpc = { group = "com.rapid7.client", name = "dcerpc", version.ref = "dcerpc" }\n',
                         "DCERPC catalog alias")
    write(rel, t)

    rel = "app/build.gradle"
    t = read(rel)
    if "implementation(libs.dcerpc)" not in t:
        t = replace_once(t, "    implementation libs.nanohttpd\n",
                         "    implementation libs.nanohttpd\n"
                         "    implementation libs.smbj\n"
                         "    implementation(libs.dcerpc) { exclude group: 'com.hierynomus', module: 'smbj' }\n",
                         "SMB runtime dependencies")
    write(rel, t)

    rel = "app/proguard-rules.pro"
    t = read(rel)
    if "-dontwarn java.rmi.UnmarshalException" not in t:
        t = t.rstrip() + "\n\n# " + MARK + "\n-dontwarn java.rmi.UnmarshalException\n"
    write(rel, t)

def patch_mobile_home() -> None:
    rel = "app/src/mobile/java/com/fongmi/android/tv/ui/activity/HomeActivity.java"
    t = read(rel)
    if "Setting.isSmbEntryEnabled()" not in t:
        t = replace_once(t,
            "        mBinding.navigation.getMenu().findItem(R.id.live).setVisible(LiveConfig.hasUrl());",
            "        mBinding.navigation.getMenu().findItem(R.id.live).setVisible(LiveConfig.hasUrl());\n"
            "        android.view.MenuItem smbItem = mBinding.navigation.getMenu().findItem(R.id.smb);\n"
            "        androidx.core.view.MenuItemCompat.setIconTintList(smbItem, null);\n"
            "        smbItem.setVisible(com.fongmi.android.tv.setting.Setting.isSmbEntryEnabled());\n"
            "        resizeSmbNavigationIcon();",
            "mobile SMB navigation visibility")
    if "private void resizeSmbNavigationIcon()" not in t:
        t = replace_once(t, "    private boolean openLive() {",
"""    private void resizeSmbNavigationIcon() {
        mBinding.navigation.post(() -> {
            View item = mBinding.navigation.findViewById(R.id.smb);
            if (item == null) return;
            int iconId = getResources().getIdentifier("navigation_bar_item_icon_view", "id", getPackageName());
            if (iconId == 0) return;
            View icon = item.findViewById(iconId);
            if (icon == null) return;
            int size = (int) (32f * getResources().getDisplayMetrics().density + 0.5f);
            android.view.ViewGroup.LayoutParams params = icon.getLayoutParams();
            if (params == null) return;
            params.width = size;
            params.height = size;
            icon.setLayoutParams(params);
        });
    }

    private boolean openLive() {""", "SMB navigation icon sizing")
    if "SmbBrowserActivity.start(this)" not in t:
        t = replace_once(t,
            "        if (item.getItemId() == R.id.live) return openLive();",
            "        if (item.getItemId() == R.id.live) return openLive();\n"
            "        if (item.getItemId() == R.id.smb) {\n"
            "            SmbBrowserActivity.start(this);\n"
            "            return false;\n"
            "        }",
            "mobile SMB navigation action")
    resume_marker = "    protected void onResume() {"
    if resume_marker not in t:
        anchor = "    @Override\\n    public boolean onNavigationItemSelected(@NonNull MenuItem item) {"
        method = "    @Override\\n    protected void onResume() {\\n        super.onResume();\\n        setNavigation();\\n    }\\n\\n"
        t = replace_once(t, anchor, method + anchor, "refresh mobile navigation on resume")
    else:
        resume_start = t.index(resume_marker)
        resume_end = t.find("\\n    }", resume_start)
        if resume_end < 0:
            raise SystemExit("[smb] mobile onResume block end missing")
        resume_body = t[resume_start:resume_end]
        if "setNavigation();" not in resume_body:
            super_call = "        super.onResume();"
            if super_call not in resume_body:
                raise SystemExit("[smb] mobile onResume super-call missing")
            insert_at = resume_start + resume_body.index(super_call) + len(super_call)
            t = t[:insert_at] + "\\n        setNavigation();" + t[insert_at:]
    write(rel, t)

def patch_video_activity() -> None:
    for rel, tv in (
        ("app/src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java", False),
        ("app/src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java", True),
    ):
        t = read(rel)
        if "public static void startSmb(Activity activity" not in t:
            anchor = '''    public static void start(Activity activity, String url) {
        start(activity, SiteApi.PUSH, url, url);
    }
'''
            body = '''\n    public static void startSmb(Activity activity, String key, String id, String name) {
        Intent intent = createIntent(activity, key, id, name, null);
        intent.putExtra("collect", false);
'''
            if tv:
                body += '        intent.putExtra("cast", false);\n'
            body += '''        intent.putExtra("mark", (String) null);
        intent.putExtra("smb_source", true);
        activity.startActivity(intent);
    }
'''
            t = replace_once(t, anchor, anchor + body, "SMB playback launch")
        write(rel, t)

def patch_tv_home_and_icon() -> None:
    rel = "app/src/leanback/java/com/fongmi/android/tv/ui/activity/HomeActivity.java"
    t = read(rel)
    old = "        else if (id == R.string.home_setting) SettingActivity.start(this);"
    new = "        } else if (id == R.string.home_smb) com.fongmi.android.tv.ui.activity.SmbBrowserActivity.start(this);\n" + old
    t = replace_once(t, old, new, "TV SMB function action")
    write(rel, t)

    rel = "app/src/leanback/java/com/fongmi/android/tv/bean/Func.java"
    t = read(rel)
    t = replace_once(t,
        "        else if (resId == R.string.home_setting) this.drawable = R.drawable.ic_home_setting;",
        "        else if (resId == R.string.home_smb) this.drawable = R.drawable.ic_nav_smb;\n"
        "        else if (resId == R.string.home_setting) this.drawable = R.drawable.ic_home_setting;",
        "TV SMB icon mapping")
    write(rel, t)

    rel = "app/src/leanback/java/com/fongmi/android/tv/ui/presenter/FuncPresenter.java"
    t = read(rel)
    t = replace_once(t,
        "        holder.binding.icon.setImageResource(item.getDrawable());",
        "        if (item.getResId() == com.fongmi.android.tv.R.string.home_smb) holder.binding.icon.setImageTintList(null);\n"
        "        holder.binding.icon.setImageResource(item.getDrawable());",
        "TV SMB icon tint")
    write(rel, t)

def main() -> None:
    patch_overlay_sources()
    patch_player_setting()
    patch_manifest_and_dependencies()
    patch_mobile_home()
    patch_video_activity()
    patch_tv_home_and_icon()
    print("[smb] complete SMB integration injected")

if __name__ == "__main__":
    main()
