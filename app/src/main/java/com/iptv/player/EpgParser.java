package com.iptv.player;

import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

public class EpgParser {

    public static List<Program> parse(String xml) {
        List<Program> list = new ArrayList<>();
        if (xml == null) return list;
        try {
            XmlPullParser p = Xml.newPullParser();
            p.setInput(new StringReader(xml));
            int type = p.getEventType();
            while (type != XmlPullParser.END_DOCUMENT) {
                if (type == XmlPullParser.START_TAG && "programme".equals(p.getName())) {
                    String cid = p.getAttributeValue(null, "channel");
                    String start = p.getAttributeValue(null, "start");
                    String end = p.getAttributeValue(null, "stop");
                    if (end == null || end.isEmpty()) end = p.getAttributeValue(null, "end");
                    String title = "", desc = "";
                    int inner = p.next();
                    while (inner != XmlPullParser.END_TAG || !"programme".equals(p.getName())) {
                        if (inner == XmlPullParser.END_DOCUMENT) break;
                        if (inner == XmlPullParser.START_TAG) {
                            if ("title".equals(p.getName())) title = p.nextText();
                            else if ("desc".equals(p.getName())) desc = p.nextText();
                        }
                        inner = p.next();
                        if (inner == XmlPullParser.END_TAG && "programme".equals(p.getName())) break;
                    }
                    list.add(new Program(cid == null ? "" : cid,
                            title == null ? "" : title,
                            start == null ? "" : start,
                            end == null ? "" : end,
                            desc == null ? "" : desc));
                }
                type = p.next();
            }
        } catch (XmlPullParserException | IOException e) {
            e.printStackTrace();
        }
        return list;
    }

    /**
     * 找出此刻正在播出的节目下标。规则：start <= now < end，左闭右开。
     * 不在任何节目时段内时，退回到下一个待播节目；都过了就返回 -1。
     * nowStamp 形如 202611302010（本地时间）。
     */
    public static int indexOfNow(List<Program> list, String nowStamp) {
        if (list == null || list.isEmpty() || nowStamp == null || nowStamp.length() < 12) return -1;
        for (int i = 0; i < list.size(); i++) {
            Program p = list.get(i);
            String ps = p.start != null && p.start.length() >= 12 ? p.start.substring(0, 12) : "";
            String pe = p.end != null && p.end.length() >= 12 ? p.end.substring(0, 12) : "";
            if (!ps.isEmpty() && ps.compareTo(nowStamp) <= 0 && nowStamp.compareTo(pe) < 0) return i;
        }
        for (int i = 0; i < list.size(); i++) {
            Program p = list.get(i);
            if (p.start != null && p.start.length() >= 12 && p.start.substring(0, 12).compareTo(nowStamp) > 0) return i;
        }
        return -1;
    }

    /** 格式化 XMLTV 时间 20261130193000 +0800 -> "19:30" */
    public static String fmtTime(String raw) {
        if (raw == null || raw.length() < 12) return "";
        String hm = raw.substring(8, 12);
        return hm.substring(0, 2) + ":" + hm.substring(2);
    }
}
