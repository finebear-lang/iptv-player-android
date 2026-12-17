package com.iptv.player;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.List;

public class M3uParserTest {

    @Test public void parsesVlcHeadersAndMergesSources() {
        String m3u = "#EXTM3U\n"
                + "#EXTINF:-1 tvg-id=\"cctv1\" tvg-name=\"CCTV1\" tvg-logo=\"\" group-title=\"央视\",CCTV-1\n"
                + "#EXTVLCOPT:http-user-agent=Mozilla/5.0 UA\n"
                + "#EXTVLCOPT:http-referrer=https://example.com/ref\n"
                + "http://example.com/a.m3u8\n"
                + "#EXTINF:-1 tvg-id=\"cctv1\" tvg-name=\"CCTV1\" group-title=\"央视\",CCTV-1\n"
                + "http://example.com/b.m3u8\n"
                + "#EXTINF:-1,Other\n"
                + "http://example.com/c.m3u8\n";
        List<Channel> ch = M3uParser.parse(m3u);
        assertEquals(2, ch.size());
        Channel c = ch.get(0);
        assertEquals("cctv1", c.id);
        assertEquals(2, c.sources.size());
        assertEquals("http://example.com/a.m3u8", c.sources.get(0).url);
        assertEquals("Mozilla/5.0 UA", c.sources.get(0).userAgent);
        assertEquals("https://example.com/ref", c.sources.get(0).referrer);
        assertEquals("", c.sources.get(1).userAgent);
        assertEquals("", c.sources.get(1).referrer);
        assertEquals("其他", ch.get(1).group);
    }

    @Test public void extGrpOverridesGroup() {
        String m3u = "#EXTINF:-1 tvg-name=\"CCTV2\",CCTV-2\n"
                + "#EXTGRP:央视\n"
                + "http://example.com/a.m3u8\n";
        List<Channel> ch = M3uParser.parse(m3u);
        assertEquals(1, ch.size());
        assertEquals("央视", ch.get(0).group);
    }

    @Test public void dropsNumericMiguUrls() {
        String m3u = "#EXTINF:-1 tvg-id=\"migu1\" tvg-name=\"咪咕\" group-title=\"通用\",咪咕\n"
                + "http://example.com/123456\n"
                + "#EXTINF:-1 tvg-id=\"ok\" tvg-name=\"正常\" group-title=\"通用\",正常\n"
                + "http://example.com/proxy/123456.m3u8\n"
                + "#EXTINF:-1 tvg-id=\"ok2\" tvg-name=\"正常2\" group-title=\"通用\",正常2\n"
                + "http://example.com/stream/index.m3u8\n";
        List<Channel> ch = M3uParser.parse(m3u);
        assertEquals(1, ch.size());
        assertEquals("ok2", ch.get(0).id);
    }
}
