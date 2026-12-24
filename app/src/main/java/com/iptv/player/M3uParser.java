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
     * #EXTVLCOPT 里的 User-Agent / Referer。坏源过滤仍然逐条生效。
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
                Map<String, String> attrs = parseAttributes(line);
                radio = "true".equalsIgnoreCase(attrs.get("radio"));
                id = attrs.get("tvg-id");
                name = attrs.get("tvg-name");
                logo = attrs.get("tvg-logo");
                group = attrs.get("group-title");
                if (id == null) id = "";
                if (name == null) name = "";
                if (logo == null) logo = "";
                if (group == null) group = "";
                if (name.isEmpty()) {
                    // 属性里的逗号（如 tvg-id="a,b"）不能当频道名分隔符
                    int c = indexOfUnquotedComma(line);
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
                        && !isBadUrl(line, name, id, group)) {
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
                        if (!ch.hasSource(line)) ch.addSource(src);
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

    /**
     * 过滤坏源：只针对咪咕数字 ID（返回非视频流，播不了）及其全代理路径。
     * 普通订阅里数字 ID 可能是合法点播/直播地址，不能只凭“末段全数字”就整条丢掉。
     * 命中条件：
     *   1) 咪咕域名（migu.cn / miguvideo.com / migutv.com 等）且末段是数字；
     *   2) 路径里带 /proxy/<数字>[.m3u8]（咪咕 ID 经代理转发后的既定形态）；
     *   3) 频道名、tvg-id 或分组明确写着“咪咕/migu”且末段是数字。
     */
    private static boolean isBadUrl(String url, String name, String id, String group) {
        if (url == null) return false;
        if (!hasNumericTail(url)) return false;
        String host = hostOf(url).toLowerCase(Locale.ROOT);
        String path = pathOf(url).toLowerCase(Locale.ROOT);
        if (host.contains("migu")) return true;
        if (path.contains("/proxy/")) return true;
        String meta = ((name == null ? "" : name) + "|" + (id == null ? "" : id)
                + "|" + (group == null ? "" : group)).toLowerCase(Locale.ROOT);
        return meta.contains("咪咕") || meta.contains("migu");
    }

    private static boolean hasNumericTail(String url) {
        String u = url;
        int q = u.indexOf('?');
        if (q >= 0) u = u.substring(0, q);
        int h = u.indexOf('#');
        if (h >= 0) u = u.substring(0, h);
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        int lastSlash = u.lastIndexOf('/');
        if (lastSlash < 0 || lastSlash == u.length() - 1) return false;
        String tail = u.substring(lastSlash + 1);
        if (tail.isEmpty()) return false;
        int dot = tail.lastIndexOf('.');
        if (dot > 0) {
            String ext = tail.substring(dot + 1).toLowerCase(Locale.ROOT);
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

    /** 取 URL 的主机部分（不含 scheme、用户信息和端口）。 */
    private static String hostOf(String url) {
        int scheme = url.indexOf("://");
        int start = scheme >= 0 ? scheme + 3 : 0;
        int end = url.indexOf('/', start);
        int q = url.indexOf('?', start);
        if (q >= 0 && (end < 0 || q < end)) end = q;
        if (end < 0) end = url.length();
        String host = url.substring(start, end);
        int at = host.lastIndexOf('@');
        if (at >= 0) host = host.substring(at + 1);
        if (host.startsWith("[")) return host; // IPv6 字面量不参与咪咕域名判断
        int colon = host.indexOf(':');
        if (colon >= 0) host = host.substring(0, colon);
        return host;
    }

    /** 取 URL 的路径部分（不含 query/fragment）。 */
    private static String pathOf(String url) {
        int scheme = url.indexOf("://");
        int start = scheme >= 0 ? scheme + 3 : 0;
        int p = url.indexOf('/', start);
        if (p < 0) return "";
        int end = url.length();
        int q = url.indexOf('?', p);
        if (q >= 0) end = q;
        int h = url.indexOf('#', p);
        if (h >= 0 && h < end) end = h;
        return url.substring(p, end);
    }

    /** 找到不在引号内的第一个逗号（属性区与频道名的分隔符）。 */
    static int indexOfUnquotedComma(String line) {
        char quote = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quote != 0) {
                if (c == '\\' && i + 1 < line.length()) {
                    i++;
                    continue;
                }
                if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == ',') {
                return i;
            }
        }
        return -1;
    }

    /**
     * 解析 #EXTINF 属性区。支持双引号、单引号与不带引号的值；引号内的逗号/空格不截断。
     * 属性区截至第一个未加引号的逗号（其后是频道显示名）。
     */
    static Map<String, String> parseAttributes(String line) {
        Map<String, String> out = new LinkedHashMap<>();
        int end = indexOfUnquotedComma(line);
        if (end < 0) end = line.length();
        int start = line.indexOf(':');
        int i = start >= 0 ? start + 1 : 0;
        while (i < end) {
            while (i < end) {
                char c = line.charAt(i);
                if (c == ' ' || c == '\t' || c == ',') i++;
                else break;
            }
            if (i >= end) break;
            int keyStart = i;
            while (i < end) {
                char c = line.charAt(i);
                if (c == '=' || c == ' ' || c == '\t' || c == ',') break;
                i++;
            }
            String key = line.substring(keyStart, i).trim().toLowerCase(Locale.ROOT);
            while (i < end && (line.charAt(i) == ' ' || line.charAt(i) == '\t')) i++;
            if (i >= end || line.charAt(i) != '=') {
                // 时长等裸标记，跳过
                if (i == keyStart) i++;
                continue;
            }
            i++; // '='
            while (i < end && (line.charAt(i) == ' ' || line.charAt(i) == '\t')) i++;
            String value;
            if (i < end && (line.charAt(i) == '"' || line.charAt(i) == '\'')) {
                char quote = line.charAt(i++);
                StringBuilder sb = new StringBuilder();
                while (i < end) {
                    char c = line.charAt(i++);
                    if (c == '\\' && i < end) {
                        sb.append(line.charAt(i++));
                        continue;
                    }
                    if (c == quote) break;
                    sb.append(c);
                }
                value = sb.toString();
            } else {
                int vStart = i;
                while (i < end) {
                    char c = line.charAt(i);
                    if (c == ' ' || c == '\t' || c == ',') break;
                    i++;
                }
                value = line.substring(vStart, i);
            }
            if (!key.isEmpty()) out.put(key, value.trim());
        }
        return out;
    }
}
