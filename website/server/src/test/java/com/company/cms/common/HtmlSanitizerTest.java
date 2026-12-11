package com.company.cms.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HtmlSanitizerTest {

    private final HtmlSanitizer sanitizer = new HtmlSanitizer();

    @Test
    void stripsScriptsIframesAndEventHandlers() {
        String dirty = "<p onclick=\"alert(1)\">安全正文</p>"
                + "<script>alert('xss')</script>"
                + "<iframe src=\"https://evil.example\"></iframe>"
                + "<svg onload=\"alert(2)\"></svg>";

        String clean = sanitizer.sanitize(dirty);

        assertTrue(clean.contains("<p>安全正文</p>"));
        assertFalse(clean.contains("script"));
        assertFalse(clean.contains("iframe"));
        assertFalse(clean.contains("onclick"));
        assertFalse(clean.contains("onload"));
        assertFalse(clean.contains("<svg"));
    }

    @Test
    void hardensLinksAndRejectsDangerousProtocols() {
        String dirty = "<a href=\"javascript:alert(1)\">bad1</a>"
                + "<a href=\"data:text/html,<script>alert(1)</script>\">bad2</a>"
                + "<a href=\"https://example.com/docs\">ext</a>"
                + "<a href=\"mailto:sales@example.com\" target=\"_blank\" rel=\"opener\">mail</a>";

        String clean = sanitizer.sanitize(dirty);

        assertFalse(clean.contains("javascript:"));
        assertFalse(clean.contains("data:text/html"));
        assertTrue(clean.contains("href=\"https://example.com/docs\""));
        assertTrue(clean.contains("target=\"_blank\""));
        assertTrue(clean.contains("rel=\"noopener noreferrer\""));
        assertTrue(clean.contains("<a href=\"mailto:sales@example.com\">mail</a>"));
    }

    @Test
    void allowsOnlyControlledMediaImagesAndNormalizesAttributes() {
        String dirty = "<img src=\"https://evil.example/a.png\" alt=\"ext\">"
                + "<img src=\"data:image/png;base64,AAAA\" alt=\"b64\">"
                + "<img data-media-id=\"0\" src=\"/api/public/media/0\">"
                + "<img data-media-id='42' src=\"javascript:alert(1)\" onerror=\"alert(1)\" alt=\"ok1\">"
                + "<img src=\"/api/admin/media/99/file\" alt=\"ok2\">";

        String clean = sanitizer.sanitize(dirty);

        assertFalse(clean.contains("evil.example"));
        assertFalse(clean.contains("data:image"));
        assertFalse(clean.contains("onerror"));
        assertFalse(clean.contains("media/0"));
        assertTrue(clean.contains("data-media-id=\"42\""));
        assertTrue(clean.contains("src=\"/api/public/media/42\""));
        assertTrue(clean.contains("data-media-id=\"99\""));
        assertTrue(clean.contains("src=\"/api/public/media/99\""));
        assertTrue(clean.contains("loading=\"lazy\""));
    }

    @Test
    void textStripsAllHtmlTags() {
        assertEquals("企业官网 标题", sanitizer.text("<h2>企业官网</h2> <script>x()</script><p>标题</p>"));
        assertEquals("", sanitizer.text("   "));
        assertEquals("", sanitizer.text(null));
    }
}
