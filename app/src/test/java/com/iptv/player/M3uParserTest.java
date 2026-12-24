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
        assertEquals(2, c.urls.size());
        assertEquals("http://example.com/b.m3u8", c.urls.get(1));
        assertEquals("http://example.com/a.m3u8", c.url);
        assertEquals("http://example.com/b.m3u8", c.urlAt(1));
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

    @Test public void keepsNumericPathsThatAreNotMigu() {
        String m3u = "#EXTM3U\n"
                + "#EXTINF:-1 tvg-id=\"a\" tvg-name=\"普通1\" group-title=\"通用\",普通1\n"
                + "http://example.com/live/12345.m3u8\n"
                + "#EXTINF:-1 tvg-id=\"b\" tvg-name=\"普通2\" group-title=\"通用\",普通2\n"
                + "http://example.com/live/12345\n"
                + "#EXTINF:-1 tvg-id=\"c\" tvg-name=\"普通3\" group-title=\"通用\",普通3\n"
                + "http://example.com/live/123456\n";
        List<Channel> ch = M3uParser.parse(m3u);
        assertEquals(3, ch.size());
        assertEquals("http://example.com/live/12345.m3u8", ch.get(0).url);
        assertEquals("http://example.com/live/12345", ch.get(1).url);
        assertEquals("http://example.com/live/123456", ch.get(2).url);
    }

    @Test public void dropsNumericMiguHostEvenWithoutMiguName() {
        String m3u = "#EXTM3U\n"
                + "#EXTINF:-1 tvg-id=\"x\" tvg-name=\"普通\" group-title=\"通用\",普通\n"
                + "http://cache.miguvideo.com/live/123456\n"
                + "#EXTINF:-1 tvg-id=\"y\" tvg-name=\"普通2\" group-title=\"通用\",普通2\n"
                + "http://cache.miguvideo.com/live/index.m3u8\n";
        List<Channel> ch = M3uParser.parse(m3u);
        assertEquals(1, ch.size());
        assertEquals("y", ch.get(0).id);
    }

    @Test public void handlesQuotedCommasAndSingleQuotedAttributes() {
        String m3u = "#EXTM3U\n"
                + "#EXTINF:-1 tvg-id=\"a,b\" group-title=\"A,B\",NameWithCommaAttr\n"
                + "http://example.com/a.m3u8\n"
                + "#EXTINF:-1 tvg-id='x' group-title='SQ',SingleQuoted\n"
                + "http://example.com/b.m3u8\n"
                + "#EXTINF:-1 tvg-id=abc group-title=G,Unquoted\n"
                + "http://example.com/c.m3u8\n";
        List<Channel> ch = M3uParser.parse(m3u);
        assertEquals(3, ch.size());
        assertEquals("a,b", ch.get(0).id);
        assertEquals("A,B", ch.get(0).group);
        assertEquals("NameWithCommaAttr", ch.get(0).name);
        assertEquals("x", ch.get(1).id);
        assertEquals("SQ", ch.get(1).group);
        assertEquals("SingleQuoted", ch.get(1).name);
        assertEquals("abc", ch.get(2).id);
        assertEquals("G", ch.get(2).group);
        assertEquals("Unquoted", ch.get(2).name);
    }
    @Test public void parsesRadioFlagAndMerges() {
        String m3u = "#EXTM3U\n"
                + "#EXTINF:-1 tvg-id=\"dal\" tvg-name=\"大连交通广播\" radio=\"true\" group-title=\"广播\",大连交通广播\n"
                + "http://example.com/pass/radio-cn-dalian-12\n"
                + "#EXTINF:-1 tvg-id=\"tv\" tvg-name=\"CCTV1\" group-title=\"央视\",CCTV-1\n"
                + "http://example.com/live/cctv1.m3u8\n"
                + "#EXTINF:-1 tvg-id=\"dal\" tvg-name=\"大连交通广播\" radio=\"true\" group-title=\"广播\",大连交通广播\n"
                + "http://example.com/pass/radio-cn-dalian-12-b\n";
        List<Channel> ch = M3uParser.parse(m3u);
        assertEquals(2, ch.size());
        assertEquals(true, ch.get(0).radio);
        assertEquals(2, ch.get(0).sources.size());
        assertEquals(false, ch.get(1).radio);
    }

    @Test public void stripsPrivateUseGlyphsFromName() {
        String m3u = "#EXTM3U\n"
                + "#EXTINF:-1 tvg-id=\"cnr8\" tvg-name=\"CNR-8 \u6c11\u65cf\u4e4b\u58f0 \uc870\uc120\uc5b4\ubc29\uc1a1 \ue2cb\ue328\ue289 \ue2d4\ue29d\" group-title=\"\u5168\u56fd\u5e7f\u64ad\",CNR-8\n"
                + "http://example.com/pass/radio-rb-cn-1234abcd\n"
                + "#EXTINF:-1 tvg-id=\"g\" tvg-name=\"  \u4e2d\u592e  \ue2cb\u7535\u53f0  \" group-title=\"\u5e7f\u64ad\",x\n"
                + "http://example.com/pass/radio-rb-cn-5678abcd\n";
        List<Channel> ch = M3uParser.parse(m3u);
        assertEquals(2, ch.size());
        assertEquals("CNR-8 \u6c11\u65cf\u4e4b\u58f0 \uc870\uc120\uc5b4\ubc29\uc1a1", ch.get(0).name);
        assertEquals("\u4e2d\u592e \u7535\u53f0", ch.get(1).name);
    }
}
