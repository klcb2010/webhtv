package com.fongmi.android.tv.player.extractor;

import android.net.Uri;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Base64;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.media3.common.MimeTypes;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Sub;
import com.fongmi.android.tv.bean.Url;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.exception.ExtractException;
import com.fongmi.android.tv.setting.OutputSetting;
import com.fongmi.android.tv.utils.ModDebugLog;
import com.fongmi.android.tv.utils.ResUtil;
import com.github.catvod.runtime.NewPipeRuntime;
import com.github.catvod.runtime.NewPipeRuntime.Audio;
import com.github.catvod.runtime.NewPipeRuntime.AudioRole;
import com.github.catvod.runtime.NewPipeRuntime.Media;
import com.github.catvod.runtime.NewPipeRuntime.Progressive;
import com.github.catvod.runtime.NewPipeRuntime.Sabr;
import com.github.catvod.runtime.NewPipeRuntime.Track;
import com.github.catvod.runtime.NewPipeRuntime.Video;
import com.github.catvod.utils.UriUtil;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

public class YouTube implements Source.Extractor {

    private static final String DASH_NAMESPACE = "urn:mpeg:dash:schema:mpd:2011";
    private static final String XSI_NAMESPACE = "http://www.w3.org/2001/XMLSchema-instance";
    private static final String DASH_PROFILE = "urn:mpeg:dash:profile:isoff-on-demand:2011";

    private static final Comparator<Video> VIDEO_QUALITY = Comparator.comparingInt(Video::height)
            .thenComparing(video -> YouTubeFormats.hdrLabel(video) != null)
            .thenComparing(Video::framerate, Comparator.nullsFirst(Integer::compareTo))
            .reversed();

    @Override
    public boolean match(Uri uri) {
        return isYouTube(uri);
    }

    static boolean isYouTube(Uri uri) {
        String host = UriUtil.host(uri);
        return host.equals("youtube.com") || host.endsWith(".youtube.com") || host.equals("youtu.be") || host.endsWith(".youtu.be");
    }

    @Override
    public String fetch(String url) throws Exception {
        Playback playback = resolve(NewPipeRuntime.get().extract(url), false);
        if (playback.sabr() != null) throw new ExtractException(ResUtil.getString(R.string.error_play_url));
        return playback.url();
    }

    @Override
    public String fetch(Result result) throws Exception {
        // fengmi.newpipe: 诊断日志（仅调试日志开启时写入 mod.log）
        String url = result.getUrl().v();
        long started = SystemClock.elapsedRealtime();
        try {
            Media info = NewPipeRuntime.get().extract(url);
            ModDebugLog.i("YT", "extract url=" + shortUrl(url) + " ms=" + (SystemClock.elapsedRealtime() - started)
                    + " id=" + info.id() + " live=" + (info.live() == null ? "-" : info.live().isEmpty() ? "empty" : "url")
                    + " prog=" + (info.progressive() == null ? "-" : info.progressive().height())
                    + " v=" + info.videos().size() + " a=" + info.audios().size() + " sabr=" + info.streams().size() + " sub=" + info.subtitles().size());
            Playback playback = resolve(info, false);
            List<Sub> subtitles = getSubtitles(info);
            Vod vod = convert(info).trans();
            if (playback.qualities() == null) result.setUrl(playback.url());
            result.useYouTubeSource(playback.sabr(), playback.qualities());
            result.setSubs(subtitles);
            result.setList(List.of(vod));
            ModDebugLog.i("YT", "resolve ok sabr=" + (playback.sabr() != null) + " url=" + shortUrl(playback.url()));
            return playback.url();
        } catch (Exception e) {
            ModDebugLog.w("YT", "fetch failed url=" + shortUrl(url) + " ms=" + (SystemClock.elapsedRealtime() - started) + " " + e + " | " + trace(e));
            // fengmi.newpipe: 只有油管站点（key=YouTube / YouTube1）才走隐藏 WebView 兜底，其它站点不起 WebView
            Playback fallback = webViewAllowed(result.getKey()) ? webViewPlayback(url, e) : null;
            if (fallback != null) {
                result.setUrl(fallback.url());
                result.useYouTubeSource(fallback.sabr(), fallback.qualities());
                ModDebugLog.i("YT", "webview fallback ok sabr=" + (fallback.sabr() != null) + " url=" + shortUrl(fallback.url())
                        + " total=" + (SystemClock.elapsedRealtime() - started));
                return fallback.url();
            }
            throw e;
        }
    }

    // fengmi.newpipe: WebView 兜底白名单（只有油管站点才启用，避免对普通站点消耗 WebView 资源）
    private static boolean webViewAllowed(@Nullable String key) {
        return key != null && ("youtube".equalsIgnoreCase(key) || "youtube1".equalsIgnoreCase(key));
    }

    // fengmi.newpipe: 隐藏 WebView 兜底（NewPipe 匿名提取被风控拦截时，等同浏览器取流）
    @Nullable
    private Playback webViewPlayback(String url, Throwable cause) {
        String id = videoId(url);
        if (id == null) return null;
        ModDebugLog.i("YT", "webview start id=" + id + " cause=" + (cause == null ? "-" : cause.getClass().getSimpleName()));
        try {
            YouTubeWebView.Data data = YouTubeWebView.load(id, false);
            if (data == null) return null;
            if (!data.formats.isEmpty()) {
                YouTubeWebView.Track best = data.formats.get(0);
                ModDebugLog.i("YT", "webview progressive itag=" + best.itag + " h=" + best.height);
                return new Playback(best.url, null);
            }
            YouTubeWebView.Track video = data.video;
            YouTubeWebView.Track audio = data.audio;
            if (video == null || audio == null) return null;
            if (video.indexEnd <= video.indexStart || audio.indexEnd <= audio.indexStart) {
                ModDebugLog.w("YT", "webview no range v=" + video.indexStart + "-" + video.indexEnd + " a=" + audio.indexStart + "-" + audio.indexEnd);
                return null;
            }
            Video v = new Video(webViewTrack(video), video.width > 0 ? video.width : null, video.height > 0 ? video.height : null, video.fps > 0 ? video.fps : null, false, null);
            Audio a = new Audio(webViewTrack(audio), null, null, null, (AudioRole) null);
            String mpd = getMpd(data.duration, List.of(v), List.of(a), null);
            ModDebugLog.i("YT", "webview mpd v=" + video.itag + "@" + video.height + " a=" + audio.itag + " dur=" + data.duration);
            return new Playback(mpd, null);
        } catch (Throwable t) {
            ModDebugLog.w("YT", "webview fallback failed url=" + shortUrl(url) + " " + t);
            return null;
        }
    }

    private Track webViewTrack(YouTubeWebView.Track item) {
        String mime = item.mimeType == null ? "" : item.mimeType;
        String codec = item.codec == null ? "" : item.codec;
        int semi = mime.indexOf(';');
        if (semi > 0) {
            if (codec.isEmpty()) {
                String rest = mime.substring(semi + 1);
                int at = rest.indexOf("codecs=\"");
                if (at >= 0) {
                    int start = at + 8;
                    int end = rest.indexOf('"', start);
                    if (end > start) codec = rest.substring(start, end);
                }
            }
            mime = mime.substring(0, semi).trim();
        }
        Integer bitrate = item.bitrate > 0 ? (int) item.bitrate : null;
        return new Track(item.itag, item.url, mime, codec, bitrate, (int) item.initStart, (int) item.initEnd, (int) item.indexStart, (int) item.indexEnd);
    }

    @Nullable
    private static String videoId(String url) {
        if (TextUtils.isEmpty(url)) return null;
        try {
            Uri uri = UriUtil.uri(url);
            String id = null;
            if (isYouTube(uri)) id = uri.getQueryParameter("v");
            if (TextUtils.isEmpty(id)) {
                List<String> segments = uri.getPathSegments();
                if (segments != null && !segments.isEmpty()) id = segments.get(segments.size() - 1);
            }
            if (id == null) return null;
            id = id.trim();
            int at = id.indexOf('@');
            if (at > 0) id = id.substring(0, at);
            return id.matches("[A-Za-z0-9_-]{11}") ? id : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String shortUrl(String url) {
        if (url == null) return "null";
        int comma = url.indexOf(";base64,");
        if (comma >= 0) return url.substring(0, comma + 8) + "...(" + url.length() + ")";
        return url.length() <= 160 ? url : url.substring(0, 160) + "...(" + url.length() + ")";
    }

    private static String trace(Throwable e) {
        try {
            String stack = Log.getStackTraceString(e);
            return stack.length() <= 1500 ? stack : stack.substring(0, 1500);
        } catch (Throwable t) {
            return String.valueOf(t);
        }
    }

    private Playback resolve(Media info, boolean offerQualities) throws Exception {
        if (info.live() != null) {
            ModDebugLog.i("YT", "resolve live");
            if (info.live().isEmpty()) throw new ExtractException(ResUtil.getString(R.string.error_play_url));
            return new Playback(info.live(), null);
        }
        List<Audio> audio = info.audios();
        List<Video> video = info.videos();
        if (!audio.isEmpty() && !video.isEmpty()) return dashPlayback(info, offerQualities);
        Progressive progressive = info.progressive();
        if (progressive != null) return progressivePlayback(info, progressive, offerQualities);
        SabrSource sabr = getSabr(info, getVideoSupport(info), 0);
        if (sabr != null) return new Playback(getSabrMpd(sabr), sabr);
        ModDebugLog.w("YT", "resolve no stream v=" + video.size() + " a=" + audio.size() + " sabr=" + info.streams().size());
        if (audio.isEmpty() && video.isEmpty()) throw new ExtractException(ResUtil.getString(R.string.error_play_url));
        return new Playback(getMpd(info.duration(), video, audio, null), null);
    }

    private Playback progressivePlayback(Media info, Progressive progressive, boolean offerQualities) throws Exception {
        String url = progressive.url();
        int height = progressive.height();
        SabrSource sabr = offerQualities && height > 0 ? getSabr(info, getVideoSupport(info), height) : null;
        return sabr == null ? new Playback(url, null) : withSabrQuality(url, formatResolution(progressive.width(), height), sabr);
    }

    private Playback dashPlayback(Media info, boolean offerQualities) throws Exception {
        String url = getMpd(info.duration(), info.videos(), info.audios(), null);
        YouTubeFormats support = offerQualities ? getVideoSupport(info) : null;
        if (support == null) return new Playback(url, null);
        Video direct = null;
        for (Video video : info.videos()) {
            Integer height = video.height();
            if (height == null || height <= (direct == null ? 0 : direct.height())) continue;
            if (support.supports(video)) direct = video;
        }
        int height = direct == null ? 0 : direct.height();
        SabrSource sabr = getSabr(info, support, height);
        if (sabr == null) return new Playback(url, null);
        String label = direct == null ? "DASH" : formatResolution(direct.width(), height) + " DASH";
        return withSabrQuality(url, label, sabr);
    }

    private String formatResolution(@Nullable Integer width, int height) {
        return width != null && width > 0 ? width + " × " + height : height + "p";
    }

    private Playback withSabrQuality(String url, String label, SabrSource sabr) throws Exception {
        Url qualities = Url.create().add(label, url).add(sabr.video().height() + "p SABR", getSabrMpd(sabr));
        qualities.set(Result.YOUTUBE_SABR_QUALITY);
        return new Playback(qualities.v(), sabr, qualities);
    }

    private String getSabrMpd(SabrSource sabr) throws Exception {
        return getMpd(sabr.durationSeconds(), sabr.videos(), sabr.audios(), sabr);
    }

    private Vod convert(Media info) {
        Vod vod = new Vod();
        vod.setName(info.title());
        vod.setDirector(info.author());
        if (info.description() != null) vod.setContent(info.description());
        if (info.thumbnail() != null) vod.setPic(info.thumbnail());
        return vod;
    }

    @Nullable
    private SabrSource getSabr(Media info, @Nullable YouTubeFormats support, int directHeight) {
        if (support == null) {
            ModDebugLog.i("YT", "sabr skip: no stream support");
            return null;
        }
        SabrSource selected = null;
        for (Sabr sabr : info.streams()) {
            List<Audio> audios = selectAudios(sabr);
            if (audios.isEmpty()) {
                ModDebugLog.i("YT", "sabr audios unusable raw=" + sabr.audios().size() + (sabr.audios().isEmpty() ? "" : " first=" + audioInfo(sabr.audios().get(0))));
                continue;
            }
            List<Video> videos = selectVideos(sabr, support, directHeight);
            if (videos.isEmpty()) {
                ModDebugLog.i("YT", "sabr videos unusable raw=" + sabr.videos().size() + (sabr.videos().isEmpty() ? "" : " first=" + videoInfo(sabr.videos().get(0)) + " supported=" + supportedCount(sabr, support)));
                continue;
            }
            if (selected == null || VIDEO_QUALITY.compare(videos.get(0), selected.video()) < 0) selected = new SabrSource(info.id(), info.duration(), audios, videos, sabr.factory());
        }
        return selected;
    }

    private String audioInfo(Audio audio) {
        Track track = audio.track();
        return track.codec() + "/" + track.mimeType() + "/br=" + track.bitrate() + "/role=" + audio.role() + "/locale=" + audio.locale();
    }

    private String videoInfo(Video video) {
        Track track = video.track();
        return track.codec() + "/" + track.mimeType() + "/br=" + track.bitrate() + "/" + video.width() + "x" + video.height() + "/fps=" + video.framerate() + "/hdr=" + video.hdr() + "/tf=" + video.transfer();
    }

    private int supportedCount(Sabr sabr, YouTubeFormats support) {
        int count = 0;
        for (Video video : sabr.videos()) {
            try {
                if (support.supports(video)) count++;
            } catch (Throwable ignored) {
            }
        }
        return count;
    }

    @Nullable
    private YouTubeFormats getVideoSupport(Media info) {
        if (info.streams().isEmpty()) return null;
        return new YouTubeFormats();
    }

    private List<Audio> selectAudios(Sabr sabr) {
        boolean preferAac = OutputSetting.isPreferAAC();
        Comparator<Audio> quality = Comparator.comparing(Audio::original).thenComparing(format -> preferAac && isAac(format)).thenComparingInt(format -> format.track().bitrate());
        Map<AudioTrack, Audio> tracks = new LinkedHashMap<>();
        List<Audio> candidates = sabr.audios().stream().filter(this::isSabrAudio).sorted(quality.reversed()).toList();
        for (Audio audio : candidates) tracks.putIfAbsent(new AudioTrack(audio.locale(), audio.role(), audio.channelCount()), audio);
        return List.copyOf(tracks.values());
    }

    private List<Video> selectVideos(Sabr sabr, YouTubeFormats support, int directHeight) {
        List<Video> candidates = sabr.videos().stream().filter(this::isSabrVideo).filter(video -> video.height() > directHeight).sorted(VIDEO_QUALITY).toList();
        List<Video> supported = new ArrayList<>();
        for (Video video : candidates) if (support.supports(video)) supported.add(video);
        return supported;
    }

    private boolean isAac(Audio format) {
        return MimeTypes.AUDIO_MP4.equals(format.track().mimeType()) && format.track().codec().startsWith("mp4a.");
    }

    private boolean isSabrAudio(Audio format) {
        if (format.track().codec() == null || format.track().bitrate() == null) return false;
        return isAac(format) || MimeTypes.AUDIO_WEBM.equals(format.track().mimeType()) && "opus".equals(format.track().codec());
    }

    private boolean isSabrVideo(Video format) {
        if (format.track().codec() == null || format.width() == null || format.height() == null || format.track().bitrate() == null) return false;
        String mime = format.track().mimeType();
        if (MimeTypes.VIDEO_MP4.equals(mime)) return format.track().codec().startsWith("avc1.") || format.track().codec().startsWith("av01.");
        return MimeTypes.VIDEO_WEBM.equals(mime) && MimeTypes.VIDEO_VP9.equals(MimeTypes.getMediaMimeType(format.track().codec()));
    }

    private String getMpd(long durationSeconds, List<Video> videoFormats, List<Audio> audioFormats, @Nullable SabrSource sabr) throws Exception {
        String duration = "PT" + Math.max(0, durationSeconds) + "S";
        Document doc = newDocument();
        Element mpd = append(doc, doc, "MPD");
        attr(mpd, "xmlns:xsi", XSI_NAMESPACE);
        attr(mpd, "xmlns", DASH_NAMESPACE);
        attr(mpd, "xsi:schemaLocation", DASH_NAMESPACE + " DASH-MPD.xsd");
        attr(mpd, "type", "static");
        attr(mpd, "mediaPresentationDuration", duration);
        attr(mpd, "minBufferTime", "PT1.500S");
        attr(mpd, "profiles", DASH_PROFILE);
        Element period = append(doc, mpd, "Period");
        attr(period, "duration", duration);
        attr(period, "start", "PT0S");
        Set<Video> preferred = videoFormats.size() > 1 ? new YouTubeFormats().preferred(videoFormats) : Set.of();
        for (int i = 0; i < videoFormats.size(); i++) {
            Video video = videoFormats.get(i);
            String url = sabr == null ? video.track().url() : sabr.videoUrl(i);
            boolean alternate = sabr == null ? !preferred.isEmpty() && !preferred.contains(video) : i != 0;
            addVideo(doc, period, video, url, alternate);
        }
        for (int i = 0; i < audioFormats.size(); i++) {
            Audio audio = audioFormats.get(i);
            addAudio(doc, period, audio, sabr == null ? audio.track().url() : sabr.audioUrl(i));
        }
        return toDataUri(MimeTypes.APPLICATION_MPD, documentToXml(doc));
    }

    private void addVideo(Document doc, Element period, Video format, String url, boolean alternate) {
        Element set = addAdaptationSet(doc, period, "video", format.track().mimeType());
        attr(set, "label", YouTubeFormats.hdrLabel(format));
        if (alternate) addRole(doc, set, "alternate");
        Element representation = addRepresentation(doc, set, format.track().id(), format.track().bitrate(), format.track().codec(), url);
        attr(representation, "height", format.height());
        attr(representation, "width", format.width());
        attr(representation, "frameRate", format.framerate());
        attr(representation, "maxPlayoutRate", "1");
        attr(representation, "startWithSAP", "1");
        addSegmentBase(doc, representation, format.track());
    }

    private void addAudio(Document doc, Element period, Audio format, String url) {
        Locale locale = format.locale();
        Element set = addAdaptationSet(doc, period, "audio", format.track().mimeType());
        if (locale != null) attr(set, "lang", locale.toLanguageTag());
        if (format.role() != null) {
            String role = switch (format.role()) {
                case ORIGINAL -> "main";
                case DUBBED -> "dub";
                case DESCRIPTIVE -> "description";
                case SECONDARY -> "alternate";
            };
            addRole(doc, set, role);
        }
        Element representation = addRepresentation(doc, set, format.track().id(), format.track().bitrate(), format.track().codec(), url);
        attr(representation, "audioSamplingRate", format.sampleRate());
        Integer channels = format.channelCount();
        if (channels != null && channels > 0) {
            Element configuration = append(doc, representation, "AudioChannelConfiguration");
            attr(configuration, "schemeIdUri", "urn:mpeg:dash:23003:3:audio_channel_configuration:2011");
            attr(configuration, "value", channels);
        }
        addSegmentBase(doc, representation, format.track());
    }

    private void addRole(Document doc, Element set, String value) {
        Element role = append(doc, set, "Role");
        attr(role, "schemeIdUri", "urn:mpeg:dash:role:2011");
        attr(role, "value", value);
    }

    private Element addAdaptationSet(Document doc, Element period, String contentType, String mimeType) {
        Element adaptationSet = append(doc, period, "AdaptationSet");
        attr(adaptationSet, "contentType", contentType);
        attr(adaptationSet, "mimeType", mimeType);
        attr(adaptationSet, "subsegmentAlignment", "true");
        Element content = append(doc, adaptationSet, "ContentComponent");
        attr(content, "contentType", contentType);
        return adaptationSet;
    }

    private Element addRepresentation(Document doc, Element adaptationSet, int id, Integer bandwidth, String codecs, String url) {
        Element representation = append(doc, adaptationSet, "Representation");
        attr(representation, "id", id);
        attr(representation, "bandwidth", bandwidth);
        attr(representation, "codecs", codecs);
        attr(representation, "mimeType", adaptationSet.getAttribute("mimeType"));
        append(doc, representation, "BaseURL").setTextContent(url);
        return representation;
    }

    private void addSegmentBase(Document doc, Element representation, Track track) {
        Element segmentBase = append(doc, representation, "SegmentBase");
        attr(segmentBase, "indexRange", range(track.indexStart(), track.indexEnd()));
        Element initialization = append(doc, segmentBase, "Initialization");
        attr(initialization, "range", range(track.initStart(), track.initEnd()));
    }

    private List<Sub> getSubtitles(Media info) {
        List<Sub> subtitles = new ArrayList<>();
        for (var item : info.subtitles()) {
            String url = item.url();
            String mime = item.mimeType();
            if (MimeTypes.APPLICATION_TTML.equals(mime) && !TextUtils.isEmpty(url) && (url.startsWith("http://") || url.startsWith("https://"))) {
                url = getVttSubtitleUrl(UriUtil.uri(url));
                mime = MimeTypes.TEXT_VTT;
            }
            if (MimeTypes.APPLICATION_TTML.equals(item.mimeType()) || MimeTypes.TEXT_VTT.equals(item.mimeType())) subtitles.add(Sub.from(item.label(), url, item.language(), mime));
        }
        return subtitles;
    }

    private String getVttSubtitleUrl(Uri uri) {
        Uri.Builder builder = uri.buildUpon().clearQuery();
        for (String name : uri.getQueryParameterNames()) {
            if ("fmt".equalsIgnoreCase(name)) continue;
            for (String value : uri.getQueryParameters(name)) builder.appendQueryParameter(name, value);
        }
        builder.appendQueryParameter("fmt", "vtt");
        return builder.build().toString();
    }

    private String range(long start, long end) {
        return start + "-" + end;
    }

    private String toDataUri(String mimeType, String content) {
        return "data:" + mimeType + ";base64," + Base64.encodeToString(content.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }

    private Document newDocument() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        return factory.newDocumentBuilder().newDocument();
    }

    private String documentToXml(Document doc) throws Exception {
        TransformerFactory factory = TransformerFactory.newInstance();
        Transformer transformer = factory.newTransformer();
        transformer.setOutputProperty(OutputKeys.VERSION, "1.0");
        transformer.setOutputProperty(OutputKeys.ENCODING, StandardCharsets.UTF_8.name());
        transformer.setOutputProperty(OutputKeys.STANDALONE, "no");
        StringWriter result = new StringWriter();
        transformer.transform(new DOMSource(doc), new StreamResult(result));
        return result.toString();
    }

    private Element append(Document doc, org.w3c.dom.Node parent, String name) {
        Element child = doc.createElement(name);
        parent.appendChild(child);
        return child;
    }

    private void attr(Element element, String name, String value) {
        if (value != null && !value.isEmpty()) element.setAttribute(name, value);
    }

    private void attr(Element element, String name, Integer value) {
        if (value != null && value > 0) attr(element, name, String.valueOf(value));
    }

    private record Playback(String url, @Nullable SabrSource sabr, @Nullable Url qualities) {
        private Playback(String url, @Nullable SabrSource sabr) {
            this(url, sabr, null);
        }
    }

    private record AudioTrack(@Nullable Locale locale, @Nullable AudioRole role, @Nullable Integer channelCount) {}

    public record Parser(String url) implements Callable<List<Episode>> {

        public static boolean match(String url) {
            Uri uri = UriUtil.uri(url);
            String scheme = UriUtil.scheme(uri);
            return ("http".equals(scheme) || "https".equals(scheme)) && isYouTube(uri) && !TextUtils.isEmpty(uri.getQueryParameter("list"));
        }

        public static Parser get(String url) {
            return new Parser(url);
        }

        @Override
        public List<Episode> call() throws Exception {
            if (Thread.currentThread().isInterrupted()) throw new CancellationException();
            List<Episode> episodes = new ArrayList<>();
            for (var item : NewPipeRuntime.get().playlist(url)) episodes.add(Episode.create(item.name(), item.url()));
            if (episodes.isEmpty()) throw new ExtractException(ResUtil.getString(R.string.error_play_url));
            return episodes;
        }
    }
}
