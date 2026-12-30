package com.ayf.androidvideodown.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;

public final class HttpUtil {

    private HttpUtil() {
    }

    public static class Resp {
        public int code;
        public String location;
        public String body;
    }

    public static Resp request(String method, String url, Map<String, String> headers, String body,
                               int connectTimeout, int readTimeout) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        try {
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod(method);
            conn.setConnectTimeout(connectTimeout);
            conn.setReadTimeout(readTimeout);
            if (headers != null) {
                for (Map.Entry<String, String> entry : headers.entrySet()) {
                    conn.setRequestProperty(entry.getKey(), entry.getValue());
                }
            }
            if (body != null) {
                conn.setDoOutput(true);
                byte[] payload = body.getBytes("UTF-8");
                conn.setFixedLengthStreamingMode(payload.length);
                OutputStream os = conn.getOutputStream();
                try {
                    os.write(payload);
                    os.flush();
                } finally {
                    os.close();
                }
            }
            Resp resp = new Resp();
            resp.code = conn.getResponseCode();
            resp.location = conn.getHeaderField("Location");
            InputStream is = null;
            if (resp.code >= 400) {
                is = conn.getErrorStream();
            } else {
                try {
                    is = conn.getInputStream();
                } catch (IOException e) {
                    is = conn.getErrorStream();
                }
            }
            if (is != null) {
                resp.body = readAll(is);
            } else {
                resp.body = "";
            }
            return resp;
        } finally {
            conn.disconnect();
        }
    }

    public static String readAll(InputStream is) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        try {
            while ((n = is.read(buffer)) != -1) {
                bos.write(buffer, 0, n);
            }
        } finally {
            is.close();
        }
        return new String(bos.toByteArray(), "UTF-8");
    }
}
