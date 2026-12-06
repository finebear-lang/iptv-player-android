package com.iptv.player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class M3uParser {

    /**
     * 解析订阅。同一个 tvg-id（没有则用 分组+名称）出现多次时**合并成一个频道**，
     * 多个 URL 按清单顺序收进 Channel.urls，供播放页切换源。
     * 这样列表里不会出现两条同名频道，坏源过滤仍然逐条生效。
     */
    public static List<Channel> parse(String content) {
        List<Channel> list = new ArrayList<>();
        if (content == null) return list;
        Map<String, Channel> built = new LinkedHashMap<>();

        String[] lines = content.split("\\r?\\n");
        String id = "", name = "", group = "", logo = "";
        for (String raw : lines) {
            String line = raw.trim();
            if (line.startsWith("#EXTINF")) {
                id = attr(line, "tvg-id");
                name = attr(line, "tvg-name");
                logo = attr(line, "tvg-logo");
                group = attr(line, "group-title");
                if (name.isEmpty()) {
                    int c = line.indexOf(',');
                    if (c > 0) name = line.substring(c + 1).trim();
                }
            } else if (!line.isEmpty() && !line.startsWith("#")) {
                if (!name.isEmpty() && (line.startsWith("http://") || line.startsWith("https://"))
                        && !isBadUrl(line)) {
                    String g = group.isEmpty() ? "其他" : group;
                    String key = id.isEmpty() ? (g + "|" + name) : id;
                    Channel ch = built.get(key);
                    if (ch == null) {
                        List<String> urls = new ArrayList<>();
                        urls.add(line);
                        ch = new Channel(id, name, g, logo, urls);
                        built.put(key, ch);
                        list.add(ch);
                    } else if (!ch.urls.contains(line)) {
                        ch.urls.add(line);
                    }
                }
                id = name = group = logo = "";
            }
        }
        return list;
    }

    // 过滤坏源：咪咕数字ID（返回非视频流，播不了）。
    // 普通订阅是 /纯数字；?relay=2 全代理订阅会改写成 /proxy/<纯数字>.m3u8，两种都要认。
    private static boolean isBadUrl(String url) {
        if (url == null) return false;
        int q = url.indexOf('?');
        if (q >= 0) url = url.substring(0, q);
        int h = url.indexOf('#');
        if (h >= 0) url = url.substring(0, h);
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        int lastSlash = url.lastIndexOf('/');
        if (lastSlash < 0 || lastSlash == url.length() - 1) return false;
        String tail = url.substring(lastSlash + 1);
        if (tail.isEmpty()) return false;
        int dot = tail.lastIndexOf('.');
        if (dot > 0) {
            String ext = tail.substring(dot + 1).toLowerCase();
            if (ext.equals("m3u8") || ext.equals("ts") || ext.equals("flv")
                    || ext.equals("mp4") || ext.equals("m3u") || ext.equals("php")
                    || ext.equals("xml") || ext.equals("aac") || ext.equals("mp3")) {
                tail = tail.substring(0, dot);
            }
        }
        if (tail.isEmpty()) return false;
        for (int i = 0; i < tail.length(); i++) {
            if (!Character.isDigit(tail.charAt(i))) return false;
        }
        return true;
    }

    private static String attr(String line, String key) {
        String marker = key + "=\"";
        int s = line.indexOf(marker);
        if (s < 0) return "";
        s += marker.length();
        int e = line.indexOf('"', s);
        if (e < 0) return "";
        return line.substring(s, e).trim();
    }
}
