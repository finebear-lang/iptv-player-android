package com.iptv.player;

import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.io.StringReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class EpgParser {

    private static final Pattern TIME_PATTERN = Pattern.compile(
            "^\\s*(\\d{8})(\\d{2})(\\d{2})(\\d{2})?\\s*([+-]\\d{2}:?\\d{2}|Z|UTC)?\\s*$",
            Pattern.CASE_INSENSITIVE);

    public static List<Program> parse(String xml) {
        return parseGuide(xml).programs;
    }

    /**
     * 解析 XMLTV：同时读取 &lt;programme&gt; 和 &lt;channel&gt; 的 display-name，
     * 后者用于 M3U 没有 tvg-id / ID 不一致时的频道匹配兜底。
     */
    public static EpgGuide parseGuide(String xml) {
        if (xml == null) return EpgGuide.EMPTY;
        List<Program> list = new ArrayList<>();
        Map<String, List<String>> names = new HashMap<>();
        try {
            XmlPullParser p = Xml.newPullParser();
            p.setInput(new StringReader(xml));
            int type = p.getEventType();
            while (type != XmlPullParser.END_DOCUMENT) {
                if (type == XmlPullParser.START_TAG) {
                    if ("programme".equals(p.getName())) {
                        list.add(readProgramme(p));
                    } else if ("channel".equals(p.getName())) {
                        readChannel(p, names);
                    }
                }
                type = p.next();
            }
        } catch (XmlPullParserException | IOException e) {
            e.printStackTrace();
        }
        return new EpgGuide(list, names);
    }

    private static Program readProgramme(XmlPullParser p) throws XmlPullParserException, IOException {
        String cid = p.getAttributeValue(null, "channel");
        String start = p.getAttributeValue(null, "start");
        String end = p.getAttributeValue(null, "stop");
        if (end == null || end.isEmpty()) end = p.getAttributeValue(null, "end");
        String title = "", desc = "";
        int inner = p.next();
        while (inner != XmlPullParser.END_DOCUMENT) {
            if (inner == XmlPullParser.END_TAG && "programme".equals(p.getName())) break;
            if (inner == XmlPullParser.START_TAG) {
                if ("title".equals(p.getName())) {
                    String t = p.nextText();
                    title = t == null ? "" : t;
                } else if ("desc".equals(p.getName())) {
                    String d = p.nextText();
                    desc = d == null ? "" : d;
                }
            }
            inner = p.next();
        }
        return new Program(cid == null ? "" : cid,
                title == null ? "" : title,
                normalizeTime(start),
                normalizeTime(end),
                desc == null ? "" : desc);
    }

    private static void readChannel(XmlPullParser p, Map<String, List<String>> names)
            throws XmlPullParserException, IOException {
        String id = p.getAttributeValue(null, "id");
        List<String> displayNames = new ArrayList<>();
        int inner = p.next();
        while (inner != XmlPullParser.END_DOCUMENT) {
            if (inner == XmlPullParser.END_TAG && "channel".equals(p.getName())) break;
            if (inner == XmlPullParser.START_TAG && "display-name".equals(p.getName())) {
                String t = p.nextText();
                if (t != null) {
                    String s = t.trim();
                    if (!s.isEmpty()) displayNames.add(s);
                }
            }
            inner = p.next();
        }
        if (id != null && !id.isEmpty() && !displayNames.isEmpty()) {
            names.put(id, displayNames);
        }
    }

    /**
     * 把 XMLTV 时间（可能带 +0800 / +0000 / Z 时区）换算成设备本地时间，
     * 统一输出 14 位 yyyyMMddHHmmss，后续的日期过滤 / 正在播出判断都按本地时间比较。
     * 不带时区的按本地时间原样处理；解析失败原样返回。
     */
    static String normalizeTime(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        Matcher m = TIME_PATTERN.matcher(s);
        if (!m.matches()) return s;
        String ymd = m.group(1);
        String hh = m.group(2);
        String mm = m.group(3);
        String ss = m.group(4) == null ? "00" : m.group(4);
        String tz = m.group(5);
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyyMMddHHmmss", Locale.ROOT);
            in.setLenient(false);
            if (tz == null || tz.isEmpty()) {
                in.setTimeZone(TimeZone.getDefault());
            } else if (tz.equalsIgnoreCase("Z") || tz.equalsIgnoreCase("UTC")) {
                in.setTimeZone(TimeZone.getTimeZone("UTC"));
            } else {
                String sign = tz.substring(0, 1);
                String digits = tz.substring(1).replace(":", "");
                in.setTimeZone(TimeZone.getTimeZone("GMT" + sign + digits));
            }
            Date d = in.parse(ymd + hh + mm + ss);
            SimpleDateFormat out = new SimpleDateFormat("yyyyMMddHHmmss", Locale.ROOT);
            out.setTimeZone(TimeZone.getDefault());
            return out.format(d);
        } catch (Exception e) {
            return s;
        }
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
            if (!ps.isEmpty() && !pe.isEmpty() && ps.compareTo(nowStamp) <= 0 && nowStamp.compareTo(pe) < 0) return i;
        }
        for (int i = 0; i < list.size(); i++) {
            Program p = list.get(i);
            if (p.start != null && p.start.length() >= 12 && p.start.substring(0, 12).compareTo(nowStamp) > 0) return i;
        }
        return -1;
    }

    /** 格式化（已换算到本地的）XMLTV 时间 20261130193000 -> "19:30" */
    public static String fmtTime(String raw) {
        if (raw == null || raw.length() < 12) return "";
        String hm = raw.substring(8, 12);
        return hm.substring(0, 2) + ":" + hm.substring(2);
    }
}
