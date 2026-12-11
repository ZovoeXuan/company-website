package com.company.cms.content;

import com.company.cms.common.ApiException;
import com.company.cms.common.PageQuery;
import com.company.cms.common.PageResult;
import com.company.cms.media.MediaRepository;
import com.company.cms.media.MediaRow;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 公开内容组装：
 * - 严格校验公开列表传入的 categoryId（有效且类型匹配，否则返回 400，见 §6.10）；
 * - 列表与详情均采用批量 IN 预加载媒体、分类与关联内容，彻底消除 2N+2 / 40+ 次 N+1 查询。
 */
@Service
public class PublicContentService {

    private final ContentRepository contents;
    private final CategoryRepository categories;
    private final MediaRepository mediaRepository;
    private final ContentRefRepository contentRefs;

    public PublicContentService(ContentRepository contents, CategoryRepository categories,
                                MediaRepository mediaRepository, ContentRefRepository contentRefs) {
        this.contents = contents;
        this.categories = categories;
        this.mediaRepository = mediaRepository;
        this.contentRefs = contentRefs;
    }

    public PageResult<Map<String, Object>> list(ContentType type, Long categoryId, String keyword,
                                                int page, int pageSize) {
        PageQuery pq = PageQuery.of(page, pageSize, 12);
        if (categoryId != null && !contents.existsPublishedCategory(categoryId, type)) {
            throw ApiException.validation("categoryId", "分类不存在、未发布或与内容类型不匹配");
        }
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        if (normalizedKeyword.length() > 50) {
            throw ApiException.validation("keyword", "搜索关键字不能超过 50 字");
        }

        boolean newsOrder = type == ContentType.NEWS;
        List<ContentRow> rows = contents.findPublished(type, categoryId, normalizedKeyword,
                newsOrder, pq.offset(), pq.pageSize());
        long total = contents.countPublished(type, categoryId, normalizedKeyword);

        Map<Long, MediaRow> mediaMap = preloadSummaryMedia(rows);
        Map<Long, CategoryRow> categoryMap = preloadCategories(rows);

        List<Map<String, Object>> items = rows.stream()
                .map(row -> toSummary(row, mediaMap, categoryMap))
                .toList();
        return PageResult.of(items, pq.page(), pq.pageSize(), total);
    }

    public Map<String, Object> detail(ContentType type, long id) {
        ContentRow row = contents.findPublishedById(id)
                .filter(found -> found.contentType() == type)
                .orElseThrow(() -> ApiException.notFound("内容不存在或未发布"));
        return toDetail(row);
    }

    public List<Map<String, Object>> categories(ContentType type) {
        return categories.findPublished(type).stream()
                .map(category -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", String.valueOf(category.id()));
                    item.put("name", category.publishedName());
                    item.put("sortOrder", category.publishedSortOrder());
                    return item;
                })
                .toList();
    }

    private Map<Long, MediaRow> preloadSummaryMedia(List<ContentRow> rows) {
        Set<Long> mediaIds = new LinkedHashSet<>();
        for (ContentRow row : rows) {
            JsonNode json = row.published();
            if (json != null) {
                Long coverId = longOrNull(json.get("coverMediaId"));
                if (coverId != null) mediaIds.add(coverId);
                Long logoId = longOrNull(json.get("logoMediaId"));
                if (logoId != null) mediaIds.add(logoId);
            }
        }
        if (mediaIds.isEmpty()) return Map.of();
        return mediaRepository.findByIds(mediaIds).stream()
                .collect(Collectors.toMap(MediaRow::id, Function.identity()));
    }

    private Map<Long, CategoryRow> preloadCategories(List<ContentRow> rows) {
        Set<Long> catIds = new LinkedHashSet<>();
        for (ContentRow row : rows) {
            if (row.publishedCategoryId() != null) {
                catIds.add(row.publishedCategoryId());
            }
        }
        if (catIds.isEmpty()) return Map.of();
        return categories.findByIds(catIds).stream()
                .collect(Collectors.toMap(CategoryRow::id, Function.identity()));
    }

    private Map<String, Object> toSummary(ContentRow row, Map<Long, MediaRow> mediaMap,
                                          Map<Long, CategoryRow> categoryMap) {
        JsonNode json = row.published();
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", String.valueOf(row.id()));
        item.put("title", text(json, "title"));
        item.put("summary", text(json, "summary"));
        item.put("cover", cover(json, mediaMap));
        item.put("logo", media(longOrNull(json == null ? null : json.get("logoMediaId")), text(json, "customerName"), mediaMap));
        item.put("coverAlt", text(json, "coverAlt"));
        item.put("categoryId", row.publishedCategoryId() == null ? null
                : String.valueOf(row.publishedCategoryId()));
        CategoryRow cat = row.publishedCategoryId() == null ? null : categoryMap.get(row.publishedCategoryId());
        item.put("categoryName", cat == null ? null : cat.publishedName());

        copyIfPresent(json, item, "industry", "customerName", "outcomes", "displayTime", "quoteText", "quoteAuthor");
        if (!item.containsKey("displayTime") && row.publishedAt() != null) {
            item.put("displayTime", row.publishedAt().toLocalDate().toString());
        }
        return item;
    }

    private Map<String, Object> toDetail(ContentRow row) {
        JsonNode json = row.published();
        List<Long> targetIds = contentRefs.findPublishedTargets("CONTENT", row.id());
        Map<Long, ContentRow> relatedById = new HashMap<>();
        if (!targetIds.isEmpty()) {
            for (ContentRow target : contents.findPublishedByIds(targetIds)) {
                relatedById.put(target.id(), target);
            }
        }

        // 批量预加载主内容 + 关联内容的全部媒体与分类（从 40+ 次 SQL 压降至 <= 4 次）
        Set<Long> allMediaIds = new LinkedHashSet<>();
        Set<Long> allCatIds = new LinkedHashSet<>();
        if (row.publishedCategoryId() != null) allCatIds.add(row.publishedCategoryId());
        if (json != null) {
            addLong(allMediaIds, json.get("coverMediaId"));
            addLong(allMediaIds, json.get("heroMediaId"));
            addLong(allMediaIds, json.get("logoMediaId"));
            JsonNode features = json.get("features");
            if (features != null && features.isArray()) {
                for (JsonNode f : features) {
                    addLong(allMediaIds, f.get("iconMediaId"));
                }
            }
        }
        for (ContentRow target : relatedById.values()) {
            if (target.publishedCategoryId() != null) allCatIds.add(target.publishedCategoryId());
            if (target.published() != null) addLong(allMediaIds, target.published().get("coverMediaId"));
        }

        Map<Long, MediaRow> mediaMap = allMediaIds.isEmpty() ? Map.of()
                : mediaRepository.findByIds(allMediaIds).stream()
                .collect(Collectors.toMap(MediaRow::id, Function.identity()));
        Map<Long, CategoryRow> categoryMap = allCatIds.isEmpty() ? Map.of()
                : categories.findByIds(allCatIds).stream()
                .collect(Collectors.toMap(CategoryRow::id, Function.identity()));

        Map<String, Object> detail = toSummary(row, mediaMap, categoryMap);
        copyIfPresent(json, detail, "bodyHtml", "seo", "author", "sourceName", "sourceUrl",
                "quoteText", "quoteAuthor", "effectMetrics", "roleTabs", "terminalTools");

        detail.put("hero", media(longOrNull(json == null ? null : json.get("heroMediaId")),
                text(json, "title"), mediaMap));
        detail.put("features", titledMediaItems(json == null ? null : json.get("features"), "icon", mediaMap));
        detail.put("pains", titledPlainItems(json == null ? null : json.get("pains")));
        detail.put("benefits", titledPlainItems(json == null ? null : json.get("benefits")));

        List<Map<String, Object>> relatedCases = new ArrayList<>();
        List<Map<String, Object>> relatedProducts = new ArrayList<>();
        List<Map<String, Object>> relatedSolutions = new ArrayList<>();
        for (Long targetId : targetIds) {
            ContentRow target = relatedById.get(targetId);
            if (target == null) continue;
            Map<String, Object> summary = toSummary(target, mediaMap, categoryMap);
            switch (target.contentType()) {
                case CASE -> relatedCases.add(summary);
                case PRODUCT -> relatedProducts.add(summary);
                case SOLUTION -> relatedSolutions.add(summary);
                default -> {
                }
            }
        }
        if (!relatedCases.isEmpty()) detail.put("relatedCases", relatedCases);
        if (!relatedProducts.isEmpty()) detail.put("relatedProducts", relatedProducts);
        if (!relatedSolutions.isEmpty()) detail.put("relatedSolutions", relatedSolutions);

        if (row.contentType() == ContentType.NEWS) {
            contents.findAdjacentNews(row.id(), true)
                    .ifPresent(prev -> detail.put("prev", Map.of(
                            "id", String.valueOf(prev.id()), "title", titleOf(prev))));
            contents.findAdjacentNews(row.id(), false)
                    .ifPresent(next -> detail.put("next", Map.of(
                            "id", String.valueOf(next.id()), "title", titleOf(next))));
        }
        return detail;
    }

    private List<Map<String, Object>> titledMediaItems(JsonNode source, String mediaField,
                                                       Map<Long, MediaRow> mediaMap) {
        List<Map<String, Object>> items = new ArrayList<>();
        if (source == null || !source.isArray()) {
            return items;
        }
        for (JsonNode item : source) {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("title", text(item, "title"));
            String tag = text(item, "tag");
            if (!tag.isEmpty()) {
                view.put("tag", tag);
            }
            view.put("description", text(item, "description"));
            view.put("icon", media(longOrNull(item.get(mediaField + "MediaId")), text(item, "title"), mediaMap));
            items.add(view);
        }
        return items;
    }

    private List<Map<String, Object>> titledPlainItems(JsonNode source) {
        List<Map<String, Object>> items = new ArrayList<>();
        if (source == null || !source.isArray()) {
            return items;
        }
        for (JsonNode item : source) {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("title", text(item, "title"));
            view.put("description", text(item, "description"));
            items.add(view);
        }
        return items;
    }

    private Map<String, Object> media(Long id, String alt, Map<Long, MediaRow> mediaMap) {
        if (id == null) {
            return null;
        }
        MediaRow media = mediaMap.get(id);
        if (media == null) {
            return null;
        }
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", String.valueOf(id));
        view.put("url", "/api/public/media/" + id);
        view.put("alt", alt == null ? "" : alt);
        view.put("width", media.width());
        view.put("height", media.height());
        view.put("type", media.mediaType());
        view.put("durationMs", media.durationMs());
        return view;
    }

    private String titleOf(ContentRow row) {
        return row.publishedTitle() == null ? "" : row.publishedTitle();
    }

    private Map<String, Object> cover(JsonNode json, Map<Long, MediaRow> mediaMap) {
        Long mediaId = longOrNull(json == null ? null : json.get("coverMediaId"));
        if (mediaId == null) {
            return null;
        }
        MediaRow media = mediaMap.get(mediaId);
        if (media == null) {
            return null;
        }
        String alt = text(json, "coverAlt");
        if (alt.isBlank()) {
            alt = text(json, "title");
        }
        Map<String, Object> cover = new LinkedHashMap<>();
        cover.put("id", String.valueOf(mediaId));
        cover.put("url", "/api/public/media/" + mediaId);
        cover.put("alt", alt);
        cover.put("width", media.width());
        cover.put("height", media.height());
        return cover;
    }

    private void addLong(Set<Long> set, JsonNode node) {
        Long val = longOrNull(node);
        if (val != null) set.add(val);
    }

    private void copyIfPresent(JsonNode json, Map<String, Object> target, String... fields) {
        if (json == null) {
            return;
        }
        for (String field : fields) {
            JsonNode value = json.get(field);
            if (value != null && !value.isNull()) {
                target.put(field, value.isTextual() ? value.asString() : value);
            }
        }
    }

    private String text(JsonNode node, String field) {
        if (node == null) {
            return "";
        }
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? "" : value.asString();
    }

    private Long longOrNull(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        return node.isNumber() ? node.asLong() : null;
    }
}
