package com.iptv.player;

import android.os.Handler;
import android.os.Looper;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 用 Grok API 给节目单生成一句话摘要。
 *
 * 走 xAI 的 Responses API（Chat Completions 已标记 deprecated），模型选非推理型
 * grok-4.20-non-reasoning：EPG 摘要这种短任务用推理模型会白等好几分钟。
 * API Key 由用户在「设置」里自行填写，不随仓库分发。
 */
public class GrokClient {

    /** 同一个节目已经有请求在跑时，第二次调用拿到的错误码。 */
    public static final String ERROR_BUSY = "该节目正在生成中，请稍候";

    private static final String ENDPOINT = "https://api.x.ai/v1/responses";
    /** 唯一允许携带 API Key 的主机；改 endpoint 时必须同时通过这里的校验。 */
    static final String ENDPOINT_HOST = "api.x.ai";
    /** 非推理型：摘要这种短任务不该等思维链。输入 $1.25 / 输出 $2.50 每百万 token。 */
    private static final String MODEL = "grok-4.20-non-reasoning";

    private static final String INSTRUCTIONS =
            "你是电视节目单助手。用户会给你一条节目的标题和原简介。"
            + "请用一句中文概括这个节目讲什么，不超过 40 个字。"
            + "只能依据给出的信息，不要编造嘉宾、剧情或年份。"
            + "如果原简介为空或没有实质信息，就只回一句它可能是什么类型（如新闻、电视剧、体育赛事），"
            + "不要补充你不知道的内容。直接输出这句话，不要加任何前缀。";

    /**
     * 单线程串行执行：连续长按多个节目时，请求排队而不是叠一堆线程，
     * 也避免同一节目被重复计费。
     */
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "grok-summary");
        t.setDaemon(true);
        return t;
    });

    /** 正在请求中的节目，键与缓存键一致：频道ID|开始时间。 */
    private static final Set<String> IN_FLIGHT =
            Collections.synchronizedSet(new HashSet<String>());

    public interface Callback {
        /**
         * 二者只会有一个非空。
         * error 为 {@link #ERROR_BUSY} 时表示同一节目正在生成，不是失败。
         */
        void done(String summary, String error);
    }

    public static void summarize(final Program p, final String apiKey, final Callback cb) {
        final String jobKey = p.channelId + "|" + p.start;
        if (!IN_FLIGHT.add(jobKey)) {
            post(() -> cb.done(null, ERROR_BUSY));
            return;
        }

        POOL.execute(() -> {
            String summary = null;
            String error = null;
            HttpURLConnection conn = null;
            try {
                if (!isAllowedEndpoint(ENDPOINT)) {
                    throw new IllegalStateException("接口地址不安全");
                }
                String desc = p.desc == null ? "" : p.desc.trim();
                if (desc.length() > 1200) desc = desc.substring(0, 1200);

                JsonObject body = new JsonObject();
                body.addProperty("model", MODEL);
                body.addProperty("instructions", INSTRUCTIONS);
                body.addProperty("input",
                        "频道节目：" + p.title + "\n时间：" + EpgParser.fmtTime(p.start)
                                + "-" + EpgParser.fmtTime(p.end) + "\n原简介：" + desc);
                body.addProperty("max_output_tokens", 200);
                body.addProperty("store", false);

                byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);

                conn = (HttpURLConnection) new URL(ENDPOINT).openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(60000);
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conn.setRequestProperty("Authorization", "Bearer " + apiKey);
                conn.setRequestProperty("Accept", "application/json");

                try (OutputStream os = conn.getOutputStream()) {
                    os.write(payload);
                }

                int code = conn.getResponseCode();
                InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
                String resp = read(is);

                if (code >= 200 && code < 300) {
                    summary = extractText(resp);
                    if (summary == null || summary.isEmpty()) error = "接口没有返回文本";
                    else summary = summary.trim();
                } else {
                    error = "HTTP " + code + "：" + extractError(resp);
                }
            } catch (Exception e) {
                error = e.getClass().getSimpleName() + "：" + e.getMessage();
            } finally {
                if (conn != null) conn.disconnect();
                IN_FLIGHT.remove(jobKey);
            }

            final String s = summary, e = error;
            post(() -> cb.done(s, e));
        });
    }

    /** 只允许 https://api.x.ai/...；防止以后改错 endpoint 时把密钥明文或发往别的域。 */
    static boolean isAllowedEndpoint(String endpoint) {
        if (endpoint == null) return false;
        try {
            URL u = new URL(endpoint);
            return "https".equalsIgnoreCase(u.getProtocol())
                    && ENDPOINT_HOST.equalsIgnoreCase(u.getHost());
        } catch (Exception e) {
            return false;
        }
    }

    private static void post(Runnable r) {
        new Handler(Looper.getMainLooper()).post(r);
    }

    /** Responses API 顶层有 output_text 便利字段，没有就遍历 output[].content[].text。 */
    private static String extractText(String json) {
        if (json == null || json.isEmpty()) return null;
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonElement direct = root.get("output_text");
            if (direct != null && !direct.isJsonNull()) {
                String t = direct.getAsString();
                if (t != null && !t.trim().isEmpty()) return t;
            }
            JsonElement out = root.get("output");
            if (out != null && out.isJsonArray()) {
                StringBuilder sb = new StringBuilder();
                for (JsonElement item : out.getAsJsonArray()) {
                    if (!item.isJsonObject()) continue;
                    JsonElement content = item.getAsJsonObject().get("content");
                    if (content == null || !content.isJsonArray()) continue;
                    for (JsonElement c : content.getAsJsonArray()) {
                        if (!c.isJsonObject()) continue;
                        JsonObject co = c.getAsJsonObject();
                        JsonElement t = co.get("text");
                        if (t != null && !t.isJsonNull()) sb.append(t.getAsString());
                    }
                }
                return sb.length() == 0 ? null : sb.toString();
            }
        } catch (Exception ignore) {
            // 解析失败就返回 null，由上层给出空文本提示
        }
        return null;
    }

    private static String extractError(String json) {
        if (json == null || json.isEmpty()) return "无响应内容";
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonElement err = root.get("error");
            if (err != null && err.isJsonObject()) {
                JsonElement msg = err.getAsJsonObject().get("message");
                if (msg != null && !msg.isJsonNull()) return msg.getAsString();
            }
            if (err != null && err.isJsonPrimitive()) return err.getAsString();
        } catch (Exception ignore) {
        }
        return json.length() > 200 ? json.substring(0, 200) + "…" : json;
    }

    private static String read(InputStream is) {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
        } catch (Exception ignore) {
        }
        return sb.toString();
    }
}
