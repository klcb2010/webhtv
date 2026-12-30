package com.fongmi.android.tv.player.exo;

import android.app.ActivityManager;
import android.content.Context;

final class ExoBufferBudget {

    private static final int MIN_TARGET_BYTES = 16 * 1024 * 1024;
    private static final int MAX_TARGET_BYTES = 256 * 1024 * 1024;
    private static final int LOW_RAM_PERCENT = 20;
    private static final int NORMAL_RAM_PERCENT = 30;
    private static final int LOW_RAM_RESERVED_BYTES = 48 * 1024 * 1024;
    private static final int NORMAL_RESERVED_BYTES = 64 * 1024 * 1024;

    private ExoBufferBudget() {
    }

    static int getEffectiveTargetBytes(Context context, int requestedTargetBytes) {
        ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        boolean lowRam = manager != null && manager.isLowRamDevice();
        long heapLimit = Math.max(0L, Runtime.getRuntime().maxMemory());
        int percent = lowRam ? LOW_RAM_PERCENT : NORMAL_RAM_PERCENT;
        int reserve = lowRam ? LOW_RAM_RESERVED_BYTES : NORMAL_RESERVED_BYTES;
        long minimum = Math.min(MIN_TARGET_BYTES, heapLimit);
        long proportional = Math.max(minimum, heapLimit * percent / 100);
        long headroom = Math.max(minimum, heapLimit - reserve);
        long safeLimit = Math.min(heapLimit, Math.min(MAX_TARGET_BYTES, Math.min(proportional, headroom)));
        int requested = requestedTargetBytes > 0 ? requestedTargetBytes : MAX_TARGET_BYTES;
        return (int) Math.max(0, Math.min(requested, safeLimit));
    }
}
