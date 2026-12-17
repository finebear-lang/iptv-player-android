package com.iptv.player;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class Loader {

    /** 后台刷新结果：拿到新内容、304 未变化、或失败。 */
    public interface RefreshCallback {
        void changed(String content);
        void notModified();
        void failed(String reason);
    }

    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 30000;

    /**
     * 后台刷新订阅/EPG：带 ETag / Last-Modified 条件请求，成功才原子覆盖缓存。
     * 只负责网络，界面先用 readCacheString() 立即显示缓存。
     */
    public static void refresh(final Context c, final String urlStr, final String cacheName,
                               final RefreshCallback cb) {
        final Handler main = new Handler(Looper.getMainLooper());
        final String url = urlStr == null ? "" : urlStr.trim();
        if (url.isEmpty()) {
            main.post(() -> cb.failed("地址为空"));
            return;
        }
        final File cacheFile = Store.cache(c, cacheName);
        final boolean hasCache = cacheFile.exists() && cacheFile.length() > 0;
        final String etag = hasCache ? readMeta(c, cacheName + ".etag") : "";
        final String lastMod = hasCache ? readMeta(c, cacheName + ".lastmod") : "";

        new Thread(() -> {
            String content = null;
            boolean notModified = false;
            String error = null;
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                conn.setReadTimeout(READ_TIMEOUT_MS);
                conn.setRequestMethod("GET");
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("Accept", "*/*");
                if (!etag.isEmpty()) conn.setRequestProperty("If-None-Match", etag);
                if (!lastMod.isEmpty()) conn.setRequestProperty("If-Modified-Since", lastMod);
                int code = conn.getResponseCode();
                if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                    notModified = true;
                } else if (code == HttpURLConnection.HTTP_OK) {
                    byte[] raw;
                    try (InputStream in = conn.getInputStream()) {
                        raw = ContentCodec.readAll(in);
                    }
                    byte[] data = ContentCodec.gunzipIfNeeded(raw);
                    String text = ContentCodec.decodeText(data, conn.getContentType());
                    if (text.isEmpty()) throw new IOException("内容为空");
                    writeAtomic(cacheFile, text.getBytes(StandardCharsets.UTF_8));
                    saveMeta(c, cacheName, conn.getHeaderField("ETag"), conn.getHeaderField("Last-Modified"));
                    content = text;
                } else {
                    error = "HTTP " + code;
                }
            } catch (Exception e) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            } finally {
                if (conn != null) conn.disconnect();
            }
            final String fc = content;
            final boolean fn = notModified;
            final String fe = error;
            main.post(() -> {
                if (fc != null) cb.changed(fc);
                else if (fn) cb.notModified();
                else cb.failed(fe == null ? "网络错误" : fe);
            });
        }, "iptv-refresh-" + cacheName).start();
    }

    public static boolean hasCache(Context c, String name) {
        File f = Store.cache(c, name);
        return f.exists() && f.length() > 0;
    }

    /** 删除缓存和条件请求元数据（修改订阅地址后调用）。 */
    public static void deleteCache(Context c, String name) {
        deleteQuietly(Store.cache(c, name));
        deleteQuietly(Store.cache(c, name + ".etag"));
        deleteQuietly(Store.cache(c, name + ".lastmod"));
    }

    public static String readCacheString(Context c, String name) {
        try {
            File f = Store.cache(c, name);
            if (!f.exists()) return "";
            StringBuilder sb = new StringBuilder();
            try (java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) sb.append(line).append('\n');
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static void saveMeta(Context c, String cacheName, String etag, String lastModified) {
        if (etag != null && !etag.isEmpty()) writeMeta(c, cacheName + ".etag", etag);
        else deleteQuietly(Store.cache(c, cacheName + ".etag"));
        if (lastModified != null && !lastModified.isEmpty()) writeMeta(c, cacheName + ".lastmod", lastModified);
        else deleteQuietly(Store.cache(c, cacheName + ".lastmod"));
    }

    private static String readMeta(Context c, String name) {
        try {
            File f = Store.cache(c, name);
            if (!f.exists()) return "";
            return new String(readBytes(f), StandardCharsets.UTF_8).trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static void writeMeta(Context c, String name, String value) {
        try {
            writeAtomic(Store.cache(c, name), value.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            // 元数据写失败只影响下一次条件请求，不影响内容本身
        }
    }

    private static byte[] readBytes(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            return ContentCodec.readAll(in);
        }
    }

    private static void writeAtomic(File target, byte[] data) throws IOException {
        File dir = target.getParentFile();
        if (dir != null && !dir.exists()) dir.mkdirs();
        File tmp = new File(dir, target.getName() + ".tmp-" + Thread.currentThread().getId());
        try (OutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
            out.flush();
            if (out instanceof FileOutputStream) ((FileOutputStream) out).getFD().sync();
        }
        if (!tmp.renameTo(target)) {
            deleteQuietly(target);
            if (!tmp.renameTo(target)) {
                deleteQuietly(tmp);
                throw new IOException("写入缓存失败");
            }
        }
    }

    private static void deleteQuietly(File f) {
        try {
            if (f != null && f.exists()) f.delete();
        } catch (Exception ignored) {
        }
    }
}
