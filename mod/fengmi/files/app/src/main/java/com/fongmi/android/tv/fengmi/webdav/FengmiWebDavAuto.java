package com.fongmi.android.tv.fengmi.webdav;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.service.PlaybackService;
import com.github.catvod.utils.Task;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Auto trigger for the WebDAV sync:
 * - app enters foreground: sync when last sync is stale (> 30 min)
 * - a playback page (VideoActivity) is left
 * - app goes to background (all activities stopped)
 * Runs at most once per 60 s, and is deferred while background playback is active.
 */
public final class FengmiWebDavAuto {

    private static final long OPEN_DELAY = 5000L;
    private static final long LEAVE_DELAY = 1500L;
    private static final long MIN_INTERVAL = 60_000L;
    private static final long OPEN_STALE = 30 * 60_000L;
    private static final long PLAYING_RETRY = 60_000L;

    private static final AtomicBoolean registered = new AtomicBoolean();
    private static final AtomicInteger started = new AtomicInteger();
    private static final AtomicBoolean pending = new AtomicBoolean();
    private static volatile long lastRunAt;

    private FengmiWebDavAuto() {
    }

    public static void register() {
        if (!registered.compareAndSet(false, true)) return;
        final Application app = App.get();
        if (app == null) {
            registered.set(false);
            return;
        }
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
            }

            @Override
            public void onActivityStarted(@NonNull Activity activity) {
                if (started.incrementAndGet() == 1) onOpen();
            }

            @Override
            public void onActivityResumed(@NonNull Activity activity) {
            }

            @Override
            public void onActivityPaused(@NonNull Activity activity) {
            }

            @Override
            public void onActivityStopped(@NonNull Activity activity) {
                int count = started.decrementAndGet();
                if (isPlaybackActivity(activity)) {
                    if (count < 0) started.set(0);
                    schedule(LEAVE_DELAY);
                } else if (count <= 0) {
                    started.set(0);
                    schedule(LEAVE_DELAY);
                }
            }

            @Override
            public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {
            }

            @Override
            public void onActivityDestroyed(@NonNull Activity activity) {
            }
        });
    }

    private static boolean isPlaybackActivity(Activity activity) {
        return activity != null && activity.getClass().getName().endsWith(".ui.activity.VideoActivity");
    }

    private static boolean configured() {
        return !FengmiWebDavPrefs.url().isEmpty() && !FengmiWebDavPrefs.modules().isEmpty();
    }

    private static void onOpen() {
        long last = FengmiWebDavPrefs.lastSync();
        if (last <= 0 || System.currentTimeMillis() - last >= OPEN_STALE) schedule(OPEN_DELAY);
    }

    private static void schedule(long delay) {
        schedule(delay, false);
    }

    private static void schedule(long delay, boolean force) {
        if (!configured()) return;
        if (!force && System.currentTimeMillis() - lastRunAt < MIN_INTERVAL) return;
        if (!pending.compareAndSet(false, true)) return;
        Task.schedule(() -> {
            pending.set(false);
            run(force);
        }, delay, TimeUnit.MILLISECONDS);
    }

    private static void run(boolean force) {
        if (!configured()) return;
        if (!force && System.currentTimeMillis() - lastRunAt < MIN_INTERVAL) return;
        if (PlaybackService.isRunning()) {
            schedule(PLAYING_RETRY, true);
            return;
        }
        lastRunAt = System.currentTimeMillis();
        FengmiWebDavEngine.sync(null);
    }
}
