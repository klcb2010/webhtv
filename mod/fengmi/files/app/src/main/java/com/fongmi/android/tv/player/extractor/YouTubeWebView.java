package com.fongmi.android.tv.player.extractor;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Base64;
import android.webkit.CookieManager;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.player.sabr.PoTokenWebViewMinter;
import com.fongmi.android.tv.utils.ModDebugLog;
import com.fongmi.android.tv.utils.WebViewUtil;
import com.github.catvod.net.OkHttp;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * fengmi: YouTube 匿名兜底解析（当内置 NewPipe 提取被 YouTube 风控 / LOGIN_REQUIRED 拦住时）。
 *
 * <p>两条路：
 * <ol>
 *   <li>隐藏 WebView 打开 watch 页面，页面自身用 BotGuard 拿 poToken 后重新请求 player 接口，
 *       轮询 {@code movie_player.getPlayerResponse()} 拿到流信息（短超时，快）；</li>
 *   <li>WebView 页面仍被要求登录时，用 {@link PoTokenWebViewMinter} 铸 content-bound poToken +
 *       visitorData，直接 POST innertube {@code youtubei/v1/player}（WEB client，带
 *       serviceIntegrityDimensions.poToken），用返回的 streamingData 取流。</li>
 * </ol>
 *
 * <p>全程无界面、不弹窗；失败返回 null，由调用方照旧走失败分支。</p>
 */
final class YouTubeWebView {

    private static final String TAG = "YT";
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final String FALLBACK_API_KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8";
    private static final String FALLBACK_CLIENT_VERSION = "2.20250101.00.00";
    private static final long FIRST_DELAY_MS = 1500L;
    private static final long POLL_MS = 700L;
    private static final long PAGE_TIMEOUT_MS = 5000L;
    private static final long PAGE_AWAIT_MS = PAGE_TIMEOUT_MS + 4000L;
    private static final long CACHE_TTL_MS = 10 * 60 * 1000L;
    private static final int CACHE_SIZE = 16;

    // 返回紧凑 JSON；非 OK 时只返回 status/reason，让 Java 侧继续轮询（最多 PAGE_TIMEOUT_MS）
    private static final String SCRIPT = "(function(){try{"
            + "var r0=window.ytInitialPlayerResponse||null;"
            + "var r1=null;"
            + "var p=document.getElementById('movie_player');"
            + "if(p&&typeof p.getPlayerResponse==='function'){try{r1=p.getPlayerResponse();}catch(e){}}"
            + "var r=(r1&&r1.streamingData)?r1:((r0&&r0.streamingData)?r0:(r1||r0));"
            + "if(!r)return '';"
            + "var ps=r.playabilityStatus||{};var st=ps.status||'';if(!st)return '';"
            + "if(st!=='OK')return JSON.stringify({status:st,reason:ps.reason||''});"
            + "var sd=r.streamingData;if(!sd)return JSON.stringify({status:'NOSTREAM'});"
            + "var out={status:'OK',duration:(r.videoDetails&&r.videoDetails.lengthSeconds)?parseInt(r.videoDetails.lengthSeconds,10):0,fmts:[],v:null,a:null};"
            + "var fm=sd.formats||[];"
            + "for(var i=0;i<fm.length;i++){var f=fm[i];if(!f.url)continue;out.fmts.push({i:f.itag||0,w:f.width||0,h:f.height||0,m:f.mimeType||'',c:f.codec||'',b:f.bitrate||0,u:f.url});}"
            + "var ad=sd.adaptiveFormats||[];"
            + "var bv=null,bh=-1,bb=-1;"
            + "for(var j=0;j<ad.length;j++){var x=ad[j];if(!x.url||!x.mimeType)continue;if(x.mimeType.indexOf('video/')!==0)continue;var h=x.height||0;if(h>bh||(h===bh&&(x.bitrate||0)>bb)){bv=x;bh=h;bb=x.bitrate||0;}}"
            + "if(bv)out.v={i:bv.itag||0,u:bv.url,m:bv.mimeType,c:bv.codec||'',b:bv.bitrate||0,w:bv.width||0,h:bv.height||0,f:bv.fps||0,ir:bv.initRange,ix:bv.indexRange};"
            + "var ba=null,br=-1;"
            + "for(var k=0;k<ad.length;k++){var y=ad[k];if(!y.url||!y.mimeType)continue;if(y.mimeType.indexOf('audio/')!==0)continue;var ab=y.bitrate||0;if(y.mimeType.indexOf('mp4')>=0&&ab<=170000&&ab>br){ba=y;br=ab;}}"
            + "if(!ba){for(var m=0;m<ad.length;m++){var z=ad[m];if(z.url&&z.mimeType&&z.mimeType.indexOf('audio/')===0){ba=z;break;}}}"
            + "if(ba)out.a={i:ba.itag||0,u:ba.url,m:ba.mimeType,c:ba.codec||'',b:ba.bitrate||0,ir:ba.initRange,ix:ba.indexRange};"
            + "return JSON.stringify(out);"
            + "}catch(e){return '';}})()";

    private static final Map<String, CacheEntry> CACHE = new LinkedHashMap<String, CacheEntry>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    private YouTubeWebView() {
    }

    static final class Track {
        int itag;
        String url;
        String mimeType;
        String codec;
        long bitrate;
        int width;
        int height;
        int fps;
        long initStart;
        long initEnd;
        long indexStart;
        long indexEnd;
    }

    static final class Data {
        String status = "";
        long duration;
        final List<Track> formats = new ArrayList<>();
        Track video;
        Track audio;
    }

    private static final class CacheEntry {
        final Data data;
        final long time;

        CacheEntry(Data data) {
            this.data = data;
            this.time = SystemClock.elapsedRealtime();
        }
    }

    static Data load(String videoId, boolean useCache) {
        if (TextUtils.isEmpty(videoId)) return null;
        if (useCache) {
            synchronized (CACHE) {
                CacheEntry entry = CACHE.get(videoId);
                if (entry != null && SystemClock.elapsedRealtime() - entry.time < CACHE_TTL_MS) {
                    ModDebugLog.i(TAG, "webview cache hit id=" + videoId);
                    return entry.data;
                }
            }
        }
        long started = SystemClock.elapsedRealtime();
        Data data = WebViewUtil.support() ? loadPage(videoId, started) : null;
        if (data == null) data = loadInnertube(videoId, started);
        if (data == null) {
            ModDebugLog.w(TAG, "webview fallback give up id=" + videoId + " ms=" + (SystemClock.elapsedRealtime() - started));
            return null;
        }
        ModDebugLog.i(TAG, "webview ready id=" + videoId + " ms=" + (SystemClock.elapsedRealtime() - started)
                + " dur=" + data.duration + " formats=" + data.formats.size()
                + " v=" + (data.video == null ? "-" : data.video.itag + "@" + data.video.height)
                + " a=" + (data.audio == null ? "-" : data.audio.itag + "@" + data.audio.bitrate));
        synchronized (CACHE) {
            CACHE.put(videoId, new CacheEntry(data));
        }
        return data;
    }

    // ---------------------------------------------------------------- 路线 1：隐藏 WebView 打开页面
    private static Data loadPage(String videoId, long started) {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Data> payload = new AtomicReference<>();
        AtomicReference<String> error = new AtomicReference<>();
        AtomicReference<String> lastStatus = new AtomicReference<>();
        Handler handler = new Handler(Looper.getMainLooper());
        handler.post(() -> start(videoId, handler, payload, error, lastStatus, done));
        boolean completed;
        try {
            completed = done.await(PAGE_AWAIT_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
        if (!completed) {
            ModDebugLog.w(TAG, "webview page timeout id=" + videoId + " ms=" + (SystemClock.elapsedRealtime() - started));
            return null;
        }
        Data data = payload.get();
        if (data == null) {
            ModDebugLog.w(TAG, "webview page failed id=" + videoId + " " + (error.get() == null ? "" : error.get())
                    + (lastStatus.get() == null ? "" : " status=" + lastStatus.get())
                    + " ms=" + (SystemClock.elapsedRealtime() - started));
        }
        return data;
    }

    private static void start(String videoId, Handler handler,
                              AtomicReference<Data> payload, AtomicReference<String> error,
                              AtomicReference<String> lastStatus, CountDownLatch done) {
        WebView view;
        try {
            view = new WebView(App.get());
        } catch (Throwable t) {
            error.set("create " + t);
            done.countDown();
            return;
        }
        try {
            WebSettings settings = view.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setDatabaseEnabled(true);
            settings.setUserAgentString(UA);
            settings.setLoadWithOverviewMode(true);
            settings.setUseWideViewPort(true);
            settings.setMediaPlaybackRequiresUserGesture(false);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
            CookieManager cookies = CookieManager.getInstance();
            cookies.setAcceptCookie(true);
            cookies.setAcceptThirdPartyCookies(view, true);
        } catch (Throwable ignored) {
        }
        AtomicBoolean finished = new AtomicBoolean(false);
        Runnable cleanup = () -> {
            if (!finished.compareAndSet(false, true)) return;
            try {
                view.stopLoading();
            } catch (Throwable ignored) {
            }
            try {
                view.loadUrl("about:blank");
            } catch (Throwable ignored) {
            }
            try {
                view.destroy();
            } catch (Throwable ignored) {
            }
            done.countDown();
        };
        long deadline = SystemClock.elapsedRealtime() + PAGE_TIMEOUT_MS;
        Runnable[] poll = new Runnable[1];
        poll[0] = () -> {
            if (finished.get()) return;
            if (SystemClock.elapsedRealtime() > deadline) {
                error.set("poll timeout");
                cleanup.run();
                return;
            }
            try {
                view.evaluateJavascript(SCRIPT, value -> {
                    if (finished.get()) return;
                    String text = decode(value);
                    if (text != null) {
                        String status = statusOf(text);
                        if ("OK".equals(status)) {
                            Data data = parseCompact(text);
                            if (data != null) {
                                payload.set(data);
                                cleanup.run();
                                return;
                            }
                        } else if ("NOSTREAM".equals(status)) {
                            error.set("no stream");
                            cleanup.run();
                            return;
                        } else if (!status.isEmpty()) {
                            lastStatus.set(status + " " + reasonOf(text));
                        }
                    }
                    handler.postDelayed(poll[0], POLL_MS);
                });
            } catch (Throwable t) {
                error.set("eval " + t);
                cleanup.run();
            }
        };
        view.setWebViewClient(new WebViewClient() {
            @Override
            public void onReceivedError(WebView v, WebResourceRequest request, WebResourceError err) {
                if (request != null && request.isForMainFrame()) error.set("page " + err.getErrorCode());
            }
        });
        try {
            view.loadUrl("https://www.youtube.com/watch?v=" + videoId);
        } catch (Throwable t) {
            error.set("load " + t);
            cleanup.run();
            return;
        }
        handler.postDelayed(poll[0], FIRST_DELAY_MS);
        handler.postDelayed(cleanup, PAGE_TIMEOUT_MS + 1500L);
    }

    // ---------------------------------------------------------------- 路线 2：poToken + innertube player
    private static final String VR_UA = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12; en_US; Quest 3 Build/SQ3A.220605.009.A1) gzip";

    private static Data loadInnertube(String videoId, long started) {
        try {
            String loginCookie = YouTubeLogin.cookie();
            if (!loginCookie.isEmpty()) {
                // 已登录：优先用账号 Cookie（跳过匿名 poToken，避免 visitorData 与 Cookie 不一致）
                String[] cfg = fetchYtcfg(loginCookie);
                String visitorData = cfg == null ? "" : cfg[0];
                String clientVersion = cfg == null || cfg[1].isEmpty() ? FALLBACK_CLIENT_VERSION : cfg[1];
                String apiKey = cfg == null || cfg[2].isEmpty() ? FALLBACK_API_KEY : cfg[2];
                ModDebugLog.i(TAG, "innertube login cookie=" + loginCookie.length() + " visitor=" + visitorData.length()
                        + " ver=" + clientVersion + " ms=" + (SystemClock.elapsedRealtime() - started));
                Data data = tryClient("web-login", "WEB", clientVersion, "1", UA, null, visitorData, null, apiKey, loginCookie, videoId, started);
                if (data != null) return data;
                return tryClient("android_vr-login", "ANDROID_VR", "1.60.19", "28", VR_UA, vrContext(), visitorData, null, apiKey, loginCookie, videoId, started);
            }
            PoTokenWebViewMinter minter = new PoTokenWebViewMinter(OkHttp.client());
            byte[] bytes = minter.poToken(videoId);
            String token = minter.tokenText();
            if (token == null || token.isEmpty()) {
                if (bytes == null || bytes.length == 0) return null;
                token = Base64.encodeToString(bytes, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
            }
            String visitorData = minter.visitorData() == null ? "" : minter.visitorData();
            String clientVersion = minter.clientVersion() == null ? "" : minter.clientVersion();
            String apiKey = minter.apiKey() == null ? "" : minter.apiKey();
            String cookie = minter.cookie() == null ? "" : minter.cookie();
            if (clientVersion.isEmpty()) clientVersion = FALLBACK_CLIENT_VERSION;
            if (apiKey.isEmpty()) apiKey = FALLBACK_API_KEY;
            ModDebugLog.i(TAG, "innertube token=" + token.length() + " visitor=" + visitorData.length()
                    + " cookie=" + cookie.length() + " login=false ver=" + clientVersion
                    + " ms=" + (SystemClock.elapsedRealtime() - started));
            Data data = tryClient("web", "WEB", clientVersion, "1", UA, null, visitorData, token, apiKey, cookie, videoId, started);
            if (data != null) return data;
            return tryClient("android_vr", "ANDROID_VR", "1.60.19", "28", VR_UA, vrContext(), visitorData, token, apiKey, cookie, videoId, started);
        } catch (Throwable t) {
            ModDebugLog.w(TAG, "innertube failed ms=" + (SystemClock.elapsedRealtime() - started) + " " + t);
            return null;
        }
    }

    private static JSONObject vrContext() {
        try {
            JSONObject vr = new JSONObject();
            vr.put("deviceMake", "Oculus");
            vr.put("deviceModel", "Quest 3");
            vr.put("androidSdkVersion", 32);
            vr.put("osName", "Android");
            vr.put("osVersion", "12");
            return vr;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 用 Cookie 抓 youtube 首页 ytcfg，取 [VISITOR_DATA, INNERTUBE_CLIENT_VERSION, INNERTUBE_API_KEY]。 */
    private static String[] fetchYtcfg(String cookie) {
        try {
            Request request = new Request.Builder().url("https://www.youtube.com/")
                    .header("User-Agent", UA)
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .header("Cookie", cookie)
                    .build();
            try (Response response = OkHttp.client(15000L).newCall(request).execute()) {
                if (!response.isSuccessful() || response.body() == null) return null;
                String html = response.body().string();
                return new String[]{match(html, "\"VISITOR_DATA\":\"(.*?)\""), match(html, "\"INNERTUBE_CLIENT_VERSION\":\"(.*?)\""), match(html, "\"INNERTUBE_API_KEY\":\"(.*?)\"" )};
            }
        } catch (Throwable t) {
            ModDebugLog.w(TAG, "ytcfg fetch failed " + t);
            return null;
        }
    }

    private static String match(String text, String regex) {
        try {
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(regex).matcher(text);
            return matcher.find() ? matcher.group(1) : "";
        } catch (Throwable t) {
            return "";
        }
    }

    private static Data tryClient(String tag, String name, String version, String clientId, String userAgent,
                                  JSONObject extra, String visitorData, String token, String apiKey,
                                  String cookie, String videoId, long started) {
        try {
            JSONObject client = new JSONObject();
            client.put("clientName", name);
            client.put("clientVersion", version);
            client.put("hl", "en");
            client.put("gl", "US");
            if (!visitorData.isEmpty()) client.put("visitorData", visitorData);
            if (extra != null) {
                for (java.util.Iterator<String> it = extra.keys(); it.hasNext(); ) {
                    String k = it.next();
                    client.put(k, extra.get(k));
                }
            }
            JSONObject body = new JSONObject();
            body.put("context", new JSONObject().put("client", client));
            body.put("videoId", videoId);
            body.put("contentCheckOk", true);
            body.put("racyCheckOk", true);
            if (token != null && !token.isEmpty()) body.put("serviceIntegrityDimensions", new JSONObject().put("poToken", token));
            Request.Builder builder = new Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false&key=" + apiKey)
                    .header("User-Agent", userAgent)
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .header("Origin", "https://www.youtube.com")
                    .header("Referer", "https://www.youtube.com/watch?v=" + videoId)
                    .header("X-Goog-Visitor-Id", visitorData)
                    .header("X-Youtube-Client-Name", clientId)
                    .header("X-Youtube-Client-Version", version)
                    .post(RequestBody.create(body.toString(), MediaType.parse("application/json")));
            if (cookie != null && !cookie.isEmpty()) builder.header("Cookie", cookie);
            try (Response response = OkHttp.client(15000L).newCall(builder.build()).execute()) {
                if (!response.isSuccessful()) {
                    ModDebugLog.w(TAG, "innertube(" + tag + ") http=" + response.code() + " ms=" + (SystemClock.elapsedRealtime() - started));
                    return null;
                }
                ResponseBody rb = response.body();
                if (rb == null) return null;
                Data data = fromPlayerResponse(new JSONObject(rb.string()), started, tag);
                if (data != null) ModDebugLog.i(TAG, "innertube(" + tag + ") ok");
                return data;
            }
        } catch (Throwable t) {
            ModDebugLog.w(TAG, "innertube(" + tag + ") failed " + t);
            return null;
        }
    }

    private static Data fromPlayerResponse(JSONObject r, long started, String tag) {
        JSONObject ps = r.optJSONObject("playabilityStatus");
        String status = ps == null ? "" : ps.optString("status", "");
        if (!"OK".equals(status)) {
            ModDebugLog.w(TAG, "innertube(" + tag + ") status=" + status + " reason=" + (ps == null ? "" : ps.optString("reason", ""))
                    + " ms=" + (SystemClock.elapsedRealtime() - started));
            return null;
        }
        JSONObject sd = r.optJSONObject("streamingData");
        if (sd == null) {
            ModDebugLog.w(TAG, "innertube(" + tag + ") no streamingData");
            return null;
        }
        Data data = new Data();
        data.status = status;
        JSONObject details = r.optJSONObject("videoDetails");
        data.duration = details == null ? 0L : details.optLong("lengthSeconds", 0L);
        JSONArray fm = sd.optJSONArray("formats");
        if (fm != null) {
            for (int i = 0; i < fm.length(); i++) {
                Track track = rawTrack(fm.optJSONObject(i));
                if (track != null) data.formats.add(track);
            }
            data.formats.sort((a, b) -> Integer.compare(b.height, a.height));
        }
        JSONArray ad = sd.optJSONArray("adaptiveFormats");
        if (ad != null) {
            Track video = null;
            Track audioMp4 = null;
            Track audioAny = null;
            for (int i = 0; i < ad.length(); i++) {
                JSONObject item = ad.optJSONObject(i);
                if (item == null) continue;
                String mime = item.optString("mimeType", "");
                Track track = rawTrack(item);
                if (track == null) continue;
                if (mime.startsWith("video/")) {
                    if (video == null || track.height > video.height
                            || (track.height == video.height && track.bitrate > video.bitrate)) video = track;
                } else if (mime.startsWith("audio/")) {
                    if (audioAny == null) audioAny = track;
                    if (mime.contains("mp4") && track.bitrate <= 170000 && (audioMp4 == null || track.bitrate > audioMp4.bitrate)) audioMp4 = track;
                }
            }
            data.video = video;
            data.audio = audioMp4 != null ? audioMp4 : audioAny;
        }
        return data;
    }

    private static Track rawTrack(JSONObject item) {
        if (item == null) return null;
        String url = item.optString("url", "");
        if (url.isEmpty()) return null;
        Track track = new Track();
        track.itag = item.optInt("itag", 0);
        track.url = url;
        track.mimeType = item.optString("mimeType", "");
        track.codec = "";
        track.bitrate = item.optLong("bitrate", 0L);
        track.width = item.optInt("width", 0);
        track.height = item.optInt("height", 0);
        track.fps = item.optInt("fps", 0);
        JSONObject init = item.optJSONObject("initRange");
        if (init != null) {
            track.initStart = number(init.optString("start", "0"));
            track.initEnd = number(init.optString("end", "0"));
        }
        JSONObject index = item.optJSONObject("indexRange");
        if (index != null) {
            track.indexStart = number(index.optString("start", "0"));
            track.indexEnd = number(index.optString("end", "0"));
        }
        return track;
    }

    private static String decode(String value) {
        if (value == null || value.isEmpty() || "null".equals(value)) return null;
        try {
            Object decoded = new JSONTokener(value).nextValue();
            if (!(decoded instanceof String)) return null;
            String text = (String) decoded;
            return text.isEmpty() ? null : text;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String statusOf(String text) {
        try {
            return new JSONObject(text).optString("status", "");
        } catch (Throwable t) {
            return "";
        }
    }

    private static String reasonOf(String text) {
        try {
            return new JSONObject(text).optString("reason", "");
        } catch (Throwable t) {
            return "";
        }
    }

    private static Data parseCompact(String text) {
        try {
            JSONObject json = new JSONObject(text);
            Data data = new Data();
            data.status = json.optString("status", "OK");
            data.duration = json.optLong("duration", 0L);
            JSONArray formats = json.optJSONArray("fmts");
            if (formats != null) {
                for (int i = 0; i < formats.length(); i++) {
                    Track track = compactTrack(formats.optJSONObject(i));
                    if (track != null) data.formats.add(track);
                }
                data.formats.sort((a, b) -> Integer.compare(b.height, a.height));
            }
            data.video = compactTrack(json.optJSONObject("v"));
            data.audio = compactTrack(json.optJSONObject("a"));
            return data;
        } catch (Throwable t) {
            ModDebugLog.w(TAG, "webview parse failed " + t);
            return null;
        }
    }

    private static Track compactTrack(JSONObject item) {
        if (item == null) return null;
        String url = item.optString("u", "");
        if (url.isEmpty()) return null;
        Track track = new Track();
        track.itag = item.optInt("i", 0);
        track.url = url;
        track.mimeType = item.optString("m", "");
        track.codec = item.optString("c", "");
        track.bitrate = item.optLong("b", 0L);
        track.width = item.optInt("w", 0);
        track.height = item.optInt("h", 0);
        track.fps = item.optInt("f", 0);
        JSONObject init = item.optJSONObject("ir");
        if (init != null) {
            track.initStart = number(init.optString("start", "0"));
            track.initEnd = number(init.optString("end", "0"));
        }
        JSONObject index = item.optJSONObject("ix");
        if (index != null) {
            track.indexStart = number(index.optString("start", "0"));
            track.indexEnd = number(index.optString("end", "0"));
        }
        return track;
    }

    private static long number(String value) {
        try {
            return Long.parseLong(value.trim());
        } catch (Throwable t) {
            return 0L;
        }
    }
}
