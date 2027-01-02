package com.fongmi.android.tv.player.extractor;

import android.webkit.CookieManager;

/**
 * fengmi: YouTube 壳子登录（App 内 WebView 登录后共享 CookieManager）。
 *
 * <p>匿名 IP 被 YouTube 风控（Sign in to confirm you're not a bot）时，在 App 的 WebActivity
 * 里登录一次 YouTube；Cookie 由 WebView 的 CookieManager 持久保存，这里读取后交给
 * innertube player 请求使用。</p>
 */
public final class YouTubeLogin {

    private static final String HOME = "https://www.youtube.com";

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
}
