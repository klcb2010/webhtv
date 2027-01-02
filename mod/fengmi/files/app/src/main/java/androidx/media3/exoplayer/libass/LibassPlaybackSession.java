/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package androidx.media3.exoplayer.libass;

import static com.google.common.base.Preconditions.checkState;

import android.content.Context;
import android.view.View;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.Tracks;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.Renderer;
import androidx.media3.exoplayer.text.SubtitleTranscript;
import androidx.media3.extractor.ExtractorsFactory;
import androidx.media3.extractor.text.SubtitleParser;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Owns all libass state associated with one ExoPlayer and its preloader.
 *
 * <p>Public FongMi 5.8.9 API surface, backed by the open-source FongMi/media libass module
 * ({@code LibassMediaState}, {@code LibassSubtitleView}, {@code LibassNative}).
 */
@UnstableApi
public final class LibassPlaybackSession implements AutoCloseable {

  private final LibassConfiguration configuration;
  private final Map<MediaItem, LibassMediaState> states;
  private final @Nullable String fontConfig;
  private final @Nullable String fontsDirectory;
  private final @Nullable String defaultFontFamily;
  private final boolean available;

  @Nullable private MediaItem currentMediaItem;
  @Nullable private MediaItem previousMediaItem;
  @Nullable private MediaItem preloadMediaItem;
  @Nullable private LibassSubtitleView subtitleView;
  private int videoWidth;
  private int videoHeight;
  private long positionUs;
  private long textOffsetUs;
  private float bottomPositionFraction = 1.0f;
  private float secondaryBottomPositionFraction = 1.0f;
  private float fontScale = 1.0f;
  private boolean closed;

  /** Creates a session using the given configuration and the current enablement setting. */
  public LibassPlaybackSession(LibassConfiguration configuration) {
    this.configuration = configuration;
    this.fontConfig = configuration.fontConfig;
    this.fontsDirectory = configuration.fontsDirectory;
    this.defaultFontFamily = configuration.defaultFontFamily;
    this.available = LibassLibrary.isEnabled() && LibassLibrary.isNativeAvailable();
    this.states = new HashMap<>();
  }

  /** Returns the configuration this session was created with. */
  public LibassConfiguration getConfiguration() {
    return configuration;
  }

  /** Returns whether this session can use native libass rendering. */
  public synchronized boolean isAvailable() {
    return available && !closed;
  }

  /** Keeps the Media3 async writer contract; nothing has to be flushed to native yet. */
  public ListenableFuture<Void> applyOptions() {
    return Futures.immediateVoidFuture();
  }

  /** Creates the renderer that drives libass from ExoPlayer's playback clock. */
  public synchronized Renderer createClockRenderer() {
    checkOpenAndAvailable();
    return new LibassClockRenderer(this::onPositionUs);
  }

  /** Creates matching subtitle-parser and extractor factories for {@code mediaItem}. */
  public synchronized MediaComponents createMediaComponents(
      MediaItem mediaItem, ExtractorsFactory extractorsFactory) {
    return createMediaComponents(mediaItem, extractorsFactory, null);
  }

  /**
   * Creates matching subtitle-parser and extractor factories for {@code mediaItem}.
   *
   * <p>{@code transcript} is accepted for API compatibility; libass renders the ASS track itself,
   * so nothing is forwarded to the transcript session.
   */
  public synchronized MediaComponents createMediaComponents(
      MediaItem mediaItem, ExtractorsFactory extractorsFactory, @Nullable SubtitleTranscript transcript) {
    checkOpenAndAvailable();
    LibassMediaState state = getOrCreate(mediaItem);
    applyRenderOptions(state);
    // fengmi.exo-cues: EXO 下所有文本字幕（含 ASS/SSA）统一走 Media3 自带解析产出 cues，
    // 由 LibassPlayerViewController 的自绘 TextView 叠加层按个性设置渲染（与 webhtv EXO 分支一致：
    // 关掉原生 ASS 会话，交给 SubtitleView/自绘层）。libass 会话在此链路不再接管 ASS 轨，
    // 因为原 libass 管线在 EXO 下收不到帧输出，表现就是「EXO 下 ASS 字幕不显示」。
    SubtitleParser.Factory subtitleParserFactory =
        androidx.media3.extractor.text.DefaultSubtitleParserFactory.createForExtraction();
    return new MediaComponents(
        extractorsFactory.setSubtitleParserFactory(subtitleParserFactory),
        subtitleParserFactory);
  }

  /** Sets the bottom position fraction (0..1) of the primary subtitle. */
  public synchronized void setBottomPositionFraction(float fraction) {
    bottomPositionFraction = clampFraction(fraction);
    updateSubtitlePosition();
  }

  /** Returns the bottom position fraction (0..1) of the primary subtitle. */
  public synchronized float getBottomPositionFraction() {
    return bottomPositionFraction;
  }

  /** Sets the bottom position fraction (0..1) of the secondary subtitle. */
  public synchronized void setSecondaryBottomPositionFraction(float fraction) {
    secondaryBottomPositionFraction = clampFraction(fraction);
  }

  /** Returns the bottom position fraction (0..1) of the secondary subtitle. */
  public synchronized float getSecondaryBottomPositionFraction() {
    return secondaryBottomPositionFraction;
  }

  /** Sets the font scale applied to rendered subtitles. */
  public synchronized void setFontScale(float scale, boolean applyToEmbeddedStyles) {
    fontScale = scale > 0 ? scale : 1.0f;
    for (LibassMediaState state : states.values()) {
      applyRenderOptions(state);
    }
  }

  /** Returns the configured font scale. */
  public synchronized float getFontScale() {
    return fontScale;
  }

  /** Activates and retains state for the media item being played. */
  public synchronized void setCurrentMediaItem(MediaItem mediaItem) {
    if (!available || closed) {
      return;
    }
    if (!mediaItem.equals(currentMediaItem)) {
      previousMediaItem = currentMediaItem;
    }
    currentMediaItem = mediaItem;
    LibassMediaState state = getOrCreate(mediaItem);
    applyRenderOptions(state);
    if (subtitleView != null) {
      subtitleView.setMediaState(state);
    }
    releaseUnusedStates();
  }

  /** Retains or releases state for the one media item being preloaded. */
  public synchronized void setPreloadMediaItem(@Nullable MediaItem mediaItem) {
    if (!available || closed) {
      return;
    }
    preloadMediaItem = mediaItem;
    if (mediaItem != null) {
      applyRenderOptions(getOrCreate(mediaItem));
    }
    releaseUnusedStates();
  }

  /** Returns the media item currently registered for preloading. */
  @Nullable
  public synchronized MediaItem getPreloadMediaItem() {
    return preloadMediaItem;
  }

  /** Updates the active ASS/SSA track from ExoPlayer's selected tracks. */
  public synchronized void setActiveTracks(Tracks tracks) {
    LibassMediaState state = getCurrentState();
    if (state == null) {
      return;
    }
    @Nullable Format format = findSelectedAssFormat(tracks);
    if (format == null) {
      state.clearActiveTrack();
    } else {
      state.setActiveTrack(format);
    }
    updateSubtitlePosition();
  }

  /** Applies Media3's text display offset. A positive value delays subtitles. */
  public synchronized void setTextOffsetMs(long textOffsetMs) {
    textOffsetUs = textOffsetMs * 1000;
    updateSubtitlePosition();
  }

  /** Updates the video storage size used for ASS script coordinate scaling. */
  public synchronized void setVideoSize(int width, int height) {
    if (width <= 0 || height <= 0) {
      return;
    }
    videoWidth = width;
    videoHeight = height;
    if (subtitleView != null) {
      subtitleView.setVideoSize(width, height);
    }
  }

  /** Creates and attaches a transparent subtitle overlay owned by this session. */
  public synchronized View attachSubtitleView(Context context) {
    checkOpenAndAvailable();
    checkState(subtitleView == null, "A libass subtitle view is already attached");
    LibassSubtitleView view = new LibassSubtitleView(context);
    subtitleView = view;
    view.setMediaState(getCurrentState());
    if (videoWidth > 0 && videoHeight > 0) {
      view.setVideoSize(videoWidth, videoHeight);
    }
    view.onPositionUs(getSubtitlePositionUs());
    return view;
  }

  /** Detaches and releases the overlay returned by {@link #attachSubtitleView}. */
  public synchronized void detachSubtitleView(View view) {
    if (subtitleView != view) {
      return;
    }
    subtitleView.setMediaState(null);
    subtitleView.close();
    subtitleView = null;
  }

  @Override
  public synchronized void close() {
    if (closed) {
      return;
    }
    closed = true;
    if (subtitleView != null) {
      subtitleView.setMediaState(null);
      subtitleView.close();
      subtitleView = null;
    }
    for (LibassMediaState state : states.values()) {
      state.close();
    }
    states.clear();
    currentMediaItem = null;
    previousMediaItem = null;
    preloadMediaItem = null;
  }

  /* package */ synchronized long getSubtitlePositionUs() {
    return Math.max(0, positionUs - textOffsetUs);
  }

  /* package */ synchronized void onPositionUs(long positionUs) {
    this.positionUs = positionUs;
    updateSubtitlePosition();
  }

  private void applyRenderOptions(LibassMediaState state) {
    state.setFontScale(fontScale);
  }

  private void updateSubtitlePosition() {
    if (subtitleView != null) {
      subtitleView.onPositionUs(getSubtitlePositionUs());
    }
  }

  private static float clampFraction(float fraction) {
    if (Float.isNaN(fraction)) {
      return 1.0f;
    }
    return Math.max(0f, Math.min(1f, fraction));
  }

  @Nullable
  private LibassMediaState getCurrentState() {
    return currentMediaItem == null ? null : states.get(currentMediaItem);
  }

  private LibassMediaState getOrCreate(MediaItem mediaItem) {
    LibassMediaState state = states.get(mediaItem);
    if (state == null) {
      state = new LibassMediaState(fontConfig, fontsDirectory, defaultFontFamily, available);
      states.put(mediaItem, state);
    }
    return state;
  }

  private void releaseUnusedStates() {
    Iterator<Map.Entry<MediaItem, LibassMediaState>> iterator = states.entrySet().iterator();
    while (iterator.hasNext()) {
      Map.Entry<MediaItem, LibassMediaState> entry = iterator.next();
      MediaItem mediaItem = entry.getKey();
      if (!mediaItem.equals(currentMediaItem)
          && !mediaItem.equals(previousMediaItem)
          && !mediaItem.equals(preloadMediaItem)) {
        entry.getValue().close();
        iterator.remove();
      }
    }
  }

  private void checkOpenAndAvailable() {
    checkState(!closed, "Libass playback session is closed");
    checkState(available, "libmedia3ass is unavailable");
  }

  @Nullable
  private static Format findSelectedAssFormat(Tracks tracks) {
    for (Tracks.Group group : tracks.getGroups()) {
      if (group.getType() != C.TRACK_TYPE_TEXT) {
        continue;
      }
      for (int i = 0; i < group.length; i++) {
        if (!group.isTrackSelected(i)) {
          continue;
        }
        Format format = group.getTrackFormat(i);
        if (MimeTypes.TEXT_SSA.equals(format.sampleMimeType)
            || MimeTypes.TEXT_SSA.equals(format.codecs)) {
          return format;
        }
      }
    }
    return null;
  }

  /** Factories that must share one per-media libass state. */
  public static final class MediaComponents {
    public final ExtractorsFactory extractorsFactory;
    public final SubtitleParser.Factory subtitleParserFactory;

    private MediaComponents(
        ExtractorsFactory extractorsFactory, SubtitleParser.Factory subtitleParserFactory) {
      this.extractorsFactory = extractorsFactory;
      this.subtitleParserFactory = subtitleParserFactory;
    }
  }
}
