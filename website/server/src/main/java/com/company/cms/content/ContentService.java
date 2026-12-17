package com.company.cms.content;

import com.company.cms.ai.event.CmsPublishedChangeEvent;
import com.company.cms.auth.CmsPrincipal;
import com.company.cms.common.ApiException;
import com.company.cms.common.ErrorCode;
import com.company.cms.common.FieldErrorItem;
import com.company.cms.common.HtmlSanitizer;
import com.company.cms.common.PageQuery;
import com.company.cms.common.PageResult;
import com.company.cms.common.UtcTime;
import com.company.cms.media.MediaRefRepository;
import com.company.cms.media.MediaService;
import com.company.cms.revision.RevisionRepository;
import com.company.cms.site.PublicVersionService;
import com.company.cms.site.SiteConfigRepository;
import com.company.cms.system.AuditLogService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 内容核心：草稿保存、发布快照、下线、删除保护与引用维护。
 * 严格保证「编辑 -> 保存草稿 -> 重新加载 -> 发布 -> 公开接口 -> 正式页面」六步字段契约一致。
 */
@Service
public class ContentService {

    private static final int MAX_TITLE = 120;
    private static final int MAX_SUMMARY = 300;
    private static final int MAX_BODY = 100_000;
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final ContentRepository contents;
    private final CategoryRepository categories;
    private final SiteConfigRepository siteConfigs;
    private final MediaService mediaService;
    private final MediaRefRepository mediaRefs;
    private final ContentRefRepository contentRefs;
    private final AuditLogService audit;
    private final ObjectMapper objectMapper;
    private final HtmlSanitizer htmlSanitizer;
    private final PublicVersionService versionService;
    private final RevisionRepository revisions;
    private final ApplicationEventPublisher eventPublisher;

    public ContentService(ContentRepository contents, CategoryRepository categories,
                          SiteConfigRepository siteConfigs,
                          MediaService mediaService, MediaRefRepository mediaRefs,
                          ContentRefRepository contentRefs, AuditLogService audit,
                          ObjectMapper objectMapper, HtmlSanitizer htmlSanitizer,
                          PublicVersionService versionService,
                          RevisionRepository revisions,
                          ApplicationEventPublisher eventPublisher) {
        this.contents = contents;
        this.categories = categories;
        this.siteConfigs = siteConfigs;
        this.mediaService = mediaService;
        this.mediaRefs = mediaRefs;
        this.contentRefs = contentRefs;
        this.audit = audit;
        this.objectMapper = objectMapper;
        this.htmlSanitizer = htmlSanitizer;
        this.versionService = versionService;
        this.revisions = revisions;
        this.eventPublisher = eventPublisher;
    }

    // ---------- 查询 ----------

    public PageResult<ContentView> list(String typeRaw, String keyword, Long categoryId,
                                        String statusRaw, Boolean unpublishedChanges, PageQuery query) {
        ContentType type = typeRaw == null || typeRaw.isBlank() ? null : ContentType.parse(typeRaw);
        PublicationStatus status = statusRaw == null || statusRaw.isBlank()
                ? null : parseStatus(statusRaw);

        ContentRepository.AdminFilter filter =
                new ContentRepository.AdminFilter(type, keyword, categoryId, status, unpublishedChanges);
        List<ContentRow> rows = contents.findPage(filter, query.offset(), query.pageSize());
        long total = contents.count(filter);

        Set<Long> categoryIds = new LinkedHashSet<>();
        for (ContentRow row : rows) {
            if (row.publishedCategoryId() != null) categoryIds.add(row.publishedCategoryId());
            Long draftCid = row.draft() == null ? null : longOrNull(row.draft().get("categoryId"));
            if (draftCid != null) categoryIds.add(draftCid);
        }
        Map<Long, CategoryRow> categoryMap = new HashMap<>();
        if (!categoryIds.isEmpty()) {
            for (CategoryRow c : categories.findByIds(categoryIds)) {
                categoryMap.put(c.id(), c);
            }
        }

        List<ContentView> items = rows.stream().map(row -> toView(row, categoryMap)).toList();
        return PageResult.of(items, query.page(), query.pageSize(), total);
    }

    public ContentDetailView detail(long id) {
        ContentRow row = contents.findById(id).orElseThrow(() -> ApiException.notFound("内容不存在"));
        return new ContentDetailView(toView(row, Map.of()), row.draft(), row.published());
    }

    public List<ContentRefRepository.IncomingRef> incomingRefs(long id) {
        return contentRefs.findIncoming(id);
    }

    public List<Map<String, Object>> referenceViews(long id) {
        return contentRefs.findIncoming(id).stream().map(ref -> {
            String sourceTitle;
            String sourceKey = "";
            String adminPath = "";
            if ("CONFIG".equals(ref.sourceKind())) {
                var cfgOpt = siteConfigs.findById(ref.sourceId());
                if (cfgOpt.isPresent()) {
                    var key = cfgOpt.get().key();
                    sourceKey = key.name();
                    switch (key) {
                        case HOME -> {
                            sourceTitle = "官网首页";
                            String fp = ref.fieldPath() == null ? "" : ref.fieldPath();
                            if (fp.startsWith("cases")) adminPath = "/home?tab=cases";
                            else if (fp.startsWith("customers")) adminPath = "/home?tab=customers";
                            else if (fp.startsWith("news")) adminPath = "/home?tab=news";
                            else if (fp.startsWith("services")) adminPath = "/home?tab=services";
                            else if (fp.startsWith("features")) adminPath = "/home?tab=features";
                            else if (fp.startsWith("hero")) adminPath = "/home?tab=hero";
                            else adminPath = "/home";
                        }
                        case NAVIGATION -> {
                            sourceTitle = "顶栏导航与下拉菜单";
                            adminPath = "/settings/navigation";
                        }
                        case SITE -> {
                            sourceTitle = "品牌标识、页脚与栏目横幅";
                            adminPath = "/settings/site";
                        }
                        case ABOUT -> {
                            sourceTitle = "关于我们";
                            adminPath = "/pages/about";
                        }
                        case CONTACT -> {
                            sourceTitle = "联系我们与在线留资";
                            adminPath = "/pages/contact";
                        }
                        case PRIVACY -> {
                            sourceTitle = "隐私说明协议";
                            adminPath = "/pages/privacy";
                        }
                        default -> {
                            sourceTitle = "站点配置：" + key.name();
                            adminPath = "/settings/site";
                        }
                    }
                } else {
                    sourceTitle = "站点配置 #" + ref.sourceId();
                    adminPath = "/settings/site";
                }
            } else {
                var contentOpt = contents.findById(ref.sourceId());
                if (contentOpt.isPresent()) {
                    ContentRow source = contentOpt.get();
                    sourceKey = source.contentType().name();
                    String dTitle = text(source.draft(), "title");
                    sourceTitle = !dTitle.isBlank() ? dTitle
                            : (source.publishedTitle() != null ? source.publishedTitle() : "");
                    String slug = switch (source.contentType()) {
                        case PRODUCT -> "products";
                        case SOLUTION -> "solutions";
                        case CASE -> "cases";
                        case NEWS -> "news";
                        case CUSTOMER -> "customers";
                    };
                    adminPath = "/contents/" + slug + "/" + source.id() + "/edit";
                } else {
                    sourceTitle = "关联内容 #" + ref.sourceId();
                }
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("sourceKind", ref.sourceKind());
            item.put("sourceId", String.valueOf(ref.sourceId()));
            item.put("sourceKey", sourceKey);
            item.put("sourceTitle", sourceTitle);
            item.put("stage", ref.stage());
            item.put("fieldPath", ref.fieldPath());
            item.put("adminPath", adminPath);
            return item;
        }).toList();
    }

    // ---------- 写操作 ----------

    @Transactional
    public ContentDetailView create(String typeRaw, JsonNode draft, CmsPrincipal actor) {
        ContentType type = ContentType.parse(typeRaw);
        JsonNode normalized = validate(type, draft, false, null);
        long id = contents.insert(type, normalized, actor.id());
        replaceDraftRefs("CONTENT", id, normalized);
        audit.success(actor.id(), "CONTENT_CREATE", "CONTENT", id,
                "新建 " + type.name() + "：" + text(normalized, "title"));
        ContentRow row = contents.findById(id).orElseThrow();
        return new ContentDetailView(toView(row, Map.of()), row.draft(), row.published());
    }

    @Transactional
    public ContentDetailView saveDraft(long id, JsonNode draft, int expectedLockVersion, CmsPrincipal actor) {
        ContentRow row = contents.findById(id).orElseThrow(() -> ApiException.notFound("内容不存在"));
        JsonNode normalized = validate(row.contentType(), draft, false, id);

        int updated = contents.updateDraft(id, normalized, expectedLockVersion, actor.id());
        if (updated == 0) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT, "内容已被他人修改，请刷新后重试");
        }
        replaceDraftRefs("CONTENT", id, normalized);

        ContentRow latest = contents.findById(id).orElseThrow();
        return new ContentDetailView(toView(latest, Map.of()), latest.draft(), latest.published());
    }

    @Transactional
    public void publish(long id, int expectedLockVersion, int expectedDraftVersion, CmsPrincipal actor) {
        ContentRow row = contents.findById(id).orElseThrow(() -> ApiException.notFound("内容不存在"));

        if (row.draftVersion() != expectedDraftVersion) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT, "草稿已变化，请刷新后重新发布");
        }

        JsonNode normalized = validate(row.contentType(), row.draft(), true, id);
        Long categoryId = longOrNull(normalized.get("categoryId"));
        int sortOrder = intOrDefault(normalized.get("sortOrder"), 9999);
        LocalDateTime displayTime = row.contentType() == ContentType.NEWS ? displayTimeOf(normalized) : null;

        String rawTitle = text(normalized, "title");
        String projectedTitle = (row.contentType() == ContentType.CUSTOMER && rawTitle.isBlank())
                ? "客户标识 #" + id
                : rawTitle;
        if (row.published() != null && row.publishedVersion() != null) {
            revisions.recordSnapshot("CONTENT", row.id(), row.contentType().name(), row.publishedVersion(),
                    row.publishedTitle() != null ? row.publishedTitle() : "", row.published(), null,
                    row.publishedAt() != null ? row.publishedAt() : UtcTime.now());
        }
        int updated = contents.publish(id, normalized, projectedTitle, categoryId, sortOrder,
                displayTime, expectedLockVersion, expectedDraftVersion, actor.id());
        if (updated == 0) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT, "内容已被他人修改，请刷新后重试");
        }

        replaceDraftRefs("CONTENT", id, normalized);
        mediaRefs.copyStage("CONTENT", id, "DRAFT", "PUBLISHED");
        contentRefs.copyStage("CONTENT", id, "DRAFT", "PUBLISHED");
        revisions.recordSnapshot("CONTENT", row.id(), row.contentType().name(), row.draftVersion(),
                projectedTitle, normalized, actor.id(), UtcTime.now());

        audit.success(actor.id(), "CONTENT_PUBLISH", "CONTENT", id,
                row.draftVersion(), row.draftVersion(),
                "发布 " + row.contentType().name() + "：" + projectedTitle);
        versionService.evictAfterCommitOrNow();
        eventPublisher.publishEvent(CmsPublishedChangeEvent.contentChanged(
                row.contentType(), id, CmsPublishedChangeEvent.ChangeAction.PUBLISHED, actor.id()));
    }

    @Transactional
    public ContentDetailView discardDraft(long id, int expectedLockVersion, CmsPrincipal actor) {
        ContentRow row = contents.findById(id).orElseThrow(() -> ApiException.notFound("内容不存在"));
        if (row.published() == null || row.publishedVersion() == null) {
            throw ApiException.validation("draft", "当前内容尚未发布，没有可还原的线上版本");
        }
        int updated = contents.discardDraft(id, expectedLockVersion, actor.id());
        if (updated == 0) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT, "内容已被他人修改，请刷新后重试");
        }
        replaceDraftRefs("CONTENT", id, row.published());
        audit.success(actor.id(), "CONTENT_DISCARD_DRAFT", "CONTENT", id,
                row.publishedVersion(), row.publishedVersion(),
                "放弃未发布草稿 " + row.contentType().name() + " #" + id);
        return detail(id);
    }

    @Transactional
    public ContentDetailView resetVersion(long id, int expectedLockVersion, CmsPrincipal actor) {
        ContentRow row = contents.findById(id).orElseThrow(() -> ApiException.notFound("内容不存在"));
        int newDraftVersion;
        Integer newPublishedVersion;
        if (row.publishedVersion() == null) {
            newDraftVersion = 1;
            newPublishedVersion = null;
        } else if (row.draftVersion() > row.publishedVersion()) {
            newDraftVersion = 2;
            newPublishedVersion = 1;
        } else {
            newDraftVersion = 1;
            newPublishedVersion = 1;
        }
        int updated = contents.resetVersion(id, newDraftVersion, newPublishedVersion, expectedLockVersion, actor.id());
        if (updated == 0) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT, "内容已被他人修改，请刷新后重试");
        }
        revisions.deleteByTarget("CONTENT", row.id());
        if (newPublishedVersion != null && row.published() != null) {
            String snapTitle = row.publishedTitle() != null ? row.publishedTitle() : "";
            revisions.recordSnapshot("CONTENT", row.id(), row.contentType().name(), 1,
                    snapTitle, row.published(), actor.id(), UtcTime.now());
        }
        audit.success(actor.id(), "CONTENT_VERSION_RESET", "CONTENT", id,
                newDraftVersion, newPublishedVersion,
                "重置内容版本号 " + row.contentType().name() + " #" + id + " -> draft v" + newDraftVersion
                        + (newPublishedVersion != null ? " / published v1" : ""));
        if (newPublishedVersion != null) {
            versionService.evictAfterCommitOrNow();
        }
        return detail(id);
    }

    @Transactional
    public void restoreFromSnapshot(long id, JsonNode snapshot, int fromVersion,
                                    boolean alsoPublish, CmsPrincipal actor) {
        ContentRow row = contents.findById(id).orElseThrow(() -> ApiException.notFound("内容不存在"));
        JsonNode normalized = validate(row.contentType(), snapshot, alsoPublish, id);
        int updated = contents.updateDraft(id, normalized, row.lockVersion(), actor.id());
        if (updated == 0) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT, "内容已被他人修改，请刷新后重试");
        }
        replaceDraftRefs("CONTENT", id, normalized);

        ContentRow afterDraft = contents.findById(id).orElseThrow(() -> ApiException.notFound("内容不存在"));
        if (alsoPublish) {
            if (afterDraft.published() != null && afterDraft.publishedVersion() != null) {
                revisions.recordSnapshot("CONTENT", afterDraft.id(), afterDraft.contentType().name(),
                        afterDraft.publishedVersion(),
                        afterDraft.publishedTitle() != null ? afterDraft.publishedTitle() : "",
                        afterDraft.published(), null,
                        afterDraft.publishedAt() != null ? afterDraft.publishedAt() : UtcTime.now());
            }
            Long categoryId = longOrNull(normalized.get("categoryId"));
            int sortOrder = intOrDefault(normalized.get("sortOrder"), 9999);
            LocalDateTime displayTime = afterDraft.contentType() == ContentType.NEWS
                    ? displayTimeOf(normalized) : null;
            String rawTitle = text(normalized, "title");
            String projectedTitle = (afterDraft.contentType() == ContentType.CUSTOMER && rawTitle.isBlank())
                    ? "客户标识 #" + id
                    : rawTitle;
            int pubUpdated = contents.publish(id, normalized, projectedTitle, categoryId, sortOrder,
                    displayTime, afterDraft.lockVersion(), afterDraft.draftVersion(), actor.id());
            if (pubUpdated == 0) {
                throw new ApiException(ErrorCode.VERSION_CONFLICT, "内容已被他人修改，请刷新后重试");
            }
            mediaRefs.copyStage("CONTENT", id, "DRAFT", "PUBLISHED");
            contentRefs.copyStage("CONTENT", id, "DRAFT", "PUBLISHED");
            revisions.recordSnapshot("CONTENT", afterDraft.id(), afterDraft.contentType().name(),
                    afterDraft.draftVersion(), projectedTitle, normalized, actor.id(), UtcTime.now());
            audit.success(actor.id(), "CONTENT_RESTORE", "CONTENT", id,
                    afterDraft.draftVersion(), afterDraft.draftVersion(),
                    "从历史版本 v" + fromVersion + " 复原并发布 " + afterDraft.contentType().name() + "：" + projectedTitle);
            versionService.evictAfterCommitOrNow();
            eventPublisher.publishEvent(CmsPublishedChangeEvent.contentChanged(
                    afterDraft.contentType(), id, CmsPublishedChangeEvent.ChangeAction.PUBLISHED, actor.id()));
        } else {
            audit.success(actor.id(), "CONTENT_RESTORE", "CONTENT", id,
                    afterDraft.draftVersion(), afterDraft.publishedVersion(),
                    "从历史版本 v" + fromVersion + " 复原草稿 " + afterDraft.contentType().name() + " #" + id);
        }
    }

    @Transactional
    public void offline(long id, int expectedLockVersion, CmsPrincipal actor) {
        ContentRow row = contents.findById(id).orElseThrow(() -> ApiException.notFound("内容不存在"));
        int updated = contents.offline(id, expectedLockVersion, actor.id());
        if (updated == 0) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT, "内容状态已变化，请刷新后重试");
        }
        audit.success(actor.id(), "CONTENT_OFFLINE", "CONTENT", id,
                "下线 " + row.contentType().name() + "：" + row.publishedTitle());
        versionService.evictAfterCommitOrNow();
        eventPublisher.publishEvent(CmsPublishedChangeEvent.contentChanged(
                row.contentType(), id, CmsPublishedChangeEvent.ChangeAction.OFFLINE, actor.id()));
    }

    @Transactional
    public void delete(long id, int expectedLockVersion, CmsPrincipal actor) {
        ContentRow row = contents.findById(id).orElseThrow(() -> ApiException.notFound("内容不存在"));
        if (row.status().isPublished()) {
            throw new ApiException(ErrorCode.REFERENCED, "已发布的内容不能直接删除，请先下线");
        }
        if (contentRefs.hasIncoming(id)) {
            throw new ApiException(ErrorCode.REFERENCED, "该内容仍被其他内容引用，请先解除引用");
        }
        int updated = contents.logicalDelete(id, expectedLockVersion);
        if (updated == 0) {
            throw new ApiException(ErrorCode.VERSION_CONFLICT, "内容已被他人修改，请刷新后重试");
        }
        mediaRefs.deleteBySource("CONTENT", id);
        contentRefs.deleteBySource("CONTENT", id);
        audit.success(actor.id(), "CONTENT_DELETE", "CONTENT", id,
                "删除 " + row.contentType().name() + "：" + text(row.draft(), "title"));
        eventPublisher.publishEvent(CmsPublishedChangeEvent.contentChanged(
                row.contentType(), id, CmsPublishedChangeEvent.ChangeAction.DELETED, actor.id()));
    }

    @Transactional
    public Map<String, Object> reorder(String contentTypeRaw, Long id, Integer targetPosition,
                                       List<Long> orderedIds, CmsPrincipal actor) {
        ContentType type = ContentType.parse(contentTypeRaw);
        List<Long> allIds = new ArrayList<>(contents.findOrderedIdsByType(type));
        if (allIds.isEmpty()) {
            return Map.of("total", 0);
        }
        if (id != null && targetPosition != null) {
            if (!allIds.remove(id)) {
                throw ApiException.notFound("目标内容不存在");
            }
            int clamped = Math.max(1, Math.min(allIds.size() + 1, targetPosition));
            allIds.add(clamped - 1, id);
        } else if (orderedIds != null && !orderedIds.isEmpty()) {
            Set<Long> subsetSet = new LinkedHashSet<>(orderedIds);
            List<Long> cleanOrdered = new ArrayList<>();
            for (Long oid : subsetSet) {
                if (allIds.contains(oid)) {
                    cleanOrdered.add(oid);
                }
            }
            if (!cleanOrdered.isEmpty()) {
                List<Integer> slots = new ArrayList<>();
                for (int i = 0; i < allIds.size(); i++) {
                    if (subsetSet.contains(allIds.get(i))) {
                        slots.add(i);
                    }
                }
                for (int i = 0; i < Math.min(slots.size(), cleanOrdered.size()); i++) {
                    allIds.set(slots.get(i), cleanOrdered.get(i));
                }
            }
        }
        for (int i = 0; i < allIds.size(); i++) {
            contents.updateSortOrder(allIds.get(i), i + 1);
        }
        audit.success(actor.id(), "CONTENT_REORDER", "CONTENT", id,
                "调整 " + type.name() + " 排序，共 " + allIds.size() + " 条");
        versionService.evictAfterCommitOrNow();
        return Map.of("total", allIds.size());
    }

    // ---------- 校验与引用 ----------

    private JsonNode validate(ContentType type, JsonNode draft, boolean forPublish, Long selfId) {
        if (draft == null || !draft.isObject()) {
            throw ApiException.validation("draft", "内容必须是 JSON 对象");
        }
        List<FieldErrorItem> errors = new ArrayList<>();
        if (type == ContentType.CUSTOMER) {
            return validateCustomer(draft, forPublish, errors);
        }

        ObjectNode normalized = objectMapper.createObjectNode();

        String title = text(draft, "title").trim();
        if (title.isEmpty()) {
            if (forPublish) {
                errors.add(new FieldErrorItem("title", "发布前必须填写标题"));
            }
        } else if (title.length() > MAX_TITLE) {
            errors.add(new FieldErrorItem("title", "标题不能超过 " + MAX_TITLE + " 字"));
        }
        normalized.put("title", title);

        String summary = text(draft, "summary").trim();
        if (summary.length() > MAX_SUMMARY) {
            errors.add(new FieldErrorItem("summary", "摘要不能超过 " + MAX_SUMMARY + " 字"));
        }
        if (forPublish && summary.isEmpty() && type != ContentType.NEWS) {
            errors.add(new FieldErrorItem("summary", "发布前必须填写摘要"));
        }
        normalized.put("summary", summary);

        String rawBody = text(draft, "bodyHtml");
        if (rawBody.length() > MAX_BODY) {
            errors.add(new FieldErrorItem("bodyHtml", "正文不能超过 " + MAX_BODY + " 字符"));
        }
        String bodyHtml = htmlSanitizer.sanitize(rawBody);
        if (bodyHtml.length() > MAX_BODY) {
            errors.add(new FieldErrorItem("bodyHtml", "正文不能超过 " + MAX_BODY + " 字符"));
        }
        if (!bodyHtml.isBlank()) {
            ObjectNode bodyCheck = objectMapper.createObjectNode();
            bodyCheck.put("bodyHtml", bodyHtml);
            for (JsonRefs.MediaRef ref : JsonRefs.mediaRefs(bodyCheck)) {
                if (!mediaExists(ref.mediaId())) {
                    errors.add(new FieldErrorItem("bodyHtml", "正文中引用的素材 #" + ref.mediaId() + " 不存在或已删除"));
                }
            }
        }
        if (forPublish && type != ContentType.PRODUCT && bodyHtml.isBlank()) {
            errors.add(new FieldErrorItem("bodyHtml", "发布前必须填写正文"));
        }
        if (!bodyHtml.isEmpty()) {
            normalized.put("bodyHtml", bodyHtml);
        }

        normalized.put("sortOrder", sortOrder(draft, errors));

        Long categoryId = longOrNull(draft.get("categoryId"));
        if (categoryId == null) {
            if (forPublish && type.requiresCategoryOnPublish()) {
                errors.add(new FieldErrorItem("categoryId", "该类型发布前必须选择分类"));
            }
        } else {
            CategoryRow category = categories.findById(categoryId).orElse(null);
            if (category == null || category.categoryType() != type) {
                errors.add(new FieldErrorItem("categoryId", "分类不存在或类型不匹配"));
            } else {
                if (forPublish && !category.status().isPublished()) {
                    errors.add(new FieldErrorItem("categoryId", "分类尚未发布，请先发布分类"));
                }
                normalized.put("categoryId", categoryId);
            }
        }

        Long coverId = mediaId(draft.get("coverMediaId"), "coverMediaId", "封面图片", errors);
        if (coverId == null && forPublish) {
            errors.add(new FieldErrorItem("coverMediaId", "发布前必须选择封面"));
        }
        if (coverId != null) {
            normalized.put("coverMediaId", coverId);
            String coverAlt = limit(text(draft, "coverAlt"), 120, "coverAlt", "封面替代文字", errors);
            normalized.put("coverAlt", coverAlt.isEmpty() ? title : coverAlt);
        }

        Long heroId = mediaId(draft.get("heroMediaId"), "heroMediaId", "主图", errors);
        if (heroId != null) {
            normalized.put("heroMediaId", heroId);
        }

        JsonNode seo = draft.get("seo");
        ObjectNode seoNode = objectMapper.createObjectNode();
        String seoTitle = seo != null ? limit(text(seo, "title"), 80, "seo.title", "SEO 标题", errors)
                : limit(text(draft, "seoTitle"), 80, "seo.title", "SEO 标题", errors);
        String seoDescription = seo != null
                ? limit(text(seo, "description"), 200, "seo.description", "SEO 描述", errors)
                : limit(text(draft, "seoDescription"), 200, "seo.description", "SEO 描述", errors);
        if (!seoTitle.isEmpty()) {
            seoNode.put("title", seoTitle);
        }
        if (!seoDescription.isEmpty()) {
            seoNode.put("description", seoDescription);
        }
        if (!seoNode.isEmpty()) {
            normalized.set("seo", seoNode);
        }

        switch (type) {
            case PRODUCT -> {
                JsonNode featSource = draft.get("features");
                if ((featSource == null || !featSource.isArray() || featSource.isEmpty())
                        && draft.get("hardwareModules") != null && draft.get("hardwareModules").isArray()) {
                    featSource = draft.get("hardwareModules");
                }
                normalized.set("features", titledItems(featSource, "features", 8, true, errors));
                normalized.set("effectMetrics", metricItems(draft.get("effectMetrics"), "effectMetrics", 6, errors));
                normalized.set("roleTabs", roleTabs(draft.get("roleTabs"), errors));
                normalized.set("terminalTools", terminalTools(draft.get("terminalTools"), errors));
                normalized.set("relatedSolutionIds",
                        refIds(draft.get("relatedSolutionIds"), "relatedSolutionIds", 6,
                                ContentType.SOLUTION, forPublish, selfId, errors));
                normalized.set("relatedCaseIds",
                        refIds(draft.get("relatedCaseIds"), "relatedCaseIds", 6,
                                ContentType.CASE, forPublish, selfId, errors));
            }
            case SOLUTION -> {
                normalized.put("industry", limit(text(draft, "industry"), 60, "industry", "所属行业", errors));
                normalized.set("pains", titledItems(draft.get("pains"), "pains", 6, false, errors));
                normalized.set("benefits", titledItems(draft.get("benefits"), "benefits", 6, false, errors));
                normalized.set("relatedProductIds",
                        refIds(draft.get("relatedProductIds"), "relatedProductIds", 6,
                                ContentType.PRODUCT, forPublish, selfId, errors));
                normalized.set("relatedCaseIds",
                        refIds(draft.get("relatedCaseIds"), "relatedCaseIds", 6,
                                ContentType.CASE, forPublish, selfId, errors));
            }
            case CASE -> {
                String customerName = limit(text(draft, "customerName"), 60,
                        "customerName", "客户名称", errors);
                if (forPublish && customerName.isBlank()) {
                    errors.add(new FieldErrorItem("customerName", "发布前必须填写客户名称"));
                }
                normalized.put("customerName", customerName);
                Long logoId = mediaId(draft.get("logoMediaId"), "logoMediaId", "客户标识", errors);
                if (logoId != null) {
                    normalized.put("logoMediaId", logoId);
                }
                normalized.put("industry", limit(text(draft, "industry"), 60, "industry", "所属行业", errors));
                String caseDisplayTime = displayTime(draft, false, errors);
                if (!caseDisplayTime.isEmpty()) {
                    normalized.put("displayTime", caseDisplayTime);
                }
                normalized.set("outcomes", metricItems(draft.get("outcomes"), "outcomes", 4, errors));
                String quoteText = limit(text(draft, "quoteText"), 300, "quoteText", "引用语", errors);
                String quoteAuthor = limit(text(draft, "quoteAuthor"), 60, "quoteAuthor", "引用人", errors);
                if (quoteText.isEmpty() != quoteAuthor.isEmpty()) {
                    errors.add(new FieldErrorItem("quoteText", "引用语与引用人需成对填写"));
                }
                if (!quoteText.isEmpty()) {
                    normalized.put("quoteText", quoteText);
                    normalized.put("quoteAuthor", quoteAuthor);
                }
                normalized.set("relatedProductIds",
                        refIds(draft.get("relatedProductIds"), "relatedProductIds", 6,
                                ContentType.PRODUCT, forPublish, selfId, errors));
                normalized.set("relatedSolutionIds",
                        refIds(draft.get("relatedSolutionIds"), "relatedSolutionIds", 6,
                                ContentType.SOLUTION, forPublish, selfId, errors));
            }
            case NEWS -> {
                normalized.put("author", limit(text(draft, "author"), 50, "author", "作者", errors));
                String displayTime = displayTime(draft, forPublish, errors);
                if (!displayTime.isEmpty()) {
                    normalized.put("displayTime", displayTime);
                }
                String sourceName = limit(text(draft, "sourceName"), 100, "sourceName", "来源名称", errors);
                String sourceUrl = externalUrl(draft.get("sourceUrl"), "sourceUrl", "来源链接", errors);
                if (!sourceUrl.isEmpty() && sourceName.isEmpty()) {
                    errors.add(new FieldErrorItem("sourceName", "填写来源链接时必须填写来源名称"));
                }
                normalized.put("sourceName", sourceName);
                if (!sourceUrl.isEmpty()) {
                    normalized.put("sourceUrl", sourceUrl);
                }
            }
            default -> {
            }
        }

        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR,
                    forPublish ? "请完善发布内容" : "请检查草稿内容", errors);
        }
        return normalized;
    }

    private JsonNode validateCustomer(JsonNode draft, boolean forPublish, List<FieldErrorItem> errors) {
        ObjectNode normalized = objectMapper.createObjectNode();
        String title = limit(text(draft, "title").trim(), 60, "title", "客户名称", errors);
        normalized.put("title", title);

        Long logoId = mediaId(draft.get("logoMediaId"), "logoMediaId", "客户 Logo", errors);
        if (logoId == null && forPublish) {
            errors.add(new FieldErrorItem("logoMediaId", "发布前必须上传客户 Logo"));
        }
        if (logoId != null) {
            normalized.put("logoMediaId", logoId);
        }
        String logoAlt = limit(text(draft, "logoAlt").trim(), 120, "logoAlt", "Logo 替代文字", errors);
        normalized.put("logoAlt", logoAlt.isEmpty() ? (title.isEmpty() ? "客户标识" : title) : logoAlt);

        String website = externalUrl(draft.get("websiteUrl"), "websiteUrl", "客户网址", errors);
        if (!website.isEmpty()) {
            normalized.put("websiteUrl", website);
        }
        normalized.put("sortOrder", sortOrder(draft, errors));

        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR,
                    forPublish ? "请完善发布内容" : "请检查草稿内容", errors);
        }
        return normalized;
    }

    private ArrayNode titledItems(JsonNode source, String field, int max, boolean withIcon,
                                  List<FieldErrorItem> errors) {
        ArrayNode result = objectMapper.createArrayNode();
        if (source == null || source.isNull()) {
            return result;
        }
        if (!source.isArray()) {
            errors.add(new FieldErrorItem(field, "格式不正确"));
            return result;
        }
        if (source.size() > max) {
            errors.add(new FieldErrorItem(field, "最多 " + max + " 条"));
        }
        for (int i = 0; i < Math.min(source.size(), max); i++) {
            JsonNode item = source.get(i);
            String path = field + "[" + i + "]";
            if (item == null || !item.isObject()) {
                errors.add(new FieldErrorItem(path, "格式不正确"));
                continue;
            }
            ObjectNode node = objectMapper.createObjectNode();
            String itemTitle = limit(text(item, "title"), 40, path + ".title", "标题", errors);
            if (itemTitle.isEmpty()) {
                errors.add(new FieldErrorItem(path + ".title", "请填写标题"));
            }
            node.put("title", itemTitle);
            String tag = limit(text(item, "tag"), 30, path + ".tag", "标签", errors);
            if (!tag.isEmpty()) {
                node.put("tag", tag);
            }
            node.put("description",
                    limit(text(item, "description"), 300, path + ".description", "说明", errors));
            if (withIcon) {
                Long iconId = mediaId(item.get("iconMediaId"), path + ".iconMediaId", "图标", errors);
                if (iconId != null) {
                    node.put("iconMediaId", iconId);
                }
            }
            result.add(node);
        }
        return result;
    }

    private ArrayNode metricItems(JsonNode source, String field, int max, List<FieldErrorItem> errors) {
        ArrayNode result = objectMapper.createArrayNode();
        if (source == null || source.isNull()) {
            return result;
        }
        if (!source.isArray()) {
            errors.add(new FieldErrorItem(field, "格式不正确"));
            return result;
        }
        if (source.size() > max) {
            errors.add(new FieldErrorItem(field, "最多 " + max + " 条"));
        }
        for (int i = 0; i < Math.min(source.size(), max); i++) {
            JsonNode item = source.get(i);
            String path = field + "[" + i + "]";
            if (item == null || !item.isObject()) {
                errors.add(new FieldErrorItem(path, "格式不正确"));
                continue;
            }
            ObjectNode node = objectMapper.createObjectNode();
            String value = limit(text(item, "displayValue"), 24, path + ".displayValue", "数值", errors);
            String label = limit(text(item, "label"), 60, path + ".label", "指标名称", errors);
            if (value.isEmpty() || label.isEmpty()) {
                errors.add(new FieldErrorItem(path, "数值与名称都必须填写"));
            }
            node.put("displayValue", value);
            node.put("label", label);
            result.add(node);
        }
        return result;
    }

    private ArrayNode roleTabs(JsonNode source, List<FieldErrorItem> errors) {
        ArrayNode result = objectMapper.createArrayNode();
        if (source == null || source.isNull() || !source.isArray()) {
            return result;
        }
        for (int i = 0; i < Math.min(source.size(), 6); i++) {
            JsonNode item = source.get(i);
            if (item == null || !item.isObject()) continue;
            String path = "roleTabs[" + i + "]";
            String role = limit(text(item, "role"), 30, path + ".role", "角色名称", errors);
            if (role.isEmpty()) continue;
            ObjectNode node = objectMapper.createObjectNode();
            node.put("role", role);
            node.put("headline", limit(text(item, "headline"), 120, path + ".headline", "角色核心价值", errors));
            ArrayNode bullets = objectMapper.createArrayNode();
            JsonNode bNode = item.get("bullets");
            if (bNode != null && bNode.isArray()) {
                for (int j = 0; j < Math.min(bNode.size(), 8); j++) {
                    String b = bNode.get(j) != null ? bNode.get(j).asString().trim() : "";
                    if (!b.isEmpty()) {
                        bullets.add(limit(b, 150, path + ".bullets[" + j + "]", "价值要点", errors));
                    }
                }
            }
            node.set("bullets", bullets);
            result.add(node);
        }
        return result;
    }

    private ArrayNode terminalTools(JsonNode source, List<FieldErrorItem> errors) {
        ArrayNode result = objectMapper.createArrayNode();
        if (source == null || source.isNull() || !source.isArray()) {
            return result;
        }
        for (int i = 0; i < Math.min(source.size(), 6); i++) {
            JsonNode item = source.get(i);
            if (item == null || !item.isObject()) continue;
            String path = "terminalTools[" + i + "]";
            String name = limit(text(item, "name"), 40, path + ".name", "终端工具名称", errors);
            if (name.isEmpty()) continue;
            ObjectNode node = objectMapper.createObjectNode();
            node.put("name", name);
            node.put("badge", limit(text(item, "badge"), 24, path + ".badge", "终端类型角标", errors));
            node.put("description", limit(text(item, "description"), 200, path + ".description", "终端说明", errors));
            result.add(node);
        }
        return result;
    }

    private ArrayNode refIds(JsonNode source, String field, int max, ContentType expected,
                             boolean forPublish, Long selfId, List<FieldErrorItem> errors) {
        ArrayNode result = objectMapper.createArrayNode();
        if (source == null || source.isNull()) {
            return result;
        }
        if (!source.isArray()) {
            errors.add(new FieldErrorItem(field, "格式不正确"));
            return result;
        }
        if (source.size() > max) {
            errors.add(new FieldErrorItem(field, "最多关联 " + max + " 项"));
        }
        List<Long> seen = new ArrayList<>();
        for (int i = 0; i < Math.min(source.size(), max); i++) {
            Long id = longOrNull(source.get(i));
            String path = field + "[" + i + "]";
            if (id == null) {
                errors.add(new FieldErrorItem(path, "内容 ID 不合法"));
                continue;
            }
            if (seen.contains(id)) {
                errors.add(new FieldErrorItem(path, "同一内容不能重复关联"));
                continue;
            }
            if (selfId != null && id.equals(selfId)) {
                errors.add(new FieldErrorItem(path, "不能关联自身"));
                continue;
            }
            seen.add(id);
            ContentRow target = contents.findById(id).orElse(null);
            if (target == null) {
                errors.add(new FieldErrorItem(path, "关联的内容不存在"));
                continue;
            }
            if (target.contentType() != expected) {
                errors.add(new FieldErrorItem(path, "关联内容类型不匹配"));
                continue;
            }
            if (forPublish && !target.status().isPublished()) {
                errors.add(new FieldErrorItem(path, "关联内容尚未发布"));
                continue;
            }
            result.add(id);
        }
        return result;
    }

    private int sortOrder(JsonNode draft, List<FieldErrorItem> errors) {
        JsonNode node = draft.get("sortOrder");
        if (node == null || node.isNull()) {
            return 100;
        }
        if (!node.canConvertToInt() || node.asInt() < 0 || node.asInt() > 9999) {
            errors.add(new FieldErrorItem("sortOrder", "排序值需在 0 到 9999 之间"));
            return 100;
        }
        return node.asInt();
    }

    private String displayTime(JsonNode draft, boolean forPublish, List<FieldErrorItem> errors) {
        String raw = text(draft, "displayTime").trim();
        if (raw.isEmpty()) {
            if (forPublish) {
                errors.add(new FieldErrorItem("displayTime", "新闻必须填写展示日期"));
            }
            return "";
        }
        try {
            LocalDate date = LocalDate.parse(raw.substring(0, Math.min(10, raw.length())));
            if (date.isAfter(LocalDate.now(BUSINESS_ZONE))) {
                errors.add(new FieldErrorItem("displayTime", "展示日期不能晚于今天，首版不支持定时发布"));
                return "";
            }
            return date.toString();
        } catch (DateTimeParseException ex) {
            errors.add(new FieldErrorItem("displayTime", "日期格式需为 yyyy-MM-dd"));
            return "";
        }
    }

    private Long mediaId(JsonNode node, String path, String label, List<FieldErrorItem> errors) {
        Long id = longOrNull(node);
        if (id == null) {
            return null;
        }
        if (!mediaExists(id)) {
            errors.add(new FieldErrorItem(path, label + "不存在"));
            return null;
        }
        return id;
    }

    private String externalUrl(JsonNode node, String path, String label, List<FieldErrorItem> errors) {
        if (node == null || node.isNull()) {
            return "";
        }
        String url = node.asString().trim();
        if (url.isEmpty()) {
            return "";
        }
        String lower = url.toLowerCase();
        if ((!lower.startsWith("http://") && !lower.startsWith("https://")) || url.length() > 500) {
            errors.add(new FieldErrorItem(path, label + "必须是 http/https 完整地址"));
            return "";
        }
        return url;
    }

    private String limit(String value, int max, String path, String label, List<FieldErrorItem> errors) {
        if (value.length() > max) {
            errors.add(new FieldErrorItem(path, label + "不能超过 " + max + " 字"));
        }
        return value;
    }

    private void replaceDraftRefs(String sourceKind, long sourceId, JsonNode draft) {
        List<MediaRefRepository.MediaRefRow> mediaRows = JsonRefs.mediaRefs(draft).stream()
                .map(ref -> new MediaRefRepository.MediaRefRow(ref.mediaId(), ref.path()))
                .toList();
        mediaRefs.replaceStage(sourceKind, sourceId, "DRAFT", mediaRows);

        List<ContentRefRepository.RefRow> contentRows = JsonRefs.contentRefs(draft).stream()
                .map(ref -> new ContentRefRepository.RefRow(ref.contentId(), ref.path()))
                .toList();
        contentRefs.replaceStage(sourceKind, sourceId, "DRAFT", contentRows);
    }

    private boolean mediaExists(long id) {
        try {
            mediaService.require(id);
            return true;
        } catch (ApiException ex) {
            return false;
        }
    }

    private LocalDateTime displayTimeOf(JsonNode normalized) {
        String raw = text(normalized, "displayTime");
        return raw.isEmpty() ? null : LocalDate.parse(raw.substring(0, Math.min(10, raw.length()))).atStartOfDay();
    }

    private PublicationStatus parseStatus(String raw) {
        try {
            return PublicationStatus.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            throw ApiException.validation("publicationStatus", "状态不合法");
        }
    }

    /**
     * 草稿预览视图：复用与公开详情一致的归一化、清洗与字段结构，
     * 并将正文中受控图片地址转换为后台鉴权地址 /api/admin/media/{id}/file。
     */
    public Map<String, Object> previewView(long id) {
        ContentRow row = contents.findById(id)
                .orElseThrow(() -> ApiException.notFound("内容不存在"));
        JsonNode draft = row.draft() == null ? objectMapper.createObjectNode() : row.draft();

        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", String.valueOf(row.id()));
        view.put("contentType", row.contentType().name());
        view.put("status", row.status().name());
        view.put("draftVersion", row.draftVersion());
        view.put("publishedVersion", row.publishedVersion());
        view.put("hasUnpublishedChanges", row.hasUnpublishedChanges());
        view.put("title", text(draft, "title"));
        view.put("summary", text(draft, "summary"));

        String rawHtml = htmlSanitizer.sanitize(text(draft, "bodyHtml"));
        String adminPreviewHtml = rawHtml.replaceAll(
                "/api/public/media/(\\d+)", "/api/admin/media/$1/file");
        view.put("bodyHtml", adminPreviewHtml);

        view.put("cover", previewMedia(draft.get("coverMediaId"), text(draft, "coverAlt")));
        view.put("logo", previewMedia(draft.get("logoMediaId"), text(draft, "logoAlt")));
        view.put("hero", previewMedia(draft.get("heroMediaId"), text(draft, "title")));

        Long catId = longOrNull(draft.get("categoryId"));
        view.put("categoryId", catId == null ? null : String.valueOf(catId));
        view.put("categoryName", catId == null ? null
                : categories.findById(catId).map(CategoryRow::draftName).orElse(null));

        for (String field : List.of("features", "effectMetrics", "roleTabs", "terminalTools",
                "outcomes", "pains", "benefits", "quoteText", "quoteAuthor",
                "customerName", "industry", "displayTime", "author", "sourceName", "sourceUrl", "seo")) {
            JsonNode value = draft.get(field);
            if (value != null && !value.isNull()) {
                view.put(field, value);
            }
        }

        List<Map<String, Object>> relatedCases = new ArrayList<>();
        List<Map<String, Object>> relatedProducts = new ArrayList<>();
        List<Map<String, Object>> relatedSolutions = new ArrayList<>();
        List<Map<String, Object>> related = new ArrayList<>();
        for (JsonRefs.ContentRef ref : JsonRefs.contentRefs(draft)) {
            contents.findPublishedById(ref.contentId()).ifPresent(target -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", String.valueOf(target.id()));
                item.put("contentType", target.contentType().name());
                item.put("title", text(target.published(), "title"));
                item.put("summary", text(target.published(), "summary"));
                related.add(item);
                switch (target.contentType()) {
                    case CASE -> relatedCases.add(item);
                    case PRODUCT -> relatedProducts.add(item);
                    case SOLUTION -> relatedSolutions.add(item);
                    default -> {
                    }
                }
            });
        }
        view.put("related", related);
        view.put("relatedCases", relatedCases);
        view.put("relatedProducts", relatedProducts);
        view.put("relatedSolutions", relatedSolutions);
        return view;
    }

    private Map<String, Object> previewMedia(JsonNode node, String alt) {
        Long mediaId = longOrNull(node);
        if (mediaId == null) {
            return null;
        }
        try {
            var media = mediaService.require(mediaId);
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("id", String.valueOf(mediaId));
            view.put("url", "/api/admin/media/" + mediaId + "/file");
            view.put("width", media.width());
            view.put("height", media.height());
            view.put("type", media.mediaType());
            view.put("alt", alt == null ? "" : alt);
            return view;
        } catch (ApiException ex) {
            return null;
        }
    }

    private ContentView toView(ContentRow row, Map<Long, CategoryRow> categoryMap) {
        String draftTitle = text(row.draft(), "title");
        String pubTitle = row.publishedTitle();
        String primaryTitle = !draftTitle.isBlank() ? draftTitle : (pubTitle != null ? pubTitle : "");
        if (row.contentType() == ContentType.CUSTOMER && primaryTitle.isBlank()) {
            primaryTitle = "客户标识 #" + row.id();
        }

        Long draftCatId = row.draft() == null ? null : longOrNull(row.draft().get("categoryId"));
        Long pubCatId = row.publishedCategoryId();
        Long effectiveCatId = draftCatId != null ? draftCatId : pubCatId;

        String draftCategoryName = resolveCategoryName(draftCatId, categoryMap, true);
        String publishedCategoryName = resolveCategoryName(pubCatId, categoryMap, false);
        String primaryCategoryName = draftCategoryName != null ? draftCategoryName : publishedCategoryName;

        int draftSort = row.draft() == null ? 100 : intOrDefault(row.draft().get("sortOrder"), 100);
        String draftDisplayTime = text(row.draft(), "displayTime");
        String pubDisplayTime = row.publishedDisplayTime() == null ? null
                : row.publishedDisplayTime().toLocalDate().toString();

        return new ContentView(
                String.valueOf(row.id()),
                row.contentType().name(),
                primaryTitle,
                pubTitle,
                row.status().name(),
                row.draftVersion(),
                row.publishedVersion(),
                row.lockVersion(),
                row.hasUnpublishedChanges(),
                effectiveCatId == null ? null : String.valueOf(effectiveCatId),
                primaryCategoryName,
                pubCatId == null ? null : String.valueOf(pubCatId),
                publishedCategoryName,
                draftSort,
                !draftDisplayTime.isBlank() ? draftDisplayTime : pubDisplayTime,
                row.publishedAt() == null ? null : row.publishedAt().atOffset(ZoneOffset.UTC).toString(),
                coverMediaId(row),
                row.updatedAt() == null ? null : row.updatedAt().atOffset(ZoneOffset.UTC).toString()
        );
    }

    private String resolveCategoryName(Long catId, Map<Long, CategoryRow> map, boolean preferDraft) {
        if (catId == null) return null;
        CategoryRow cat = map.containsKey(catId) ? map.get(catId) : categories.findById(catId).orElse(null);
        if (cat == null) return null;
        if (preferDraft) {
            return cat.draftName() != null && !cat.draftName().isBlank() ? cat.draftName() : cat.publishedName();
        }
        return cat.publishedName() != null && !cat.publishedName().isBlank() ? cat.publishedName() : cat.draftName();
    }

    private String coverMediaId(ContentRow row) {
        String field = row.contentType() == ContentType.CUSTOMER ? "logoMediaId" : "coverMediaId";
        JsonNode draftValue = row.draft() == null ? null : row.draft().get(field);
        if (draftValue != null && !draftValue.isNull()) {
            return draftValue.asString();
        }
        JsonNode publishedValue = row.published() == null ? null : row.published().get(field);
        return publishedValue == null || publishedValue.isNull() ? null : publishedValue.asString();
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
        if (node.isNumber()) {
            long val = node.asLong();
            return val > 0 ? val : null;
        }
        String raw = node.asString().trim();
        return raw.matches("^\\d{1,18}$") ? Long.parseLong(raw) : null;
    }

    private int intOrDefault(JsonNode node, int fallback) {
        return node != null && node.canConvertToInt() ? node.asInt() : fallback;
    }

    public record ContentView(
            String id,
            String contentType,
            String title,
            String publishedTitle,
            String status,
            int draftVersion,
            Integer publishedVersion,
            int lockVersion,
            boolean hasUnpublishedChanges,
            String categoryId,
            String categoryName,
            String publishedCategoryId,
            String publishedCategoryName,
            int sortOrder,
            String displayTime,
            String publishedAt,
            String coverMediaId,
            String updatedAt
    ) {
    }

    public record ContentDetailView(
            ContentView content,
            JsonNode draft,
            JsonNode published
    ) {
    }
}
