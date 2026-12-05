package com.fongmi.android.tv.keepalive;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.fongmi.android.tv.BuildConfig;
import com.fongmi.android.tv.diag.ChuangweiProbe;

/**
 * 闹钟兜底 + 开机自启（仅 nofinish 版）。
 * AlarmManager 每 4 分钟叫醒一次，把 :guard 服务重新拉起来。
 */
public class KeepAliveReceiver extends BroadcastReceiver {

    public static final String ACTION_WATCHDOG = "com.fongmi.android.tv.keepalive.WATCHDOG";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!BuildConfig.NO_FINISH) return;
        try {
            ChuangweiProbe.event("KEEPALIVE-WAKE", intent == null ? "null" : String.valueOf(intent.getAction()));
            KeepAlive.startGuard(context);
            KeepAlive.scheduleAlarm(context);
        } catch (Throwable ignored) {
        }
    }
}
