package com.company.cms.common;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Cleaner;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 富文本白名单清洗与受控媒体节点归一化（基于 DOM Cleaner，杜绝字符串替换 XSS 绕过）：
 * - 标签严格收敛至 §12.1 白名单；
 * - <img> 仅允许站内受控素材（data-media-id），自动归一化 src 为 /api/public/media/{id}，拒绝外链与 base64；
 * - <a> 仅允许 http/https/mailto 协议，外链强制补齐 rel="noopener noreferrer" 与 target="_blank"。
 */
@Component
public class HtmlSanitizer {

    public static final int MAX_LENGTH = 100_000;
    private static final String BASE_URI = "https://cms-internal.local";
    private static final String RELATIVE_IMAGE = "/api/public/media/";
    private static final Pattern MEDIA_URL_PATTERN = Pattern.compile(
            "^/api/(?:public|admin)/media/(\\d{1,18})(?:/file)?(?:#video)?$");
    private static final Pattern STYLE_WIDTH_PATTERN = Pattern.compile(
            "(?:^|;)\\s*width\\s*:\\s*(\\d{1,4})(px|%)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern STYLE_ALIGN_PATTERN = Pattern.compile(
            "(?:^|;)\\s*text-align\\s*:\\s*(left|center|right)\\b", Pattern.CASE_INSENSITIVE);

    private final Safelist safelist = new Safelist()
            .addTags("p", "br", "h2", "h3", "h4", "ul", "ol", "li",
                    "strong", "b", "em", "i", "u", "s", "blockquote", "a", "img", "video",
                    "figure", "figcaption", "table", "thead", "tbody", "tr", "th", "td", "hr")
            .addAttributes("img", "src", "alt", "width", "height", "loading",
                    "data-media-id", "data-width", "data-align")
            .addAttributes("video", "src", "width", "height", "controls", "playsinline",
                    "preload", "muted", "loop", "data-media-id", "data-width", "data-align")
            .addAttributes("figure", "data-width", "data-align")
            .addAttributes("p", "data-align")
            .addAttributes("h2", "data-align")
            .addAttributes("h3", "data-align")
            .addAttributes("h4", "data-align")
            .addAttributes("a", "href", "title", "rel", "target")
            .addAttributes("td", "colspan", "rowspan")
            .addAttributes("th", "colspan", "rowspan")
            .addProtocols("a", "href", "http", "https", "mailto")
            .preserveRelativeLinks(true);

    private final Document.OutputSettings outputSettings =
            new Document.OutputSettings().prettyPrint(false);

    public String sanitize(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }

        // 1. 先解析 DOM，提取合法受控媒体 ID，并将受限的 style 宽度/对齐迁移为安全 data-* 属性
        Document dirty = Jsoup.parseBodyFragment(html, BASE_URI);
        for (Element el : dirty.select("p, h2, h3, h4, figure, img, video")) {
            migrateSafeLayoutFromStyle(el);
        }
        for (Element img : dirty.select("img")) {
            String mediaId = extractControlledMediaId(img);
            if (mediaId != null) {
                img.attr("data-media-id", mediaId);
                img.removeAttr("src");
            } else {
                img.remove();
            }
        }
        for (Element video : dirty.select("video")) {
            String mediaId = extractControlledMediaId(video);
            if (mediaId != null) {
                video.attr("data-media-id", mediaId);
                video.removeAttr("src");
            } else {
                video.remove();
            }
        }

        // 2. 用 Jsoup DOM Cleaner 严格按白名单清洗
        Document cleaned = new Cleaner(safelist).clean(dirty);
        cleaned.outputSettings(outputSettings);

        // 3. 清洗后二次收敛 <img> 与 <video>：只保留有效受控媒体，注入统一公开地址与受控尺寸/对齐
        for (Element img : cleaned.select("img")) {
            String mediaId = img.attr("data-media-id").trim();
            if (!mediaId.matches("^\\d{1,18}$") || Long.parseLong(mediaId) <= 0) {
                img.remove();
                continue;
            }
            img.attr("data-media-id", mediaId);
            img.attr("src", RELATIVE_IMAGE + mediaId);
            img.attr("loading", "lazy");
            normalizeDimensionAttr(img, "width");
            normalizeDimensionAttr(img, "height");
            normalizeDataWidth(img);
            normalizeDataAlign(img);
        }
        for (Element video : cleaned.select("video")) {
            String mediaId = video.attr("data-media-id").trim();
            if (!mediaId.matches("^\\d{1,18}$") || Long.parseLong(mediaId) <= 0) {
                video.remove();
                continue;
            }
            video.attr("data-media-id", mediaId);
            video.attr("src", RELATIVE_IMAGE + mediaId);
            video.attr("controls", "controls");
            video.attr("playsinline", "playsinline");
            video.attr("preload", "metadata");
            normalizeDimensionAttr(video, "width");
            normalizeDimensionAttr(video, "height");
            normalizeDataWidth(video);
            normalizeDataAlign(video);
        }
        for (Element fig : cleaned.select("figure")) {
            normalizeDataWidth(fig);
            normalizeDataAlign(fig);
        }
        for (Element block : cleaned.select("p, h2, h3, h4")) {
            normalizeDataAlign(block);
        }

        // 4. 清洗后二次核验 <a>：防止协议走私并补全安全属性
        for (Element anchor : cleaned.select("a")) {
            String rawHref = anchor.attr("href").trim();
            String safeHref = sanitizeHref(rawHref);
            if (safeHref == null) {
                anchor.removeAttr("href");
                anchor.removeAttr("target");
                anchor.removeAttr("rel");
            } else {
                anchor.attr("href", safeHref);
                String lower = safeHref.toLowerCase(Locale.ROOT);
                if (lower.startsWith("http://") || lower.startsWith("https://")) {
                    anchor.attr("target", "_blank");
                    anchor.attr("rel", "noopener noreferrer");
                } else {
                    anchor.removeAttr("target");
                    anchor.removeAttr("rel");
                }
            }
        }

        return cleaned.body().html();
    }

    /** 纯文本字段：去掉所有标签，只保留文字。 */
    public String text(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        return Jsoup.parse(html).text().trim();
    }

    private String extractControlledMediaId(Element img) {
        String dataId = img.attr("data-media-id").trim();
        if (dataId.matches("^\\d{1,18}$") && Long.parseLong(dataId) > 0) {
            return dataId;
        }
        String src = img.attr("src").trim();
        Matcher matcher = MEDIA_URL_PATTERN.matcher(src);
        if (matcher.matches()) {
            String id = matcher.group(1);
            return Long.parseLong(id) > 0 ? id : null;
        }
        return null;
    }

    private void migrateSafeLayoutFromStyle(Element el) {
        String style = el.attr("style");
        if (style == null || style.isBlank()) {
            return;
        }
        if (el.attr("data-width").isBlank()
                && ("img".equalsIgnoreCase(el.tagName())
                || "video".equalsIgnoreCase(el.tagName())
                || "figure".equalsIgnoreCase(el.tagName()))) {
            Matcher wm = STYLE_WIDTH_PATTERN.matcher(style);
            if (wm.find()) {
                el.attr("data-width", wm.group(1) + wm.group(2).toLowerCase(Locale.ROOT));
            }
        }
        if (el.attr("data-align").isBlank()) {
            Matcher am = STYLE_ALIGN_PATTERN.matcher(style);
            if (am.find()) {
                el.attr("data-align", am.group(1).toLowerCase(Locale.ROOT));
            }
        }
    }

    private void normalizeDataWidth(Element el) {
        String raw = el.attr("data-width").trim().toLowerCase(Locale.ROOT);
        if (raw.isEmpty()) {
            el.removeAttr("data-width");
            return;
        }
        if (raw.matches("^\\d{1,3}%$")) {
            int pct = Integer.parseInt(raw.substring(0, raw.length() - 1));
            pct = Math.max(15, Math.min(100, pct));
            el.attr("data-width", pct + "%");
            return;
        }
        if (raw.matches("^\\d{2,4}px$")) {
            int px = Integer.parseInt(raw.substring(0, raw.length() - 2));
            px = Math.max(120, Math.min(1000, px));
            el.attr("data-width", px + "px");
            return;
        }
        el.removeAttr("data-width");
    }

    private void normalizeDataAlign(Element el) {
        String raw = el.attr("data-align").trim().toLowerCase(Locale.ROOT);
        if ("left".equals(raw) || "center".equals(raw) || "right".equals(raw)) {
            el.attr("data-align", raw);
        } else {
            el.removeAttr("data-align");
        }
    }

    private void normalizeDimensionAttr(Element el, String attr) {
        String raw = el.attr(attr).trim();
        if (raw.matches("^\\d{2,4}$")) {
            int val = Integer.parseInt(raw);
            if (val >= 20 && val <= 4000) {
                el.attr(attr, String.valueOf(val));
                return;
            }
        }
        el.removeAttr(attr);
    }

    private String sanitizeHref(String rawHref) {
        if (rawHref.isEmpty()) {
            return null;
        }
        // 拒绝包含控制字符或空白伪装的协议字符串
        for (int i = 0; i < rawHref.length(); i++) {
            char c = rawHref.charAt(i);
            if (c <= 0x1F || c == 0x7F) {
                return null;
            }
        }
        String lower = rawHref.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("mailto:")) {
            return rawHref;
        }
        return null;
    }
}
