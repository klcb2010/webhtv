package com.fongmi.android.tv.player.extractor;

import android.app.Activity;
import android.content.Intent;
import android.webkit.CookieManager;

import com.fongmi.android.tv.App;

/**
 * fengmi: YouTube 壳子登录（App 内 WebView 登录后共享 CookieManager）。
 *
 * <p>匿名 IP 被 YouTube 风控（Sign in to confirm you're not a bot）时，在 App 的 WebActivity
 * 里登录一次 YouTube；Cookie 由 WebView 的 CookieManager 持久保存，这里读取后交给
 * innertube player 请求使用。</p>
 */
public final class YouTubeLogin {

    private static final String HOME = "https://www.youtube.com";
    private static final int MAX_TICKS = 240;
    private static volatile boolean watching;

    private YouTubeLogin() {
    }

    /** 读出 WebView CookieManager 里 youtube.com 的全部 Cookie（未登录时也可能有访客 Cookie）。 */
    public static String cookie() {
        try {
            CookieManager manager = CookieManager.getInstance();
            String value = manager.getCookie(HOME);
            return value == null ? "" : value;
        } catch (Throwable t) {
            return "";
        }
    }

    /** 已登录的判据：存在 SAPISID / __Secure-3PSID 这类账号 Cookie。 */
    public static boolean loggedIn() {
        String value = cookie();
        return value.contains("SAPISID=") || value.contains("__Secure-3PSID=");
    }

    /** 登录页打开后轮询：检测到账号 Cookie 就自动回到首页（省得手动返回/重启）。 */
    public static void watchLogin() {
        if (watching) return;
        watching = true;
        tick(0);
    }

    private static void tick(int count) {
        App.post(() -> {
            try {
                if (loggedIn()) {
                    watching = false;
                    backHome();
                    return;
                }
                if (count >= MAX_TICKS) {
                    watching = false;
                    return;
                }
                App.post(() -> tick(count + 1), 1500L);
            } catch (Throwable t) {
                watching = false;
            }
        });
    }

    private static void backHome() {
        try {
            Activity top = App.activity();
            if (top == null) return;
            Intent intent = new Intent(top, com.fongmi.android.tv.ui.activity.HomeActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            top.startActivity(intent);
            if (!(top instanceof com.fongmi.android.tv.ui.activity.HomeActivity)) top.finish();
        } catch (Throwable ignored) {
        }
    }
}
