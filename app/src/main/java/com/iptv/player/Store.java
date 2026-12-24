package com.iptv.player;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class Store {
    private static final String PREF = "iptv_pref";
    private static final int SUMMARY_LIMIT = 200;
    private static final String GROK_KEY = "grokKey";

    /**
     * 默认订阅地址。本开源版本故意留空：
     * 首次启动请进入「设置」填入你自己的 M3U 订阅地址（以及可选的 EPG 节目单地址）。
     */
    public static final String DEFAULT_M3U = "";
    public static final String DEFAULT_EPG = "";

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static String m3u(Context c) {
        return prefs(c).getString("m3u", DEFAULT_M3U);
    }

    public static String epg(Context c) {
        return prefs(c).getString("epg", DEFAULT_EPG);
    }

    /** 用户是否保存过订阅地址（包括主动清空），用于区分首次启动和“已清空”。 */
    public static boolean hasM3uSetting(Context c) {
        return prefs(c).contains("m3u");
    }

    public static void save(Context c, String m3u, String epg) {
        prefs(c).edit().putString("m3u", m3u).putString("epg", epg).apply();
    }

    /** xAI API Key，用于节目单 AI 摘要。留空则该功能不可用；新值用 Keystore 加密保存。 */
    public static String grokKey(Context c) {
        String key = SecretStore.get(c, GROK_KEY, "");
        if (!key.isEmpty()) {
            if (prefs(c).contains(GROK_KEY)) {
                prefs(c).edit().remove(GROK_KEY).apply();
            }
            return key;
        }
        // 从旧版的明文 SharedPreferences 迁移一次
        String legacy = prefs(c).getString(GROK_KEY, "");
        if (!legacy.isEmpty()) {
            if (SecretStore.put(c, GROK_KEY, legacy)) {
                prefs(c).edit().remove(GROK_KEY).apply();
            }
            return legacy;
        }
        return "";
    }

    /** 保存成功返回 true；加密失败时不会退回明文。 */
    public static boolean saveGrokKey(Context c, String key) {
        boolean ok = SecretStore.put(c, GROK_KEY, key);
        if (ok && prefs(c).contains(GROK_KEY)) {
            prefs(c).edit().remove(GROK_KEY).apply();
        }
        return ok;
    }

    /** 摘要缓存，按 频道ID+开始时间 做键，避免同一节目反复调用 API。 */
    public static String summary(Context c, String key) {
        return prefs(c).getString("sum_" + key, "");
    }

    public static void saveSummary(Context c, String key, String text) {
        SharedPreferences p = prefs(c);
        long now = System.currentTimeMillis();
        SharedPreferences.Editor e = p.edit()
                .putString("sum_" + key, text)
                .putLong("sum_ts_" + key, now);
        List<String> others = new ArrayList<>();
        Map<String, ?> all = p.getAll();
        for (String k : all.keySet()) {
            if (k.startsWith("sum_") && !k.startsWith("sum_ts_") && !k.equals("sum_" + key)) {
                others.add(k);
            }
        }
        int total = others.size() + 1;
        if (total > SUMMARY_LIMIT) {
            Collections.sort(others, (a, b) -> Long.compare(
                    p.getLong("sum_ts_" + a.substring(4), 0L),
                    p.getLong("sum_ts_" + b.substring(4), 0L)));
            int remove = total - SUMMARY_LIMIT;
            for (int i = 0; i < remove && i < others.size(); i++) {
                String k = others.get(i);
                e.remove(k);
                e.remove("sum_ts_" + k.substring(4));
            }
        }
        e.apply();
    }

    public static File cache(Context c, String name) {
        return new File(c.getCacheDir(), name);
    }
}
