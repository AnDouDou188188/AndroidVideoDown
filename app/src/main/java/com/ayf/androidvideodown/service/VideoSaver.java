package com.ayf.androidvideodown.service;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

public final class VideoSaver {

    private static final String TAG = "VideoSaver";

    private static final String MOBILE_UA =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 16_6 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.6 Mobile/15E148 Safari/604.1";

    public interface ProgressListener {
        void onProgress(int percent);
    }

    private VideoSaver() {
    }

    private static String safeTitle(String title) {
        if (title == null) {
            title = "";
        }
        String cleaned = title.replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]", " ").trim();
        if (cleaned.length() == 0) {
            return "video_" + System.currentTimeMillis();
        }
        if (cleaned.length() > 40) {
            return cleaned.substring(0, 40);
        }
        return cleaned;
    }

    private static Map<String, String> buildDownloadHeaders(String referer) {
        Map<String, String> headers = new HashMap<>();
        headers.put("User-Agent", MOBILE_UA);
        headers.put("Accept", "*/*");
        if (referer != null && referer.length() > 0) {
            headers.put("Referer", referer);
        }
        if (referer != null && referer.contains("channels.weixin.qq.com")) {
            headers.put("Origin", "https://channels.weixin.qq.com");
        }
        return headers;
    }

    private static void downloadToFile(String url, String referer, File target,
                                       ProgressListener listener, byte[] xorKey) throws Exception {
        HttpURLConnection conn = null;
        InputStream in = null;
        FileOutputStream out = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(120000);
            for (Map.Entry<String, String> entry : buildDownloadHeaders(referer).entrySet()) {
                conn.setRequestProperty(entry.getKey(), entry.getValue());
            }
            int code = conn.getResponseCode();
            if (code >= 400) {
                throw new RuntimeException("视频下载失败（HTTP " + code + "）");
            }
            long totalBytes = conn.getContentLengthLong();
            in = new BufferedInputStream(conn.getInputStream());
            out = new FileOutputStream(target);
            byte[] buffer = new byte[16384];
            long receivedBytes = 0;
            int lastPercent = -1;
            int xorPos = 0;
            int n;
            while ((n = in.read(buffer)) != -1) {
                if (n == 0) {
                    continue;
                }
                receivedBytes += n;
                if (xorKey != null && xorKey.length > 0 && xorPos < xorKey.length) {
                    for (int i = 0; i < n && xorPos < xorKey.length; i++) {
                        buffer[i] = (byte) (buffer[i] ^ xorKey[xorPos]);
                        xorPos++;
                    }
                }
                out.write(buffer, 0, n);
                if (totalBytes > 0) {
                    int percent = (int) Math.floor(receivedBytes * 100.0 / totalBytes);
                    if (percent > lastPercent && percent < 100) {
                        lastPercent = percent;
                        if (listener != null) {
                            listener.onProgress(percent);
                        }
                    }
                }
            }
            out.flush();
        } catch (RuntimeException e) {
            throw e;
        } catch (IOException e) {
            throw new RuntimeException("视频下载失败，请检查网络后重试");
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (IOException ignored) {
                }
            }
            if (out != null) {
                try {
                    out.close();
                } catch (IOException ignored) {
                }
            }
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static void copyToStream(File source, OutputStream os) throws IOException {
        FileInputStream fis = new FileInputStream(source);
        try {
            byte[] buffer = new byte[16384];
            int n;
            while ((n = fis.read(buffer)) != -1) {
                os.write(buffer, 0, n);
            }
            os.flush();
        } finally {
            fis.close();
        }
    }

    private static boolean writeToGallery(Context context, File tempFile, String title) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentResolver resolver = context.getContentResolver();
            ContentValues values = new ContentValues();
            values.put(MediaStore.Video.Media.DISPLAY_NAME, safeTitle(title) + ".mp4");
            values.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
            values.put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/视频备份助手");
            values.put(MediaStore.Video.Media.IS_PENDING, 1);
            Uri uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) {
                throw new RuntimeException("视频写入失败，请清理存储空间后重试");
            }
            try {
                OutputStream os = resolver.openOutputStream(uri);
                if (os == null) {
                    throw new IOException("no output stream");
                }
                try {
                    copyToStream(tempFile, os);
                } finally {
                    os.close();
                }
                ContentValues done = new ContentValues();
                done.put(MediaStore.Video.Media.IS_PENDING, 0);
                resolver.update(uri, done, null, null);
                return true;
            } catch (Exception e) {
                try {
                    resolver.delete(uri, null, null);
                } catch (Exception ignored) {
                }
                throw new RuntimeException("视频写入失败，请清理存储空间后重试");
            }
        }

        File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "视频备份助手");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new RuntimeException("视频写入失败，请清理存储空间后重试");
        }
        File dest = new File(dir, safeTitle(title) + ".mp4");
        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(dest);
            copyToStream(tempFile, fos);
            fos.close();
            fos = null;
            MediaScannerConnection.scanFile(context, new String[]{dest.getAbsolutePath()},
                    new String[]{"video/mp4"}, null);
            return true;
        } catch (IOException e) {
            throw new RuntimeException("视频写入失败，请清理存储空间后重试");
        } finally {
            if (fos != null) {
                try {
                    fos.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static boolean downloadAndSave(Context context, String videoUrl, String title, String referer,
                                           byte[] xorKey, ProgressListener listener) {
        if (listener != null) {
            listener.onProgress(1);
        }
        File tempFile = new File(context.getCacheDir(), "tmp_" + System.currentTimeMillis() + ".mp4");
        try {
            downloadToFile(videoUrl, referer, tempFile, listener, xorKey);
            if (!tempFile.exists() || tempFile.length() <= 0) {
                throw new RuntimeException("下载内容为空，请重试");
            }
            if (listener != null) {
                listener.onProgress(99);
            }
            boolean saved = writeToGallery(context, tempFile, title);
            if (saved && listener != null) {
                listener.onProgress(100);
            }
            return saved;
        } catch (RuntimeException e) {
            String msg = e.getMessage();
            if (msg == null || msg.length() == 0) {
                msg = "保存失败，请重试";
            }
            throw new RuntimeException(msg);
        } catch (Exception e) {
            Log.e(TAG, "save failed", e);
            throw new RuntimeException("保存失败，请重试");
        } finally {
            if (tempFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tempFile.delete();
            }
        }
    }

    public static boolean saveVideoToGallery(Context context, String videoUrl, String title, String referer,
                                             ProgressListener listener) {
        return downloadAndSave(context, videoUrl, title, referer, null, listener);
    }

    public static boolean saveXorVideoToGallery(Context context, String videoUrl, String title, String referer,
                                                String xorKeyBase64, ProgressListener listener) {
        byte[] xorKey = null;
        if (xorKeyBase64 != null && xorKeyBase64.length() > 0) {
            try {
                xorKey = Base64.decode(xorKeyBase64, Base64.DEFAULT);
            } catch (Exception e) {
                Log.e(TAG, "invalid xor key base64");
                xorKey = null;
            }
        }
        return downloadAndSave(context, videoUrl, title, referer, xorKey, listener);
    }
}
