package com.ayf.androidvideodown.service;

import android.util.Log;

import com.ayf.androidvideodown.model.VideoInfo;

import java.io.IOException;
import java.net.URLDecoder;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class WechatChannels {

    private static final String TAG = "WechatChannels";
    private static final String CHANNELS_ORIGIN = "https://channels.weixin.qq.com";
    private static final String CHANNELS_REFERER = "https://channels.weixin.qq.com/";
    private static final String PREVIEW_API = "https://channels.weixin.qq.com/finder-preview/api/feed/get_feed_info";

    private static final String DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private WechatChannels() {
    }

    static class ChannelsRef {
        String shortUri = "";
        String token = "";
        String exportId = "";
        String objectId = "";
        String error = "";

        boolean usable() {
            return shortUri.length() > 0 || exportId.length() > 0 || objectId.length() > 0;
        }
    }

    static class ChannelsFeed {
        boolean ok = false;
        String title = "";
        String author = "";
        String coverUrl = "";
        String videoUrl = "";
        String decodeKey = "";
        int width = 0;
        int height = 0;
        String message = "";
    }

    private static String jsonEscape(String value) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            int code = (int) ch;
            if (ch == '"') {
                out.append("\\\"");
            } else if (ch == '\\') {
                out.append("\\\\");
            } else if (ch == '\n') {
                out.append("\\n");
            } else if (ch == '\r') {
                out.append("\\r");
            } else if (ch == '\t') {
                out.append("\\t");
            } else if (code < 0x20) {
                out.append(' ');
            } else {
                out.append(ch);
            }
        }
        return out.toString();
    }

    private static String replaceUnicodeEscapes(String value) {
        Matcher m = Pattern.compile("\\\\u([0-9a-fA-F]{4})").matcher(value);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String hex = m.group(1);
            m.appendReplacement(sb, Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(hex, 16))));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String decodeJsonText(String value) {
        if (value.length() == 0) {
            return "";
        }
        String result = value;
        result = replaceUnicodeEscapes(result);
        result = result.replace("\\/", "/");
        result = result.replace("\\n", " ");
        result = result.replace("\\t", " ");
        result = result.replace("\\r", " ");
        result = result.replace("\\\"", "\"");
        result = result.replaceAll("(?i)\\\\u002F", "/");
        result = result.replaceAll("(?i)\\\\u0026", "&");
        result = result.replace("&amp;", "&");
        return result.trim();
    }

    private static String queryParam(String url, String key) {
        Matcher matched = Pattern.compile("[?&]" + key + "=([^&#]+)").matcher(url);
        if (matched.find()) {
            String raw = matched.group(1);
            try {
                return URLDecoder.decode(raw, "UTF-8");
            } catch (Exception e) {
                return raw;
            }
        }
        return "";
    }

    static ChannelsRef parseRef(String rawInput) {
        ChannelsRef ref = new ChannelsRef();
        String url = rawInput == null ? "" : rawInput.trim();
        if (url.length() == 0) {
            ref.error = "未发现视频号链接";
            return ref;
        }

        ref.token = queryParam(url, "token");
        if (ref.token.length() == 0) {
            ref.token = queryParam(url, "generalToken");
        }
        String eid = queryParam(url, "eid");
        if (eid.length() == 0) {
            eid = queryParam(url, "exportId");
        }
        String queryId = queryParam(url, "id");

        Matcher shortMatch = Pattern.compile("/sph/([A-Za-z0-9_\\-]+)", Pattern.CASE_INSENSITIVE).matcher(url);
        if (shortMatch.find()) {
            ref.shortUri = shortMatch.group(1);
        }
        if (ref.shortUri.length() == 0 && queryId.length() > 0
                && Pattern.compile("finder-preview/pages/sph", Pattern.CASE_INSENSITIVE).matcher(url).find()) {
            ref.shortUri = queryId;
        }

        Matcher exportMatch = Pattern.compile("export/([A-Za-z0-9_\\-+/=]+)", Pattern.CASE_INSENSITIVE).matcher(url);
        if (exportMatch.find()) {
            ref.exportId = exportMatch.group(1);
        }
        if (ref.exportId.length() == 0) {
            ref.exportId = eid;
        }

        if (ref.shortUri.length() == 0 && ref.exportId.length() == 0) {
            if (url.matches("[0-9]{8,}")) {
                ref.objectId = url;
            } else if (url.matches("[A-Za-z0-9_\\-]{6,64}")) {
                ref.shortUri = url;
            }
        }

        if (!ref.usable()) {
            ref.error = "无法识别视频号标识，请粘贴完整的分享链接";
        }
        return ref;
    }

    private static String jsonStringValue(String json, String key) {
        Pattern pattern = Pattern.compile("\"" + key + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
        Matcher matched = pattern.matcher(json);
        if (matched.find()) {
            return decodeJsonText(matched.group(1));
        }
        return "";
    }

    private static String nestedString(String json, String nodeKey, String field) {
        Pattern pattern = Pattern.compile(
                "\"" + nodeKey + "\"\\s*:\\s*\\{[^{}]*?\"" + field + "\"\\s*:\\s*\"([^\"]*)\"");
        Matcher matched = pattern.matcher(json);
        if (matched.find()) {
            return decodeJsonText(matched.group(1));
        }
        return "";
    }

    private static int nestedNumber(String json, String nodeKey, String field) {
        Pattern pattern = Pattern.compile(
                "\"" + nodeKey + "\"\\s*:\\s*\\{[^{}]*?\"" + field + "\"\\s*:\\s*(\\d+)");
        Matcher matched = pattern.matcher(json);
        if (matched.find()) {
            try {
                return Integer.parseInt(matched.group(1), 10);
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return 0;
    }

    private static String pickVideoUrl(String json) {
        String url = nestedString(json, "h264VideoInfo", "videoUrl");
        if (url.length() == 0) {
            url = nestedString(json, "h265VideoInfo", "videoUrl");
        }
        if (url.length() == 0) {
            url = jsonStringValue(json, "videoUrl");
        }
        return url;
    }

    private static String pickDecodeKey(String json) {
        String key = nestedString(json, "h264VideoInfo", "decodeKey");
        if (key.length() == 0) {
            key = nestedString(json, "h265VideoInfo", "decodeKey");
        }
        if (key.length() == 0) {
            key = jsonStringValue(json, "decodeKey");
        }
        return key;
    }

    private static ChannelsFeed fetchFeedInfo(ChannelsRef ref) {
        ChannelsFeed feed = new ChannelsFeed();

        String body = "{\"baseReq\":{\"generalToken\":\"" + jsonEscape(ref.token) + "\"";
        if (ref.shortUri.length() > 0) {
            body += ",\"shortUri\":\"" + jsonEscape(ref.shortUri) + "\"";
        } else if (ref.exportId.length() > 0) {
            body += ",\"exportId\":\"" + jsonEscape(ref.exportId) + "\"";
        } else {
            body += ",\"objectId\":\"" + jsonEscape(ref.objectId) + "\"";
        }
        body += "}";

        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("Accept", "application/json, text/plain, */*");
        headers.put("Origin", CHANNELS_ORIGIN);
        headers.put("Referer", CHANNELS_REFERER);
        headers.put("User-Agent", DESKTOP_UA);

        HttpUtil.Resp response;
        try {
            response = HttpUtil.request("POST", PREVIEW_API, headers, body, 12000, 20000);
        } catch (IOException e) {
            throw new RuntimeException("网络连接失败，请检查网络后重试");
        }

        String text = response.body == null ? "" : response.body;
        if (text.length() == 0) {
            feed.message = "视频号接口无响应";
            return feed;
        }

        Matcher rootCode = Pattern.compile("^\\s*\\{\\s*\"errCode\"\\s*:\\s*(-?\\d+)").matcher(text);
        if (rootCode.find()) {
            int code = 0;
            try {
                code = Integer.parseInt(rootCode.group(1), 10);
            } catch (NumberFormatException ignored) {
            }
            if (code != 0) {
                String msg = jsonStringValue(text, "errMsg");
                feed.message = msg.length() > 0 ? msg : ("errCode=" + rootCode.group(1));
                return feed;
            }
        }

        Matcher typeMatch = Pattern.compile("\"errMsg\"\\s*:\\s*\\{[^{}]*?\"type\"\\s*:\\s*(-?\\d+)").matcher(text);
        int errType = 0;
        if (typeMatch.find()) {
            try {
                errType = Integer.parseInt(typeMatch.group(1), 10);
            } catch (NumberFormatException ignored) {
            }
        }
        Matcher messageMatch = Pattern.compile("\"message\"\\s*:\\s*\"([^\"]*)\"").matcher(text);
        if (messageMatch.find()) {
            feed.message = decodeJsonText(messageMatch.group(1));
        }

        feed.title = jsonStringValue(text, "description");
        feed.author = jsonStringValue(text, "nickname");
        feed.coverUrl = jsonStringValue(text, "coverUrl");
        feed.videoUrl = pickVideoUrl(text);
        feed.decodeKey = pickDecodeKey(text);
        if (feed.videoUrl.length() > 0) {
            feed.width = nestedNumber(text, "h264VideoInfo", "width");
            feed.height = nestedNumber(text, "h264VideoInfo", "height");
        }

        feed.ok = errType == 0 && (feed.videoUrl.length() > 0 || feed.title.length() > 0);
        if (errType != 0 && feed.message.length() == 0) {
            feed.message = "该内容在预览场景不可用（errMsg.type=" + errType + "）";
        }
        return feed;
    }

    public static VideoInfo resolveChannelsVideo(String rawUrl) {
        ChannelsRef ref = parseRef(rawUrl);
        if (!ref.usable()) {
            throw new RuntimeException(ref.error.length() > 0 ? ref.error : "无法识别视频号链接");
        }

        ChannelsFeed feed = fetchFeedInfo(ref);

        if (feed.videoUrl.length() > 0) {
            VideoInfo info = new VideoInfo();
            info.platform = "微信视频";
            info.referer = CHANNELS_REFERER;
            info.title = feed.title.length() > 0 ? feed.title : "视频号视频";
            info.author = feed.author;
            info.coverUrl = feed.coverUrl;
            info.videoUrl = feed.videoUrl;
            info.decodeKey = feed.decodeKey;
            info.width = feed.width;
            info.height = feed.height;
            return info;
        }

        if (ref.token.length() == 0) {
            String suffix = feed.message.length() > 0 ? "（接口返回：" + feed.message + "）" : "";
            throw new RuntimeException("视频号短链不含授权令牌，服务端不会下发视频" + suffix
                    + "。请在微信中打开该视频，点「…」→「复制链接」，得到形如 "
                    + "channels.weixin.qq.com/finder-preview/pages/feed?token=…&eid=… 的链接后再粘贴解析，"
                    + "或直接粘贴视频直链。");
        }

        String reason = feed.message.length() > 0 ? feed.message : "内容可能已删除或接口已变更";
        throw new RuntimeException("视频号接口未返回视频地址：" + reason);
    }
}
