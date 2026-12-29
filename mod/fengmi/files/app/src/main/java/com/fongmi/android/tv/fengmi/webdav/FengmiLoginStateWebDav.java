package com.fongmi.android.tv.fengmi.webdav;

import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.utils.LoginStateSync;
import com.github.catvod.utils.Path;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * fengmi: WebDAV 登录态同步（对应鱼壳 LoginStateSync.createArchive / restoreArchive）。
 * 合并策略：远端归档条目比本机文件新（或本机不存在）才写回本机，随后把本机（含刚合并进来的）
 * 登录态重新打包上传，实现两端收敛。
 */
public final class FengmiLoginStateWebDav {

    public static final String FILE_NAME = "fengmi-login-state.zip";

    private FengmiLoginStateWebDav() {
    }

    public static String fileName() {
        String path = FengmiWebDavPrefs.path();
        if (path == null) path = "";
        path = path.trim();
        while (path.startsWith("/")) path = path.substring(1);
        if (!path.isEmpty() && !path.endsWith("/")) path = path + "/";
        return path + FILE_NAME;
    }

    public static String sync(FengmiWebDavClient client) throws Exception {
        if (!Setting.isLoginStateSync()) return "登录态同步已关闭";
        String name = fileName();
        int restored = 0;
        byte[] remote = client.getBytes(name);
        if (remote != null && remote.length > 0) {
            File remoteFile = File.createTempFile("fengmi-login-remote-", ".zip", Path.cache());
            try {
                try (BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(remoteFile))) {
                    out.write(remote);
                }
                File filtered = filterNewer(remoteFile);
                if (filtered != null) {
                    try {
                        restored = LoginStateSync.restoreArchive(filtered);
                    } finally {
                        Path.clear(filtered);
                    }
                }
            } finally {
                Path.clear(remoteFile);
            }
        }
        int uploaded = 0;
        LoginStateSync.Archive archive = LoginStateSync.createArchive();
        if (archive != null && archive.getFile() != null) {
            try {
                client.putBytes(name, readAll(archive.getFile()));
                uploaded = archive.getCount();
            } finally {
                archive.delete();
            }
        }
        return "登录态 恢复 " + restored + " 个 / 上传 " + uploaded + " 个";
    }

    /**
     * 从远端归档里挑出「本机不存在 或 比本机新」的条目，另存为临时 zip 交给 restoreArchive。
     */
    private static File filterNewer(File remoteFile) throws Exception {
        File out = File.createTempFile("fengmi-login-filter-", ".zip", Path.cache());
        int count = 0;
        try (ZipFile zf = new ZipFile(remoteFile);
             ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out)))) {
            Enumeration<? extends ZipEntry> entries = zf.entries();
            byte[] buffer = new byte[16 * 1024];
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String path = entry.getName();
                LoginStateSync.PathState state = LoginStateSync.pathState(path);
                boolean take = !state.isExists() || entry.getTime() > state.getModified();
                if (!take) continue;
                ZipEntry copy = new ZipEntry(path);
                if (entry.getTime() > 0) copy.setTime(entry.getTime());
                zos.putNextEntry(copy);
                try (InputStream in = zf.getInputStream(entry)) {
                    int read;
                    while ((read = in.read(buffer)) > 0) zos.write(buffer, 0, read);
                }
                zos.closeEntry();
                count++;
            }
        }
        if (count == 0) {
            Path.clear(out);
            return null;
        }
        return out;
    }

    private static byte[] readAll(File file) throws Exception {
        try (java.io.BufferedInputStream in = new java.io.BufferedInputStream(new java.io.FileInputStream(file))) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
            return out.toByteArray();
        }
    }
}
