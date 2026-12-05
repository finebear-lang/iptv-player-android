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

    /** 格式化 XMLTV 时间 20261130193000 +0800 -> "19:30" */
    public static String fmtTime(String raw) {
        if (raw == null || raw.length() < 12) return "";
        String hm = raw.substring(8, 12);
        return hm.substring(0, 2) + ":" + hm.substring(2);
    }
}
