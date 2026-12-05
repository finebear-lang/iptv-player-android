package com.iptv.player;

public class Program {
    public final String channelId;
    public final String title;
    public final String start;
    public final String end;
    public final String desc;

    public Program(String channelId, String title, String start, String end, String desc) {
        this.channelId = channelId;
        this.title = title;
        this.start = start;
        this.end = end;
        this.desc = desc;
    }
}
