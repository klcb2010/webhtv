package com.fongmi.android.tv.player;

import com.github.catvod.crawler.DebugLogStore;
import com.github.catvod.crawler.diagnostics.DiagnosticEvent;

/**
 * fengmi: 5.8.9 点播播放生命周期事件（供 diagnostics 调试日志「播放流程」分类展示）。
 */
public final class DiagnosticHooks {

    private static final String TRACE = "portable-player";
    private static final String INSTANCE = "app";
    private static final long GENERATION = 1;
    private static final long ATTEMPT = 1;

    private DiagnosticHooks() {
    }

    private static void emit(String name, String... kv) {
        if (!DebugLogStore.acceptsEvent(name)) return;
        try {
            DiagnosticEvent event = new DiagnosticEvent(name, TRACE, INSTANCE, GENERATION, ATTEMPT);
            for (int i = 0; i + 1 < kv.length; i += 2) event.observed(kv[i], kv[i + 1]);
            DebugLogStore.event(event);
        } catch (RuntimeException ignored) {
        }
    }

    public static void prepare() {
        emit("play.prepare");
    }

    public static void error(String msg) {
        emit("play.error", "message", msg == null ? "" : msg);
    }

    public static void state(int state) {
        String value = switch (state) {
            case 1 -> "idle";
            case 2 -> "buffering";
            case 3 -> "ready";
            case 4 -> "ended";
            default -> "unknown-" + state;
        };
        emit("play.state", "state", value);
    }
}
