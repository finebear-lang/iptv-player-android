package com.iptv.player;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class Loader {

    public interface Callback {
        void done(String content);
    }

    public static void fetch(final Context c, final String urlStr, final String cacheName, final Callback cb) {
        new Thread(() -> {
            String result = readCache(c, cacheName);
            try {
                URL url = new URL(urlStr);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(15000);
                conn.setRequestMethod("GET");
                int code = conn.getResponseCode();
                if (code == 200) {
                    InputStream is = conn.getInputStream();
                    StringBuilder sb = new StringBuilder();
                    BufferedReader r = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line).append('\n');
                    r.close();
                    is.close();
                    conn.disconnect();
                    result = sb.toString();
                    writeCache(c, cacheName, result);
                } else {
                    conn.disconnect();
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            final String out = result;
            if (cb != null) new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> cb.done(out));
        }).start();
    }

    public static String readCacheString(Context c, String name) {
        return readCache(c, name);
    }

    private static String readCache(Context c, String name) {
        try {
            File f = Store.cache(c, name);
            if (!f.exists()) return "";
            StringBuilder sb = new StringBuilder();
            BufferedReader r = new BufferedReader(new InputStreamReader(new java.io.FileInputStream(f), StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
            r.close();
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static void writeCache(Context c, String name, String content) {
        try {
            FileOutputStream fos = new FileOutputStream(Store.cache(c, name));
            fos.write(content.getBytes(StandardCharsets.UTF_8));
            fos.close();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
