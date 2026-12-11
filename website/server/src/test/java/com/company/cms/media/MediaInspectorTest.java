package com.company.cms.media;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MediaInspectorTest {

    @Test
    void inspectsValidPngAndRejectsSpoofedHeader() throws Exception {
        byte[] png = new byte[32];
        byte[] sig = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(sig, 0, png, 0, sig.length);
        png[12] = 'I';
        png[13] = 'H';
        png[14] = 'D';
        png[15] = 'R';
        writeIntBE(png, 16, 1920);
        writeIntBE(png, 20, 800);

        ImageInspector.ImageInfo info = ImageInspector.inspect(png);
        assertEquals("png", info.extension());
        assertEquals("image/png", info.mimeType());
        assertEquals(1920, info.width());
        assertEquals(800, info.height());

        byte[] spoofed = png.clone();
        spoofed[7] = 0x00;
        assertThrows(IOException.class, () -> ImageInspector.inspect(spoofed));
    }

    @Test
    void inspectsJpegWithLargeExifAndFillBytesBeforeSof0() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // SOI
        out.write(0xFF);
        out.write(0xD8);
        // APP1 segment > 8 KB
        int exifLen = 9000;
        out.write(0xFF);
        out.write(0xE1);
        out.write((exifLen >> 8) & 0xFF);
        out.write(exifLen & 0xFF);
        out.write(new byte[exifLen - 2]);
        // Consecutive 0xFF fill bytes before SOF0 (0xC0)
        out.write(0xFF);
        out.write(0xFF);
        out.write(0xFF);
        out.write(0xC0);
        // Length = 11, precision = 8, height = 720, width = 1280
        out.write(0x00);
        out.write(0x0B);
        out.write(0x08);
        out.write((720 >> 8) & 0xFF);
        out.write(720 & 0xFF);
        out.write((1280 >> 8) & 0xFF);
        out.write(1280 & 0xFF);
        out.write(new byte[4]);

        ImageInspector.ImageInfo info = ImageInspector.inspect(out.toByteArray());
        assertEquals("jpg", info.extension());
        assertEquals("image/jpeg", info.mimeType());
        assertEquals(1280, info.width());
        assertEquals(720, info.height());
    }

    @Test
    void inspectsWebpVp8Vp8lAndVp8x() throws Exception {
        // VP8 lossy: 640x480
        byte[] vp8 = new byte[32];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, vp8, 0, 4);
        System.arraycopy("WEBP".getBytes(StandardCharsets.US_ASCII), 0, vp8, 8, 4);
        System.arraycopy("VP8 ".getBytes(StandardCharsets.US_ASCII), 0, vp8, 12, 4);
        vp8[26] = (byte) (640 & 0xFF);
        vp8[27] = (byte) ((640 >> 8) & 0xFF);
        vp8[28] = (byte) (480 & 0xFF);
        vp8[29] = (byte) ((480 >> 8) & 0xFF);
        ImageInspector.ImageInfo lossy = ImageInspector.inspect(vp8);
        assertEquals("webp", lossy.extension());
        assertEquals(640, lossy.width());
        assertEquals(480, lossy.height());

        // VP8L lossless: 300x200 -> (w-1) | ((h-1) << 14)
        byte[] vp8l = new byte[28];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, vp8l, 0, 4);
        System.arraycopy("WEBP".getBytes(StandardCharsets.US_ASCII), 0, vp8l, 8, 4);
        System.arraycopy("VP8L".getBytes(StandardCharsets.US_ASCII), 0, vp8l, 12, 4);
        int bits = (300 - 1) | ((200 - 1) << 14);
        vp8l[21] = (byte) (bits & 0xFF);
        vp8l[22] = (byte) ((bits >> 8) & 0xFF);
        vp8l[23] = (byte) ((bits >> 16) & 0xFF);
        vp8l[24] = (byte) ((bits >> 24) & 0xFF);
        ImageInspector.ImageInfo lossless = ImageInspector.inspect(vp8l);
        assertEquals(300, lossless.width());
        assertEquals(200, lossless.height());

        // VP8X extended: 1024x768 -> 24-bit (w-1), (h-1)
        byte[] vp8x = new byte[32];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, vp8x, 0, 4);
        System.arraycopy("WEBP".getBytes(StandardCharsets.US_ASCII), 0, vp8x, 8, 4);
        System.arraycopy("VP8X".getBytes(StandardCharsets.US_ASCII), 0, vp8x, 12, 4);
        int wMinus1 = 1024 - 1;
        int hMinus1 = 768 - 1;
        vp8x[24] = (byte) (wMinus1 & 0xFF);
        vp8x[25] = (byte) ((wMinus1 >> 8) & 0xFF);
        vp8x[26] = (byte) ((wMinus1 >> 16) & 0xFF);
        vp8x[27] = (byte) (hMinus1 & 0xFF);
        vp8x[28] = (byte) ((hMinus1 >> 8) & 0xFF);
        vp8x[29] = (byte) ((hMinus1 >> 16) & 0xFF);
        ImageInspector.ImageInfo ext = ImageInspector.inspect(vp8x);
        assertEquals(1024, ext.width());
        assertEquals(768, ext.height());
    }

    @Test
    void inspectsMp4AndWebmAndRejectsHtmlPolyglotAndMkv() throws Exception {
        // Valid MP4: size=24, ftyp, major=isom, minor=0, compat=mp42
        byte[] mp4 = new byte[24];
        writeIntBE(mp4, 0, 24);
        System.arraycopy("ftyp".getBytes(StandardCharsets.US_ASCII), 0, mp4, 4, 4);
        System.arraycopy("isom".getBytes(StandardCharsets.US_ASCII), 0, mp4, 8, 4);
        System.arraycopy("mp42".getBytes(StandardCharsets.US_ASCII), 0, mp4, 16, 4);
        VideoInspector.VideoInfo mp4Info = VideoInspector.inspect(mp4);
        assertEquals("mp4", mp4Info.extension());
        assertEquals("video/mp4", mp4Info.mimeType());

        // HTML polyglot starting with "<!--ftypisom" has huge ASCII boxSize -> rejected
        byte[] polyglot = "<!--ftypisom<script>alert(1)</script>-->".getBytes(StandardCharsets.US_ASCII);
        assertThrows(IOException.class, () -> VideoInspector.inspect(polyglot));

        // Disallowed QuickTime brand without MP4 compatible brand -> rejected
        byte[] mov = new byte[20];
        writeIntBE(mov, 0, 20);
        System.arraycopy("ftyp".getBytes(StandardCharsets.US_ASCII), 0, mov, 4, 4);
        System.arraycopy("qt  ".getBytes(StandardCharsets.US_ASCII), 0, mov, 8, 4);
        assertThrows(IOException.class, () -> VideoInspector.inspect(mov));

        // Valid WebM: EBML header + "webm" DocType
        byte[] webm = new byte[32];
        webm[0] = 0x1A;
        webm[1] = 0x45;
        webm[2] = (byte) 0xDF;
        webm[3] = (byte) 0xA3;
        System.arraycopy("webm".getBytes(StandardCharsets.US_ASCII), 0, webm, 16, 4);
        VideoInspector.VideoInfo webmInfo = VideoInspector.inspect(webm);
        assertEquals("webm", webmInfo.extension());
        assertEquals("video/webm", webmInfo.mimeType());

        // Matroska (EBML + "matroska") -> rejected
        byte[] mkv = new byte[32];
        mkv[0] = 0x1A;
        mkv[1] = 0x45;
        mkv[2] = (byte) 0xDF;
        mkv[3] = (byte) 0xA3;
        System.arraycopy("matroska".getBytes(StandardCharsets.US_ASCII), 0, mkv, 16, 8);
        assertThrows(IOException.class, () -> VideoInspector.inspect(mkv));
    }

    private static void writeIntBE(byte[] buf, int offset, int value) {
        buf[offset] = (byte) ((value >> 24) & 0xFF);
        buf[offset + 1] = (byte) ((value >> 16) & 0xFF);
        buf[offset + 2] = (byte) ((value >> 8) & 0xFF);
        buf[offset + 3] = (byte) (value & 0xFF);
    }
}
