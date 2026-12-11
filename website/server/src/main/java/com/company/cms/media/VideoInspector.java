package com.company.cms.media;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * 严格校验视频文件头魔数与容器品牌，防止 HTML 多义文件（如 <!--ftyp...）或非 WebM 的 MKV 绕过：
 * - MP4：ftyp box 尺寸合法（16..512 字节且为 4 的倍数）+ major/compatible brand 命中 MP4 品牌白名单；
 * - WebM：EBML 魔数（1A 45 DF A3）且头部 64 字节内包含 DocType = "webm"。
 */
public final class VideoInspector {

    public record VideoInfo(String extension, String mimeType) {
    }

    private static final Set<String> MP4_BRANDS = Set.of(
            "isom", "iso2", "iso5", "iso6", "mp41", "mp42", "avc1", "M4V ", "dash", "msnv", "mp71"
    );

    private VideoInspector() {
    }

    public static VideoInfo inspect(byte[] data) throws IOException {
        if (data == null || data.length < 16) {
            throw new IOException("文件内容过短");
        }
        if (isMp4(data)) {
            return new VideoInfo("mp4", "video/mp4");
        }
        if (isWebm(data)) {
            return new VideoInfo("webm", "video/webm");
        }
        throw new IOException("不是受支持的视频格式");
    }

    private static boolean isMp4(byte[] data) {
        int boxSize = ((data[0] & 0xFF) << 24)
                | ((data[1] & 0xFF) << 16)
                | ((data[2] & 0xFF) << 8)
                | (data[3] & 0xFF);
        if (boxSize < 16 || boxSize > 512 || (boxSize % 4) != 0) {
            return false;
        }
        String boxType = new String(data, 4, 4, StandardCharsets.US_ASCII);
        if (!"ftyp".equals(boxType)) {
            return false;
        }
        String majorBrand = new String(data, 8, 4, StandardCharsets.US_ASCII);
        if (MP4_BRANDS.contains(majorBrand)) {
            return true;
        }
        int limit = Math.min(data.length, boxSize);
        for (int offset = 16; offset + 4 <= limit; offset += 4) {
            String compat = new String(data, offset, 4, StandardCharsets.US_ASCII);
            if (MP4_BRANDS.contains(compat)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isWebm(byte[] data) {
        if ((data[0] & 0xFF) != 0x1A || (data[1] & 0xFF) != 0x45
                || (data[2] & 0xFF) != 0xDF || (data[3] & 0xFF) != 0xA3) {
            return false;
        }
        int scanLen = Math.min(data.length, 64);
        String headerAscii = new String(data, 4, scanLen - 4, StandardCharsets.ISO_8859_1);
        return headerAscii.contains("webm");
    }
}
