package com.fongmi.android.tv.server.process;

import android.text.TextUtils;

import com.fongmi.android.tv.server.impl.Process;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.utils.FengmiLogcat;

import java.util.Map;

import fi.iki.elonen.NanoHTTPD;
import fi.iki.elonen.NanoHTTPD.IHTTPSession;
import fi.iki.elonen.NanoHTTPD.Response;

/**
 * fengmi: 调试日志 HTTP 接口（对应鱼壳 DebugLogs 的 /debug/logs）。
 * GET /debug/logs      → 深色网页，每 3 秒自动刷新最近日志
 * GET /debug/logs.txt  → 纯文本
 * GET /debug/logs?lines=2000 → 指定行数（默认 800）
 * 开关：个性设置 → 调试日志（默认开）。
 */
public class FengmiDebugLogs implements Process {

    private static final int DEFAULT_LINES = 800;
    private static final int MAX_LINES = 5000;

    @Override
    public boolean isRequest(IHTTPSession session, String url) {
        return url.startsWith("/debug/logs");
    }

    @Override
    public Response doResponse(IHTTPSession session, String url, Map<String, String> files) {
        if (!Setting.isDebugLog()) {
            return text(Response.Status.FORBIDDEN, "调试日志已关闭（设置 → 个性设置 → 调试日志）");
        }
        int lines = lines(session.getParms() == null ? null : session.getParms().get("lines"));
        String log = FengmiLogcat.recent(lines);
        Response response;
        if (url.endsWith(".txt")) {
            response = NanoHTTPD.newFixedLengthResponse(Response.Status.OK, "text/plain; charset=utf-8", log);
        } else {
            response = NanoHTTPD.newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", page(log));
        }
        response.addHeader("Cache-Control", "no-store");
        return response;
    }

    private static Response text(Response.Status status, String text) {
        Response response = NanoHTTPD.newFixedLengthResponse(status, "text/plain; charset=utf-8", text);
        response.addHeader("Cache-Control", "no-store");
        return response;
    }

    private static int lines(String value) {
        if (TextUtils.isEmpty(value)) return DEFAULT_LINES;
        try {
            int lines = Integer.parseInt(value.trim());
            if (lines < 50) lines = 50;
            if (lines > MAX_LINES) lines = MAX_LINES;
            return lines;
        } catch (Throwable e) {
            return DEFAULT_LINES;
        }
    }

    private static String page(String log) {
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>调试日志</title>"
                + "<style>body{margin:0;background:#0f1115;color:#d6dae3;font:12px/1.5 ui-monospace,Menlo,Consolas,monospace}"
                + "header{position:sticky;top:0;display:flex;gap:12px;align-items:center;padding:8px 12px;background:#1b1f27;border-bottom:1px solid #2a2f3a}"
                + "header a{color:#7cc2ff;text-decoration:none}pre{padding:12px;margin:0;white-space:pre-wrap;word-break:break-all}"
                + "</style></head><body>"
                + "<header><b>调试日志</b><a href=\"/debug/logs\">刷新</a><a href=\"/debug/logs.txt\">纯文本</a></header>"
                + "<pre id=\"log\">" + TextUtils.htmlEncode(log == null ? "" : log) + "</pre>"
                + "<script>setInterval(async()=>{try{const r=await fetch('/debug/logs.txt',{cache:'no-store'});"
                + "document.getElementById('log').textContent=await r.text();}catch(e){}},3000);</script>"
                + "</body></html>";
    }
}
