package com.iptv.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class EpgGuideTest {

    private static EpgGuide guide() {
        List<Program> ps = new ArrayList<>();
        ps.add(new Program("cctv1", "A", "20261212120000", "20261212130000", ""));
        ps.add(new Program("cctv1", "B", "20261212130000", "20261212140000", ""));
        ps.add(new Program("ln", "L", "20261212123000", "20261212133000", ""));
        Map<String, List<String>> names = new HashMap<>();
        names.put("cctv1", Arrays.asList("CCTV-1", "CCTV1高清"));
        names.put("ln", Arrays.asList("辽宁卫视"));
        return new EpgGuide(ps, names);
    }

    private static Channel ch(String id, String name) {
        return new Channel(id, name, "g", "", "http://example.com/a.m3u8");
    }

    @Test public void matchesByTvgId() {
        EpgGuide g = guide();
        Channel c = ch("cctv1", "CCTV-1");
        assertEquals("A", g.current(c, "202612121210").title);
        assertEquals("B", g.next(c, "202612121210").title);
        assertEquals("B", g.current(c, "202612121300").title);
        assertNull(g.next(c, "202612121300"));
    }

    @Test public void matchesByDisplayNameWhenIdMissing() {
        EpgGuide g = guide();
        Channel c = ch("", "CCTV1高清");
        assertEquals("A", g.current(c, "202612121210").title);
        assertEquals(2, g.programsFor(c, "20261212").size());
        Channel c2 = ch("x", "CCTV-1");
        assertEquals("A", g.current(c2, "202612121210").title);
        Channel c3 = ch("", "辽宁卫视");
        assertEquals("L", g.current(c3, "202612121300").title);
    }

    @Test public void exactIdWinsOverName() {
        EpgGuide g = guide();
        Channel c = ch("cctv1", "辽宁卫视");
        assertEquals("A", g.current(c, "202612121210").title);
        assertEquals(1, g.idsFor(c).size());
        assertTrue(g.idsFor(c).contains("cctv1"));
    }

    @Test public void dayFilterAndUnknownChannel() {
        EpgGuide g = guide();
        Channel c = ch("cctv1", "CCTV-1");
        assertEquals(2, g.programsFor(c, "20261212").size());
        assertEquals(0, g.programsFor(c, "20261213").size());
        assertEquals(0, g.programsFor(ch("none", "没有这个台"), "20261212").size());
        assertNull(g.current(ch("none", "没有这个台"), "202612121210"));
        assertNull(g.next(ch("none", "没有这个台"), "202612121210"));
    }

    @Test public void emptyGuideIsSafe() {
        EpgGuide g = EpgGuide.EMPTY;
        Channel c = ch("cctv1", "CCTV-1");
        assertEquals(0, g.programsFor(c, "20261212").size());
        assertNull(g.current(c, "202612121210"));
        assertNull(g.next(c, "202612121210"));
    }
}
