package com.fongmi.android.tv.ui.fragment;

import android.content.Intent;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.FragmentSettingPlayerBinding;
import com.fongmi.android.tv.impl.BufferListener;
import com.fongmi.android.tv.impl.SpeedListener;
import com.fongmi.android.tv.impl.UaListener;
import com.fongmi.android.tv.setting.PlaybackPerformanceSetting;
import com.fongmi.android.tv.setting.PlayerButtonSetting;
import com.fongmi.android.tv.setting.FengmiPlayerSetting;
import com.fongmi.android.tv.setting.FengmiPreloadSetting;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.ui.base.BaseFragment;
import com.fongmi.android.tv.ui.dialog.BufferDialog;
import com.fongmi.android.tv.ui.dialog.ChoiceDialog;
import com.fongmi.android.tv.ui.dialog.MpvConfDialog;
import com.fongmi.android.tv.ui.dialog.PlaybackPerformanceDialog;
import com.fongmi.android.tv.ui.dialog.PlayerButtonConfigDialog;
import com.fongmi.android.tv.ui.dialog.PlayerKernelDialog;
import com.fongmi.android.tv.ui.dialog.PlayerOsdDialog;
import com.fongmi.android.tv.ui.dialog.SpeedDialog;
import com.fongmi.android.tv.ui.dialog.UaDialog;
import com.fongmi.android.tv.utils.FileUtil;
import com.fongmi.android.tv.utils.ResUtil;

import java.text.DecimalFormat;

public class SettingPlayerFragment extends BaseFragment implements UaListener, BufferListener, SpeedListener {

    private FragmentSettingPlayerBinding mBinding;
    private DecimalFormat format;
    private String[] background;
    private String[] backBuffer;
    private String[] bufferBytes;
    private String[] caption;
    private String[] kernel;
    private String[] padLiveMode;
    private String[] playCache;
    private String[] render;
    private String[] scale;
    private String[] osd;

    public static SettingPlayerFragment newInstance() {
        return new SettingPlayerFragment();
    }

    private String getSwitch(boolean value) {
        return getString(value ? R.string.setting_on : R.string.setting_off);
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return mBinding = FragmentSettingPlayerBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        format = new DecimalFormat("0.#");
        PlaybackPerformanceSetting.ensureInitialized();
        mBinding.uaText.setText(Setting.getUa());
        mBinding.aacText.setText(getSwitch(FengmiPlayerSetting.isPreferAAC()));
        mBinding.tunnelText.setText(getSwitch(FengmiPlayerSetting.isTunnel()));
        setPerformanceText();
        setPadLiveModeText();
        setPlayerButtonsText();
        mBinding.adblockText.setText(getSwitch(Setting.isAdblock()));
        mBinding.speedText.setText(format.format(FengmiPlayerSetting.getSpeed()));
        mBinding.bufferText.setText(String.valueOf(FengmiPlayerSetting.getBuffer()));
        mBinding.bufferBytesText.setText((bufferBytes = ResUtil.getStringArray(R.array.select_buffer_bytes))[FengmiPlayerSetting.getBufferBytesOption()]);
        mBinding.backBufferText.setText((backBuffer = ResUtil.getStringArray(R.array.select_back_buffer))[FengmiPlayerSetting.getBackBufferOption()]);
        mBinding.playCacheText.setText((playCache = ResUtil.getStringArray(R.array.select_play_cache))[FengmiPlayerSetting.getPlayCacheOption()]);
        setPreloadText();
        mBinding.autoPlayText.setText(getSwitch(FengmiPlayerSetting.isAutoPlay()));
        mBinding.autoChangeText.setText(getSwitch(FengmiPlayerSetting.isAutoChange()));
        mBinding.audioDecodeText.setText(getSwitch(FengmiPlayerSetting.isAudioPrefer()));
        mBinding.audioPassThroughText.setText(getSwitch(FengmiPlayerSetting.isAudioPassThrough()));
        mBinding.videoDecodeText.setText(getSwitch(FengmiPlayerSetting.isVideoPrefer()));
        mBinding.caption.setVisibility(FengmiPlayerSetting.hasCaption() ? View.VISIBLE : View.GONE);
        mBinding.osdText.setText(getOsdText(osd = ResUtil.getStringArray(R.array.select_player_osd)));
        mBinding.kernelText.setText((kernel = ResUtil.getStringArray(R.array.select_player_kernel))[FengmiPlayerSetting.getPlayer()]);
        mBinding.scaleText.setText((scale = ResUtil.getStringArray(R.array.select_scale))[FengmiPlayerSetting.getScale()]);
                setMpvRows();
        mBinding.renderText.setText((render = ResUtil.getStringArray(R.array.select_render))[FengmiPlayerSetting.getRender()]);
        mBinding.captionText.setText((caption = ResUtil.getStringArray(R.array.select_caption))[FengmiPlayerSetting.isCaption() ? 1 : 0]);
        mBinding.backgroundText.setText((background = ResUtil.getStringArray(R.array.select_background))[FengmiPlayerSetting.getBackground()]);

    }

    @Override
    protected void initEvent() {
        mBinding.ua.setOnClickListener(this::onUa);
        mBinding.aac.setOnClickListener(this::setAAC);
        mBinding.kernel.setOnClickListener(this::onKernel);
        mBinding.scale.setOnClickListener(this::onScale);
                mBinding.mpvConfig.setOnClickListener(view -> MpvConfDialog.show(this));
        mBinding.blurayMenu.setOnClickListener(view -> {
            FengmiPlayerSetting.putBlurayMenu(!FengmiPlayerSetting.isBlurayMenu());
            mBinding.blurayMenuText.setText(getSwitch(FengmiPlayerSetting.isBlurayMenu()));
        });
        mBinding.osd.setOnClickListener(this::onOsd);
        mBinding.playerButtons.setOnClickListener(view -> PlayerButtonConfigDialog.show(this, this::setPlayerButtonsText));
        mBinding.padLive.setOnClickListener(this::setPadLiveMode);
        mBinding.speed.setOnClickListener(this::onSpeed);
        mBinding.buffer.setOnClickListener(this::onBuffer);
        mBinding.bufferBytes.setOnClickListener(this::onBufferBytes);
        mBinding.backBuffer.setOnClickListener(this::onBackBuffer);
        mBinding.playCache.setOnClickListener(this::onPlayCache);
        mBinding.preload.setOnClickListener(this::setPreload);
        mBinding.preloadThread.setOnClickListener(this::onPreloadThread);
        mBinding.preloadSize.setOnClickListener(this::onPreloadSize);
        mBinding.preloadTime.setOnClickListener(this::onPreloadTime);
        mBinding.preloadAhead.setOnClickListener(this::onPreloadAhead);
        mBinding.preloadPause.setOnClickListener(this::onPreloadPause);
        mBinding.autoPlay.setOnClickListener(this::setAutoPlay);
        mBinding.autoChange.setOnClickListener(this::setAutoChange);
        mBinding.render.setOnClickListener(this::setRender);
        mBinding.tunnel.setOnClickListener(this::setTunnel);
        mBinding.exo4kCompat.setOnClickListener(this::onPerformance);
        mBinding.caption.setOnClickListener(this::setCaption);
        mBinding.adblock.setOnClickListener(this::setAdblock);
        mBinding.caption.setOnLongClickListener(this::onCaption);
        mBinding.background.setOnClickListener(this::onBackground);
        mBinding.audioDecode.setOnClickListener(this::setAudioDecode);
        mBinding.audioPassThrough.setOnClickListener(this::setAudioPassThrough);
        mBinding.videoDecode.setOnClickListener(this::setVideoDecode);
    }

    private void onUa(View view) {
        UaDialog.show(this);
    }

    @Override
    public void setUa(String ua) {
        mBinding.uaText.setText(ua);
        Setting.putUa(ua);
    }

    private void setAAC(View view) {
        FengmiPlayerSetting.putPreferAAC(!FengmiPlayerSetting.isPreferAAC());
        PlaybackPerformanceSetting.markCustom();
        mBinding.aacText.setText(getSwitch(FengmiPlayerSetting.isPreferAAC()));
        setPerformanceText();
    }

    private void onKernel(View view) {
        PlayerKernelDialog.show(this, FengmiPlayerSetting.getPlayer(), which -> {
            mBinding.kernelText.setText(kernel[which]);
            FengmiPlayerSetting.putPlayer(which);
            refreshKernelRows();
        });
    }

    private void onScale(View view) {
        ChoiceDialog.showSingle(this, R.string.player_scale, scale, FengmiPlayerSetting.getScale(), which -> {
            mBinding.scaleText.setText(scale[which]);
            FengmiPlayerSetting.putScale(which);
        });
    }

    private void refreshKernelRows() {
        mBinding.aacText.setText(getSwitch(FengmiPlayerSetting.isPreferAAC()));
        mBinding.bufferText.setText(String.valueOf(FengmiPlayerSetting.getBuffer()));
        mBinding.bufferBytesText.setText(bufferBytes[FengmiPlayerSetting.getBufferBytesOption()]);
        mBinding.backBufferText.setText(backBuffer[FengmiPlayerSetting.getBackBufferOption()]);
        mBinding.playCacheText.setText(playCache[FengmiPlayerSetting.getPlayCacheOption()]);
        setPreloadText();
        mBinding.audioDecodeText.setText(getSwitch(FengmiPlayerSetting.isAudioPrefer()));
        mBinding.audioPassThroughText.setText(getSwitch(FengmiPlayerSetting.isAudioPassThrough()));
        mBinding.videoDecodeText.setText(getSwitch(FengmiPlayerSetting.isVideoPrefer()));
        setMpvRows();
        setPerformanceText();
    }

    private void setMpvRows() {
        boolean visible = FengmiPlayerSetting.getPlayer() == FengmiPlayerSetting.MPV;
        mBinding.mpvConfig.setVisibility(visible ? View.VISIBLE : View.GONE);
        mBinding.blurayMenu.setVisibility(visible ? View.VISIBLE : View.GONE);
        mBinding.mpvConfigText.setText(getString(R.string.player_mpv_conf));
        mBinding.blurayMenuText.setText(getSwitch(FengmiPlayerSetting.isBlurayMenu()));
    }

    private void onOsd(View view) {
        PlayerOsdDialog.show(this, osd, getOsdChecked(), checked -> {
            setOsdChecked(checked);
            mBinding.osdText.setText(getOsdText(osd));
        });
    }

    private void setPlayerButtonsText() {
        mBinding.playerButtonsText.setText(getString(R.string.player_button_config_summary, PlayerButtonSetting.getVisibleCount(), PlayerButtonSetting.getTotalCount()));
    }

    private void setPadLiveModeText() {
        mBinding.padLive.setVisibility(ResUtil.isPad() ? View.VISIBLE : View.GONE);
        mBinding.padLiveText.setText((padLiveMode = ResUtil.getStringArray(R.array.select_pad_live_mode))[FengmiPlayerSetting.getPadLiveMode()]);
    }

    private void setPadLiveMode(View view) {
        int index = (FengmiPlayerSetting.getPadLiveMode() + 1) % padLiveMode.length;
        FengmiPlayerSetting.putPadLiveMode(index);
        mBinding.padLiveText.setText(padLiveMode[index]);
    }

    private boolean[] getOsdChecked() {
        return new boolean[]{FengmiPlayerSetting.isOsdTitle(), FengmiPlayerSetting.isOsdResolution(), FengmiPlayerSetting.isOsdTime(), FengmiPlayerSetting.isOsdProgress(), FengmiPlayerSetting.isOsdTraffic(), FengmiPlayerSetting.isOsdMini(), FengmiPlayerSetting.isOsdDiagnostics()};
    }

    private void setOsdChecked(boolean[] checked) {
        FengmiPlayerSetting.putOsdTitle(checked[0]);
        FengmiPlayerSetting.putOsdResolution(checked[1]);
        FengmiPlayerSetting.putOsdTime(checked[2]);
        FengmiPlayerSetting.putOsdProgress(checked[3]);
        FengmiPlayerSetting.putOsdTraffic(checked[4]);
        FengmiPlayerSetting.putOsdMini(checked[5]);
        FengmiPlayerSetting.putOsdDiagnostics(checked[6]);
    }

    private String getOsdText(String[] items) {
        boolean[] checked = getOsdChecked();
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < checked.length; i++) {
            if (!checked[i]) continue;
            if (builder.length() > 0) builder.append(" / ");
            builder.append(items[i]);
        }
        return builder.length() == 0 ? getString(R.string.setting_off) : builder.toString();
    }

    private void onSpeed(View view) {
        SpeedDialog.show(this);
    }

    @Override
    public void setSpeed(float speed) {
        mBinding.speedText.setText(format.format(speed));
        FengmiPlayerSetting.putSpeed(speed);
    }

    private void onBuffer(View view) {
        BufferDialog.show(this);
    }

    @Override
    public void setBuffer(int times) {
        mBinding.bufferText.setText(String.valueOf(times));
        FengmiPlayerSetting.putBuffer(times);
        PlaybackPerformanceSetting.markCustom();
        setPerformanceText();
    }

    private void onBufferBytes(View view) {
        ChoiceDialog.showSingle(this, R.string.player_buffer_bytes, bufferBytes, FengmiPlayerSetting.getBufferBytesOption(), which -> {
            mBinding.bufferBytesText.setText(bufferBytes[which]);
            FengmiPlayerSetting.putBufferBytesOption(which);
            PlaybackPerformanceSetting.markCustom();
            setPerformanceText();
        });
    }

    private void onBackBuffer(View view) {
        ChoiceDialog.showSingle(this, R.string.player_back_buffer, backBuffer, FengmiPlayerSetting.getBackBufferOption(), which -> {
            mBinding.backBufferText.setText(backBuffer[which]);
            FengmiPlayerSetting.putBackBufferOption(which);
            PlaybackPerformanceSetting.markCustom();
            setPerformanceText();
        });
    }

    private void onPlayCache(View view) {
        ChoiceDialog.showSingle(this, R.string.player_cache, playCache, FengmiPlayerSetting.getPlayCacheOption(), which -> {
            mBinding.playCacheText.setText(playCache[which]);
            FengmiPlayerSetting.putPlayCacheOption(which);
            PlaybackPerformanceSetting.markCustom();
            setPerformanceText();
        });
    }

    private void setPreload(View view) {
        FengmiPreloadSetting.putPreload(!FengmiPreloadSetting.isPreload());
        PlaybackPerformanceSetting.markCustom();
        setPreloadText();
        setPerformanceText();
    }

    private void onPreloadThread(View view) {
        String[] items = getPreloadThreadItems();
        ChoiceDialog.showSingle(this, R.string.player_preload_threads, items, FengmiPreloadSetting.getPreloadThreads() - FengmiPreloadSetting.MIN_THREADS, which -> {
            FengmiPreloadSetting.putPreloadThreads(FengmiPreloadSetting.MIN_THREADS + which);
            PlaybackPerformanceSetting.markCustom();
            setPreloadText();
            setPerformanceText();
        });
    }

    private void onPreloadSize(View view) {
        String[] items = getPreloadSizeItems();
        ChoiceDialog.showSingle(this, R.string.player_preload_size, items, FengmiPreloadSetting.getPreloadSizeIndex(), which -> {
            FengmiPreloadSetting.putPreloadSizeMb(FengmiPreloadSetting.getPreloadSizeMbAt(which));
            PlaybackPerformanceSetting.markCustom();
            setPreloadText();
            setPerformanceText();
        });
    }

    private void onPreloadTime(View view) {
        String[] items = getPreloadTimeItems();
        ChoiceDialog.showSingle(this, R.string.player_preload_time, items, getPreloadTimeIndex(), which -> {
            FengmiPreloadSetting.putPreloadTimeSeconds(FengmiPreloadSetting.MIN_TIME_SECONDS + which * FengmiPreloadSetting.STEP_TIME_SECONDS);
            PlaybackPerformanceSetting.markCustom();
            setPreloadText();
            setPerformanceText();
        });
    }

    private void onPreloadAhead(View view) {
        String[] items = new String[FengmiPreloadSetting.getPreloadAheadOptionCount()];
        for (int i = 0; i < items.length; i++) {
            items[i] = getPreloadAheadText(FengmiPreloadSetting.getPreloadAheadSecondsAt(i));
        }
        ChoiceDialog.showSingle(this, R.string.player_preload_ahead, items, FengmiPreloadSetting.getPreloadAheadIndex(), which -> {
            FengmiPreloadSetting.putPreloadAheadSeconds(FengmiPreloadSetting.getPreloadAheadSecondsAt(which));
            PlaybackPerformanceSetting.markCustom();
            setPreloadText();
            setPerformanceText();
        });
    }

    private void onPreloadPause(View view) {
        String[] items = {
                getString(R.string.player_preload_pause_always),
                getString(R.string.player_preload_pause_wifi)};
        ChoiceDialog.showSingle(this, R.string.player_preload_pause, items, FengmiPreloadSetting.getPausePreloadPolicyIndex(), which -> {
            FengmiPreloadSetting.putPausePreloadPolicy(FengmiPreloadSetting.getPausePreloadPolicyAt(which));
            PlaybackPerformanceSetting.markCustom();
            setPreloadText();
            setPerformanceText();
        });
    }

    private void setPreloadText() {
        boolean preload = FengmiPreloadSetting.isPreload();
        mBinding.preloadText.setText(getSwitch(preload));
        mBinding.preloadThread.setVisibility(preload ? View.VISIBLE : View.GONE);
        mBinding.preloadSize.setVisibility(preload ? View.VISIBLE : View.GONE);
        mBinding.preloadTime.setVisibility(preload ? View.VISIBLE : View.GONE);
        mBinding.preloadAhead.setVisibility(preload ? View.VISIBLE : View.GONE);
        mBinding.preloadPause.setVisibility(preload ? View.VISIBLE : View.GONE);
        mBinding.preloadThreadText.setText(getString(R.string.player_preload_threads_value, FengmiPreloadSetting.getPreloadThreads()));
        mBinding.preloadSizeText.setText(FileUtil.byteCountToDisplaySize(FengmiPreloadSetting.getPreloadSizeBytes()));
        mBinding.preloadTimeText.setText(getString(R.string.player_preload_time_value, FengmiPreloadSetting.getPreloadTimeSeconds()));
        mBinding.preloadAheadText.setText(getPreloadAheadText(FengmiPreloadSetting.getPreloadAheadSeconds()));
        mBinding.preloadPauseText.setText(getPreloadPauseText());
    }

    private String[] getPreloadThreadItems() {
        String[] items = new String[FengmiPreloadSetting.MAX_THREADS - FengmiPreloadSetting.MIN_THREADS + 1];
        for (int i = 0; i < items.length; i++) items[i] = getString(R.string.player_preload_threads_value, FengmiPreloadSetting.MIN_THREADS + i);
        return items;
    }

    private String[] getPreloadSizeItems() {
        String[] items = new String[FengmiPreloadSetting.getPreloadSizeOptionCount()];
        for (int i = 0; i < items.length; i++) items[i] = FileUtil.byteCountToDisplaySize(FengmiPreloadSetting.getPreloadSizeMbAt(i) * 1024L * 1024L);
        return items;
    }

    private String[] getPreloadTimeItems() {
        String[] items = new String[getPreloadTimeCount()];
        for (int i = 0; i < items.length; i++) items[i] = getString(R.string.player_preload_time_value, FengmiPreloadSetting.MIN_TIME_SECONDS + i * FengmiPreloadSetting.STEP_TIME_SECONDS);
        return items;
    }

    private int getPreloadTimeIndex() {
        return Math.min(Math.max((FengmiPreloadSetting.getPreloadTimeSeconds() - FengmiPreloadSetting.MIN_TIME_SECONDS) / FengmiPreloadSetting.STEP_TIME_SECONDS, 0), getPreloadTimeCount() - 1);
    }

    private int getPreloadTimeCount() {
        return (FengmiPreloadSetting.MAX_TIME_SECONDS - FengmiPreloadSetting.MIN_TIME_SECONDS) / FengmiPreloadSetting.STEP_TIME_SECONDS + 1;
    }

    private String getPreloadAheadText(int seconds) {
        return seconds == FengmiPreloadSetting.WHOLE_MEDIA_AHEAD_SECONDS
                ? getString(R.string.player_preload_ahead_whole)
                : getString(R.string.player_preload_ahead_value, seconds / 60);
    }

    private String getPreloadPauseText() {
        return getString(switch (FengmiPreloadSetting.getPausePreloadPolicy()) {
            case FengmiPreloadSetting.PAUSE_PRELOAD_ALWAYS -> R.string.player_preload_pause_always;
            default -> R.string.player_preload_pause_wifi;
        });
    }

    private void setAutoPlay(View view) {
        FengmiPlayerSetting.putAutoPlay(!FengmiPlayerSetting.isAutoPlay());
        mBinding.autoPlayText.setText(getSwitch(FengmiPlayerSetting.isAutoPlay()));
    }

    private void setAutoChange(View view) {
        FengmiPlayerSetting.putAutoChange(!FengmiPlayerSetting.isAutoChange());
        mBinding.autoChangeText.setText(getSwitch(FengmiPlayerSetting.isAutoChange()));
    }

    private void setRender(View view) {
        if (FengmiPlayerSetting.isTunnel() && FengmiPlayerSetting.getRender() == 0) setTunnel(view);
        int index = (FengmiPlayerSetting.getRender() + 1) % render.length;
        mBinding.renderText.setText(render[index]);
        FengmiPlayerSetting.putRender(index);
        PlaybackPerformanceSetting.markCustom();
        setPerformanceText();
    }

    private void setTunnel(View view) {
        FengmiPlayerSetting.putTunnel(!FengmiPlayerSetting.isTunnel());
        PlaybackPerformanceSetting.markCustom();
        mBinding.tunnelText.setText(getSwitch(FengmiPlayerSetting.isTunnel()));
        if (FengmiPlayerSetting.isTunnel() && FengmiPlayerSetting.getRender() == 1) setRender(view);
        setPerformanceText();
    }

    private void onPerformance(View view) {
        PlaybackPerformanceDialog.show(this, this::refreshPerformanceSettings);
    }

    private void refreshPerformanceSettings() {
        mBinding.bufferText.setText(String.valueOf(FengmiPlayerSetting.getBuffer()));
        mBinding.bufferBytesText.setText(bufferBytes[FengmiPlayerSetting.getBufferBytesOption()]);
        mBinding.backBufferText.setText(backBuffer[FengmiPlayerSetting.getBackBufferOption()]);
        mBinding.playCacheText.setText(playCache[FengmiPlayerSetting.getPlayCacheOption()]);
        mBinding.renderText.setText(render[FengmiPlayerSetting.getRender()]);
        mBinding.tunnelText.setText(getSwitch(FengmiPlayerSetting.isTunnel()));
        mBinding.aacText.setText(getSwitch(FengmiPlayerSetting.isPreferAAC()));
        mBinding.audioDecodeText.setText(getSwitch(FengmiPlayerSetting.isAudioPrefer()));
        mBinding.audioPassThroughText.setText(getSwitch(FengmiPlayerSetting.isAudioPassThrough()));
        mBinding.videoDecodeText.setText(getSwitch(FengmiPlayerSetting.isVideoPrefer()));
        setPreloadText();
        setPerformanceText();

    }

    private void setPerformanceText() {
        mBinding.exo4kCompatText.setText(PlaybackPerformanceSetting.getSummary());
    }

    private void hidePerformanceRows() {
        mBinding.render.setVisibility(View.GONE);
        mBinding.buffer.setVisibility(View.GONE);
        mBinding.bufferBytes.setVisibility(View.GONE);
        mBinding.backBuffer.setVisibility(View.GONE);
        mBinding.playCache.setVisibility(View.GONE);
        mBinding.preload.setVisibility(View.GONE);
        mBinding.preloadThread.setVisibility(View.GONE);
        mBinding.preloadSize.setVisibility(View.GONE);
        mBinding.preloadTime.setVisibility(View.GONE);
        mBinding.preloadAhead.setVisibility(View.GONE);
        mBinding.preloadPause.setVisibility(View.GONE);
        mBinding.tunnel.setVisibility(View.GONE);
        mBinding.audioDecode.setVisibility(View.GONE);
        mBinding.audioPassThrough.setVisibility(View.GONE);
        mBinding.videoDecode.setVisibility(View.GONE);
        mBinding.aac.setVisibility(View.GONE);
    }

    private void setCaption(View view) {
        FengmiPlayerSetting.putCaption(!FengmiPlayerSetting.isCaption());
        mBinding.captionText.setText(caption[FengmiPlayerSetting.isCaption() ? 1 : 0]);
    }

    private boolean onCaption(View view) {
        if (FengmiPlayerSetting.isCaption()) startActivity(new Intent(Settings.ACTION_CAPTIONING_SETTINGS));
        return FengmiPlayerSetting.isCaption();
    }

    private void setAdblock(View view) {
        Setting.putAdblock(!Setting.isAdblock());
        mBinding.adblockText.setText(getSwitch(Setting.isAdblock()));
    }

    private void onBackground(View view) {
        ChoiceDialog.showSingle(this, R.string.player_background, background, FengmiPlayerSetting.getBackground(), which -> {
            mBinding.backgroundText.setText(background[which]);
            FengmiPlayerSetting.putBackground(which);
        });
    }

    private void setAudioDecode(View view) {
        FengmiPlayerSetting.putAudioPrefer(!FengmiPlayerSetting.isAudioPrefer());
        PlaybackPerformanceSetting.markCustom();
        mBinding.audioDecodeText.setText(getSwitch(FengmiPlayerSetting.isAudioPrefer()));
        setPerformanceText();
    }

    private void setAudioPassThrough(View view) {
        FengmiPlayerSetting.putAudioPassThrough(!FengmiPlayerSetting.isAudioPassThrough());
        PlaybackPerformanceSetting.markCustom();
        mBinding.audioPassThroughText.setText(getSwitch(FengmiPlayerSetting.isAudioPassThrough()));
        setPerformanceText();
    }

    private void setVideoDecode(View view) {
        FengmiPlayerSetting.putVideoPrefer(!FengmiPlayerSetting.isVideoPrefer());
        PlaybackPerformanceSetting.markCustom();
        mBinding.videoDecodeText.setText(getSwitch(FengmiPlayerSetting.isVideoPrefer()));
        setPerformanceText();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        if (!hidden) initView();
    }
}
