package com.iptv.player;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 赛事直播（WebSports）选线路的纯工具：URL 参数处理与 ?lines=1 JSON 解析，便于 JVM 单测。 */
public final class RelayLines {
    private RelayLines() {}

    public static final int ACTION_RETRY = 0;
    public static final int ACTION_FALLBACK_AUTO = 1;
    public static final int ACTION_NEXT_SOURCE = 2;
    public static final int ACTION_FAIL = 3;

    public static final class Option {
        public final String key;
        public final String host;
        public final int height;
        public final int segments;
        public final double windowSec;
        public final boolean active;

        public Option(String key, String host, int height, int segments, double windowSec, boolean active) {
            this.key = key == null ? "" : key;
            this.host = host == null || host.isEmpty() ? this.key : host;
            this.height = height;
            this.segments = segments;
            this.windowSec = windowSec;
            this.active = active;
        }

        public String qualityLabel() {
            return height > 0 ? height + "p" : "清晰度未知";
        }

        public String windowLabel() {
            if (windowSec <= 0) return "缓冲窗口未知";
            String dur = windowSec >= 10
                    ? Math.round(windowSec) + " 秒"
                    : String.format(Locale.ROOT, "%.1f 秒", windowSec);
            return segments > 0 ? segments + " 片 / " + dur : dur;
        }

        public String displayName() {
            return host == null || host.isEmpty() ? key : host;
        }
    }

    public static final class Result {
        public final boolean success;
        public final String message;
        public final String active;
        public final List<Option> lines;

        public Result(boolean success, String message, String active, List<Option> lines) {
            this.success = success;
            this.message = message == null ? "" : message;
            this.active = active == null ? "" : active;
            this.lines = lines == null ? new ArrayList<>() : lines;
        }

        static Result failure(String message) {
            return new Result(false, message, "", new ArrayList<>());
        }

        /** 服务端当前激活线路在 lines 里的下标；找不到返回 -1。 */
        public int activeIndex() {
            if (lines.isEmpty()) return -1;
            if (!active.isEmpty()) {
                for (int i = 0; i < lines.size(); i++) {
                    if (active.equals(lines.get(i).key)) return i;
                }
            }
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).active) return i;
            }
            return -1;
        }
    }

    /** 拼 ?lines=1：保留原 query 其它参数与 #fragment，已有 lines 参数替换为 1。 */
    public static String linesQueryUrl(String base) {
        if (base == null) return "";
        String frag = "";
        String clean = base;
        int hash = clean.indexOf('#');
        if (hash >= 0) {
            frag = clean.substring(hash);
            clean = clean.substring(0, hash);
        }
        clean = removeQueryParam(clean, "lines");
        return appendRawQueryParam(clean, "lines", "1") + frag;
    }

    /** 追加 line=<urlencode>，去掉旧 line 参数并保留其它参数和 fragment。 */
    public static String appendLineParam(String url, String line) {
        if (url == null) return "";
        if (line == null || line.isEmpty()) return url;
        String frag = "";
        String clean = url;
        int hash = clean.indexOf('#');
        if (hash >= 0) {
            frag = clean.substring(hash);
            clean = clean.substring(0, hash);
        }
        clean = removeQueryParam(clean, "line");
        try {
            return appendRawQueryParam(clean, "line", URLEncoder.encode(line, "UTF-8")) + frag;
        } catch (UnsupportedEncodingException e) {
            return url;
        }
    }

    /** 非广播常规重试路径：出错后的下一步动作（便于单测覆盖失败回退）。 */
    public static int nextErrorAction(boolean singleSourceLines, String forcedLine,
                                      int retryCount, int failedSources, int sourceCount) {
        if (retryCount < 2) return ACTION_RETRY;
        if (singleSourceLines && forcedLine != null && !forcedLine.isEmpty()) return ACTION_FALLBACK_AUTO;
        if (failedSources + 1 < sourceCount) return ACTION_NEXT_SOURCE;
        return ACTION_FAIL;
    }

    /** 解析服务端 lines=1 响应：{success, message, active, lines:[{key,host,height,segments,windowSec,active}]}。 */
    public static Result parse(String json) {
        if (json == null || json.trim().isEmpty()) return Result.failure("服务端没有返回线路");
        try {
            JsonElement el = JsonParser.parseString(json);
            if (el == null || !el.isJsonObject()) return Result.failure("服务端返回格式不正确");
            JsonObject root = el.getAsJsonObject();
            boolean success = optBoolean(root, "success", false);
            String message = optString(root, "message", "");
            if (!success) return Result.failure(message.isEmpty() ? "服务端没有返回线路" : message);
            String active = optString(root, "active", "");
            List<Option> lines = new ArrayList<>();
            JsonArray arr = root.has("lines") && root.get("lines").isJsonArray()
                    ? root.getAsJsonArray("lines") : null;
            if (arr != null) {
                for (JsonElement item : arr) {
                    if (item == null || !item.isJsonObject()) continue;
                    JsonObject o = item.getAsJsonObject();
                    String key = optString(o, "key", "");
                    if (key.isEmpty()) continue;
                    String host = optString(o, "host", "");
                    if (host.isEmpty()) host = key;
                    lines.add(new Option(key, host, optInt(o, "height", 0), optInt(o, "segments", 0),
                            optDouble(o, "windowSec", 0), optBoolean(o, "active", false)));
                }
            }
            return new Result(true, message, active, lines);
        } catch (Exception e) {
            String msg = e.getMessage();
            return Result.failure("线路列表解析失败：" + (msg == null || msg.isEmpty() ? "格式错误" : msg));
        }
    }

    private static String removeQueryParam(String url, String name) {
        int q = url.indexOf('?');
        if (q < 0) return url;
        String path = url.substring(0, q);
        String query = url.substring(q + 1);
        if (query.isEmpty()) return path;
        StringBuilder sb = new StringBuilder();
        for (String part : query.split("&", -1)) {
            if (part.isEmpty()) continue;
            int eq = part.indexOf('=');
            String key = eq < 0 ? part : part.substring(0, eq);
            if (name.equals(key)) continue;
            if (sb.length() > 0) sb.append('&');
            sb.append(part);
        }
        return sb.length() == 0 ? path : path + "?" + sb;
    }

    private static String appendRawQueryParam(String url, String name, String value) {
        String pair = name + "=" + value;
        int q = url.indexOf('?');
        if (q < 0) return url + "?" + pair;
        if (url.endsWith("?") || url.endsWith("&")) return url + pair;
        return url + "&" + pair;
    }

    private static String optString(JsonObject o, String name, String def) {
        try {
            if (!o.has(name) || o.get(name).isJsonNull()) return def;
            return o.get(name).getAsString();
        } catch (Exception e) {
            return def;
        }
    }

    private static boolean optBoolean(JsonObject o, String name, boolean def) {
        try {
            if (!o.has(name) || o.get(name).isJsonNull()) return def;
            return o.get(name).getAsBoolean();
        } catch (Exception e) {
            return def;
        }
    }

    private static int optInt(JsonObject o, String name, int def) {
        try {
            if (!o.has(name) || o.get(name).isJsonNull()) return def;
            return o.get(name).getAsInt();
        } catch (Exception e) {
            return def;
        }
    }

    private static double optDouble(JsonObject o, String name, double def) {
        try {
            if (!o.has(name) || o.get(name).isJsonNull()) return def;
            return o.get(name).getAsDouble();
        } catch (Exception e) {
            return def;
        }
    }
}
