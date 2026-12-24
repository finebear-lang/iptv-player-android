package com.iptv.player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 解析后的 EPG 索引：按 XMLTV channel id 建节目索引，并用 &lt;channel&gt; 的
 * display-name 做频道名兜底匹配（M3U 没有 tvg-id 或两边 ID 不一致时也能出节目单）。
 * 纯 Java，便于单测。
 */
public final class EpgGuide {
    public static final EpgGuide EMPTY = new EpgGuide(Collections.emptyList(), Collections.emptyMap());

    public final List<Program> programs;
    private final Map<String, List<Program>> byId;
    private final Map<String, List<String>> idsByKey;

    public EpgGuide(List<Program> programs, Map<String, List<String>> channelDisplayNames) {
        List<Program> copy = programs == null ? new ArrayList<>() : new ArrayList<>(programs);
        Collections.sort(copy, (a, b) -> {
            String sa = a.start == null ? "" : a.start;
            String sb = b.start == null ? "" : b.start;
            return sa.compareTo(sb);
        });
        this.programs = Collections.unmodifiableList(copy);

        Map<String, List<Program>> by = new HashMap<>();
        for (Program p : this.programs) {
            String id = p.channelId == null ? "" : p.channelId;
            if (id.isEmpty()) continue;
            List<Program> l = by.get(id);
            if (l == null) {
                l = new ArrayList<>();
                by.put(id, l);
            }
            l.add(p);
        }
        this.byId = by;

        Map<String, List<String>> keys = new HashMap<>();
        if (channelDisplayNames != null) {
            for (Map.Entry<String, List<String>> e : channelDisplayNames.entrySet()) {
                String id = e.getKey();
                if (id == null || id.isEmpty() || e.getValue() == null) continue;
                for (String rawName : e.getValue()) {
                    String key = normalizeName(rawName);
                    if (key.isEmpty()) continue;
                    addKey(keys, key, id);
                    String stripped = stripQuality(key);
                    if (!stripped.isEmpty() && !stripped.equals(key)) addKey(keys, stripped, id);
                }
            }
        }
        this.idsByKey = keys;
    }

    private static void addKey(Map<String, List<String>> map, String key, String id) {
        List<String> l = map.get(key);
        if (l == null) {
            l = new ArrayList<>();
            map.put(key, l);
        }
        if (!l.contains(id)) l.add(id);
    }

    /** 频道名归一化：小写、去空白与常见分隔标点。 */
    static String normalizeName(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == 0x3000 || Character.isWhitespace(cp)) continue;
            if ("-_·.。,，、:：;；/\\|()[]{}（）【】《》<>\"'“”‘’".indexOf(cp) >= 0) continue;
            sb.appendCodePoint(Character.toLowerCase(cp));
        }
        return sb.toString();
    }

    /** 去掉“高清/HD/4K”等画质后缀，避免 CCTV1高清 匹配不到 CCTV1。 */
    static String stripQuality(String n) {
        String[] suffixes = {"高清", "超清", "标清", "蓝光", "hd", "fhd", "uhd", "4k", "8k", "sd"};
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String suffix : suffixes) {
                if (n.length() > suffix.length() && n.endsWith(suffix)) {
                    n = n.substring(0, n.length() - suffix.length());
                    changed = true;
                    break;
                }
            }
        }
        return n;
    }

    /** 给频道找出所有可能对应的 XMLTV channel id：优先精确 id，否则按名称兜底。 */
    public Set<String> idsFor(String channelId, String channelName) {
        Set<String> ids = new LinkedHashSet<>();
        String cid = channelId == null ? "" : channelId;
        if (!cid.isEmpty() && byId.containsKey(cid)) {
            ids.add(cid);
            return ids;
        }
        String nameKey = normalizeName(channelName);
        if (!nameKey.isEmpty()) {
            addIds(ids, idsByKey.get(nameKey));
            addIds(ids, idsByKey.get(stripQuality(nameKey)));
        }
        String idKey = normalizeName(cid);
        if (!idKey.isEmpty()) {
            addIds(ids, idsByKey.get(idKey));
            addIds(ids, idsByKey.get(stripQuality(idKey)));
        }
        return ids;
    }

    public Set<String> idsFor(Channel ch) {
        return ch == null ? Collections.emptySet() : idsFor(ch.id, ch.name);
    }

    private static void addIds(Set<String> out, List<String> ids) {
        if (ids != null) out.addAll(ids);
    }

    /** 某频道某天（yyyyMMdd）的节目，按开始时间升序。 */
    public List<Program> programsFor(String channelId, String channelName, String day) {
        if (day == null || day.isEmpty()) return Collections.emptyList();
        Set<String> ids = idsFor(channelId, channelName);
        if (ids.isEmpty()) return Collections.emptyList();
        List<Program> out = new ArrayList<>();
        for (String id : ids) {
            List<Program> l = byId.get(id);
            if (l == null) continue;
            for (Program p : l) {
                if (p.start != null && p.start.length() >= 8 && p.start.startsWith(day)) out.add(p);
            }
        }
        if (out.size() > 1) {
            Collections.sort(out, (a, b) -> {
                String sa = a.start == null ? "" : a.start;
                String sb = b.start == null ? "" : b.start;
                return sa.compareTo(sb);
            });
        }
        return out;
    }

    public List<Program> programsFor(Channel ch, String day) {
        return ch == null ? Collections.emptyList() : programsFor(ch.id, ch.name, day);
    }

    /** 当前正在播出的节目（start &lt;= now &lt; end）；没有则返回 null。 */
    public Program current(String channelId, String channelName, String now12) {
        if (now12 == null || now12.length() < 12) return null;
        Set<String> ids = idsFor(channelId, channelName);
        for (String id : ids) {
            List<Program> l = byId.get(id);
            if (l == null) continue;
            for (Program p : l) {
                String s = stamp12(p.start);
                String e = stamp12(p.end);
                if (s.isEmpty() || e.isEmpty()) continue;
                if (s.compareTo(now12) <= 0 && now12.compareTo(e) < 0) return p;
            }
        }
        return null;
    }

    public Program current(Channel ch, String now12) {
        return ch == null ? null : current(ch.id, ch.name, now12);
    }

    /** 下一个待播节目（start &gt; now）；没有则返回 null。 */
    public Program next(String channelId, String channelName, String now12) {
        if (now12 == null || now12.length() < 12) return null;
        Set<String> ids = idsFor(channelId, channelName);
        Program best = null;
        String bestStart = null;
        for (String id : ids) {
            List<Program> l = byId.get(id);
            if (l == null) continue;
            for (Program p : l) {
                String s = stamp12(p.start);
                if (s.isEmpty() || s.compareTo(now12) <= 0) continue;
                if (bestStart == null || s.compareTo(bestStart) < 0) {
                    bestStart = s;
                    best = p;
                }
            }
        }
        return best;
    }

    public Program next(Channel ch, String now12) {
        return ch == null ? null : next(ch.id, ch.name, now12);
    }

    public String nowTitle(Channel ch, String now12) {
        Program p = current(ch, now12);
        return p == null ? null : p.title;
    }

    public static String stamp12(String raw) {
        return raw != null && raw.length() >= 12 ? raw.substring(0, 12) : "";
    }
}
