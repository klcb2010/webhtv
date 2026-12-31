package com.fongmi.android.tv.player.subtitle;

import androidx.annotation.Nullable;
import androidx.media3.exoplayer.libass.LibassFontConfig;
import androidx.media3.exoplayer.libass.LibassFontFile;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.player.mpv.MpvConfigFile;
import com.github.catvod.utils.Path;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

public final class AndroidFontConfig {

    private static final String FONTS_CONF = "fonts.conf";

    private static final String DEFAULT_FONT_ASSET = "fonts/yiqicukai.ttf";
    private static final String DEFAULT_FONT_FILE = "yiqicukai.ttf";

    @Nullable
    public static synchronized String getDefaultFontFamily() {
        File font = ensureDefaultFont();
        if (font == null || !font.isFile() || font.length() < 1000) return null;
        try {
            return LibassFontFile.getFamilyName(font);
        } catch (IOException | SecurityException e) {
            return null;
        }
    }

    @Nullable
    private static File ensureDefaultFont() {
        String fontId = "yiqicukai";
        try { fontId = com.fongmi.android.tv.setting.Setting.getSubtitleFontId(); } catch (Throwable ignored) {}
        if ("system".equals(fontId)) return null;
        String assetName = fontId + ".ttf";
        File directory = ExternalFont.getDirectory();
        File selected = new File(directory, assetName);
        if (selected.isFile() && selected.length() > 1000) return selected;
        if (!directory.exists() && !directory.mkdirs()) return null;
        File temporarySelected = new File(directory, assetName + ".tmp");
        try (InputStream input = App.get().getAssets().open("fonts/" + assetName);
             FileOutputStream output = new FileOutputStream(temporarySelected)) {
            byte[] buffer = new byte[16384];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            output.flush();
            output.getFD().sync();
            if (temporarySelected.length() < 1000 || !temporarySelected.renameTo(selected)) return null;
            return selected;
        } catch (IOException | SecurityException e) {
            return null;
        } finally {
            Path.clear(temporarySelected);
        }
    }

    /* legacy default-font copy retained for backwards compatibility */
    @Nullable
    private static File ensureDefaultFontLegacy() {
        File directory = ExternalFont.getDirectory();
        File target = new File(directory, DEFAULT_FONT_FILE);
        if (target.isFile() && target.length() > 1000) return target;
        if (!directory.exists() && !directory.mkdirs()) return null;
        File temporary = new File(directory, DEFAULT_FONT_FILE + ".tmp");
        try (InputStream input = App.get().getAssets().open(DEFAULT_FONT_ASSET);
             FileOutputStream output = new FileOutputStream(temporary)) {
            byte[] buffer = new byte[16384];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            output.flush();
            output.getFD().sync();
            if (temporary.length() < 1000) return null;
            if (target.exists() && !target.delete()) return null;
            if (!temporary.renameTo(target)) return null;
            return target;
        } catch (IOException | SecurityException e) {
            return null;
        } finally {
            Path.clear(temporary);
        }
    }

    /** Returns the personal-settings font as a native MPV/Exo font item. */
    @Nullable
    public static synchronized ExternalFont.Item getSelectedFont() {
        File file = ensureDefaultFont();
        return file == null ? null : ExternalFont.find(file.getName());
    }

    @Nullable
    public static synchronized File prepare() {
        File output = Path.mpv(FONTS_CONF);
        File temporary = new File(output.getParentFile(), UUID.randomUUID().toString());
        try {
            LibassFontConfig.write(temporary, Path.mpvCache(), ExternalFont.getDirectories(MpvConfigFile.getSubtitleFontsDirectory()));
            Path.move(temporary, output);
            return output;
        } catch (IOException | SecurityException e) {
            return null;
        } finally {
            Path.clear(temporary);
        }
    }
}
