package com.company.cms.content;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从草稿 JSON 中统一提取媒体引用与内容引用：
 * 1. 字段名以 MediaId 结尾或精确为 mediaId 表示单个媒体，以 MediaIds 结尾表示媒体数组；
 * 2. 任何包含 /api/(public|admin)/media/{id} 的 URL 字符串字段（如 pageHeroes、ABOUT 图片/视频）同样登记媒体引用，
 *    避免线上 404 及素材库误判未引用；
 * 3. 正文 bodyHtml 中通过 data-media-id 或受控地址引用的媒体一并登记；
 * 4. 内容引用同时覆盖内容关联（related*Ids）与配置关联（HOME/NAVIGATION/SITE 的 contentIds 与 link）。
 */
public final class JsonRefs {

    public record MediaRef(String path, long mediaId) {
    }

    public record ContentRef(String path, long contentId) {
    }

    private static final List<String> CONTENT_REF_FIELDS = List.of(
            "relatedCaseIds", "relatedProductIds", "relatedSolutionIds");

    private static final Pattern BODY_MEDIA_PATTERN = Pattern.compile(
            "(?:data-media-id\\s*=\\s*[\"'](\\d{1,18})[\"']|/api/(?:public|admin)/media/(\\d{1,18})(?:/file)?)");

    private static final Pattern URL_MEDIA_PATTERN = Pattern.compile(
            "^/api/(?:public|admin)/media/(\\d{1,18})(?:/file)?$");

    private JsonRefs() {
    }

    public static List<MediaRef> mediaRefs(JsonNode root) {
        List<MediaRef> refs = new ArrayList<>();
        walkMedia(root, "", refs);
        return refs;
    }

    public static List<ContentRef> contentRefs(JsonNode root) {
        List<ContentRef> refs = new ArrayList<>();
        if (root == null) {
            return refs;
        }
        for (String field : CONTENT_REF_FIELDS) {
            JsonNode node = root.get(field);
            if (node == null || !node.isArray()) {
                continue;
            }
            for (int i = 0; i < node.size(); i++) {
                Long id = asLong(node.get(i));
                if (id != null) {
                    refs.add(new ContentRef(field + "[" + i + "]", id));
                }
            }
        }
        return refs;
    }

    /**
     * 提取单例配置（HOME / NAVIGATION / SITE）中全部内容引用：
     * - 所有名为 contentIds 的数组（HOME.services.groups[].contentIds、cases/customers/news.contentIds）
     * - 所有动作对象（link / moreLink）中的 CONTENT 或带 contentId 的 CONSULT 引用
     */
    public static List<ContentRef> configContentRefs(JsonNode root) {
        List<ContentRef> refs = new ArrayList<>();
        walkConfigContent(root, "", refs);
        return refs;
    }

    private static void walkMedia(JsonNode node, String path, List<MediaRef> refs) {
        if (node == null || node.isNull()) {
            return;
        }
        if (node.isObject()) {
            for (Map.Entry<String, JsonNode> entry : node.properties()) {
                String name = entry.getKey();
                String childPath = path.isEmpty() ? name : path + "." + name;
                JsonNode value = entry.getValue();

                if (name.endsWith("MediaId") || "mediaId".equals(name)) {
                    Long id = asLong(value);
                    if (id != null) {
                        refs.add(new MediaRef(childPath, id));
                    }
                    continue;
                }
                if (name.endsWith("MediaIds") && value != null && value.isArray()) {
                    for (int i = 0; i < value.size(); i++) {
                        Long id = asLong(value.get(i));
                        if (id != null) {
                            refs.add(new MediaRef(childPath + "[" + i + "]", id));
                        }
                    }
                    continue;
                }
                if ("bodyHtml".equals(name) && value != null && value.isString()) {
                    extractHtmlMediaRefs(value.asString(), childPath, refs);
                    continue;
                }
                if (value != null && value.isString()) {
                    Matcher m = URL_MEDIA_PATTERN.matcher(value.asString().trim());
                    if (m.matches()) {
                        long id = Long.parseLong(m.group(1));
                        if (id > 0) {
                            refs.add(new MediaRef(childPath, id));
                        }
                    }
                    continue;
                }
                walkMedia(value, childPath, refs);
            }
            return;
        }
        if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                walkMedia(node.get(i), path + "[" + i + "]", refs);
            }
        }
    }

    private static void walkConfigContent(JsonNode node, String path, List<ContentRef> refs) {
        if (node == null || node.isNull()) {
            return;
        }
        if (node.isObject()) {
            // 识别统一 link 对象：{ type: "CONTENT"|"CONSULT", contentId: 123 }
            JsonNode typeNode = node.get("type");
            if (typeNode != null && typeNode.isString()) {
                String type = typeNode.asString().trim().toUpperCase(java.util.Locale.ROOT);
                if ("CONTENT".equals(type) || "CONSULT".equals(type)) {
                    Long targetId = asLong(node.get("contentId"));
                    if (targetId != null) {
                        refs.add(new ContentRef(path.isEmpty() ? "link" : path, targetId));
                    }
                }
            }

            for (Map.Entry<String, JsonNode> entry : node.properties()) {
                String name = entry.getKey();
                String childPath = path.isEmpty() ? name : path + "." + name;
                JsonNode value = entry.getValue();

                if ("contentIds".equals(name) && value != null && value.isArray()) {
                    for (int i = 0; i < value.size(); i++) {
                        Long id = asLong(value.get(i));
                        if (id != null) {
                            refs.add(new ContentRef(childPath + "[" + i + "]", id));
                        }
                    }
                    continue;
                }
                walkConfigContent(value, childPath, refs);
            }
            return;
        }
        if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                walkConfigContent(node.get(i), path + "[" + i + "]", refs);
            }
        }
    }

    private static void extractHtmlMediaRefs(String html, String basePath, List<MediaRef> refs) {
        if (html == null || html.isBlank()) {
            return;
        }
        Matcher matcher = BODY_MEDIA_PATTERN.matcher(html);
        Set<Long> seen = new LinkedHashSet<>();
        int idx = 0;
        while (matcher.find()) {
            String raw = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            if (raw != null && raw.matches("^\\d{1,18}$")) {
                long id = Long.parseLong(raw);
                if (id > 0 && seen.add(id)) {
                    refs.add(new MediaRef(basePath + ".img[" + (idx++) + "]", id));
                }
            }
        }
    }

    private static Long asLong(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            long val = node.asLong();
            return val > 0 ? val : null;
        }
        if (node.isString()) {
            String text = node.asString().trim();
            if (text.matches("^\\d{1,18}$")) {
                long val = Long.parseLong(text);
                return val > 0 ? val : null;
            }
        }
        return null;
    }
}
