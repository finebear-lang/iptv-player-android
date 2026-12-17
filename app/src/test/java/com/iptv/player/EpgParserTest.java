package com.iptv.player;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

public class EpgParserTest {

    private static Program p(String start, String end) {
        return new Program("cctv1", "t", start, end, "");
    }

    private static List<Program> day() {
        List<Program> l = new ArrayList<>();
        l.add(p("20261212120000", "20261212130000"));   // 0 12:00-13:00
        l.add(p("20261212130000", "20261212140000"));   // 1 13:00-14:00
        l.add(p("20261212143000", "20261212150000"));   // 2 14:30-15:00（中间有空洞）
        return l;
    }

    @Test public void insideProgramme() {
        assertEquals(0, EpgParser.indexOfNow(day(), "202612121210"));
    }

    @Test public void exactlyAtStartCounts() {
        assertEquals(0, EpgParser.indexOfNow(day(), "202612121200"));
    }

    @Test public void exactlyAtEndGoesToNext() {
        assertEquals(1, EpgParser.indexOfNow(day(), "202612121300"));
    }

    @Test public void inGapReturnsNextUpcoming() {
        assertEquals(2, EpgParser.indexOfNow(day(), "202612121415"));
    }

    @Test public void beforeFirstReturnsFirst() {
        assertEquals(0, EpgParser.indexOfNow(day(), "202612120930"));
    }

    @Test public void afterLastReturnsMinusOne() {
        assertEquals(-1, EpgParser.indexOfNow(day(), "202612122200"));
    }

    @Test public void emptyList() {
        assertEquals(-1, EpgParser.indexOfNow(new ArrayList<>(), "202612121210"));
    }

    @Test public void normalizesTimezoneToLocal() {
        TimeZone old = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
            assertEquals("20261212200000", EpgParser.normalizeTime("20261212120000 +0000"));
            assertEquals("20261212120000", EpgParser.normalizeTime("20261212120000 +0800"));
            assertEquals("20261212200000", EpgParser.normalizeTime("20261212120000Z"));
            assertEquals("20261212120000", EpgParser.normalizeTime("20261212120000"));
            assertEquals("20261212120000", EpgParser.normalizeTime("202612121200 +0800"));
        } finally {
            TimeZone.setDefault(old);
        }
    }
}
