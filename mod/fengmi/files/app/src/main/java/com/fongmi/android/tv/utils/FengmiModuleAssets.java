package com.fongmi.android.tv.utils;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;

import androidx.core.content.pm.PackageInfoCompat;

import com.github.catvod.utils.RuntimeModule;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * fengmi: 打包在 APK assets/fengmi_modules/<id>-<abi>.apk 的运行时模块，优先于线上下载。
 * 解到 cache 模块目录后必须命名为 <versionCode>-runtime-<id>-<abi_>.apk，
 * 否则 RuntimeInstaller.validateInstallation 报 "Invalid runtime installation file"。
 */
public final class FengmiModuleAssets {

    private FengmiModuleAssets() {
    }

    public static File copy(Context context, RuntimeModule module, File directory) {
        File temp = null;
        try {
            String[] abis = Build.SUPPORTED_ABIS;
            if (abis == null || abis.length == 0) return null;
            String abi = abis[0];
            directory.mkdirs();
            temp = new File(directory, "fengmi-" + module.id + "-" + abi + ".apk");
            try (InputStream in = context.getAssets().open("fengmi_modules/" + module.id + "-" + abi + ".apk");
                 FileOutputStream os = new FileOutputStream(temp)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            }
            PackageInfo info = context.getPackageManager().getPackageArchiveInfo(temp.getAbsolutePath(), 0);
            if (info == null) return null;
            long version = PackageInfoCompat.getLongVersionCode(info);
            File out = new File(directory, version + "-runtime-" + module.id + "-" + abi.replace('-', '_') + ".apk");
            if (out.isFile()) out.delete();
            if (!temp.renameTo(out)) return null;
            temp = null;
            return out;
        } catch (Throwable e) {
            return null;
        } finally {
            if (temp != null) temp.delete();
        }
    }
}
