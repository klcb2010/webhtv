package com.fongmi.android.tv.keepalive;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import com.fongmi.android.tv.BuildConfig;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.diag.ChuangweiProbe;

import java.io.File;

/**
 * 常驻在 :guard 进程的看守服务（仅 nofinish 版）。
 *
 * 它自己是一个前台服务（adj 高、不容易被回收），负责：
 *  - 每 30s 读主进程心跳文件 ka_beat；
 *  - 心跳超过 90s 没更新，判定主进程已死；
 *  - 拉起主进程：如果被杀前正在播放（ka_play 存在），直接回到播放页，否则回首页；
 *  - 60s 冷却，避免死循环拉起。
 */
public class KeepAliveGuardService extends Service {

    private static final long CHECK_MS = 30_000L;
    private static final long STALE_MS = 90_000L;
    private static final long REVIVE_COOLDOWN_MS = 60_000L;
    private static final int NOTIFY_ID = 0x4b42;
    private static final String CHANNEL = "keepalive";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastRevive;
    private long createdAt;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                check();
            } catch (Throwable ignored) {
            }
            handler.postDelayed(this, CHECK_MS);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        if (!BuildConfig.NO_FINISH) {
            stopSelf();
            return;
        }
        createdAt = System.currentTimeMillis();
        try {
            startForeground(NOTIFY_ID, buildNotification());
        } catch (Throwable ignored) {
        }
        handler.postDelayed(tick, CHECK_MS);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!BuildConfig.NO_FINISH) {
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void check() {
        File beat = new File(getFilesDir(), KeepAlive.FILE_BEAT);
        long last = 0;
        try {
            String text = KeepAlive.read(beat).trim();
            if (!text.isEmpty()) last = Long.parseLong(text);
        } catch (Throwable ignored) {
        }
        long now = System.currentTimeMillis();
        if (last > 0 && now - last < STALE_MS) return;
        if (last <= 0 && now - createdAt < 180_000L) return;
        if (now - lastRevive < REVIVE_COOLDOWN_MS) return;
        lastRevive = now;
        revive(last, now);
    }

    private void revive(long last, long now) {
        ChuangweiProbe.event("KEEPALIVE-REVIVE", "lastBeatAgo=" + (last <= 0 ? -1 : now - last));

        String[] play = readPlay();
        Intent intent;
        if (play != null) {
            intent = new Intent();
            intent.setClassName(getPackageName(), "com.fongmi.android.tv.ui.activity.VideoActivity");
            intent.putExtra("key", play[0]);
            intent.putExtra("id", play[1]);
            intent.putExtra("name", play[2]);
        } else {
            intent = new Intent();
            intent.setClassName(getPackageName(), "com.fongmi.android.tv.ui.activity.HomeActivity");
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        try {
            startActivity(intent);
        } catch (Throwable ignored) {
        }

        try {
            Intent service = new Intent();
            service.setClassName(getPackageName(), "com.fongmi.android.tv.service.PlaybackService");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service);
            else startService(service);
        } catch (Throwable ignored) {
        }
    }

    private String[] readPlay() {
        try {
            File file = new File(getFilesDir(), KeepAlive.FILE_PLAY);
            if (!file.exists()) return null;
            String text = KeepAlive.read(file);
            String[] parts = text.split("\n", -1);
            if (parts.length < 2) return null;
            if (parts[0].isEmpty() || parts[1].isEmpty()) return null;
            String name = parts.length > 2 ? parts[2] : "";
            return new String[]{parts[0], parts[1], name};
        } catch (Throwable t) {
            return null;
        }
    }

    private Notification buildNotification() {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager != null) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "后台运行", NotificationManager.IMPORTANCE_MIN);
            channel.setShowBadge(false);
            try {
                manager.createNotificationChannel(channel);
            } catch (Throwable ignored) {
            }
        }

        int icon = R.mipmap.ic_launcher;
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) builder = new Notification.Builder(this, CHANNEL);
        else builder = new Notification.Builder(this);

        Intent open = new Intent();
        open.setClassName(getPackageName(), "com.fongmi.android.tv.ui.activity.HomeActivity");
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;

        return builder
                .setSmallIcon(icon)
                .setContentTitle("创维影视")
                .setContentText("正在后台运行")
                .setOngoing(true)
                .setPriority(Notification.PRIORITY_MIN)
                .setContentIntent(PendingIntent.getActivity(this, 0, open, flags))
                .build();
    }
}
