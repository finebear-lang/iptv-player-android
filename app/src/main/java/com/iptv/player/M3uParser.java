package com.iptv.player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class M3uParser {

    /**
     * 解析订阅。同一个 tvg-id（没有则用 分组+名称）出现多次时**合并成一个频道**，
     * 多个地址按清单顺序收进 Channel.sources，供播放页切换源；每个源可以带
     * #EXTVLCOPT 里的 User-Agent / Referer。
     * 坏源过滤仍然逐条生效。
     */
    public static List<Channel> parse(String content) {
        List<Channel> list = new ArrayList<>();
        if (content == null) return list;
        Map<String, Channel> built = new LinkedHashMap<>();

        String[] lines = content.split("\\r?\\n");
        String id = "", name = "", group = "", logo = "";
        String userAgent = "", referrer = "";
        boolean radio = false;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#EXTINF")) {
                radio = "true".equalsIgnoreCase(attr(line, "radio"));
                id = attr(line, "tvg-id");
                name = attr(line, "tvg-name");
                logo = attr(line, "tvg-logo");
                group = attr(line, "group-title");
                if (name.isEmpty()) {
                    int c = line.indexOf(',');
                    if (c > 0) name = line.substring(c + 1).trim();
                }
                name = cleanName(name);
                userAgent = "";
                referrer = "";
            } else if (line.startsWith("#EXTGRP:")) {
                String g = line.substring("#EXTGRP:".length()).trim();
                if (!g.isEmpty()) group = g;
            } else if (line.startsWith("#EXTVLCOPT:")) {
                String opt = line.substring("#EXTVLCOPT:".length()).trim();
                int eq = opt.indexOf('=');
                if (eq > 0) {
                    String k = opt.substring(0, eq).trim().toLowerCase(Locale.ROOT);
                    String v = opt.substring(eq + 1).trim();
                    if (k.contains("user-agent")) userAgent = v;
                    else if (k.contains("referer") || k.contains("referrer")) referrer = v;
                }
            } else if (!line.startsWith("#")) {
                if (!name.isEmpty() && (line.startsWith("http://") || line.startsWith("https://"))
                        && !isBadUrl(line)) {
                    String g = group.isEmpty() ? "其他" : group;
                    String key = id.isEmpty() ? (g + "|" + name) : id;
                    Channel ch = built.get(key);
                    Source src = new Source(line, userAgent, referrer);
                    if (ch == null) {
                        List<Source> sources = new ArrayList<>();
                        sources.add(src);
                        ch = new Channel(id, name, g, logo, sources, radio);
                        built.put(key, ch);
                        list.add(ch);
                    } else {
                        if (radio) ch.radio = true;
                        if (!ch.hasSource(line)) ch.sources.add(src);
                    }
                }
                id = name = group = logo = "";
                userAgent = "";
                referrer = "";
                radio = false;
            }
        }
        return list;
    }

    /**
     * 清理频道名：去掉 Unicode 私用区字形（如目录源里 CNR-8 民族之声 后面那串 \uE2CB…，字体里没有会显示成方块）、
     * 控制符、零宽字符与替换符，连续空白收成一个空格并去首尾空白。
     */
    private static String cleanName(String s) {
        if (s == null || s.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(s.length());
        boolean lastSpace = false;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            boolean drop = (cp >= 0xE000 && cp <= 0xF8FF)
                    || (cp >= 0xF0000 && cp <= 0x10FFFD)
                    || (cp >= 0xFE00 && cp <= 0xFE0F)
                    || (cp >= 0xE0100 && cp <= 0xE01EF)
                    || cp == 0xFFFD || cp == 0x200B || cp == 0x200C || cp == 0x200D || cp == 0xFEFF
                    || cp < 0x20;
            if (drop) continue;
            boolean space = Character.isWhitespace(cp) || cp == 0xA0 || cp == 0x3000;
            if (space) {
                if (!lastSpace && sb.length() > 0) sb.append(' ');
                lastSpace = true;
            } else {
                sb.appendCodePoint(cp);
                lastSpace = false;
            }
        }
        int end = sb.length();
        while (end > 0 && sb.charAt(end - 1) == ' ') end--;
        return sb.substring(0, end);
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
