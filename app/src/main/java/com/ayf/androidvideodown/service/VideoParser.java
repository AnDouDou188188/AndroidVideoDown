package com.ayf.androidvideodown.service;

import android.util.Base64;
import android.util.Log;

import com.ayf.androidvideodown.model.VideoInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class VideoParser {

    private static final String TAG = "VideoParser";

    private static final String MOBILE_UA =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 16_6 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.6 Mobile/15E148 Safari/604.1";

    private VideoParser() {
    }

    private static Map<String, String> buildHeaders(String referer) {
        Map<String, String> headers = new HashMap<>();
        headers.put("User-Agent", MOBILE_UA);
        headers.put("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/webp,*/*;q=0.8");
        headers.put("Accept-Language", "zh-CN,zh;q=0.9");
        headers.put("Referer", referer);
        headers.put("Connection", "keep-alive");
        return headers;
    }

    private static String resolveUrl(String baseUrl, String location) {
        if (location.startsWith("http://") || location.startsWith("https://")) {
            return location;
        }
        if (location.startsWith("//")) {
            return "https:" + location;
        }
        Matcher originMatch = Pattern.compile("^(https?://[^/]+)").matcher(baseUrl);
        if (originMatch.find()) {
            if (location.startsWith("/")) {
                return originMatch.group(1) + location;
            }
            return originMatch.group(1) + "/" + location;
        }
        return location;
    }

    private static String fetchText(String url, String referer) {
        String currentUrl = url;
        for (int i = 0; i < 6; i++) {
            HttpUtil.Resp resp;
            try {
                resp = HttpUtil.request("GET", currentUrl, buildHeaders(referer), null, 12000, 20000);
            } catch (IOException e) {
                throw new RuntimeException("网络连接失败，请检查网络后重试");
            }
            int code = resp.code;
            if (code >= 300 && code < 400) {
                String location = resp.location == null ? "" : resp.location;
                if (location.length() > 0) {
                    currentUrl = resolveUrl(currentUrl, location);
                    continue;
                }
            }
            return resp.body == null ? "" : resp.body;
        }
        return "";
    }

    private static String tryFetch(String url, String referer) {
        try {
            return fetchText(url, referer);
        } catch (Exception e) {
            return "";
        }
    }

    public static String extractUrl(String text) {
        if (text == null) {
            return "";
        }
        Matcher matched = Pattern.compile("https?://[^\\s\"'<>，。！？、）)】\\]]+").matcher(text);
        if (matched.find()) {
            String url = matched.group(0);
            url = url.replaceAll("[.,;:]+$", "");
            return url;
        }
        return "";
    }

    public static String detectPlatform(String url) {
        String lower = url == null ? "" : url.toLowerCase();
        if (lower.contains("douyin.com") || lower.contains("iesdouyin.com")) {
            return "抖音";
        }
        if (lower.contains("kuaishou.com") || lower.contains("kwai.com") || lower.contains("gifshow.com")) {
            return "快手";
        }
        if (lower.contains("weixin.qq.com") || lower.contains("channels.weixin")
                || lower.contains("finder.video.qq.com") || lower.contains("weixin.com")
                || lower.contains("wxapp.tc.qq.com")) {
            return "微信视频";
        }
        if (lower.contains("toutiao.com") || lower.contains("toutiaovod.com")) {
            return "今日头条";
        }
        return "通用";
    }

    private static boolean isDirectMedia(String url) {
        String lower = url.toLowerCase();
        if (lower.contains("finder.video.qq.com") || lower.contains("stodownload")
                || lower.contains("wxapp.tc.qq.com") || lower.contains("toutiaovod.com")) {
            return true;
        }
        return Pattern.compile("\\.(mp4|mov|m4v|webm|m3u8)(\\?|#|$)", Pattern.CASE_INSENSITIVE).matcher(lower).find();
    }

    private static boolean isLikelyVideo(String url) {
        if (url == null || url.length() == 0 || !url.startsWith("http")) {
            return false;
        }
        String lower = url.toLowerCase();
        if (lower.contains("picformat=") || lower.contains("wxampicformat=")) {
            return false;
        }
        if (lower.contains(".mp4") || lower.contains(".m3u8") || lower.contains(".mov") || lower.contains(".webm")) {
            return true;
        }
        if (lower.contains(".jpg") || lower.contains(".jpeg") || lower.contains(".png")
                || lower.contains(".webp") || lower.contains(".gif")) {
            return false;
        }
        return true;
    }

    private static String unescapeUrl(String value) {
        String result = value;
        result = result.replaceAll("(?i)\\\\u002F", "/");
        result = result.replaceAll("(?i)\\\\u0026", "&");
        result = result.replace("\\/", "/");
        result = result.replace("&amp;", "&");
        result = result.replace("&quot;", "\"");
        result = result.replace("&#39;", "'");
        return result.trim();
    }

    private static String decodeUnicodeEscapes(String value) {
        Matcher m = Pattern.compile("\\\\u([0-9a-fA-F]{4})").matcher(value);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1), 16))));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String decodeText(String value) {
        if (value == null || value.length() == 0) {
            return "";
        }
        String result = value;
        result = decodeUnicodeEscapes(result);
        result = result.replace("\\n", " ");
        result = result.replace("\\t", " ");
        result = result.replace("\\r", " ");
        result = result.replace("\\\"", "\"");
        result = result.replaceAll("<[^>]+>", "");
        result = result.replace("&amp;", "&");
        result = result.replace("&quot;", "\"");
        result = result.replace("&#39;", "'");
        result = result.replace("&lt;", "<");
        result = result.replace("&gt;", ">");
        return result.trim();
    }

    private static String metaContent(String html, String property) {
        if (html == null || html.length() == 0) {
            return "";
        }
        Pattern tagPattern = Pattern.compile(
                "<meta[^>]*(?:property|name)\\s*=\\s*[\"']" + Pattern.quote(property) + "[\"'][^>]*>",
                Pattern.CASE_INSENSITIVE);
        Matcher tag = tagPattern.matcher(html);
        if (!tag.find()) {
            return "";
        }
        Matcher contentMatch = Pattern.compile("content\\s*=\\s*[\"']([^\"']*)[\"']", Pattern.CASE_INSENSITIVE)
                .matcher(tag.group(0));
        if (contentMatch.find()) {
            return contentMatch.group(1);
        }
        return "";
    }

    private static String extractJsonString(String json, String key) {
        if (json == null || json.length() == 0) {
            return "";
        }
        Pattern pattern = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
        Matcher matched = pattern.matcher(json);
        if (matched.find()) {
            return matched.group(1);
        }
        return "";
    }

    private static String extractUrlListUrl(String json, String key) {
        if (json == null || json.length() == 0) {
            return "";
        }
        Pattern pattern = Pattern.compile(
                "\"" + Pattern.quote(key) + "\"\\s*:\\s*\\{[^}]*?\"url_list\"\\s*:\\s*\\[\\s*\"([^\"]+)\"");
        Matcher matched = pattern.matcher(json);
        if (matched.find()) {
            return unescapeUrl(matched.group(1));
        }
        return "";
    }

    private static String decodeRenderData(String page) {
        Matcher matched = Pattern.compile("<script[^>]*id=[\"']RENDER_DATA[\"'][^>]*>([\\s\\S]*?)</script>",
                Pattern.CASE_INSENSITIVE).matcher(page);
        if (!matched.find()) {
            return "";
        }
        try {
            String raw = matched.group(1).trim();
            return URLDecoder.decode(raw, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private static String extractDouyinId(String text) {
        String[] patterns = new String[]{
                "douyin\\.com/video/(\\d+)",
                "modal_id=(\\d+)",
                "item_ids=(\\d+)",
                "aweme_id=(\\d+)",
                "\"aweme_id\"\\s*:\\s*\"?(\\d+)\"?",
                "\"awemeId\"\\s*:\\s*\"?(\\d+)\"?"
        };
        for (String p : patterns) {
            Matcher matched = Pattern.compile(p).matcher(text);
            if (matched.find() && matched.group(1).length() >= 8) {
                return matched.group(1);
            }
        }
        return "";
    }

    private static String normalizeDouyinUrl(String value) {
        if (value == null || value.length() == 0) {
            return "";
        }
        String result = unescapeUrl(value);
        result = result.replace("/playwm/", "/play/");
        result = result.replace("playwm", "play");
        return result;
    }

    private static void fillDimensions(String json, VideoInfo info) {
        Matcher matched = Pattern.compile("\"width\"\\s*:\\s*(\\d+)\\s*,\\s*\"height\"\\s*:\\s*(\\d+)").matcher(json);
        if (matched.find()) {
            try {
                info.width = Integer.parseInt(matched.group(1), 10);
                info.height = Integer.parseInt(matched.group(2), 10);
            } catch (NumberFormatException ignored) {
            }
        }
        Matcher durationMatch = Pattern.compile("\"duration\"\\s*:\\s*(\\d+)").matcher(json);
        if (durationMatch.find()) {
            try {
                info.durationMs = Long.parseLong(durationMatch.group(1), 10);
            } catch (NumberFormatException ignored) {
            }
        }
    }

    private static VideoInfo parseDouyinJson(String json) {
        VideoInfo info = new VideoInfo();
        info.platform = "抖音";
        info.referer = "https://www.douyin.com/";
        if (json == null || json.length() == 0) {
            return info;
        }
        info.videoUrl = normalizeDouyinUrl(extractUrlListUrl(json, "play_addr"));
        if (info.videoUrl.length() == 0) {
            info.videoUrl = normalizeDouyinUrl(extractUrlListUrl(json, "download_addr"));
        }
        if (info.videoUrl.length() == 0) {
            info.videoUrl = normalizeDouyinUrl(extractUrlListUrl(json, "play_addr_h264"));
        }
        info.coverUrl = extractUrlListUrl(json, "cover");
        if (info.coverUrl.length() == 0) {
            info.coverUrl = extractUrlListUrl(json, "origin_cover");
        }
        info.title = decodeText(extractJsonString(json, "desc"));
        info.author = decodeText(extractJsonString(json, "nickname"));
        fillDimensions(json, info);
        return info;
    }

    private static VideoInfo parseDouyinPage(String page) {
        VideoInfo info = new VideoInfo();
        info.platform = "抖音";
        info.referer = "https://www.douyin.com/";
        if (page == null || page.length() == 0) {
            return info;
        }
        String renderData = decodeRenderData(page);
        String source = renderData.length() > 0 ? renderData : page;
        info.videoUrl = normalizeDouyinUrl(extractUrlListUrl(source, "play_addr"));
        if (info.videoUrl.length() == 0) {
            info.videoUrl = normalizeDouyinUrl(extractUrlListUrl(source, "download_addr"));
        }
        info.coverUrl = extractUrlListUrl(source, "cover");
        info.title = decodeText(extractJsonString(source, "desc"));
        if (info.title.length() == 0) {
            info.title = decodeText(metaContent(page, "og:title"));
        }
        info.author = decodeText(extractJsonString(source, "nickname"));
        fillDimensions(source, info);
        return info;
    }

    private static VideoInfo parseDouyin(String url) {
        String page = tryFetch(url, "https://www.douyin.com/");
        String videoId = extractDouyinId(url);
        if (videoId.length() == 0) {
            videoId = extractDouyinId(page);
        }
        if (videoId.length() > 0) {
            String itemBody = tryFetch(
                    "https://www.iesdouyin.com/web/api/v2/aweme/iteminfo/?item_ids=" + videoId,
                    "https://www.iesdouyin.com/");
            VideoInfo itemInfo = parseDouyinJson(itemBody);
            if (itemInfo.videoUrl.length() > 0) {
                return itemInfo;
            }
            String detailBody = tryFetch(
                    "https://www.douyin.com/aweme/v1/web/aweme/detail/?aweme_id=" + videoId + "&aid=6383",
                    "https://www.douyin.com/");
            VideoInfo detailInfo = parseDouyinJson(detailBody);
            if (detailInfo.videoUrl.length() > 0) {
                return detailInfo;
            }
        }
        VideoInfo pageInfo = parseDouyinPage(page);
        if (pageInfo.videoUrl.length() > 0) {
            return pageInfo;
        }
        VideoInfo genericInfo = parseOpenGraph(page, "抖音");
        if (genericInfo.videoUrl.length() > 0) {
            return genericInfo;
        }
        throw new RuntimeException("抖音解析失败，链接可能已失效或需要登录，请重新复制分享链接");
    }

    private static String kuaishouMvUrl(String page) {
        Matcher mainMatch = Pattern.compile("\"mainMvUrls\"\\s*:\\s*\\[\\s*\\{[^}]*?\"url\"\\s*:\\s*\"([^\"]+)\"").matcher(page);
        if (mainMatch.find()) {
            String candidate = unescapeUrl(mainMatch.group(1));
            if (candidate.startsWith("http")) {
                return candidate;
            }
        }
        Matcher backupMatch = Pattern.compile("\"backupUrl\"\\s*:\\s*\\[\\s*\"(https?:[^\"]+\\.mp4[^\"]*)\"").matcher(page);
        if (backupMatch.find()) {
            return unescapeUrl(backupMatch.group(1));
        }
        Matcher mp4Match = Pattern.compile("(https?://[^\"'\\\\\\s<>]+\\.mp4[^\"'\\\\\\s<>]*)").matcher(page);
        if (mp4Match.find()) {
            return unescapeUrl(mp4Match.group(1));
        }
        return "";
    }

    private static VideoInfo parseKuaishouPage(String page) {
        VideoInfo info = new VideoInfo();
        info.platform = "快手";
        info.referer = "https://www.kuaishou.com/";
        if (page == null || page.length() == 0) {
            return info;
        }
        info.videoUrl = kuaishouMvUrl(page);
        if (info.videoUrl.length() == 0) {
            String[] videoKeys = new String[]{"srcNoMark", "playUrl", "photoUrl", "play_url", "video_url"};
            for (String key : videoKeys) {
                String candidate = unescapeUrl(extractJsonString(page, key));
                if (isLikelyVideo(candidate)) {
                    info.videoUrl = candidate;
                    break;
                }
            }
        }
        info.title = decodeText(extractJsonString(page, "caption"));
        if (info.title.length() == 0) {
            info.title = decodeText(metaContent(page, "og:title"));
        }
        info.coverUrl = unescapeUrl(extractJsonString(page, "coverUrl"));
        if (info.coverUrl.length() == 0) {
            info.coverUrl = metaContent(page, "og:image");
        }
        info.author = decodeText(extractJsonString(page, "userName"));
        if (info.author.length() == 0) {
            info.author = decodeText(extractJsonString(page, "name"));
        }
        Matcher wMatch = Pattern.compile("\"width\"\\s*:\\s*(\\d+)\\s*,\\s*\"height\"\\s*:\\s*(\\d+)").matcher(page);
        if (wMatch.find()) {
            try {
                info.width = Integer.parseInt(wMatch.group(1), 10);
                info.height = Integer.parseInt(wMatch.group(2), 10);
            } catch (NumberFormatException ignored) {
            }
        }
        Matcher dMatch = Pattern.compile("\"duration\"\\s*:\\s*(\\d+)").matcher(page);
        if (dMatch.find()) {
            try {
                info.durationMs = Long.parseLong(dMatch.group(1), 10);
            } catch (NumberFormatException ignored) {
            }
        }
        return info;
    }

    private static VideoInfo parseKuaishou(String url) {
        String page = tryFetch(url, "https://www.kuaishou.com/");
        Log.i(TAG, "ks url=" + url.substring(0, Math.min(80, url.length()))
                + " len=" + page.length()
                + " head=" + page.substring(0, Math.min(320, page.length())));
        VideoInfo pageInfo = parseKuaishouPage(page);
        if (pageInfo.videoUrl.length() > 0) {
            return pageInfo;
        }
        VideoInfo genericInfo = parseOpenGraph(page, "快手");
        if (genericInfo.videoUrl.length() > 0) {
            return genericInfo;
        }
        throw new RuntimeException("快手解析失败，请确认视频为公开状态，或重新复制分享链接");
    }

    private static String pickVideoUrl(String text) {
        if (text == null || text.length() == 0) {
            return "";
        }
        String normalized = unescapeUrl(text);

        Matcher finder = Pattern.compile("https?://finder\\.video\\.qq\\.com[^\"'\\s<>]*", Pattern.CASE_INSENSITIVE)
                .matcher(normalized);
        while (finder.find()) {
            String finderUrl = finder.group(0).replaceAll("[\\\\\"',;&)\\]]+$", "");
            if (isLikelyVideo(finderUrl)) {
                return finderUrl;
            }
        }

        Matcher media = Pattern.compile("https?://[^\"'\\s<>]*?\\.(?:mp4|m3u8|mov|m4v|webm)(?:[?#&\"'\\s]|$)",
                Pattern.CASE_INSENSITIVE).matcher(normalized);
        while (media.find()) {
            String mediaUrl = media.group(0).replaceAll("[\\\\\"',;&)\\]]+$", "");
            if (isLikelyVideo(mediaUrl)) {
                return mediaUrl;
            }
        }

        String[] patterns = new String[]{
                "\"url\"\\s*:\\s*\"([^\"]*(?:mp4|m3u8|finder\\.video\\.qq\\.com|stodownload)[^\"]*)\"",
                "\"urlList\"\\s*:\\s*\\[\\s*\"([^\"]+)\"",
                "\"videoUrl\"\\s*:\\s*\"([^\"]+)\"",
                "\"video_url\"\\s*:\\s*\"([^\"]+)\"",
                "\"playUrl\"\\s*:\\s*\"([^\"]+)\"",
                "\"src\"\\s*:\\s*\"([^\"]+\\.(?:mp4|m3u8)[^\"]*)\""
        };
        for (String p : patterns) {
            Matcher matched = Pattern.compile(p, Pattern.CASE_INSENSITIVE).matcher(normalized);
            if (matched.find()) {
                String candidate = unescapeUrl(matched.group(1)).replaceAll("[\\\\\"',;&)\\]]+$", "");
                if (candidate.startsWith("//")) {
                    candidate = "https:" + candidate;
                }
                if (isLikelyVideo(candidate)) {
                    return candidate;
                }
            }
        }
        return "";
    }

    private static String wechatPlayUrl(String page) {
        if (page == null || page.length() == 0) {
            return "";
        }
        String[] patterns = new String[]{
                "<iframe[^>]+(?:data-src|src)=[\"']([^\"']*get_mp_video_play_url[^\"']*)[\"']",
                "(https?:[^\"'\\s<>]*get_mp_video_play_url[^\"'\\s<>]*)",
                "(https?:[^\"'\\s<>]*mp/videoplay\\?[^\"'\\s<>]*)"
        };
        for (String p : patterns) {
            Matcher matched = Pattern.compile(p, Pattern.CASE_INSENSITIVE).matcher(page);
            if (matched.find()) {
                String candidate = unescapeUrl(matched.group(1));
                if (candidate.startsWith("//")) {
                    candidate = "https:" + candidate;
                }
                if (candidate.startsWith("http")) {
                    return candidate;
                }
            }
        }
        return "";
    }

    private static String wechatVid(String text) {
        Matcher matched = Pattern.compile("(?:vid|videoId)[\"'=:\\s]{1,3}(wxv_[0-9A-Za-z_-]+)",
                Pattern.CASE_INSENSITIVE).matcher(text);
        if (matched.find()) {
            return matched.group(1);
        }
        Matcher loose = Pattern.compile("(wxv_[0-9A-Za-z_-]{8,})").matcher(text);
        if (loose.find()) {
            return loose.group(1);
        }
        return "";
    }

    private static void fillWechatMeta(String page, VideoInfo info) {
        if (info.title.length() == 0) {
            info.title = decodeText(metaContent(page, "og:title"));
        }
        if (info.coverUrl.length() == 0) {
            info.coverUrl = unescapeUrl(metaContent(page, "og:image"));
        }
        if (info.author.length() == 0 || info.author.equals("微信公众平台")) {
            String nickname = decodeText(extractJsonString(page, "nickname"));
            if (nickname.length() == 0) {
                nickname = decodeText(extractJsonString(page, "nick_name"));
            }
            if (nickname.length() > 0) {
                info.author = nickname;
            }
        }
    }

    private static boolean isWechatChannelsPage(String url) {
        String lower = url.toLowerCase();
        if (lower.contains("channels.weixin.qq.com")) {
            return true;
        }
        if (lower.contains("finder-preview")) {
            return true;
        }
        if (Pattern.compile("weixin\\.qq\\.com/sph/", Pattern.CASE_INSENSITIVE).matcher(lower).find()) {
            return true;
        }
        if (Pattern.compile("/sph/[0-9a-z_-]+", Pattern.CASE_INSENSITIVE).matcher(lower).find()
                && lower.contains("weixin")) {
            return true;
        }
        return false;
    }

    private static VideoInfo parseWechat(String url) {
        String referer = "https://mp.weixin.qq.com/";
        VideoInfo info = new VideoInfo();
        info.platform = "微信视频";
        info.referer = referer;

        if (isDirectMedia(url)) {
            return makeDirectInfo(url, "微信视频");
        }

        if (isWechatChannelsPage(url)) {
            return WechatChannels.resolveChannelsVideo(url);
        }

        String page = tryFetch(url, referer);
        if (page.length() == 0) {
            throw new RuntimeException("微信页面加载失败，请确认网络后重试");
        }

        fillWechatMeta(page, info);
        info.videoUrl = pickVideoUrl(page);
        if (info.videoUrl.length() > 0) {
            return info;
        }

        String playUrl = wechatPlayUrl(page);
        if (playUrl.length() > 0) {
            String detail = tryFetch(playUrl, referer);
            String candidate = pickVideoUrl(detail);
            if (candidate.length() > 0) {
                info.videoUrl = candidate;
                fillWechatMeta(detail, info);
                return info;
            }
        }

        String vid = wechatVid(url);
        if (vid.length() == 0) {
            vid = wechatVid(page);
        }
        if (vid.length() > 0) {
            String playBody = tryFetch(
                    "https://mp.weixin.qq.com/mp/videoplay?action=get_mp_video_play_url&vid=" + vid,
                    referer);
            String candidate = pickVideoUrl(playBody);
            if (candidate.length() > 0) {
                info.videoUrl = candidate;
                return info;
            }
        }

        VideoInfo genericInfo = parseOpenGraph(page, "微信视频");
        if (genericInfo.videoUrl.length() > 0) {
            genericInfo.referer = referer;
            if (genericInfo.title.length() == 0) {
                genericInfo.title = info.title;
            }
            if (genericInfo.author.length() == 0) {
                genericInfo.author = info.author;
            }
            return genericInfo;
        }

        throw new RuntimeException("未解析到微信视频地址，请复制视频直链后重试");
    }

    private static String decodeBase64UrlText(String value) {
        String b64 = value.replace('-', '+').replace('_', '/');
        while (b64.length() % 4 != 0) {
            b64 += "=";
        }
        try {
            byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
            return new String(bytes, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private static String extractToutiaoGroupId(String text) {
        String[] patterns = new String[]{
                "/(?:video|group|article|w|a)/(\\d{10,})",
                "/i(\\d{10,})",
                "[?&](?:group_id|item_id|gid)=(\\d{8,})",
                "\"groupId\"\\s*:\\s*\"(\\d+)\"",
                "\"itemId\"\\s*:\\s*\"?(\\d+)\"?",
                "\"group_id\"\\s*:\\s*\"?(\\d+)\"?",
                "\"gid\"\\s*:\\s*\"?(\\d+)\"?"
        };
        for (String p : patterns) {
            Matcher matched = Pattern.compile(p, Pattern.CASE_INSENSITIVE).matcher(text);
            if (matched.find()) {
                return matched.group(1);
            }
        }
        return "";
    }

    private static String extractToutiaoTokenFromContent(String content) {
        Matcher matched = Pattern.compile("data-token\\s*=\\s*['\"]([^'\"]+)['\"]", Pattern.CASE_INSENSITIVE)
                .matcher(content);
        if (matched.find()) {
            return matched.group(1);
        }
        return "";
    }

    static class ToutiaoPlayInfoItem {
        String mainUrl = "";
        String backupUrl = "";
        int width = 0;
        int height = 0;
        int bitrate = 0;
    }

    private static ToutiaoPlayInfoItem pickToutiaoPlayUrl(String playJson) {
        if (playJson == null || playJson.length() == 0) {
            return null;
        }
        try {
            JSONObject parsed = new JSONObject(playJson);
            JSONObject result = parsed.optJSONObject("Result");
            if (result == null) {
                return null;
            }
            JSONObject data = result.optJSONObject("Data");
            if (data == null) {
                return null;
            }
            JSONArray list = data.optJSONArray("PlayInfoList");
            if (list == null) {
                return null;
            }
            ToutiaoPlayInfoItem best = null;
            long bestScore = -1;
            for (int i = 0; i < list.length(); i++) {
                JSONObject obj = list.optJSONObject(i);
                if (obj == null) {
                    continue;
                }
                ToutiaoPlayInfoItem item = new ToutiaoPlayInfoItem();
                item.mainUrl = obj.optString("MainPlayUrl", "");
                item.backupUrl = obj.optString("BackupPlayUrl", "");
                if (item.mainUrl.length() == 0 && item.backupUrl.length() == 0) {
                    continue;
                }
                item.width = obj.optInt("Width", 0);
                item.height = obj.optInt("Height", 0);
                item.bitrate = obj.optInt("Bitrate", 0);
                long score = (long) item.width * item.height + item.bitrate;
                if (score > bestScore) {
                    bestScore = score;
                    best = item;
                }
            }
            return best;
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean resolveToutiaoByToken(String token, VideoInfo info) {
        if (token == null || token.length() == 0) {
            return false;
        }
        String decoded = decodeBase64UrlText(token);
        if (decoded.length() == 0) {
            return false;
        }
        String query;
        try {
            JSONObject tokenResponse = new JSONObject(decoded);
            query = tokenResponse.optString("GetPlayInfoToken", "");
        } catch (Exception e) {
            return false;
        }
        if (query.length() == 0) {
            return false;
        }
        String playBody = tryFetch("https://vod.bytedanceapi.com/?" + query, "https://m.toutiao.com/");
        ToutiaoPlayInfoItem playInfo = pickToutiaoPlayUrl(playBody);
        if (playInfo == null) {
            return false;
        }
        info.videoUrl = playInfo.mainUrl.length() > 0 ? playInfo.mainUrl : playInfo.backupUrl;
        if (info.width <= 0 || info.height <= 0) {
            info.width = playInfo.width;
            info.height = playInfo.height;
        }
        return info.videoUrl.length() > 0;
    }

    private static void fillToutiaoMeta(VideoInfo info, JSONObject data, String page) {
        info.title = decodeText(data.optString("title", ""));
        if (info.title.length() == 0) {
            info.title = decodeText(metaContent(page, "og:title"));
        }
        String author = "";
        JSONObject mediaUser = data.optJSONObject("media_user");
        if (mediaUser != null) {
            author = mediaUser.optString("screen_name", "");
        }
        if (author.length() == 0) {
            author = data.optString("source", "");
        }
        info.author = decodeText(author);
        info.coverUrl = unescapeUrl(data.optString("poster_url", ""));
        if (info.coverUrl.length() == 0) {
            info.coverUrl = unescapeUrl(metaContent(page, "og:image"));
        }
        long durationSeconds = data.optLong("video_duration", 0);
        if (durationSeconds > 0) {
            info.durationMs = durationSeconds * 1000;
        }
    }

    private static VideoInfo parseToutiao(String url) {
        VideoInfo info = new VideoInfo();
        info.platform = "今日头条";
        info.referer = "https://m.toutiao.com/";

        String groupId = extractToutiaoGroupId(url);
        String page = "";
        if (groupId.length() == 0) {
            page = tryFetch(url, info.referer);
            groupId = extractToutiaoGroupId(page);
        }

        if (groupId.length() > 0) {
            String infoBody = tryFetch("https://m.toutiao.com/i" + groupId + "/info/v2/", "https://m.toutiao.com/");
            JSONObject data = null;
            try {
                JSONObject parsed = new JSONObject(infoBody);
                data = parsed.optJSONObject("data");
            } catch (Exception ignored) {
                data = null;
            }
            if (data != null) {
                fillToutiaoMeta(info, data, page);
                String token = data.optString("play_auth_token_v2", "");
                if (token.length() == 0) {
                    token = extractToutiaoTokenFromContent(data.optString("content", ""));
                }
                if (token.length() > 0 && resolveToutiaoByToken(token, info)) {
                    return info;
                }
            }
        }

        if (page.length() == 0) {
            page = tryFetch(url, info.referer);
        }
        String pageToken = extractToutiaoTokenFromContent(page);
        if (pageToken.length() > 0) {
            if (info.title.length() == 0) {
                info.title = decodeText(metaContent(page, "og:title"));
            }
            if (info.coverUrl.length() == 0) {
                info.coverUrl = unescapeUrl(metaContent(page, "og:image"));
            }
            if (resolveToutiaoByToken(pageToken, info)) {
                return info;
            }
        }
        VideoInfo genericInfo = parseOpenGraph(page, "今日头条");
        if (genericInfo.videoUrl.length() > 0) {
            genericInfo.referer = info.referer;
            if (genericInfo.title.length() == 0) {
                genericInfo.title = info.title;
            }
            if (genericInfo.author.length() == 0) {
                genericInfo.author = info.author;
            }
            return genericInfo;
        }
        throw new RuntimeException("今日头条解析失败，请确认视频为公开状态，或重新复制分享链接");
    }

    private static VideoInfo parseCustom(String url) {
        String page = tryFetch(url, url);
        VideoInfo genericInfo = parseOpenGraph(page, "通用");
        if (genericInfo.videoUrl.length() > 0) {
            return genericInfo;
        }
        String candidate = pickVideoUrl(page);
        if (candidate.length() > 0) {
            genericInfo.videoUrl = candidate;
            return genericInfo;
        }
        VideoInfo jsonInfo = parseJsonVideo(page, "通用");
        if (jsonInfo.videoUrl.length() > 0) {
            return jsonInfo;
        }
        throw new RuntimeException("未能解析到视频地址，请确认链接可以在浏览器中直接播放");
    }

    private static VideoInfo parseOpenGraph(String page, String platform) {
        VideoInfo info = new VideoInfo();
        info.platform = platform;
        if (page == null || page.length() == 0) {
            return info;
        }
        String[] properties = new String[]{"og:video", "og:video:url", "og:video:secure_url", "twitter:player:stream"};
        for (String property : properties) {
            String candidate = unescapeUrl(metaContent(page, property));
            if (isLikelyVideo(candidate)) {
                info.videoUrl = candidate;
                break;
            }
        }
        if (info.videoUrl.length() == 0) {
            Matcher videoMatch = Pattern.compile("<video[^>]+src=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE)
                    .matcher(page);
            if (videoMatch.find()) {
                String candidate = unescapeUrl(videoMatch.group(1));
                if (isLikelyVideo(candidate)) {
                    info.videoUrl = candidate;
                }
            }
        }
        info.title = decodeText(metaContent(page, "og:title"));
        if (info.title.length() == 0) {
            Matcher titleMatch = Pattern.compile("<title[^>]*>([^<]*)</title>", Pattern.CASE_INSENSITIVE)
                    .matcher(page);
            if (titleMatch.find()) {
                info.title = decodeText(titleMatch.group(1));
            }
        }
        info.coverUrl = metaContent(page, "og:image");
        info.author = decodeText(metaContent(page, "og:site_name"));
        return info;
    }

    private static VideoInfo parseJsonVideo(String page, String platform) {
        VideoInfo info = new VideoInfo();
        info.platform = platform;
        if (page == null || page.length() == 0) {
            return info;
        }
        String[] keys = new String[]{"playUrl", "play_url", "video_url", "videoUrl", "srcNoMark", "masterUrl"};
        for (String key : keys) {
            String candidate = unescapeUrl(extractJsonString(page, key));
            if (isLikelyVideo(candidate)) {
                info.videoUrl = candidate;
                break;
            }
        }
        info.title = decodeText(extractJsonString(page, "title"));
        if (info.title.length() == 0) {
            info.title = decodeText(metaContent(page, "og:title"));
        }
        info.coverUrl = unescapeUrl(extractJsonString(page, "cover"));
        if (info.coverUrl.length() == 0) {
            info.coverUrl = metaContent(page, "og:image");
        }
        return info;
    }

    private static String directReferer(String url) {
        String lower = url.toLowerCase();
        if (lower.contains("qq.com") || lower.contains("weixin")) {
            return "https://channels.weixin.qq.com/";
        }
        if (lower.contains("douyin") || lower.contains("iesdouyin")) {
            return "https://www.douyin.com/";
        }
        if (lower.contains("kuaishou") || lower.contains("kwai.com")) {
            return "https://www.kuaishou.com/";
        }
        if (lower.contains("toutiao")) {
            return "https://m.toutiao.com/";
        }
        return "";
    }

    private static VideoInfo makeDirectInfo(String url, String platform) {
        VideoInfo info = new VideoInfo();
        info.platform = platform;
        info.videoUrl = url;
        info.referer = directReferer(url);
        info.title = "直接视频链接";
        Matcher nameMatch = Pattern.compile("/([^/?#]+)\\.(mp4|mov|m4v|webm|m3u8)", Pattern.CASE_INSENSITIVE)
                .matcher(url);
        if (nameMatch.find()) {
            info.title = decodeText(nameMatch.group(1).replace("%20", " "));
        }
        return info;
    }

    public static VideoInfo parseVideoLink(String rawInput) {
        String url = extractUrl(rawInput);
        if (url.length() == 0) {
            throw new RuntimeException("未发现有效链接，请粘贴完整的分享内容");
        }
        url = unescapeUrl(url);
        String platform = detectPlatform(url);
        if (isDirectMedia(url)) {
            return makeDirectInfo(url, platform);
        }
        if (platform.equals("抖音")) {
            return parseDouyin(url);
        }
        if (platform.equals("快手")) {
            return parseKuaishou(url);
        }
        if (platform.equals("微信视频")) {
            return parseWechat(url);
        }
        if (platform.equals("今日头条")) {
            return parseToutiao(url);
        }
        return parseCustom(url);
    }
}
