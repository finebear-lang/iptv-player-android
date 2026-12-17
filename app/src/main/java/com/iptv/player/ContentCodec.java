package com.iptv.player;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/** 下载内容的解压与解码（纯 Java，便于单测）。 */
final class ContentCodec {
    private static final Pattern CHARSET = Pattern.compile(
            "charset\\s*=\\s*\"?([A-Za-z0-9._-]+)", Pattern.CASE_INSENSITIVE);

    private ContentCodec() {}

    /** 如果内容带 gzip 魔数（.xml.gz / .m3u.gz 或服务端没透明解压）就解压。 */
    static byte[] gunzipIfNeeded(byte[] data) throws IOException {
        if (data == null) return new byte[0];
        if (data.length >= 2 && (data[0] & 0xff) == 0x1f && (data[1] & 0xff) == 0x8b) {
            try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(data))) {
                return readAll(in);
            }
        }
        return data;
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        return out.toByteArray();
    }

    /**
     * 按 BOM → HTTP Content-Type 的 charset → UTF-8 严格校验 → GB18030 的顺序解码。
     * 国内 IPTV 列表常见 GBK/GB2312，统一用超集 GB18030 兜底。
     */
    static String decodeText(byte[] data, String contentType) {
        if (data == null || data.length == 0) return "";
        if (data.length >= 3 && (data[0] & 0xff) == 0xEF
                && (data[1] & 0xff) == 0xBB && (data[2] & 0xff) == 0xBF) {
            return stripBom(new String(data, 3, data.length - 3, StandardCharsets.UTF_8));
        }
        if (data.length >= 2 && (data[0] & 0xff) == 0xFF && (data[1] & 0xff) == 0xFE) {
            return stripBom(new String(data, 2, data.length - 2, StandardCharsets.UTF_16LE));
        }
        if (data.length >= 2 && (data[0] & 0xff) == 0xFE && (data[1] & 0xff) == 0xFF) {
            return stripBom(new String(data, 2, data.length - 2, StandardCharsets.UTF_16BE));
        }
        Charset declared = declaredCharset(contentType);
        if (declared != null) {
            String s = decodeStrict(data, declared);
            if (s != null) return stripBom(s);
        }
        String utf8 = decodeStrict(data, StandardCharsets.UTF_8);
        if (utf8 != null) return stripBom(utf8);
        return new String(data, Charset.forName("GB18030"));
    }

    private static Charset declaredCharset(String contentType) {
        if (contentType == null) return null;
        Matcher m = CHARSET.matcher(contentType);
        if (!m.find()) return null;
        String name = m.group(1).trim().toLowerCase(Locale.ROOT);
        if (name.equals("gbk") || name.equals("gb2312") || name.equals("gb_2312-80")) {
            name = "gb18030";
        }
        // 很多服务器对文本默认声明 latin1/us-ascii，信它反而会把 GBK 解成乱码
        if (name.equals("iso-8859-1") || name.equals("latin1") || name.equals("us-ascii")) return null;
        try {
            return Charset.forName(name);
        } catch (Exception e) {
            return null;
        }
    }

    private static String decodeStrict(byte[] data, Charset cs) {
        try {
            return cs.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data)).toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    private static String stripBom(String s) {
        return s.startsWith("\uFEFF") ? s.substring(1) : s;
    }
}
