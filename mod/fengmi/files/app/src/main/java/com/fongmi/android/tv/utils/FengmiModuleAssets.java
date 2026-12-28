package com.fongmi.android.tv.utils;

import android.content.Context;
import android.os.Build;

import com.github.catvod.utils.RuntimeModule;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * fengmi: 打包在 APK assets/fengmi_modules/<id>-<abi>.apk 的运行时模块，
 * 优先于线上 catalog 下载（MPV 等）。没有对应 asset 时返回 null，回退到下载。
 */
public final class FengmiModuleAssets {

    private FengmiModuleAssets() {
    }

    public static File copy(Context context, RuntimeModule module, File directory) {
        try {
            String[] abis = Build.SUPPORTED_ABIS;
            if (abis == null || abis.length == 0) return null;
            String name = module.id + "-" + abis[0] + ".apk";
            try (InputStream in = context.getAssets().open("fengmi_modules/" + name)) {
                directory.mkdirs();
                File out = new File(directory, name);
                try (FileOutputStream os = new FileOutputStream(out)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                }
                return out;
            }
        } catch (Throwable e) {
            return null;
        }
    }
}
