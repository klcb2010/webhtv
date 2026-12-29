package com.fongmi.android.tv.player.mpv;

import com.github.catvod.utils.Path;

import java.io.File;

/**
 * fengmi: minimal shim for fish's MpvConfigStore (used by MpvConfigSync during 一键同步).
 * Fish keeps its own mpv config profile store; 5.8.9 stores mpv config in Path.mpv().
 */
public final class MpvConfigStore {

    private MpvConfigStore() {
    }

    public static File configDir() {
        try {
            return Path.mpv();
        } catch (Throwable e) {
            return Path.root();
        }
    }

    public static void ensureCustomButtonScript() {
    }
}
