package com.iptv.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LoaderCacheTest {

    @Test public void cacheNamesAreStableAndDoNotLeakUrl() {
        String url = "http://example.com/secret-token/interface.m3u";
        String a = Loader.channelsCacheName(url);
        String b = Loader.channelsCacheName(url);
        String c = Loader.channelsCacheName("http://example.com/other/interface.m3u");
        assertEquals(a, b);
        assertNotEquals(a, c);
        assertTrue(a.startsWith("channels-"));
        assertTrue(a.endsWith(".m3u"));
        assertFalse(a.contains("secret"));
        assertFalse(a.contains("example.com"));
        assertTrue(Loader.epgCacheName("http://example.com/playback.xml").startsWith("epg-"));
        assertTrue(Loader.epgCacheName("http://example.com/playback.xml").endsWith(".xml"));
    }
}
