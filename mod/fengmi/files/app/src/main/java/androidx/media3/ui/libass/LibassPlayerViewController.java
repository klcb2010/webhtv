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
package androidx.media3.ui.libass;

import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import androidx.annotation.Nullable;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.text.SubtitleFontFile;
import androidx.media3.common.util.Consumer;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.libass.LibassPlaybackSession;
import androidx.media3.exoplayer.libass.LibassSubtitleController;
import androidx.media3.ui.CaptionStyleCompat;
import androidx.media3.ui.PlayerView;
import androidx.media3.ui.SubtitleView;

/** Binds the libass subtitle pipeline to the player views. */
@UnstableApi
public final class LibassPlayerViewController {

  private final Player player;
  private final LibassPlaybackSession playbackSession;
  private final LibassSubtitleController subtitleController;

  @Nullable private CaptionStyleCompat styleOverride;
  @Nullable private String fontFamily;
  @Nullable private SubtitleFontFile fontFile;
  @Nullable private Consumer<SubtitleView> secondaryViewConfigurator;
  @Nullable private SubtitleView secondarySubtitleView;
  @Nullable private PlayerView playerView;
  @Nullable private View subtitleOverlay;
  private boolean listenerRegistered;
  private long fengmiCueLogAt;
  private boolean fengmiAssActive;
  @Nullable private android.widget.TextView fengmiCueView;
  private long fengmiCueStyleAt;

  private final Player.Listener playerListener =
      new Player.Listener() {
        @Override
        public void onTracksChanged(Tracks tracks) {
          try {
            playbackSession.setActiveTracks(tracks);
          } catch (Throwable ignored) {
            // Never let subtitle bookkeeping break playback.
          }
          try {
            boolean ass = false;
            if (tracks != null) {
              for (Tracks.Group g : tracks.getGroups()) {
                if (g.getType() != androidx.media3.common.C.TRACK_TYPE_TEXT) continue;
                for (int i = 0; i < g.length; i++) {
                  if (!g.isTrackSelected(i)) continue;
                  String m = g.getTrackFormat(i).sampleMimeType;
                  if (m != null && (m.contains("ass") || m.contains("ssa"))) ass = true;
                }
              }
            }
            fengmiAssActive = ass;
          } catch (Throwable ignored) {
          }
          com.fongmi.android.tv.player.subtitle.ExoSubtitleFix.onTracks(player, tracks);
        }

        @Override
        public void onVideoSizeChanged(VideoSize videoSize) {
          try {
            playbackSession.setVideoSize(videoSize.width, videoSize.height);
          } catch (Throwable ignored) {
            // Never let subtitle bookkeeping break playback.
          }
        }

        @Override
        public void onMediaItemTransition(@Nullable MediaItem mediaItem, int reason) {
          if (mediaItem == null) {
            return;
          }
          try {
            playbackSession.setCurrentMediaItem(mediaItem);
          } catch (Throwable ignored) {
            // Never let subtitle bookkeeping break playback.
          }
        }

        @Override
        public void onCues(androidx.media3.common.text.CueGroup cueGroup) {
          try {
            fengmiRenderCue(cueGroup);
            long now = System.currentTimeMillis();
            if (now - fengmiCueLogAt < 3000L) {
              return;
            }
            fengmiCueLogAt = now;
            int count = cueGroup == null ? -1 : cueGroup.cues.size();
            String text = "";
            int real = 0;
            try {
              if (cueGroup != null) {
                for (androidx.media3.common.text.Cue cue : cueGroup.cues) {
                  if (cue != null && cue.text != null && cue.text.length() > 0) {
                    real++;
                    if (text.length() < 40) text = text + cue.text.toString().replace('\n', ' ');
                  }
                }
              }
            } catch (Throwable ignored) {
            }
            SubtitleView vs = playerView == null ? null : playerView.getSubtitleView();
            String vsInfo = vs == null ? "null" : (vs.getClass().getSimpleName() + " vis=" + vs.getVisibility()
              + " shown=" + vs.isShown() + " w=" + vs.getWidth() + " h=" + vs.getHeight() + " child=" + vs.getChildCount());
            StringBuilder fengmiCueDbg = new StringBuilder();
            try {
              if (vs != null && vs.getChildCount() > 0) {
                for (int i = 0; i < Math.min(3, vs.getChildCount()); i++) {
                  android.view.View c = vs.getChildAt(i);
                  fengmiCueDbg.append(" c").append(i).append('=').append(c.getClass().getSimpleName())
                    .append(" vis=").append(c.getVisibility())
                    .append(" a=").append(c.getAlpha())
                    .append(" w=").append(c.getWidth()).append(" h=").append(c.getHeight());
                  if (c instanceof android.widget.TextView) {
                    android.widget.TextView tv = (android.widget.TextView) c;
                    String tt = String.valueOf(tv.getText());
                    if (tt.length() > 30) tt = tt.substring(0, 30);
                    fengmiCueDbg.append(" t=[").append(tt).append("] col=#").append(Integer.toHexString(tv.getCurrentTextColor()))
                      .append(" sz=").append(tv.getTextSize());
                  }
                }
              }
              if (vs != null) {
                int[] loc = new int[2];
                vs.getLocationOnScreen(loc);
                fengmiCueDbg.append(" loc=").append(loc[0]).append(',').append(loc[1]);
                android.view.ViewParent vp = vs.getParent();
                if (vp instanceof android.view.View) {
                  android.view.View pv2 = (android.view.View) vp;
                  fengmiCueDbg.append(" parent=").append(pv2.getClass().getSimpleName())
                    .append(" vis=").append(pv2.getVisibility())
                    .append(" kids=").append(pv2 instanceof android.view.ViewGroup ? ((android.view.ViewGroup) pv2).getChildCount() : -1);
                }
              }
            } catch (Throwable ignored) {
            }
            com.fongmi.android.tv.utils.ModDebugLog.i("ExoSubtitle", "cues=" + count + " real=" + real + " text=" + text + " view=" + vsInfo + fengmiCueDbg);
          } catch (Throwable ignored) {
            // Never let subtitle bookkeeping break playback.
          }
        }
      };

  public LibassPlayerViewController(
      Player player,
      LibassPlaybackSession playbackSession,
      LibassSubtitleController subtitleController) {
    this.player = player;
    this.playbackSession = playbackSession;
    this.subtitleController = subtitleController;
    player.addListener(playerListener);
    listenerRegistered = true;
  }

  /** Binds this controller to the player view that renders the subtitles. */
  public void bind(@Nullable PlayerView playerView) {
    if (this.playerView == playerView) {
      return;
    }
    detachOverlay();
    try {
      if (fengmiCueView != null && fengmiCueView.getParent() instanceof ViewGroup) {
        ((ViewGroup) fengmiCueView.getParent()).removeView(fengmiCueView);
      }
    } catch (Throwable ignored) {
    }
    fengmiCueView = null;
    this.playerView = playerView;
    if (playerView == null) {
      return;
    }
    attachOverlay(playerView);
    setSecondarySubtitleView(playerView.getSubtitleView());
    try {
      SubtitleView fsv = playerView.getSubtitleView();
      com.fongmi.android.tv.utils.ModDebugLog.i("ExoSubtitle", "subtitleView="
          + (fsv == null ? "null" : fsv.getClass().getSimpleName() + " vis=" + fsv.getVisibility()
              + " shown=" + fsv.isShown() + " w=" + fsv.getWidth() + " h=" + fsv.getHeight()
              + " alpha=" + fsv.getAlpha()));
    } catch (Throwable ignored) {
    }
    try {
      MediaItem item = player.getCurrentMediaItem();
      if (item != null) {
        playbackSession.setCurrentMediaItem(item);
      }
      playbackSession.setActiveTracks(player.getCurrentTracks());
    } catch (Throwable ignored) {
      // Never let subtitle bookkeeping break playback.
    }
  }

  @Nullable
  private android.widget.TextView fengmiEnsureCueView() {
    try {
      if (fengmiCueView != null) return fengmiCueView;
      PlayerView pv = playerView;
      if (pv == null) return null;
      android.widget.TextView tv = new android.widget.TextView(pv.getContext());
      tv.setVisibility(View.GONE);
      tv.setGravity(android.view.Gravity.CENTER);
      tv.setIncludeFontPadding(false);
      tv.setTextColor(android.graphics.Color.YELLOW);
      tv.setShadowLayer(4f, 0f, 2f, android.graphics.Color.BLACK);
      android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.WRAP_CONTENT,
          android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL);
      lp.bottomMargin = 80;
      pv.addView(tv, lp);
      fengmiCueView = tv;
      fengmiCueStyleAt = 0L;
      return tv;
    } catch (Throwable ignored) {
      return null;
    }
  }

  /** fengmi: EXO 文本字幕兜底自绘（原 SubtitleView 收不到/不绘制字时接管显示）。 */
  private void fengmiRenderCue(@Nullable androidx.media3.common.text.CueGroup cueGroup) {
    try {
      if (fengmiAssActive) return;
      StringBuilder all = new StringBuilder();
      if (cueGroup != null) {
        for (androidx.media3.common.text.Cue cue : cueGroup.cues) {
          if (cue == null || cue.text == null) continue;
          String s = cue.text.toString();
          if (s.length() == 0) continue;
          if (all.length() > 0) all.append('\n');
          all.append(s);
        }
      }
      android.widget.TextView tv = fengmiEnsureCueView();
      if (tv == null) return;
      if (all.length() == 0) {
        if (tv.getVisibility() != View.GONE) tv.setVisibility(View.GONE);
        return;
      }
      long now = System.currentTimeMillis();
      if (now - fengmiCueStyleAt > 1500L) {
        fengmiCueStyleAt = now;
        int color = android.graphics.Color.YELLOW;
        android.graphics.Typeface tf = android.graphics.Typeface.SANS_SERIF;
        float scale = 1.0f;
        try {
          color = com.fongmi.android.tv.setting.Setting.getSubtitleColorArgb();
          tf = com.fongmi.android.tv.setting.Setting.getSubtitleTypeface();
          scale = com.fongmi.android.tv.setting.Setting.getEffectiveSubtitleFontScale();
        } catch (Throwable ignored) {
        }
        int h = playerView == null ? 0 : playerView.getHeight();
        if (h <= 0) h = tv.getResources().getDisplayMetrics().heightPixels;
        float size = Math.max(14f, h * 0.0533f * Math.max(0.5f, scale));
        tv.setTextColor(color);
        tv.setTypeface(tf);
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size);
        tv.setShadowLayer(Math.max(3f, size * 0.07f), 0f, Math.max(1f, size * 0.04f), android.graphics.Color.BLACK);
        try {
          ViewGroup.LayoutParams lp = tv.getLayoutParams();
          if (lp instanceof android.widget.FrameLayout.LayoutParams) {
            ((android.widget.FrameLayout.LayoutParams) lp).bottomMargin = (int) (h * 0.085f);
            tv.setLayoutParams(lp);
          }
        } catch (Throwable ignored) {
        }
      }
      tv.setText(all.toString());
      if (tv.getVisibility() != View.VISIBLE) tv.setVisibility(View.VISIBLE);
      try {
        SubtitleView vs = playerView == null ? null : playerView.getSubtitleView();
        if (vs != null && vs.getVisibility() != View.INVISIBLE) vs.setVisibility(View.INVISIBLE);
      } catch (Throwable ignored) {
      }
    } catch (Throwable ignored) {
    }
  }

  /** Releases the binding to the current player view. */
  public void close() {
    if (listenerRegistered) {
      player.removeListener(playerListener);
      listenerRegistered = false;
    }
    detachOverlay();
    try {
      if (fengmiCueView != null && fengmiCueView.getParent() instanceof ViewGroup) {
        ((ViewGroup) fengmiCueView.getParent()).removeView(fengmiCueView);
      }
    } catch (Throwable ignored) {
    }
    fengmiCueView = null;
    playerView = null;
    secondarySubtitleView = null;
    secondaryViewConfigurator = null;
  }

  /** Sets the style applied to rendered subtitles, or {@code null} to keep embedded styles. */
  public void setStyleOverride(
      @Nullable CaptionStyleCompat styleOverride, @Nullable String fontFamily) {
    setStyleOverride(styleOverride, fontFamily, null);
  }

  /** Sets the style applied to rendered subtitles, or {@code null} to keep embedded styles. */
  public void setStyleOverride(
      @Nullable CaptionStyleCompat styleOverride,
      @Nullable String fontFamily,
      @Nullable SubtitleFontFile fontFile) {
    this.styleOverride = styleOverride;
    this.fontFamily = fontFamily;
    this.fontFile = fontFile;
    applyStyle();
  }

  /** Sets a configurator applied to the secondary subtitle view. */
  public void setSecondarySubtitleViewConfigurator(
      @Nullable Consumer<SubtitleView> configurator) {
    this.secondaryViewConfigurator = configurator;
    applySecondaryConfigurator();
  }

  /** Sets the view that renders the secondary subtitle track, or {@code null} to detach it. */
  public void setSecondarySubtitleView(@Nullable SubtitleView subtitleView) {
    this.secondarySubtitleView = subtitleView;
    applyStyle();
    applySecondaryConfigurator();
  }

  /** Returns the style applied to rendered subtitles, or {@code null}. */
  @Nullable
  public CaptionStyleCompat getStyleOverride() {
    return styleOverride;
  }

  /** Returns the configured font family, or {@code null}. */
  @Nullable
  public String getFontFamily() {
    return fontFamily;
  }

  /** Returns the configured font file, or {@code null}. */
  @Nullable
  public SubtitleFontFile getFontFile() {
    return fontFile;
  }

  private void attachOverlay(PlayerView playerView) {
    if (subtitleOverlay != null) {
      return;
    }
    try {
      if (!playbackSession.isAvailable()) {
        return;
      }
      View view = playbackSession.attachSubtitleView(playerView.getContext());
      playerView.addView(view, new FrameLayout.LayoutParams(-1, -1));
      subtitleOverlay = view;
    } catch (Throwable ignored) {
      subtitleOverlay = null;
    }
  }

  private void detachOverlay() {
    View overlay = subtitleOverlay;
    subtitleOverlay = null;
    if (overlay == null) {
      return;
    }
    try {
      ViewGroup parent = (ViewGroup) overlay.getParent();
      if (parent != null) {
        parent.removeView(overlay);
      }
    } catch (Throwable ignored) {
      // Already detached.
    }
    try {
      playbackSession.detachSubtitleView(overlay);
    } catch (Throwable ignored) {
      // Session already closed.
    }
  }

  private void applyStyle() {
    SubtitleView view = secondarySubtitleView;
    if (view == null) {
      return;
    }
    try {
      // 个性设置颜色/字体覆盖普通 SubtitleView 轨道；原生 ASS overlay 由 libass 独立绘制。
      int foreground = android.graphics.Color.YELLOW;
      android.graphics.Typeface typeface = android.graphics.Typeface.SANS_SERIF;
      try {
        foreground = com.fongmi.android.tv.setting.Setting.getSubtitleColorArgb();
        typeface = com.fongmi.android.tv.setting.Setting.getSubtitleTypeface();
      } catch (Throwable ignored) {
      }
      CaptionStyleCompat base = styleOverride;
      CaptionStyleCompat applied = new CaptionStyleCompat(
          foreground,
          base == null ? android.graphics.Color.TRANSPARENT : base.backgroundColor,
          base == null ? android.graphics.Color.TRANSPARENT : base.windowColor,
          base == null ? CaptionStyleCompat.EDGE_TYPE_OUTLINE : base.edgeType,
          base == null ? android.graphics.Color.BLACK : base.edgeColor,
          typeface);
      view.setApplyEmbeddedStyles(false);
      view.setStyle(applied);
      // 楷体系字号倍率仅作用于 EXO 普通字幕轨道；ASS 主画面仍由原生 libass 独立渲染。
      // FengMi 5.8.9 的 PlayerSetting 未提供字号 getter，沿用 Media3 常规字幕默认比例。
      float scaledSize = 0.0533f * com.fongmi.android.tv.setting.Setting.getEffectiveSubtitleFontScale();
      view.setFractionalTextSize(Math.max(0.02f, Math.min(0.15f, scaledSize)));
    } catch (Throwable ignored) {
      // Never let subtitle style bookkeeping break playback.
    }
  }

  private void applySecondaryConfigurator() {
    SubtitleView view = secondarySubtitleView;
    Consumer<SubtitleView> configurator = secondaryViewConfigurator;
    if (view != null && configurator != null) {
      try {
        configurator.accept(view);
      } catch (Throwable ignored) {
        // Never let subtitle style bookkeeping break playback.
      }
    }
  }
}
