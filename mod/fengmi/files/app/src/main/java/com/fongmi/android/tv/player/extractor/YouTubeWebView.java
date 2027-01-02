package com.fongmi.android.tv.player.extractor;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.webkit.CookieManager;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.utils.ModDebugLog;
import com.fongmi.android.tv.utils.WebViewUtil;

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

/**
 * fengmi: YouTube 隐藏 WebView 兜底解析。
 *
 * <p>内置 NewPipe 提取在没有 poToken 的匿名请求下，遇到被 YouTube 风控的出口 IP 会返回
 * LOGIN_REQUIRED（Sign in to confirm you're not a bot）。此时用不可见的 WebView 打开 watch
 * 页面（等同浏览器环境），页面自身会用 BotGuard 生成 poToken 并重新请求 player 接口，
 * 通过注入 JS 轮询 {@code movie_player.getPlayerResponse()}（拿不到时退回
 * {@code ytInitialPlayerResponse}），得到带 poToken 的流信息。</p>
 *
 * <p>全程无界面、不弹窗；失败返回 null，由调用方照旧走失败分支。</p>
 */
final class YouTubeWebView {

    private static final String TAG = "YT";
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final long FIRST_DELAY_MS = 1500L;
    private static final long POLL_MS = 700L;
    private static final long TIMEOUT_MS = 18000L;
    private static final long CACHE_TTL_MS = 10 * 60 * 1000L;
    private static final int CACHE_SIZE = 16;

    // 返回紧凑 JSON；非 OK 时只返回 status/reason，让 Java 侧继续轮询等页面 BotGuard 重试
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
            + "for(var i=0;i<fm.length;i++){var f=fm[i];if(!f.url)continue;out.fmts.push({i:f.itag||0,w:f.width||0,h:f.height||0,m:f.mimeType||'',u:f.url});}"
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
        if (!WebViewUtil.support()) {
            ModDebugLog.w(TAG, "webview unsupported");
            return null;
        }
        long started = SystemClock.elapsedRealtime();
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Data> payload = new AtomicReference<>();
        AtomicReference<String> error = new AtomicReference<>();
        AtomicReference<String> lastStatus = new AtomicReference<>();
        Handler handler = new Handler(Looper.getMainLooper());
        handler.post(() -> start(videoId, handler, payload, error, lastStatus, done));
        boolean completed;
        try {
            completed = done.await(TIMEOUT_MS + 4000L, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
        if (!completed) {
            ModDebugLog.w(TAG, "webview timeout id=" + videoId + " ms=" + (SystemClock.elapsedRealtime() - started));
            return null;
        }
        Data data = payload.get();
        if (data == null) {
            ModDebugLog.w(TAG, "webview empty id=" + videoId + " " + (error.get() == null ? "" : error.get())
                    + (lastStatus.get() == null ? "" : " status=" + lastStatus.get())
                    + " ms=" + (SystemClock.elapsedRealtime() - started));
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
        long deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS;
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
                            Data data = parse(text);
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
                            // 页面自身还在用 BotGuard 重试，继续等到超时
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

    private static Data parse(String text) {
        try {
            JSONObject json = new JSONObject(text);
            Data data = new Data();
            data.status = json.optString("status", "OK");
            data.duration = json.optLong("duration", 0L);
            JSONArray formats = json.optJSONArray("fmts");
            if (formats != null) {
                for (int i = 0; i < formats.length(); i++) {
                    Track track = track(formats.optJSONObject(i));
                    if (track != null) data.formats.add(track);
                }
                data.formats.sort((a, b) -> Integer.compare(b.height, a.height));
            }
            data.video = track(json.optJSONObject("v"));
            data.audio = track(json.optJSONObject("a"));
            return data;
        } catch (Throwable t) {
            ModDebugLog.w(TAG, "webview parse failed " + t);
            return null;
        }
    }

    private static Track track(JSONObject item) {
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
