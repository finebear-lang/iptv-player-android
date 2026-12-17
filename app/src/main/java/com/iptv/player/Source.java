package com.iptv.player;

import java.io.Serializable;

/** 一个播放源及其可能需要的 HTTP 请求头（来自 #EXTVLCOPT）。 */
public class Source implements Serializable {
    private static final long serialVersionUID = 1L;

    public final String url;
    public final String userAgent;
    public final String referrer;

    public Source(String url) {
        this(url, "", "");
    }

    public Source(String url, String userAgent, String referrer) {
        this.url = url == null ? "" : url;
        this.userAgent = userAgent == null ? "" : userAgent;
        this.referrer = referrer == null ? "" : referrer;
    }
}
