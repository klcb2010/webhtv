package com.fongmi.android.tv.player;

import com.github.catvod.crawler.DebugLogStore;
import com.github.catvod.crawler.diagnostics.DiagnosticAccess;
import com.github.catvod.crawler.diagnostics.DiagnosticCapture;
import com.github.catvod.crawler.diagnostics.DiagnosticCategories;
import com.github.catvod.crawler.diagnostics.DiagnosticEvent;
import com.google.gson.JsonObject;

import java.util.Set;

/**
 * fengmi: 5.8.9 port of the fish diagnostic controls (playback collector is absent here,
 * so requests are published straight to DebugLogStore; FEL bind probe is unavailable).
 */
public final class DiagnosticControls {

    public static final DiagnosticAccess ACCESS = new DiagnosticAccess();
    public static final String[] SYMPTOMS = {"黑屏", "画面不动", "无声", "断音", "音画不同步", "其他"};

    private static final String TRACE = "portable-player";
    private static final String INSTANCE = "app";
    private static final long GENERATION = 1;
    private static final long ATTEMPT = 1;

    private DiagnosticControls() {
    }

    public static void mark(String symptom) {
        if (symptom == null || !Set.of(SYMPTOMS).contains(symptom)) throw new IllegalArgumentException("请选择一种故障现象");
        if (!DebugLogStore.isEnabled()) throw new IllegalStateException("请先开启调试日志");
        if (!DebugLogStore.acceptsEvent("diag.user-mark")) return;
        DiagnosticEvent event = new DiagnosticEvent("diag.user-mark", TRACE, INSTANCE, GENERATION, ATTEMPT)
                .userReported().severity("warn")
                .observed("symptom", symptom)
                .observed("captureId", safeCaptureId())
                .requested("requestedBeforeMs", 30_000)
                .requested("requestedAfterMs", 15_000)
                .pin("last-user-mark");
        DebugLogStore.event(event);
    }

    private static String safeCaptureId() {
        DiagnosticCapture.Session session = DiagnosticCapture.current();
        return session == null ? "incident" : session.id();
    }

    public static synchronized DiagnosticCapture.Session startDepth(int seconds) {
        if (!DebugLogStore.isEnabled()) throw new IllegalStateException("请先开启调试日志");
        return DiagnosticCapture.start(TRACE, INSTANCE, GENERATION, ATTEMPT, seconds, false);
    }

    public static void startFelBindProbe() {
        throw new IllegalStateException("当前播放内核不支持 FEL 绑定对照");
    }

    public static void stopFelBindProbe() {
        // no-op: FEL bind probe is not available on the 5.8.9 playback pipeline
    }

    public static JsonObject status() {
        JsonObject result = new JsonObject();
        result.addProperty("playingContext", false);
        result.addProperty("trace", TRACE);
        result.addProperty("attempt", ATTEMPT);
        result.addProperty("engine", "portable");
        result.addProperty("protectedMedia", false);
        DiagnosticCapture.Session capture = DiagnosticCapture.current();
        result.addProperty("deepRemainingMs", capture == null ? 0 : capture.remainingMs());
        result.addProperty("felBindProbeState", "unavailable");
        result.addProperty("felBindProbeActive", false);
        result.addProperty("categories", DiagnosticCategories.summary(DebugLogStore.categories()));
        return result;
    }
}
