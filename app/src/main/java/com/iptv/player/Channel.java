package com.iptv.player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Channel {
    public final String id;
    public final String name;
    public final String group;
    public final String logo;
    /** 第一个源，保持旧调用方兼容。 */
    public final String url;
    /** 广播条目（#EXTINF 带 radio="true"）：播放时按音频流适配解析方式。 */
    public boolean radio;
    /** 该频道的全部可用源地址（按清单顺序）；至少 1 个。 */
    public final List<String> urls;
    /** 全部源及其请求头（#EXTVLCOPT 的 UA / Referer）。 */
    public final List<Source> sources;

    public Channel(String id, String name, String group, String logo, String url) {
        this(id, name, group, logo, Collections.singletonList(new Source(url)), false);
    }

    public Channel(String id, String name, String group, String logo, List<Source> sources) {
        this(id, name, group, logo, sources, false);
    }

    public Channel(String id, String name, String group, String logo, List<Source> sources, boolean radio) {
        this.id = id;
        this.name = name;
        this.group = group;
        this.logo = logo;
        this.radio = radio;
        List<Source> list = sources == null ? new ArrayList<>() : new ArrayList<>(sources);
        this.sources = list;
        List<String> u = new ArrayList<>();
        for (Source s : list) u.add(s.url);
        this.urls = u;
        this.url = u.isEmpty() ? "" : u.get(0);
    }

    /** 追加一个源，同时保持 urls 快照与 sources 同步。 */
    public void addSource(Source src) {
        if (src == null || src.url.isEmpty()) return;
        sources.add(src);
        urls.add(src.url);
    }

    public int sourceCount() {
        return sources.size();
    }

    public String urlAt(int index) {
        if (index < 0 || index >= sources.size()) return url;
        return sources.get(index).url;
    }

    public boolean hasSource(String url) {
        for (Source s : sources) {
            if (s.url.equals(url)) return true;
        }
        return false;
    }
}
