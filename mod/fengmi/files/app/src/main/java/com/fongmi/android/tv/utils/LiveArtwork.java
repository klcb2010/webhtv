package com.fongmi.android.tv.utils;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.ui.PlayerView;

import com.bumptech.glide.request.transition.Transition;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.impl.CustomTarget;

/**
 * fengmi: 直播无画面（电台/纯音频频道）时的默认占位图 R.drawable.artwork。
 * 频道没有 logo 或 logo 加载失败 → PlayerView.setDefaultArtwork(artwork)；
 * 有 logo 则照旧加载 logo（失败回退 artwork）。
 */
public final class LiveArtwork {

    private LiveArtwork() {
    }

    public static void apply(Context context, PlayerView player, String logo) {
        if (context == null || player == null) return;
        final Drawable fallback = fallback(context);
        if (TextUtils.isEmpty(logo)) {
            if (fallback != null) player.setDefaultArtwork(fallback);
            return;
        }
        ImgUtil.load(context, logo, new CustomTarget<>() {
            @Override
            public void onResourceReady(@NonNull Drawable resource, @Nullable Transition<? super Drawable> transition) {
                player.setDefaultArtwork(resource);
            }

            @Override
            public void onLoadFailed(@Nullable Drawable errorDrawable) {
                player.setDefaultArtwork(errorDrawable != null ? errorDrawable : fallback);
            }
        });
    }

    private static Drawable fallback(Context context) {
        try {
            return context.getResources().getDrawable(R.drawable.artwork);
        } catch (Throwable e) {
            return null;
        }
    }
}
