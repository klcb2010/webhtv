#!/usr/bin/env python3
"""Fengmi: YouTube / NewPipe runtime port (FongMi/TV 5.9.x NewPipe v2 layout -> 5.8.9 base).

- app/YouTube.java + YouTubeFormats + SabrSource + player/sabr/* come from mod/fengmi/files.
- catvod RuntimeModule + NewPipeRuntime come from mod/fengmi/files.
- this hook wires the remaining call sites: Result / PlaySpec / MediaItemFactory /
  ExoMediaSourceFactory / ExoPlayerEngine / ExoErrorMessageProvider / PlayerEngineFactory /
  PlayerManager timeout / module UI (mobile + leanback) / assets module / strings / manifest /
  gradle deps / proguard / removal of the old in-app NewPipeExtractor downloader.
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
MARK = "fengmi.newpipe"
J = "app/src/main/java/com/fongmi/android/tv"


def read(rel: str) -> str:
    return (ROOT / rel).read_text(encoding="utf-8")


def write(rel: str, text: str) -> None:
    (ROOT / rel).write_text(text, encoding="utf-8")


def patch(rel: str, pairs: list[tuple[str, str]]) -> None:
    text = read(rel)
    if MARK in text:
        print(f"[newpipe] already patched {rel}")
        return
    for old, new in pairs:
        if text.count(old) != 1:
            raise SystemExit(f"[newpipe] ERROR: anchor count {text.count(old)} in {rel}: {old[:70]!r}")
        text = text.replace(old, new, 1)
    write(rel, text)
    print(f"[newpipe] patched {rel}")


# ---------------------------------------------------------------- bean/Result.java
def patch_result() -> None:
    rel = f"{J}/bean/Result.java"
    patch(rel, [
        (
            "public class Result implements Parcelable {\n",
            "public class Result implements Parcelable {\n\n"
            "    public static final int YOUTUBE_DIRECT_QUALITY = 0;\n"
            "    public static final int YOUTUBE_SABR_QUALITY = 1;\n",
        ),
        (
            "import androidx.annotation.NonNull;\n",
            "import androidx.annotation.NonNull;\nimport androidx.annotation.Nullable;\n",
        ),
        (
            "import com.fongmi.android.tv.gson.UrlAdapter;\n",
            "import com.fongmi.android.tv.gson.UrlAdapter;\nimport com.fongmi.android.tv.player.extractor.SabrSource;\n",
        ),
        (
            "    private transient Auth.Context auth;\n",
            "    private transient Auth.Context auth;\n"
            "    private transient SabrSource sabr;\n"
            "    private transient String sabrUrl;\n"
            "    private transient String youTubeDirectQuality;\n",
        ),
        (
            "    public void setUrl(String url) {\n        this.url = getUrl().replace(url);\n    }\n",
            "    public void setUrl(String url) {\n"
            "        // fengmi.newpipe\n"
            "        if ((youTubeDirectQuality != null || getSabr() != null) && !getUrl().v().equals(url)) {\n"
            "            if (youTubeDirectQuality != null) this.url = null;\n"
            "            youTubeDirectQuality = null;\n"
            "            sabr = null;\n"
            "            sabrUrl = null;\n"
            "        }\n"
            "        this.url = getUrl().replace(url);\n"
            "    }\n",
        ),
        (
            "    public void setAuth(Auth.Context auth) {\n        this.auth = auth;\n    }\n",
            "    public void setAuth(Auth.Context auth) {\n        this.auth = auth;\n    }\n"
            "\n"
            "    public SabrSource getSabr() {\n"
            "        return sabrUrl != null && sabrUrl.equals(getUrl().v()) ? sabr : null;\n"
            "    }\n"
            "\n"
            "    public void useYouTubeSource(@Nullable SabrSource sabr, @Nullable Url qualities) {\n"
            "        setDirect();\n"
            "        this.sabr = sabr;\n"
            "        if (qualities == null) {\n"
            "            sabrUrl = sabr == null ? null : getUrl().v();\n"
            "            youTubeDirectQuality = null;\n"
            "        } else {\n"
            "            url = qualities;\n"
            "            sabrUrl = qualities.v(1);\n"
            "            youTubeDirectQuality = qualities.n(0);\n"
            "        }\n"
            "        header = null;\n"
            "        auth = null;\n"
            "        click = null;\n"
            "        format = null;\n"
            "    }\n"
            "\n"
            "    public void selectYouTubeQuality(int position) {\n"
            "        if (youTubeDirectQuality != null && position >= 0) getUrl().set(position);\n"
            "    }\n"
            "\n"
            "    @Nullable\n"
            "    public String getYouTubeDirectQuality() {\n"
            "        return youTubeDirectQuality;\n"
            "    }\n",
        ),
    ])


# ---------------------------------------------------------------- player/media/PlaySpec.java
def patch_playspec() -> None:
    rel = f"{J}/player/media/PlaySpec.java"
    patch(rel, [
        (
            "import com.fongmi.android.tv.bean.Timeshift;\n",
            "import com.fongmi.android.tv.bean.Timeshift;\nimport com.fongmi.android.tv.player.extractor.SabrSource;\n",
        ),
        (
            "    private Auth.Context auth;\n",
            "    private Auth.Context auth;\n    private SabrSource sabr;\n",
        ),
        (
            "        PlaySpec spec = new PlaySpec(key, result.getRealUrl(), result.getHeader(), result.getFormat(), result.getDrm(), result.getSubs(), result.getDanmaku(), metadata);\n        spec.auth = result.getAuth();\n        spec.timeshift = result.getTimeshift();\n        return spec;\n    }\n\n    public static PlaySpec fromParse(",
            "        PlaySpec spec = new PlaySpec(key, result.getRealUrl(), result.getHeader(), result.getFormat(), result.getDrm(), result.getSubs(), result.getDanmaku(), metadata);\n        spec.sabr = result.getSabr();\n        spec.auth = result.getAuth();\n        spec.timeshift = result.getTimeshift();\n        return spec;\n    }\n\n    public static PlaySpec fromParse(",
        ),
        (
            "    public void setUrl(String url) {\n        this.url = url;\n    }\n",
            "    public void setUrl(String url) {\n        this.url = url;\n        sabr = null;\n    }\n\n    public SabrSource getSabr() {\n        return sabr;\n    }\n",
        ),
        (
            "    public String getFormat() {\n        if ((format == null || format.isEmpty()) && url != null && url.contains(\"/proxy/mpd/\")) return MimeTypes.APPLICATION_MPD;\n",
            "    public String getFormat() {\n        if (sabr != null) return MimeTypes.APPLICATION_MPD;\n        if ((format == null || format.isEmpty()) && url != null && url.contains(\"/proxy/mpd/\")) return MimeTypes.APPLICATION_MPD;\n",
        ),
    ])


# ---------------------------------------------------------------- player/media/MediaItemFactory.java
def patch_media_item_factory() -> None:
    rel = f"{J}/player/media/MediaItemFactory.java"
    patch(rel, [
        (
            "                .setTag(spec.getAuth())\n",
            "                .setTag(spec.getSabr() == null ? spec.getAuth() : spec.getSabr())\n",
        ),
    ])


# ---------------------------------------------------------------- player/exo/ExoMediaSourceFactory.java
def patch_exo_factory() -> None:
    rel = f"{J}/player/exo/ExoMediaSourceFactory.java"
    patch(rel, [
        (
            "import com.fongmi.android.tv.player.media.ConcatenatingUrl;\n",
            "import com.fongmi.android.tv.player.extractor.SabrSource;\n"
            "import com.fongmi.android.tv.player.media.ConcatenatingUrl;\n"
            "import com.fongmi.android.tv.player.sabr.SabrDataSource;\n"
            "import com.fongmi.android.tv.player.sabr.SabrLoader;\n",
        ),
        (
            "        DataSource.Factory dataSourceFactory = createDataSourceFactory(ExoUtil.extractHeaders(mediaItem), ExoUtil.extractAuth(mediaItem));\n"
            "        MediaSource.Factory factory = new DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory).setSubtitleParserFactory(subtitleParserFactory);\n"
            "        return new ContentTypeResolvingMediaSource.Factory(factory, dataSourceFactory);\n",
            "        // fengmi.newpipe: SABR 轨道走 SabrDataSource，其余保持原有缓存/解析数据源\n"
            "        boolean sabr = mediaItem.localConfiguration.tag instanceof SabrSource;\n"
            "        DataSource.Factory dataSourceFactory = sabr\n"
            "                ? SabrDataSource.wrap(createUpstreamDataSourceFactory(ExoUtil.extractHeaders(mediaItem), null), new SabrLoader((SabrSource) mediaItem.localConfiguration.tag, OkHttp.player(null)))\n"
            "                : createDataSourceFactory(ExoUtil.extractHeaders(mediaItem), ExoUtil.extractAuth(mediaItem));\n"
            "        MediaSource.Factory factory = new DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory).setSubtitleParserFactory(subtitleParserFactory);\n"
            "        if (sabr) return factory.setLoadErrorHandlingPolicy(SabrDataSource.LOAD_POLICY);\n"
            "        return new ContentTypeResolvingMediaSource.Factory(factory, dataSourceFactory);\n",
        ),
    ])


# ---------------------------------------------------------------- player/exo/ExoPlayerEngine.java
def patch_exo_engine() -> None:
    rel = f"{J}/player/exo/ExoPlayerEngine.java"
    patch(rel, [
        (
            "import com.fongmi.android.tv.player.engine.PlayerEngine;\n",
            "import com.fongmi.android.tv.player.engine.PlayerEngine;\nimport com.fongmi.android.tv.player.extractor.SabrSource;\n",
        ),
        (
            "    public ErrorAction handleError(PlaybackException e) {\n",
            "    public ErrorAction handleError(PlaybackException e) {\n"
            "        // fengmi.newpipe: YouTube 验证失败直接失败，不重试；SABR 不走 MIME 重试\n"
            "        if (SabrSource.verificationError(e) != null) return ErrorAction.FATAL;\n",
        ),
        (
            "        if (spec != null) {\n            if (spec != fengmiRetrySpec) {\n",
            "        if (spec != null && spec.getSabr() == null) {\n            if (spec != fengmiRetrySpec) {\n",
        ),
    ])


# ---------------------------------------------------------------- player/exo/ExoErrorMessageProvider.java
def patch_error_provider() -> None:
    rel = f"{J}/player/exo/ExoErrorMessageProvider.java"
    patch(rel, [
        (
            "import com.github.catvod.Proxy;\n",
            "import com.fongmi.android.tv.R;\n"
            "import com.fongmi.android.tv.player.extractor.SabrSource;\n"
            "import com.fongmi.android.tv.utils.ResUtil;\n"
            "import com.github.catvod.Proxy;\n",
        ),
        (
            "    public String get(PlaybackException e) {\n        return switch (e.errorCode) {\n",
            "    public String get(PlaybackException e) {\n"
            "        // fengmi.newpipe\n"
            "        var verification = SabrSource.verificationError(e);\n"
            "        if (verification != null) return ResUtil.getString(verification.isRequired() ? R.string.error_youtube_verification : R.string.error_youtube_pending);\n"
            "        return switch (e.errorCode) {\n",
        ),
    ])


# ---------------------------------------------------------------- player/engine/PlayerEngineFactory.java
def patch_engine_factory() -> None:
    rel = f"{J}/player/engine/PlayerEngineFactory.java"
    patch(rel, [
        (
            "    public static boolean canPreload(PlayerEngine engine, PlaySpec spec) {\n",
            "    public static boolean canPreload(PlayerEngine engine, PlaySpec spec) {\n        if (spec.getSabr() != null) return false;\n",
        ),
        (
            "    static boolean requiresExo(PlaySpec spec) {\n        return isCmg(spec) || ",
            "    static boolean requiresExo(PlaySpec spec) {\n        return spec.getSabr() != null || isCmg(spec) || ",
        ),
    ])


# ---------------------------------------------------------------- player/PlayerManager.java
def patch_player_manager() -> None:
    rel = f"{J}/player/PlayerManager.java"
    patch(rel, [
        (
            "import com.fongmi.android.tv.player.media.MediaItemFactory;\n",
            "import com.fongmi.android.tv.player.extractor.SabrSource;\nimport com.fongmi.android.tv.player.media.MediaItemFactory;\n",
        ),
        (
            "    private void onPlayTimeout() {\n",
            "    private long startupTimeoutMs() {\n"
            "        // fengmi.newpipe: SABR 首次建会话要跑 PO token（WebView）\n"
            "        return spec != null && spec.getSabr() != null ? SabrSource.TOKEN_MINT_TIMEOUT_MS + Constant.TIMEOUT_PLAY : Constant.TIMEOUT_PLAY;\n"
            "    }\n"
            "\n"
            "    private void onPlayTimeout() {\n",
        ),
    ])
    text = read(rel)
    n = text.count("App.post(runnable, Constant.TIMEOUT_PLAY)")
    if n != 3:
        raise SystemExit(f"[newpipe] ERROR: PlayerManager TIMEOUT_PLAY posts = {n}")
    write(rel, text.replace("App.post(runnable, Constant.TIMEOUT_PLAY)", "App.post(runnable, startupTimeoutMs())"))
    print(f"[newpipe] PlayerManager startup timeout -> SABR aware ({n} sites)")


# ---------------------------------------------------------------- model/ModuleViewModel.java
def patch_module_view_model() -> None:
    rel = f"{J}/model/ModuleViewModel.java"
    patch(rel, [
        (
            "import com.github.catvod.runtime.PythonRuntime;\n",
            "import com.github.catvod.runtime.NewPipeRuntime;\nimport com.github.catvod.runtime.PythonRuntime;\n",
        ),
        (
            "            case MPV -> R.drawable.ic_module_mpv;\n        };\n",
            "            case MPV -> R.drawable.ic_module_mpv;\n            case NEWPIPE -> R.drawable.ic_module_newpipe;\n        };\n",
        ),
        (
            "            case MPV -> MpvUtil.loadRuntime();\n        }\n",
            "            case MPV -> MpvUtil.loadRuntime();\n            case NEWPIPE -> NewPipeRuntime.get().check();\n        }\n",
        ),
    ])


# ---------------------------------------------------------------- api/SiteApi.java (spider fallback)
def patch_youtube_spider_fallback() -> None:
    rel = f"{J}/api/SiteApi.java"
    text = read(rel)
    if "youtubeExtractorFallback" in text:
        print(f"[newpipe] already patched {rel} (youtube fallback)")
        return
    pairs = [
        (
            "            if (site.getType() == 3) {\n"
            "                playerContent = site.recent().spider().playerContent(flag, id, VodConfig.get().getFlags());\n"
            "            } else {\n",
            "            if (site.getType() == 3) {\n"
            "                // fengmi.newpipe: 油管类 jar 蜘蛛被 YouTube 风控挡住时回退内置 NewPipe 提取器\n"
            "                try {\n"
            "                    playerContent = site.recent().spider().playerContent(flag, id, VodConfig.get().getFlags());\n"
            "                } catch (Throwable e) {\n"
            "                    Result youtube = youtubeExtractorFallback(site, key, flag, id, e);\n"
            "                    if (youtube != null) return youtube;\n"
            "                    if (e instanceof Exception) throw (Exception) e;\n"
            "                    throw new IllegalStateException(e);\n"
            "                }\n"
            "            } else {\n",
        ),
        (
            "    private static Result directDetail(String id, String target, String name, @StringRes int source) throws Exception {\n",
            "    // fengmi.newpipe: 油管类站点（第三方 jar 蜘蛛）解析失败时回退内置 NewPipe 提取器\n"
            "    private static Result youtubeExtractorFallback(Site site, String key, String flag, String id, Throwable error) {\n"
            "        try {\n"
            "            if (site == null || id == null) return null;\n"
            "            String siteKey = String.valueOf(site.getKey());\n"
            "            String siteName = String.valueOf(site.getName());\n"
            "            String siteApi = String.valueOf(site.getApi());\n"
            "            boolean youtubeSite = siteKey.toLowerCase().contains(\"youtube\")\n"
            "                    || siteName.toLowerCase().contains(\"youtube\")\n"
            "                    || siteApi.toLowerCase().contains(\"youtube\")\n"
            "                    || siteName.contains(\"\\u6cb9\\u7ba1\");\n"
            "            if (!youtubeSite) return null;\n"
            "            String videoId = youtubeVideoId(id);\n"
            "            if (videoId == null) return null;\n"
            "            com.fongmi.android.tv.utils.ModDebugLog.w(\"YT\", \"spider fallback key=\" + siteKey + \" id=\" + id + \" err=\" + error);\n"
            "            Result result = new Result();\n"
            "            result.setUrl(\"https://www.youtube.com/watch?v=\" + videoId);\n"
            "            result.setParse(0);\n"
            "            result.setKey(key);\n"
            "            result.setFlag(flag);\n"
            "            result.setHeader(site.getHeader());\n"
            "            result.setPlayUrl(site.getPlayUrl());\n"
            "            return result;\n"
            "        } catch (Throwable t) {\n"
            "            return null;\n"
            "        }\n"
            "    }\n\n"
            "    private static String youtubeVideoId(String id) {\n"
            "        String value = id.trim();\n"
            "        int at = value.indexOf('@');\n"
            "        if (at > 0) value = value.substring(0, at);\n"
            "        if (value.matches(\"[A-Za-z0-9_-]{11}\")) return value;\n"
            "        int index = value.indexOf(\"v=\");\n"
            "        if (index >= 0) {\n"
            "            String rest = value.substring(index + 2);\n"
            "            int amp = rest.indexOf('&');\n"
            "            if (amp > 0) rest = rest.substring(0, amp);\n"
            "            if (rest.matches(\"[A-Za-z0-9_-]{11}\")) return rest;\n"
            "        }\n"
            "        return null;\n"
            "    }\n\n"
            "    private static Result directDetail(String id, String target, String name, @StringRes int source) throws Exception {\n",
        ),
    ]
    for old, new in pairs:
        if text.count(old) != 1:
            raise SystemExit(f"[newpipe] ERROR: anchor count {text.count(old)} in {rel}: {old[:70]!r}")
        text = text.replace(old, new, 1)
    write(rel, text)
    print(f"[newpipe] patched {rel} (youtube fallback)")


# ---------------------------------------------------------------- model/VideoViewModel.java
def patch_video_view_model() -> None:
    rel = f"{J}/model/VideoViewModel.java"
    patch(rel, [
        (
            "    private Result handleError(Throwable error) {\n        error.printStackTrace();\n",
            "    private Result handleError(Throwable error) {\n"
            "        error.printStackTrace();\n"
            "        // fengmi.newpipe: 站点/解析异常写入调试日志（界面只显示通用文案）\n"
            "        com.fongmi.android.tv.utils.ModDebugLog.w(\"Site\", \"error \" + error + \" | \" + android.util.Log.getStackTraceString(error));\n",
        ),
    ])


# ---------------------------------------------------------------- utils/RuntimeInstaller.java
def patch_runtime_installer() -> None:
    rel = f"{J}/utils/RuntimeInstaller.java"
    patch(rel, [
        (
            "        long version = prefs.getLong(INSTALL_VERSION, 0);\n",
            "        long version = readInstallVersion();\n",
        ),
        (
            "        long version = Prefers.getPrefers().getLong(INSTALL_VERSION, 0);\n",
            "        long version = readInstallVersion();\n",
        ),
        (
            "    private static void resumeConfirmation(Activity activity, boolean requested) {\n",
            "    // fengmi.newpipe: runtimeInstallVersion 可能被旧备份/恢复写成 int，直接 getLong 会抛 ClassCastException\n"
            "    private static long readInstallVersion() {\n"
            "        try {\n"
            "            return Prefers.getPrefers().getLong(INSTALL_VERSION, 0);\n"
            "        } catch (ClassCastException e) {\n"
            "            Object value = Prefers.getPrefers().getAll().get(INSTALL_VERSION);\n"
            "            return value instanceof Number ? ((Number) value).longValue() : 0;\n"
            "        }\n"
            "    }\n"
            "\n"
            "    private static void resumeConfirmation(Activity activity, boolean requested) {\n",
        ),
    ])


# ---------------------------------------------------------------- utils/ApkCache.java
def patch_apk_cache() -> None:
    rel = f"{J}/utils/ApkCache.java"
    text = read(rel)
    old = "(python|nodejs|quickjs|thunder|mpv|bdj)-(arm64_v8a|armeabi_v7a)"
    new = "(python|nodejs|quickjs|thunder|mpv|bdj|newpipe)-(arm64_v8a|armeabi_v7a)"
    if new in text:
        print(f"[newpipe] already patched {rel}")
        return
    if text.count(old) != 1:
        raise SystemExit(f"[newpipe] ERROR: ApkCache anchor {text.count(old)}")
    write(rel, text.replace(old, new, 1))
    print(f"[newpipe] patched {rel}")


# ---------------------------------------------------------------- receiver/RuntimeReceiver.java
def patch_runtime_receiver() -> None:
    rel = f"{J}/receiver/RuntimeReceiver.java"
    patch(rel, [
        (
            "import com.github.catvod.utils.RuntimeModule;\n",
            "import com.fongmi.android.tv.browse.BrowseTree;\nimport com.github.catvod.utils.RuntimeModule;\n",
        ),
        (
            "        if (isRuntimePackage(packageName)) RuntimeModule.refresh();\n",
            "        if (!isRuntimePackage(packageName)) return;\n"
            "        // fengmi.newpipe\n"
            "        RuntimeModule.refresh();\n"
            "        if (RuntimeModule.NEWPIPE.getPackageName().equals(packageName)) BrowseTree.clearVod();\n",
        ),
    ])


# ---------------------------------------------------------------- module UI (leanback + mobile)
def patch_module_ui() -> None:
    lean = "app/src/leanback/java/com/fongmi/android/tv/ui/activity/ModuleActivity.java"
    patch(lean, [
        (
            "ModuleViewModel.get(this, RuntimeModule.MPV)};",
            "ModuleViewModel.get(this, RuntimeModule.MPV), ModuleViewModel.get(this, RuntimeModule.NEWPIPE)};",
        ),
        (
            "mBinding.thunder, mBinding.mpv};",
            "mBinding.thunder, mBinding.mpv, mBinding.newpipe};",
        ),
    ])
    mob = "app/src/mobile/java/com/fongmi/android/tv/ui/fragment/ModuleFragment.java"
    patch(mob, [
        (
            "ModuleViewModel.get(getRoot(), RuntimeModule.MPV)};",
            "ModuleViewModel.get(getRoot(), RuntimeModule.MPV), ModuleViewModel.get(getRoot(), RuntimeModule.NEWPIPE)};",
        ),
        (
            "mBinding.thunder, mBinding.mpv};",
            "mBinding.thunder, mBinding.mpv, mBinding.newpipe};",
        ),
    ])
    include = (
        "\n            <include\n"
        "                android:id=\"@+id/newpipe\"\n"
        "                layout=\"@layout/item_module\"\n"
        "                android:layout_width=\"match_parent\"\n"
        "                android:layout_height=\"wrap_content\"\n"
        "                android:layout_marginTop=\"16dp\" />\n"
    )
    for rel, anchor in (
        ("app/src/leanback/res/layout/activity_module.xml", "                android:id=\"@+id/thunder\"\n"),
        ("app/src/mobile/res/layout/fragment_module.xml", "                android:id=\"@+id/thunder\"\n"),
    ):
        text = read(rel)
        if 'android:id="@+id/newpipe"' in text:
            print(f"[newpipe] already patched {rel}")
            continue
        i = text.find(anchor)
        if i < 0:
            raise SystemExit(f"[newpipe] ERROR: {rel} thunder include missing")
        end = text.find("/>", i)
        if end < 0:
            raise SystemExit(f"[newpipe] ERROR: {rel} thunder include not closed")
        end += 2
        write(rel, text[:end] + "\n" + include + text[end:])
        print(f"[newpipe] patched {rel}")


# ---------------------------------------------------------------- ui/dialog/ModuleDialog.java
def patch_module_dialog() -> None:
    rel = f"{J}/ui/dialog/ModuleDialog.java"
    patch(rel, [
        (
            "        model = ModuleViewModel.get(requireActivity(), index == 0 ? RuntimeModule.BDJ : RuntimeModule.values()[index - 1]);\n",
            "        // fengmi.newpipe: index 来自模块列表页的固定展示顺序，不能再用 RuntimeModule.values()[index - 1]\n"
            "        model = ModuleViewModel.get(requireActivity(), switch (index) {\n"
            "            case 0 -> RuntimeModule.BDJ;\n"
            "            case 1 -> RuntimeModule.PYTHON;\n"
            "            case 2 -> RuntimeModule.NODEJS;\n"
            "            case 3 -> RuntimeModule.QUICKJS;\n"
            "            case 4 -> RuntimeModule.THUNDER;\n"
            "            case 5 -> RuntimeModule.MPV;\n"
            "            default -> RuntimeModule.NEWPIPE;\n"
            "        });\n",
        ),
    ])


# ---------------------------------------------------------------- strings + manifest
def patch_resources() -> None:
    additions = {
        "app/src/main/res/values/strings.xml": (
            "    <string name=\"error_youtube_verification\">YouTube requires verification to continue playback</string>\n"
            "    <string name=\"error_youtube_pending\">YouTube playback verification is still pending</string>\n"
            "    <string name=\"error_youtube_quality\">%1$s. Select %2$s to resume playback.</string>\n"
        ),
        "app/src/main/res/values-zh-rCN/strings.xml": (
            "    <string name=\"error_youtube_verification\">YouTube 要求验证才能继续播放</string>\n"
            "    <string name=\"error_youtube_pending\">YouTube 尚未完成播放验证</string>\n"
            "    <string name=\"error_youtube_quality\">%1$s，可切换至 %2$s 继续播放</string>\n"
        ),
        "app/src/main/res/values-zh-rTW/strings.xml": (
            "    <string name=\"error_youtube_verification\">YouTube 要求驗證才能繼續播放</string>\n"
            "    <string name=\"error_youtube_pending\">YouTube 尚未完成播放驗證</string>\n"
            "    <string name=\"error_youtube_quality\">%1$s，可切換至 %2$s 繼續播放</string>\n"
        ),
    }
    for rel, block in additions.items():
        text = read(rel)
        if "error_youtube_verification" in text:
            print(f"[newpipe] already patched {rel}")
            continue
        marker = "    <string name=\"error_play_timeout\">"
        i = text.find(marker)
        if i < 0:
            raise SystemExit(f"[newpipe] ERROR: {rel} error_play_timeout missing")
        write(rel, text[:i] + block + text[i:])
        print(f"[newpipe] patched {rel}")

    rel = "app/src/main/AndroidManifest.xml"
    patch(rel, [
        (
            "        <package android:name=\"com.fongmi.runtime.mpv\" />\n",
            "        <package android:name=\"com.fongmi.runtime.mpv\" />\n        <package android:name=\"com.fongmi.runtime.newpipe\" />\n",
        ),
    ])


# ---------------------------------------------------------------- gradle / proguard / old downloader
def patch_build() -> None:
    rel = "app/build.gradle"
    patch(rel, [
        (
            "    implementation libs.newpipeextractor\n",
            "    // fengmi.newpipe: NewPipeExtractor 由运行时模块提供，app 不再内置旧版 v0.26.5\n"
            "    implementation 'androidx.webkit:webkit:1.18.0'\n",
        ),
    ])
    rel = "app/proguard-rules.pro"
    text = read(rel)
    block = (
        "# NewPipeExtractor\n"
        "-keep class org.mozilla.javascript.** { *; }\n"
        "-keep class org.mozilla.classfile.ClassFileWriter\n"
        "-keep class org.schabi.newpipe.extractor.timeago.patterns.** { *; }\n"
        "-keep class org.schabi.newpipe.extractor.services.youtube.protos.** { *; }\n"
        "-dontwarn org.mozilla.javascript.JavaToJSONConverters\n"
        "-dontwarn org.mozilla.javascript.tools.**\n"
        "-dontwarn javax.script.**\n"
        "-dontwarn jdk.dynalink.**\n\n"
    )
    if block in text:
        write(rel, text.replace(block, "", 1))
        print(f"[newpipe] patched {rel}")
    else:
        print(f"[newpipe] WARN: proguard NewPipeExtractor block not found (already removed?)")

    old = ROOT / "app/src/main/java/com/fongmi/android/tv/impl/NewPipeImpl.java"
    if old.is_file():
        old.unlink()
        print("[newpipe] removed old downloader impl/NewPipeImpl.java")


def main() -> None:
    patch_result()
    patch_playspec()
    patch_media_item_factory()
    patch_exo_factory()
    patch_exo_engine()
    patch_error_provider()
    patch_engine_factory()
    patch_player_manager()
    patch_module_view_model()
    patch_runtime_installer()
    patch_apk_cache()
    patch_runtime_receiver()
    patch_module_ui()
    patch_module_dialog()
    patch_video_view_model()
    patch_youtube_spider_fallback()
    patch_resources()
    patch_build()
    print("[newpipe] done")


if __name__ == "__main__":
    main()
