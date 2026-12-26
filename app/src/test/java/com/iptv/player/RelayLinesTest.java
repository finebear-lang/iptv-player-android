package com.iptv.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RelayLinesTest {

    @Test public void linesQueryUrlKeepsQueryAndFragment() {
        assertEquals(
                "https://example.com/PASS/relay/websports-123.m3u8?token=abc&x=1&lines=1#frag",
                RelayLines.linesQueryUrl("https://example.com/PASS/relay/websports-123.m3u8?token=abc&x=1#frag"));
    }

    @Test public void linesQueryUrlReplacesExistingLinesAndHandlesEmptyQuery() {
        assertEquals("https://example.com/p.m3u8?a=1&b=2&lines=1",
                RelayLines.linesQueryUrl("https://example.com/p.m3u8?a=1&lines=0&b=2"));
        assertEquals("https://example.com/p.m3u8?lines=1",
                RelayLines.linesQueryUrl("https://example.com/p.m3u8?lines=0"));
        assertEquals("https://example.com/p.m3u8?lines=1#frag",
                RelayLines.linesQueryUrl("https://example.com/p.m3u8?#frag"));
        assertEquals("https://example.com/p.m3u8?lines=1",
                RelayLines.linesQueryUrl("https://example.com/p.m3u8"));
    }

    @Test public void appendLineParamReplacesOldLineWithoutDoubleAmpersand() {
        assertEquals(
                "https://example.com/p.m3u8?a=1&b=2&line=cdn1.example.com#frag",
                RelayLines.appendLineParam(
                        "https://example.com/p.m3u8?a=1&line=old&b=2#frag", "cdn1.example.com"));
        assertEquals("https://example.com/p.m3u8?line=cdn1.example.com",
                RelayLines.appendLineParam("https://example.com/p.m3u8?line=old", "cdn1.example.com"));
        assertEquals("https://example.com/p.m3u8?line=cdn1.example.com",
                RelayLines.appendLineParam("https://example.com/p.m3u8?", "cdn1.example.com"));
        assertEquals("https://example.com/p.m3u8?a=1&line=cdn1.example.com",
                RelayLines.appendLineParam("https://example.com/p.m3u8?a=1", "cdn1.example.com"));
    }

    @Test public void appendLineParamEncodesValueAndEmptyKeepsUrl() {
        assertEquals("https://example.com/p.m3u8?line=cdn+1%7Ca",
                RelayLines.appendLineParam("https://example.com/p.m3u8", "cdn 1|a"));
        assertEquals("https://example.com/p.m3u8?a=1",
                RelayLines.appendLineParam("https://example.com/p.m3u8?a=1", ""));
    }

    @Test public void parseExtractsActiveAndLineOptions() {
        String json = "{\"success\":true,\"active\":\"b.example.com\",\"lines\":["
                + "{\"key\":\"a.example.com\",\"host\":\"a.example.com\",\"height\":720,\"segments\":4,\"windowSec\":12.5,\"active\":false},"
                + "{\"key\":\"b.example.com\",\"host\":\"b.example.com\",\"height\":1080,\"segments\":6,\"windowSec\":30,\"active\":true}]}";
        RelayLines.Result r = RelayLines.parse(json);
        assertTrue(r.success);
        assertEquals("b.example.com", r.active);
        assertEquals(2, r.lines.size());
        assertEquals(1, r.activeIndex());
        assertEquals("1080p", r.lines.get(1).qualityLabel());
        assertEquals("6 片 / 30 秒", r.lines.get(1).windowLabel());
        assertEquals("a.example.com", r.lines.get(0).displayName());
    }

    @Test public void parseFallsBackToLineFlagWhenActiveMissing() {
        String json = "{\"success\":true,\"lines\":["
                + "{\"key\":\"a\",\"height\":0,\"segments\":0,\"windowSec\":0},"
                + "{\"key\":\"b\",\"height\":1080,\"active\":true}]}";
        RelayLines.Result r = RelayLines.parse(json);
        assertTrue(r.success);
        assertEquals("", r.active);
        assertEquals(1, r.activeIndex());
        assertEquals("a", r.lines.get(0).displayName());
        assertEquals("清晰度未知", r.lines.get(0).qualityLabel());
    }

    @Test public void parseReportsServerErrorAndMalformedJson() {
        RelayLines.Result err = RelayLines.parse("{\"success\":false,\"message\":\"这场目前没有查到在播线路\"}");
        assertFalse(err.success);
        assertEquals("这场目前没有查到在播线路", err.message);
        assertTrue(err.lines.isEmpty());

        RelayLines.Result bad = RelayLines.parse("{not json");
        assertFalse(bad.success);
        assertTrue(bad.message.startsWith("线路列表解析失败"));

        RelayLines.Result empty = RelayLines.parse("  ");
        assertFalse(empty.success);
    }

    @Test public void nextErrorActionCoversRetryFallbackAndSourceSwitch() {
        assertEquals(RelayLines.ACTION_RETRY,
                RelayLines.nextErrorAction(true, "cdn1", 0, 0, 1));
        assertEquals(RelayLines.ACTION_RETRY,
                RelayLines.nextErrorAction(true, "cdn1", 1, 0, 1));
        assertEquals(RelayLines.ACTION_FALLBACK_AUTO,
                RelayLines.nextErrorAction(true, "cdn1", 2, 0, 1));
        // 回退自动后 forcedLine 为空：再失败两次才判定失败
        assertEquals(RelayLines.ACTION_RETRY,
                RelayLines.nextErrorAction(true, "", 0, 0, 1));
        assertEquals(RelayLines.ACTION_FAIL,
                RelayLines.nextErrorAction(true, "", 2, 0, 1));
        // 多源频道：两次失败后换下一个源
        assertEquals(RelayLines.ACTION_NEXT_SOURCE,
                RelayLines.nextErrorAction(false, "", 2, 0, 2));
        assertEquals(RelayLines.ACTION_FAIL,
                RelayLines.nextErrorAction(false, "", 2, 1, 2));
    }
}
