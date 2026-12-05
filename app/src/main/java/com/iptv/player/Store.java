package com.iptv.player;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;

public class Store {
    private static final String PREF = "iptv_pref";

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

    public static void save(Context c, String m3u, String epg) {
        prefs(c).edit().putString("m3u", m3u).putString("epg", epg).apply();
    }

    public static File cache(Context c, String name) {
        return new File(c.getCacheDir(), name);
    }
}
