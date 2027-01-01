package com.fongmi.android.tv.setting;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.utils.ResUtil;
import android.content.pm.ApplicationInfo;
import android.os.Build;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.BuildConfig;
import com.github.catvod.crawler.DebugLogStore;
import com.github.catvod.crawler.SpiderDebug;
import com.github.catvod.crawler.diagnostics.DiagnosticEvent;
import com.github.catvod.utils.Prefers;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

public class Setting {

    private static final int MIN_WALL = 0;
    private static final int MAX_WALL = 36;
    private static final int MIN_WALL_TYPE = 0;
    private static final int MAX_WALL_TYPE = 2;
    private static final int MIN_SITE_MODE = 0;
    private static final int MAX_SITE_MODE = 1;
    private static final int MIN_SYNC_MODE = 0;
    private static final int MAX_SYNC_MODE = 2;
    private static final Type STRING_LIST = new TypeToken<List<String>>() {}.getType();
    public static final int CSP_WARMUP_DISABLED = 0;
    public static final int CSP_WARMUP_DEFAULT = 1;
    public static final int CSP_WARMUP_CUSTOM = 2;

    public static String getSwitch(boolean value) {
        return ResUtil.getString(value ? R.string.setting_on : R.string.setting_off);
    }

    public static String getDoh() {
        return Prefers.getString("doh");
    }

    public static void putDoh(String doh) {
        Prefers.put("doh", doh);
    }

    public static String getUa() {
        return Prefers.getString("ua");
    }

    public static void putUa(String ua) {
        Prefers.put("ua", ua);
    }

    public static String getKeyword() {
        return Prefers.getString("keyword");
    }

    public static void putKeyword(String keyword) {
        Prefers.put("keyword", keyword);
    }

    public static String getHot() {
        return Prefers.getString("hot");
    }

    public static void putHot(String hot) {
        Prefers.put("hot", hot);
    }

    public static int getWall() {
        return Math.clamp(Prefers.getInt("wall", WALL_DREAM_PURPLE), MIN_WALL, MAX_WALL);
    }

    public static void putWall(int wall) {
        Prefers.put("wall", Math.clamp(wall, MIN_WALL, MAX_WALL));
    }

    public static int getWallType() {
        return Math.clamp(Prefers.getInt("wall_type", 0), MIN_WALL_TYPE, MAX_WALL_TYPE);
    }

    public static void putWallType(int type) {
        Prefers.put("wall_type", Math.clamp(type, MIN_WALL_TYPE, MAX_WALL_TYPE));
    }

    public static int getThemeColor() {
        return Prefers.getInt("theme_color", -1);
    }

    public static void putThemeColor(int color) {
        Prefers.put("theme_color", color);
    }

    public static int getWallColor() {
        return Prefers.getInt("wall_color", 0);
    }

    public static void putWallColor(int color) {
        Prefers.put("wall_color", color);
    }

    public static int getDynamicColor() {
        int color = getThemeColor();
        if (color == -1) return 0;
        return color != 0 ? color : getWallColor();
    }

    public static int getSiteMode() {
        return Math.clamp(Prefers.getInt("site_mode"), MIN_SITE_MODE, MAX_SITE_MODE);
    }

    public static void putSiteMode(int mode) {
        Prefers.put("site_mode", Math.clamp(mode, MIN_SITE_MODE, MAX_SITE_MODE));
    }

    public static int getSyncMode() {
        return Math.clamp(Prefers.getInt("sync_mode"), MIN_SYNC_MODE, MAX_SYNC_MODE);
    }

    public static void putSyncMode(int mode) {
        Prefers.put("sync_mode", Math.clamp(mode, MIN_SYNC_MODE, MAX_SYNC_MODE));
    }

    public static boolean isIncognito() {
        return Prefers.getBoolean("incognito");
    }

    public static void putIncognito(boolean incognito) {
        Prefers.put("incognito", incognito);
    }

    public static boolean getUpdate() {
        return Prefers.getBoolean("update", true);
    }

    public static void putUpdate(boolean update) {
        Prefers.put("update", update);
    }

    public static boolean isAdblock() {
        return Prefers.getBoolean("adblock", true);
    }

    public static void putAdblock(boolean adblock) {
        Prefers.put("adblock", adblock);
    }

    public static boolean isZhuyin() {
        return Prefers.getBoolean("zhuyin");
    }

    public static void putZhuyin(boolean zhuyin) {
        Prefers.put("zhuyin", zhuyin);
    }

    // ---- fengmi: 主分支（webhtv main）内置壁纸 10..36 ----
    public static final int WALL_GREEN = 1;
    public static final int WALL_CINEMA = 5;
    public static final int WALL_CINEMA_WARM = 6;
    public static final int WALL_CINEMA_MOSS = 7;
    public static final int WALL_CINEMA_BLUE = 8;
    public static final int WALL_CINEMA_CLAY = 9;
    public static final int WALL_AURORA_GLASS = 10;
    public static final int WALL_SUNSET_PRISM = 11;
    public static final int WALL_MINT_GLACIER = 12;
    public static final int WALL_LIQUID_CHROME = 13;
    public static final int WALL_NEON_BERRY = 14;
    public static final int WALL_CHAMPAGNE_MIST = 15;
    public static final int WALL_GLASS_GRADIENT = 16;
    public static final int WALL_DEEP_SPACE_GLASS = 17;
    public static final int WALL_POLAR_LIGHT_GLASS = 18;
    public static final int WALL_NEON_CYBER = 19;
    public static final int WALL_WARM_MOON_GLASS = 20;
    public static final int WALL_CRYSTAL_SKY = 21;
    public static final int WALL_DREAM_PURPLE = 22;
    public static final int WALL_SKY_MINT = 23;
    public static final int WALL_FOREST_MIST = 24;
    public static final int WALL_DAYLIGHT_MINIMAL = 25;
    public static final int WALL_DEEP_SEA = 26;
    public static final int WALL_VIOLET_SMOKE = 27;
    public static final int WALL_ROSE_VEIL = 28;
    public static final int WALL_EMERALD_AURORA = 29;
    public static final int WALL_BLUE_SILK = 30;
    public static final int WALL_PEACH_DAWN = 31;
    public static final int WALL_GRAPHITE_SMOKE = 32;
    public static final int WALL_PASTEL_PRISM = 33;
    public static final int WALL_MIDNIGHT_MOON = 34;
    public static final int WALL_CYAN_CRYSTAL = 35;
    public static final int WALL_LAVENDER_CRYSTAL = 36;

    private static final int[] DEFAULT_WALLS = {
            WALL_DREAM_PURPLE, WALL_LAVENDER_CRYSTAL, WALL_PASTEL_PRISM, WALL_ROSE_VEIL, WALL_VIOLET_SMOKE,
            WALL_NEON_BERRY, WALL_MIDNIGHT_MOON, WALL_NEON_CYBER, WALL_DEEP_SPACE_GLASS, WALL_GRAPHITE_SMOKE,
            WALL_DAYLIGHT_MINIMAL, WALL_SKY_MINT, WALL_POLAR_LIGHT_GLASS, WALL_GLASS_GRADIENT, WALL_CRYSTAL_SKY,
            WALL_BLUE_SILK, WALL_CYAN_CRYSTAL, WALL_MINT_GLACIER, WALL_AURORA_GLASS, WALL_DEEP_SEA,
            WALL_LIQUID_CHROME, WALL_FOREST_MIST, WALL_EMERALD_AURORA, WALL_WARM_MOON_GLASS, WALL_PEACH_DAWN,
            WALL_CHAMPAGNE_MIST, WALL_SUNSET_PRISM
    };

    public static int nextDefaultWall() {
        int wall = getWall();
        for (int i = 0; i < DEFAULT_WALLS.length; i++) {
            if (DEFAULT_WALLS[i] == wall) return DEFAULT_WALLS[(i + 1) % DEFAULT_WALLS.length];
        }
        return WALL_DREAM_PURPLE;
    }

    public static int[] getDefaultWalls() {
        return DEFAULT_WALLS.clone();
    }

    public static int getDefaultWallIndex(int wall) {
        for (int i = 0; i < DEFAULT_WALLS.length; i++) {
            if (DEFAULT_WALLS[i] == wall) return i;
        }
        return -1;
    }

    public static boolean isBuiltInWall(int wall) {
        return isBuiltInDesignWall(wall);
    }

    public static boolean isBuiltInDesignWall(int wall) {
        return getDefaultWallIndex(wall) != -1;
    }

    public static boolean isBuiltInColorWall(int wall) {
        return false;
    }

    public static int getBuiltInWallColor(int wall) {
        if (wall == WALL_AURORA_GLASS) return 0xFF2B8ECB;
        if (wall == WALL_SUNSET_PRISM) return 0xFFB65B88;
        if (wall == WALL_MINT_GLACIER) return 0xFF55BCA8;
        if (wall == WALL_LIQUID_CHROME) return 0xFF53657F;
        if (wall == WALL_NEON_BERRY) return 0xFF7B42CF;
        if (wall == WALL_CHAMPAGNE_MIST) return 0xFFB47692;
        if (wall == WALL_GLASS_GRADIENT) return 0xFF5E91B3;
        if (wall == WALL_DEEP_SPACE_GLASS) return 0xFF2E2B74;
        if (wall == WALL_POLAR_LIGHT_GLASS) return 0xFF6FA6B8;
        if (wall == WALL_NEON_CYBER) return 0xFF4B2BD8;
        if (wall == WALL_WARM_MOON_GLASS) return 0xFF9E7568;
        if (wall == WALL_CRYSTAL_SKY) return 0xFF7890C5;
        if (wall == WALL_DREAM_PURPLE) return 0xFF7560CA;
        if (wall == WALL_SKY_MINT) return 0xFF6DA6B1;
        if (wall == WALL_FOREST_MIST) return 0xFF4E8750;
        if (wall == WALL_DAYLIGHT_MINIMAL) return 0xFF7B8D9C;
        if (wall == WALL_DEEP_SEA) return 0xFF2F7290;
        if (wall == WALL_VIOLET_SMOKE) return 0xFF7C4BE2;
        if (wall == WALL_ROSE_VEIL) return 0xFFB27FAE;
        if (wall == WALL_EMERALD_AURORA) return 0xFF27B07D;
        if (wall == WALL_BLUE_SILK) return 0xFF5E9BB3;
        if (wall == WALL_PEACH_DAWN) return 0xFFC27863;
        if (wall == WALL_GRAPHITE_SMOKE) return 0xFF4B5360;
        if (wall == WALL_PASTEL_PRISM) return 0xFF8A84C8;
        if (wall == WALL_MIDNIGHT_MOON) return 0xFF4935B4;
        if (wall == WALL_CYAN_CRYSTAL) return 0xFF168BA6;
        if (wall == WALL_LAVENDER_CRYSTAL) return 0xFF8875D0;
        return 0xFF2B8ECB;
    }

    public static String getBuiltInWallName(int wall) {
        if (wall == WALL_AURORA_GLASS) return "蓝紫流光";
        if (wall == WALL_SUNSET_PRISM) return "珊瑚暮色";
        if (wall == WALL_MINT_GLACIER) return "薄荷星云";
        if (wall == WALL_LIQUID_CHROME) return "银色潮汐";
        if (wall == WALL_NEON_BERRY) return "莓果极光";
        if (wall == WALL_CHAMPAGNE_MIST) return "香槟晨雾";
        if (wall == WALL_GLASS_GRADIENT) return "玻璃渐变风";
        if (wall == WALL_DEEP_SPACE_GLASS) return "深空玻璃风";
        if (wall == WALL_POLAR_LIGHT_GLASS) return "极光轻玻璃风";
        if (wall == WALL_NEON_CYBER) return "暗夜霓虹";
        if (wall == WALL_WARM_MOON_GLASS) return "暖月玻璃风";
        if (wall == WALL_CRYSTAL_SKY) return "冰晶幻彩风";
        if (wall == WALL_DREAM_PURPLE) return "梦幻紫霞";
        if (wall == WALL_SKY_MINT) return "雾青薄荷";
        if (wall == WALL_FOREST_MIST) return "森林雾绿";
        if (wall == WALL_DAYLIGHT_MINIMAL) return "雾蓝极简";
        if (wall == WALL_DEEP_SEA) return "深海月影";
        if (wall == WALL_VIOLET_SMOKE) return "紫雾星旋";
        if (wall == WALL_ROSE_VEIL) return "玫瑰薄雾";
        if (wall == WALL_EMERALD_AURORA) return "翡翠极光";
        if (wall == WALL_BLUE_SILK) return "蓝绸流影";
        if (wall == WALL_PEACH_DAWN) return "暖桃晨光";
        if (wall == WALL_GRAPHITE_SMOKE) return "石墨烟岚";
        if (wall == WALL_PASTEL_PRISM) return "彩虹幻璃";
        if (wall == WALL_MIDNIGHT_MOON) return "午夜月影";
        if (wall == WALL_CYAN_CRYSTAL) return "水晶青蓝";
        if (wall == WALL_LAVENDER_CRYSTAL) return "薰衣水晶";
        return "梦幻紫霞";
    }

    public static String getWallDesc(String desc) {
        return getWallType() == 0 && isBuiltInWall(getWall()) ? getBuiltInWallName(getWall()) : desc;
    }

    // ==== fengmi: 鱼壳特征功能开关（默认开） ====

    public static boolean isDriveCheck() {
        return Prefers.getBoolean("drive_check", true);
    }

    public static void putDriveCheck(boolean enable) {
        Prefers.put("drive_check", enable);
    }

    public static boolean isDebugLog() {
        return DebugLogStore.isEnabled();
    }

    public static void putDebugLog(boolean enable) {
        DebugLogStore.setEnabled(enable);
        if (enable) logDebugEnvironment("enable");
    }

    /** fengmi: fish 调试日志环境事件（精简版，去掉 BuildConfig 鱼壳专有字段）。 */
    public static void logDebugEnvironment(String reason) {
        try {
            ApplicationInfo info = App.get().getApplicationInfo();
            boolean hardwareAccelerated = (info.flags & ApplicationInfo.FLAG_HARDWARE_ACCELERATED) != 0;
            DebugLogStore.event(new DiagnosticEvent("env.device", "none", "process", 0, 0)
                    .observed("reason", reason)
                    .observed("appVersion", BuildConfig.VERSION_NAME)
                    .observed("versionCode", BuildConfig.VERSION_CODE)
                    .observed("abi", Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "")
                    .observed("process64Bit", android.os.Process.is64Bit())
                    .observed("android", Build.VERSION.RELEASE)
                    .observed("api", Build.VERSION.SDK_INT)
                    .observed("targetSdk", info.targetSdkVersion)
                    .observed("manufacturer", Build.MANUFACTURER)
                    .observed("model", Build.MODEL)
                    .observed("device", Build.DEVICE)
                    .observed("hardwareAccelerated", hardwareAccelerated)
                    .pin("device"));
            SpiderDebug.log("env", "reason=%s app=%s(%s) debug=%s hardware=%s android=%s sdk=%s incremental=%s manufacturer=%s brand=%s model=%s device=%s product=%s supportedAbis=%s",
                    reason, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, BuildConfig.DEBUG, hardwareAccelerated,
                    Build.VERSION.RELEASE, Build.VERSION.SDK_INT, Build.VERSION.INCREMENTAL, Build.MANUFACTURER, Build.BRAND,
                    Build.MODEL, Build.DEVICE, Build.PRODUCT, String.join(",", Build.SUPPORTED_ABIS));
        } catch (Throwable ignored) {
        }
    }

    public static boolean isCompactEpisodeTitle() {
        return Prefers.getBoolean("compact_episode_title");
    }

    public static void putCompactEpisodeTitle(boolean compact) {
        Prefers.put("compact_episode_title", compact);
    }

    public static String getSyncPaths() {
        return Prefers.getString("sync_paths", "TV\nTVBox\nTVData");
    }

    public static void putSyncPaths(String paths) {
        Prefers.put("sync_paths", paths);
    }

    public static boolean isLoginStateSync() {
        return Prefers.getBoolean("login_state_sync", true);
    }

    public static void putLoginStateSync(boolean enable) {
        Prefers.put("login_state_sync", enable);
    }

    public static String getLoginStatePaths() {
        return Prefers.getString("login_state_paths");
    }

    public static void putLoginStatePaths(String paths) {
        Prefers.put("login_state_paths", paths);
    }

    public static String getLoginStatePendingPaths() {
        return Prefers.getString("login_state_pending_paths");
    }

    public static void putLoginStatePendingPaths(String paths) {
        Prefers.put("login_state_pending_paths", paths);
    }

    public static String getLoginStateSnapshot() {
        return Prefers.getString("login_state_snapshot");
    }

    public static void putLoginStateSnapshot(String snapshot) {
        Prefers.put("login_state_snapshot", snapshot);
    }

    public static String getLoginStateFindings() {
        return Prefers.getString("login_state_findings");
    }

    public static void putLoginStateFindings(String findings) {
        Prefers.put("login_state_findings", findings);
    }

    public static boolean isCspWarmup() {
        return getCspWarmupMode() != CSP_WARMUP_DISABLED;
    }

    public static void putCspWarmup(boolean warmup) {
        if (warmup) {
            Prefers.put("csp_warmup", true);
            if (getCspWarmupSelectedMode() == CSP_WARMUP_DISABLED) Prefers.put("csp_warmup_mode", CSP_WARMUP_DEFAULT);
        } else {
            Prefers.put("csp_warmup", false);
        }
    }

    public static int getCspWarmupMode() {
        if (!Prefers.getBoolean("csp_warmup")) return CSP_WARMUP_DISABLED;
        return getCspWarmupSelectedMode();
    }

    public static int getCspWarmupSelectedMode() {
        int mode = Prefers.getInt("csp_warmup_mode", CSP_WARMUP_DEFAULT);
        return mode == CSP_WARMUP_CUSTOM ? CSP_WARMUP_CUSTOM : CSP_WARMUP_DEFAULT;
    }

    public static void putCspWarmupMode(int mode) {
        if (mode == CSP_WARMUP_DISABLED) {
            Prefers.put("csp_warmup", false);
        } else {
            Prefers.put("csp_warmup", true);
            Prefers.put("csp_warmup_mode", mode == CSP_WARMUP_CUSTOM ? CSP_WARMUP_CUSTOM : CSP_WARMUP_DEFAULT);
        }
    }

    public static List<String> getCspWarmupSites() {
        try {
            List<String> keys = App.gson().fromJson(Prefers.getString("csp_warmup_sites", "[]"), STRING_LIST);
            if (keys == null) return Collections.emptyList();
            List<String> result = new ArrayList<>();
            for (String key : keys) if (key != null && !key.trim().isEmpty() && !result.contains(key.trim())) result.add(key.trim());
            return result;
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    public static void putCspWarmupSites(List<String> keys) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        if (keys != null) for (String key : keys) if (key != null && !key.trim().isEmpty()) result.add(key.trim());
        Prefers.put("csp_warmup_sites", App.gson().toJson(result));
    }
    /** 启动后默认进入直播；仅本次进程首次进入首页时判断。 */
    public static boolean isHomeEnterLive() {
        return Prefers.getBoolean("home_enter_live", false);
    }

    public static void putHomeEnterLive(boolean value) {
        Prefers.put("home_enter_live", value);
    }
    /** 自动检查更新：仅在常规更新检查关闭时作为补充检查。 */
    public static boolean isAutoCheckUpdate() {
        return Prefers.getBoolean("auto_check_update", false);
    }

    public static void putAutoCheckUpdate(boolean value) {
        Prefers.put("auto_check_update", value);
    }


    // Update source preferences used by the fish-style update settings dialog.
    public static String getUpdateSource() { return Prefers.getString("update_source", "oci"); }
    public static void putUpdateSource(String value) { Prefers.put("update_source", value); }
    public static String getUpdateGithubProxy() { return Prefers.getString("update_github_proxy", "github"); }
    public static void putUpdateGithubProxy(String value) { Prefers.put("update_github_proxy", value); }
    public static String getUpdateGithubProxyUrl() { return Prefers.getString("update_github_proxy_url"); }
    public static void putUpdateGithubProxyUrl(String value) { Prefers.put("update_github_proxy_url", value); }
    public static String getUpdateGithubProxyMode() { return Prefers.getString("update_github_proxy_mode", "full"); }
    public static void putUpdateGithubProxyMode(String value) { Prefers.put("update_github_proxy_mode", value); }
    public static String getUpdateOciMirror() { return Prefers.getString("update_oci_mirror", "dockerproxy"); }
    public static void putUpdateOciMirror(String value) { Prefers.put("update_oci_mirror", value); }
    public static String getUpdateOciMirrorUrl() { return Prefers.getString("update_oci_mirror_url"); }
    public static void putUpdateOciMirrorUrl(String value) { Prefers.put("update_oci_mirror_url", value); }
    /** 手机端首页推送/链接悬浮按钮；默认开启，保持 MPV 分支行为。 */
    public static boolean isHomePush() {
        return Prefers.getBoolean("home_push", true);
    }

    public static void putHomePush(boolean value) {
        Prefers.put("home_push", value);
    }


    /** 全局 Toast 显示开关；默认关闭。 */
    public static boolean isGlobalToast() {
        return Prefers.getBoolean("global_toast", false);
    }

    public static void putGlobalToast(boolean value) {
        Prefers.put("global_toast", value);
    }

    /** 直播期间临时强制 EXO，不改变用户保存的点播播放器选择。 */
    public static boolean isLiveForceExo() {
        return Prefers.getBoolean("live_force_exo", true);
    }

    public static void putLiveForceExo(boolean value) {
        Prefers.put("live_force_exo", value);
    }


    // 字幕外观设置：沿用 MPV 分支的索引和默认值，旧配置不存在时默认黄字/义启粗楷。
    private static final int[] SUBTITLE_COLORS = {
            0xFFFFFF00, 0xFFFFFFFF, 0xFF00FFFF, 0xFF00FF00,
            0xFFFF4444, 0xFFFF9800, 0xFFFF80AB
    };
    private static final String[] SUBTITLE_COLOR_LABELS = {"黄", "白", "青", "绿", "红", "橙", "粉"};
    private static final String[] SUBTITLE_FONT_IDS = {
            "yiqicukai", "huipianheyuan", "fangzhengzhunyuan", "system", "zhuziAyuanD"
    };
    private static final String[] SUBTITLE_FONT_LABELS = {
            "义启粗楷", "汇片和圆", "方正准圆", "系统默认", "筑紫A圆D"
    };

    public static int getSubtitleColorIndex() {
        int value = Prefers.getInt("subtitle_color_index", 0);
        return value >= 0 && value < SUBTITLE_COLORS.length ? value : 0;
    }

    public static void putSubtitleColorIndex(int value) {
        Prefers.put("subtitle_color_index", value >= 0 && value < SUBTITLE_COLORS.length ? value : 0);
    }

    public static int getSubtitleColorArgb() {
        return SUBTITLE_COLORS[getSubtitleColorIndex()];
    }

    public static String getSubtitleColorLabel() {
        return SUBTITLE_COLOR_LABELS[getSubtitleColorIndex()];
    }

    public static int getSubtitleFontIndex() {
        int value = Prefers.getInt("subtitle_font_index", 0);
        return value >= 0 && value < SUBTITLE_FONT_IDS.length ? value : 0;
    }

    public static void putSubtitleFontIndex(int value) {
        Prefers.put("subtitle_font_index", value >= 0 && value < SUBTITLE_FONT_IDS.length ? value : 0);
    }

    public static String getSubtitleFontId() {
        return SUBTITLE_FONT_IDS[getSubtitleFontIndex()];
    }

    public static String getSubtitleFontLabel() {
        return SUBTITLE_FONT_LABELS[getSubtitleFontIndex()];
    }

    public static android.graphics.Typeface getSubtitleTypeface() {
        try {
            String id = getSubtitleFontId();
            if ("system".equals(id)) return android.graphics.Typeface.SANS_SERIF;
            java.io.File file = new java.io.File(App.get().getFilesDir(), "subtitle_fonts/" + id + ".ttf");
            if (file.isFile() && file.length() > 1000) return android.graphics.Typeface.createFromFile(file);
            return android.graphics.Typeface.createFromAsset(App.get().getAssets(), "fonts/" + id + ".ttf");
        } catch (Throwable ignored) {
            return android.graphics.Typeface.SANS_SERIF;
        }
    }

    // EXO 字体放大：对全部字幕字体生效（不再限于义启粗楷），默认 1.20x。
    private static final float[] KAITI_SCALES = {1.00f, 1.15f, 1.20f, 1.30f, 1.40f, 1.50f, 1.60f};
    private static final String[] KAITI_SCALE_LABELS = {"1.00x", "1.15x", "1.20x", "1.30x", "1.40x", "1.50x", "1.60x"};

    public static int getKaiTiScaleCount() {
        return KAITI_SCALES.length;
    }

    public static int getKaiTiScaleIndex() {
        int value = Prefers.getInt("subtitle_kaiti_scale_index", 2);
        return value >= 0 && value < KAITI_SCALES.length ? value : 2;
    }

    public static void putKaiTiScaleIndex(int value) {
        Prefers.put("subtitle_kaiti_scale_index", Math.max(0, Math.min(value, KAITI_SCALES.length - 1)));
    }

    public static float getKaiTiScaleFactor() {
        return KAITI_SCALES[getKaiTiScaleIndex()];
    }

    public static String getKaiTiScaleLabel() {
        return KAITI_SCALE_LABELS[getKaiTiScaleIndex()];
    }

    public static boolean isKaiTiLikeSubtitleFont() {
        String id = getSubtitleFontId();
        return "yiqicukai".equals(id);
    }

    public static float getEffectiveSubtitleFontScale() {
        return getKaiTiScaleFactor();
    }

    /** 当前视频文件大小显示开关，默认开启。 */
    public static boolean isShowVideoSize() {
        return Prefers.getBoolean("show_video_size", true);
    }

    public static void putShowVideoSize(boolean enabled) {
        Prefers.put("show_video_size", enabled);
    }

    /** 退出时清理缓存阈值：0=关闭，6/8/10=缓存达到对应 GB 后清理；默认 10G。 */
    public static int getExitClearCacheGb() {
        int value = Prefers.getInt("exit_clear_cache_gb", 10);
        return value == 0 || value == 6 || value == 8 || value == 10 ? value : 10;
    }

    public static void putExitClearCacheGb(int gb) {
        Prefers.put("exit_clear_cache_gb", gb == 0 || gb == 6 || gb == 8 || gb == 10 ? gb : 10);
    }

    /** 搜索并发线程数：默认 32，运行范围 1..100，个性设置提供常用档位。 */
    public static int getSearchThread() {
        return Math.max(1, Math.min(100, Prefers.getInt("search_thread", 32)));
    }

    public static void putSearchThread(int threads) {
        Prefers.put("search_thread", Math.max(1, Math.min(100, threads)));
    }

    /** MPV 原画截图入口显示开关，默认开启。 */
    public static boolean isMpvScreenshotEnabled() {
        return Prefers.getBoolean("mpv_screenshot_enabled", true);
    }

    public static void putMpvScreenshotEnabled(boolean enabled) {
        Prefers.put("mpv_screenshot_enabled", enabled);
    }


    // ---------- 自动备份 ----------
    public static boolean isAutoBackup() {
        return Prefers.getBoolean("auto_backup", false);
    }

    public static void putAutoBackup(boolean enabled) {
        Prefers.put("auto_backup", enabled);
    }

    // ---------- 家长控制：启动密码锁 ----------
    /** Android 版本兼容的外部文件访问检查，自动备份只在有写入权限时执行。 */
    public static boolean hasFileAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (android.os.Environment.isExternalStorageManager()) return true;
            if (Build.VERSION.SDK_INT >= 33) {
                try {
                    if (androidx.core.content.ContextCompat.checkSelfPermission(App.get(), "android.permission.READ_MEDIA_IMAGES") == android.content.pm.PackageManager.PERMISSION_GRANTED) return true;
                    if (androidx.core.content.ContextCompat.checkSelfPermission(App.get(), "android.permission.READ_MEDIA_VIDEO") == android.content.pm.PackageManager.PERMISSION_GRANTED) return true;
                    if (androidx.core.content.ContextCompat.checkSelfPermission(App.get(), "android.permission.READ_MEDIA_AUDIO") == android.content.pm.PackageManager.PERMISSION_GRANTED) return true;
                } catch (Throwable ignored) {
                }
            }
            return false;
        }
        return androidx.core.content.ContextCompat.checkSelfPermission(App.get(), android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
                && androidx.core.content.ContextCompat.checkSelfPermission(App.get(), android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isChildLockEnabled() {
        return Prefers.getBoolean("child_lock_enabled", false);
    }

    public static void putChildLockEnabled(boolean enabled) {
        Prefers.put("child_lock_enabled", enabled);
    }

    public static String getChildLockPasswordHash() {
        return Prefers.getString("child_lock_password_hash", "");
    }

    public static void putChildLockPasswordHash(String hash) {
        Prefers.put("child_lock_password_hash", hash == null ? "" : hash);
    }

    public static String hashChildLockPassword(String password) {
        if (password == null || password.isEmpty()) return "";
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(password.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte b : digest) result.append(String.format("%02x", b));
            return result.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static boolean verifyChildLockPassword(String password) {
        String saved = getChildLockPasswordHash();
        return saved != null && !saved.isEmpty() && saved.equalsIgnoreCase(hashChildLockPassword(password));
    }

}
