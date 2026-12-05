package com.iptv.player;

public class Channel {
    public final String id;
    public final String name;
    public final String group;
    public final String logo;
    public final String url;

    public Channel(String id, String name, String group, String logo, String url) {
        this.id = id;
        this.name = name;
        this.group = group;
        this.logo = logo;
        this.url = url;
    }
}
