package com.fongmi.android.tv.fengmi.webdav;

import java.util.concurrent.TimeUnit;

import okhttp3.Credentials;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Minimal WebDAV client built on the OkHttp already shipped with the app.
 */
public final class FengmiWebDavClient {

    private static final MediaType XML = MediaType.get("application/xml; charset=utf-8");
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final MediaType OCTET = MediaType.get("application/octet-stream");
    private static final String PROPFIND_BODY = "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
            + "<d:propfind xmlns:d=\"DAV:\"><d:prop><d:resourcetype/></d:prop></d:propfind>";

    private final OkHttpClient client;
    private final String base;
    private final String auth;
    private String last = "";

    public FengmiWebDavClient(String url, String user, String pass) {
        this.client = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                // A redirected PUT would silently turn into a GET; treat 3xx as
                // an explicit error instead of reporting a fake success.
                .followRedirects(false)
                .followSslRedirects(false)
                .build();
        this.base = normalize(url);
        this.auth = Credentials.basic(safe(user), safe(pass));
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    public static String normalize(String url) {
        String value = safe(url).trim();
        if (value.isEmpty()) return "";
        if (!value.startsWith("http://") && !value.startsWith("https://")) value = "https://" + value;
        return value.endsWith("/") ? value : value + "/";
    }

    public String base() {
        return base;
    }

    public String last() {
        return last;
    }

    private Request.Builder req(String path) {
        return new Request.Builder().url(base + path).header("Authorization", auth);
    }

    private Request.Builder props(String path) {
        return req(path).header("Depth", "0")
                .method("PROPFIND", RequestBody.create(PROPFIND_BODY, XML));
    }

    private String describe(Response response) {
        String location = response.header("Location");
        return "HTTP " + response.code() + (location == null ? "" : " -> " + location);
    }

    /** Return true when the configured folder exists and speaks WebDAV (207). */
    public boolean ping() {
        if (base.isEmpty()) {
            last = "URL 为空";
            return false;
        }
        try (Response response = client.newCall(props("").build()).execute()) {
            last = "PROPFIND " + describe(response);
            return response.code() == 207;
        } catch (Exception e) {
            last = "PROPFIND " + e;
            return false;
        }
    }

    /** Read a text file; null when it does not exist. */
    public String get(String path) throws Exception {
        Request request = req(path).get().build();
        try (Response response = client.newCall(request).execute()) {
            if (response.code() == 404) return null;
            if (!response.isSuccessful()) {
                last = "GET " + path + " " + describe(response);
                throw new IllegalStateException(last);
            }
            ResponseBody body = response.body();
            return body == null ? "" : body.string();
        }
    }

    /** Create (PUT) a text file and verify the content is really there. */
    public boolean put(String path, String text) throws Exception {
        Request request = req(path).put(RequestBody.create(text, JSON)).build();
        try (Response response = client.newCall(request).execute()) {
            last = "PUT " + path + " " + describe(response);
            if (!response.isSuccessful()) {
                if (response.code() == 409 || response.code() == 404) {
                    if (ensureParents(path)) {
                        try (Response retry = client.newCall(request).execute()) {
                            last = "PUT(retry) " + path + " " + describe(retry);
                            if (!retry.isSuccessful()) return false;
                        }
                    } else {
                        return false;
                    }
                } else {
                    return false;
                }
            }
        }
        String back;
        try {
            back = get(path);
        } catch (Exception e) {
            last = last + " / 校验读取失败 " + e.getMessage();
            return false;
        }
        if (back == null) {
            last = last + " / 上传后读取 404（文件未写入）";
            return false;
        }
        if (!back.equals(text)) {
            last = last + " / 上传后内容不一致 len=" + back.length() + " vs " + text.length();
            return false;
        }
        return true;
    }

    /** Read a binary file; null when it does not exist. */
    public byte[] getBytes(String path) throws Exception {
        Request request = req(path).get().build();
        try (Response response = client.newCall(request).execute()) {
            if (response.code() == 404) return null;
            if (!response.isSuccessful()) {
                last = "GET " + path + " " + describe(response);
                throw new IllegalStateException(last);
            }
            ResponseBody body = response.body();
            return body == null ? new byte[0] : body.bytes();
        }
    }

    /** Upload a binary file (PUT) and verify the length written. */
    public boolean putBytes(String path, byte[] data) throws Exception {
        if (data == null) data = new byte[0];
        Request request = req(path).put(RequestBody.create(data, OCTET)).build();
        try (Response response = client.newCall(request).execute()) {
            last = "PUT " + path + " " + describe(response);
            if (!response.isSuccessful()) {
                if (response.code() == 409 || response.code() == 404) {
                    if (!ensureParents(path)) return false;
                    try (Response retry = client.newCall(request).execute()) {
                        last = "PUT(retry) " + path + " " + describe(retry);
                        if (!retry.isSuccessful()) return false;
                    }
                } else {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean ensureParents(String path) {
        String[] parts = path.split("/");
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < parts.length - 1; i++) {
            if (parts[i].isEmpty()) continue;
            current.append(parts[i]).append("/");
            try (Response response = client.newCall(req(current.toString()).method("MKCOL", RequestBody.create(new byte[0])).build()).execute()) {
                int code = response.code();
                if (!(response.isSuccessful() || code == 405 || code == 301 || code == 302)) return false;
            } catch (Exception e) {
                return false;
            }
        }
        return true;
    }
}
