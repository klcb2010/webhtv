package com.fongmi.android.tv.fengmi.webdav;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.api.config.LiveConfig;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.api.config.WallConfig;
import com.fongmi.android.tv.bean.Backup;
import com.fongmi.android.tv.impl.Callback;
import com.github.catvod.utils.Task;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Runs the two-way WebDAV sync: download bundle, merge with local data,
 * apply locally, upload the merged bundle.
 */
public final class FengmiWebDavEngine {

    public static final String FILE_NAME = "fengmi-sync.json";

    private static final AtomicBoolean BUSY = new AtomicBoolean();

    public interface Listener {
        void onResult(boolean success, String message);
    }

    private FengmiWebDavEngine() {
    }

    public static String fileName() {
        String path = FengmiWebDavPrefs.path();
        if (path == null) path = "";
        path = path.trim();
        while (path.startsWith("/")) path = path.substring(1);
        if (!path.isEmpty() && !path.endsWith("/")) path = path + "/";
        return path + FILE_NAME;
    }

    public static void sync(final Listener listener) {
        if (!BUSY.compareAndSet(false, true)) {
            if (listener != null) App.post(() -> listener.onResult(false, "正在同步"));
            return;
        }
        Task.execute(() -> {
            boolean ok;
            String message;
            try {
                message = doSync();
                ok = true;
            } catch (Throwable e) {
                message = e.getMessage() == null ? e.toString() : e.getMessage();
                ok = false;
            } finally {
                BUSY.set(false);
            }
            final boolean resultOk = ok;
            final String resultMessage = message;
            App.post(() -> {
                if (listener != null) listener.onResult(resultOk, resultMessage);
            });
        });
    }

    private static String doSync() throws Exception {
        String url = FengmiWebDavPrefs.url();
        if (url.isEmpty()) throw new IllegalArgumentException("请先填写 WebDAV 地址");
        FengmiWebDavClient client = new FengmiWebDavClient(url, FengmiWebDavPrefs.user(), FengmiWebDavPrefs.pass());
        if (!client.ping()) throw new IllegalStateException("无法访问 WebDAV 目录：" + client.last());

        String file = fileName();
        String remoteJson = client.get(file);
        Backup remote;
        if (remoteJson == null || remoteJson.trim().isEmpty()) {
            remote = new Backup();
        } else {
            remote = FengmiSyncBundle.decode(remoteJson);
            if (remote == null) throw new IllegalStateException("远端同步文件格式不正确：" + file);
        }

        Backup local = FengmiSyncBundle.local();
        Backup merged = FengmiSyncBundle.merge(local, remote, FengmiWebDavPrefs.modules());
        FengmiSyncBundle.apply(merged);

        String upload = FengmiSyncBundle.encode(merged);
        if (!client.put(file, upload)) throw new IllegalStateException("上传同步文件失败：" + client.last());

        if (FengmiWebDavPrefs.modules().contains(FengmiWebDavPrefs.MOD_LOGIN)) {
            try {
                FengmiLoginStateWebDav.sync(client);
            } catch (Throwable ignored) {
            }
        }

        long now = System.currentTimeMillis();
        FengmiWebDavPrefs.setLastSync(now);
        App.post(FengmiWebDavEngine::reload);

        return "同步完成 " + new SimpleDateFormat("MM-dd HH:mm", Locale.ROOT).format(new Date(now)) + "（" + client.last() + "）";
    }

    private static void reload() {
        try {
            VodConfig.get().init().load(new Callback());
            LiveConfig.get().init().load();
            WallConfig.get().init().load();
        } catch (Throwable ignored) {
        }
    }
}
