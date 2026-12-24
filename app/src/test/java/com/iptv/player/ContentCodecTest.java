package com.iptv.player;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPOutputStream;

public class ContentCodecTest {

    @Test public void gunzipsGzipMagic() throws Exception {
        byte[] plain = "#EXTM3U\n中文频道\n".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(bos)) {
            gz.write(plain);
        }
        byte[] out = ContentCodec.gunzipIfNeeded(bos.toByteArray());
        assertArrayEquals(plain, out);
        assertEquals("#EXTM3U\n中文频道\n", ContentCodec.decodeText(out, null));
    }

    @Test public void plainBytesPassThrough() throws Exception {
        byte[] plain = "abc".getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(plain, ContentCodec.gunzipIfNeeded(plain));
    }

    @Test public void detectsGbkWhenNoCharsetHeader() {
        String text = "央视一套 CCTV1 新闻综合";
        byte[] gbk = text.getBytes(Charset.forName("GBK"));
        assertEquals(text, ContentCodec.decodeText(gbk, null));
        assertEquals(text, ContentCodec.decodeText(gbk, "application/octet-stream"));
    }

    @Test public void usesDeclaredGbkCharset() {
        String text = "上海卫视 东方卫视";
        byte[] gbk = text.getBytes(Charset.forName("GBK"));
        assertEquals(text, ContentCodec.decodeText(gbk, "text/plain; charset=GBK"));
        assertEquals(text, ContentCodec.decodeText(gbk, "application/x-mpegurl; charset=\"gb2312\""));
    }

    @Test public void utf8BomStripped() {
        byte[] body = "频道".getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[body.length + 3];
        withBom[0] = (byte) 0xEF;
        withBom[1] = (byte) 0xBB;
        withBom[2] = (byte) 0xBF;
        System.arraycopy(body, 0, withBom, 3, body.length);
        assertEquals("频道", ContentCodec.decodeText(withBom, null));
    }

    @Test public void prefersActualUtf8OverWrongGbkHeader() {
        String text = "上海卫视 东方卫视 CCTV1";
        byte[] utf8 = text.getBytes(StandardCharsets.UTF_8);
        assertEquals(text, ContentCodec.decodeText(utf8, "text/plain; charset=GBK"));
        assertEquals(text, ContentCodec.decodeText(utf8, "application/x-mpegurl; charset=gb2312"));
    }

    @Test public void decodesGbkEvenIfHeaderSaysUtf8() {
        String text = "央视一套 新闻综合";
        byte[] gbk = text.getBytes(Charset.forName("GBK"));
        assertEquals(text, ContentCodec.decodeText(gbk, "text/plain; charset=UTF-8"));
    }

    @Test public void readAllEnforcesSizeLimit() {
        byte[] data = "12345".getBytes(StandardCharsets.UTF_8);
        assertThrows(IOException.class, () ->
                ContentCodec.readAll(new ByteArrayInputStream(data), 4));
    }
}
