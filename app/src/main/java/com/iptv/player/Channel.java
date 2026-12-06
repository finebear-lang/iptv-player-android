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
    /** 该频道的全部可用源，按清单里的出现顺序；至少 1 个。 */
    public final List<String> urls;

    public Channel(String id, String name, String group, String logo, String url) {
        this(id, name, group, logo, Collections.singletonList(url));
    }

    public Channel(String id, String name, String group, String logo, List<String> urls) {
        this.id = id;
        this.name = name;
        this.group = group;
        this.logo = logo;
        List<String> list = urls == null ? new ArrayList<>() : new ArrayList<>(urls);
        this.urls = list;
        this.url = list.isEmpty() ? "" : list.get(0);
    }

    public int sourceCount() {
        return urls.size();
    }

    public String urlAt(int index) {
        if (index < 0 || index >= urls.size()) return url;
        return urls.get(index);
    }
}
