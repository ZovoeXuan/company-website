package com.company.cms.revision;

import com.company.cms.auth.CmsPrincipal;
import com.company.cms.common.ApiException;
import com.company.cms.content.CategoryRepository;
import com.company.cms.content.CategoryRow;
import com.company.cms.content.ContentRepository;
import com.company.cms.content.ContentRow;
import com.company.cms.content.ContentService;
import com.company.cms.content.ContentType;
import com.company.cms.content.PublicationStatus;
import com.company.cms.site.SiteConfigKey;
import com.company.cms.site.SiteConfigRepository;
import com.company.cms.site.SiteConfigRow;
import com.company.cms.site.SiteConfigService;
import com.company.cms.system.RoleCode;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class RevisionService {

    private static final List<SiteConfigKey> CONFIG_ORDER = List.of(
            SiteConfigKey.HOME,
            SiteConfigKey.NAVIGATION,
            SiteConfigKey.SITE,
            SiteConfigKey.ABOUT,
            SiteConfigKey.CONTACT,
            SiteConfigKey.PRIVACY
    );

    private final RevisionRepository revisions;
    private final SiteConfigRepository siteConfigs;
    private final SiteConfigService siteConfigService;
    private final ContentRepository contents;
    private final ContentService contentService;
    private final CategoryRepository categories;

    public RevisionService(RevisionRepository revisions,
                           SiteConfigRepository siteConfigs,
                           SiteConfigService siteConfigService,
                           ContentRepository contents,
                           ContentService contentService,
                           CategoryRepository categories) {
        this.revisions = revisions;
        this.siteConfigs = siteConfigs;
        this.siteConfigService = siteConfigService;
        this.contents = contents;
        this.contentService = contentService;
        this.categories = categories;
    }

    public Map<String, Object> listRevisions(String targetKindRaw, String targetKey, Long targetId) {
        String kind = targetKindRaw == null ? "" : targetKindRaw.trim().toUpperCase(Locale.ROOT);
        if ("CONFIG".equals(kind)) {
            if (targetKey == null || targetKey.isBlank()) {
                throw ApiException.validation("targetKey", "配置标识不能为空");
            }
            SiteConfigKey key = SiteConfigKey.parse(targetKey);
            SiteConfigRow row = siteConfigs.find(key)
                    .orElseThrow(() -> ApiException.notFound("配置不存在"));
            List<RevisionRow> prev = revisions.findPreviousThree("CONFIG", row.id(), row.publishedVersion());

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("targetKind", "CONFIG");
            resp.put("targetKey", key.name());
            resp.put("targetId", String.valueOf(row.id()));
            resp.put("targetTitle", configLabel(key));
            resp.put("currentPublishedVersion", row.publishedVersion());
            resp.put("currentDraftVersion", row.draftVersion());
            resp.put("items", prev.stream().map(this::toRevisionItem).toList());
            return resp;
        }
        if ("CONTENT".equals(kind)) {
            if (targetId == null || targetId <= 0) {
                throw ApiException.validation("targetId", "内容 ID 不能为空");
            }
            ContentRow row = contents.findById(targetId)
                    .orElseThrow(() -> ApiException.notFound("内容不存在"));
            List<RevisionRow> prev = revisions.findPreviousThree("CONTENT", row.id(), row.publishedVersion());

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("targetKind", "CONTENT");
            resp.put("targetKey", row.contentType().name());
            resp.put("targetId", String.valueOf(row.id()));
            resp.put("targetTitle", contentTitle(row));
            resp.put("currentPublishedVersion", row.publishedVersion());
            resp.put("currentDraftVersion", row.draftVersion());
            resp.put("items", prev.stream().map(this::toRevisionItem).toList());
            return resp;
        }
        throw ApiException.validation("targetKind", "targetKind 必须是 CONFIG 或 CONTENT");
    }

    public Map<String, Object> restoreRevision(long revisionId, boolean alsoPublish, CmsPrincipal actor) {
        RevisionRow row = revisions.findById(revisionId)
                .orElseThrow(() -> ApiException.notFound("历史版本不存在"));
        if (alsoPublish && (actor == null || actor.roleCode() != RoleCode.ADMIN)) {
            throw ApiException.forbidden("仅管理员可将历史版本直接上线");
        }
        if ("CONFIG".equals(row.targetKind())) {
            SiteConfigKey key = SiteConfigKey.parse(row.targetKey());
            siteConfigService.restoreFromSnapshot(key, row.snapshot(), row.versionNo(), alsoPublish, actor);
        } else if ("CONTENT".equals(row.targetKind())) {
            contentService.restoreFromSnapshot(row.targetId(), row.snapshot(), row.versionNo(), alsoPublish, actor);
        } else {
            throw ApiException.validation("targetKind", "不支持的快照类型");
        }
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("restored", true);
        resp.put("targetKind", row.targetKind());
        resp.put("targetKey", row.targetKey());
        resp.put("targetId", String.valueOf(row.targetId()));
        resp.put("fromVersion", row.versionNo());
        resp.put("published", alsoPublish);
        return resp;
    }

    public Map<String, Object> listAllDrafts() {
        Map<SiteConfigKey, SiteConfigRow> allConfigMap = siteConfigs.findAllMap();
        Map<Long, Integer> configVersions = new LinkedHashMap<>();
        for (SiteConfigKey key : CONFIG_ORDER) {
            SiteConfigRow row = allConfigMap.get(key);
            if (row != null) {
                configVersions.put(row.id(), row.publishedVersion());
            }
        }
        Map<Long, Integer> configRevCounts = revisions.countPreviousByKind("CONFIG", configVersions);

        List<Map<String, Object>> configs = new ArrayList<>();
        List<Map<String, Object>> pendingConfigs = new ArrayList<>();
        for (SiteConfigKey key : CONFIG_ORDER) {
            SiteConfigRow row = allConfigMap.get(key);
            if (row == null) continue;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("key", key.name());
            item.put("label", configLabel(key));
            item.put("adminPath", configAdminPath(key));
            item.put("status", row.status().name());
            item.put("draftVersion", row.draftVersion());
            item.put("publishedVersion", row.publishedVersion());
            item.put("lockVersion", row.lockVersion());
            item.put("hasUnpublishedChanges", row.hasUnpublishedChanges());
            item.put("publishedAt", row.publishedAt() == null ? null
                    : row.publishedAt().atOffset(ZoneOffset.UTC).toString());
            item.put("revisionCount", configRevCounts.getOrDefault(row.id(), 0));
            configs.add(item);
            if (row.hasUnpublishedChanges()) {
                pendingConfigs.add(item);
            }
        }

        List<ContentRow> activeContents = contents.findActiveRecent(100);
        Map<Long, Integer> contentVersions = new LinkedHashMap<>();
        for (ContentRow row : activeContents) {
            contentVersions.put(row.id(), row.publishedVersion());
        }
        Map<Long, Integer> contentRevCounts = revisions.countPreviousByKind("CONTENT", contentVersions);

        List<Map<String, Object>> pendingContents = new ArrayList<>();
        List<Map<String, Object>> publishedContents = new ArrayList<>();
        for (ContentRow row : activeContents) {
            Map<String, Object> item = new LinkedHashMap<>();
            String slug = contentSlug(row.contentType());
            item.put("id", String.valueOf(row.id()));
            item.put("contentType", row.contentType().name());
            item.put("typeLabel", contentTypeLabel(row.contentType()));
            item.put("slug", slug);
            item.put("title", contentTitle(row));
            item.put("adminPath", "/contents/" + slug + "/" + row.id() + "/edit");
            item.put("status", row.status().name());
            item.put("draftVersion", row.draftVersion());
            item.put("publishedVersion", row.publishedVersion());
            item.put("lockVersion", row.lockVersion());
            item.put("hasUnpublishedChanges", row.hasUnpublishedChanges());
            item.put("updatedAt", row.updatedAt() == null ? null
                    : row.updatedAt().atOffset(ZoneOffset.UTC).toString());
            item.put("publishedAt", row.publishedAt() == null ? null
                    : row.publishedAt().atOffset(ZoneOffset.UTC).toString());
            item.put("revisionCount", contentRevCounts.getOrDefault(row.id(), 0));

            if (row.hasUnpublishedChanges()) {
                pendingContents.add(item);
            }
            if (row.status() == PublicationStatus.PUBLISHED && publishedContents.size() < 40) {
                publishedContents.add(item);
            }
        }

        List<Map<String, Object>> pendingCategories = new ArrayList<>();
        for (ContentType type : List.of(ContentType.CASE, ContentType.NEWS)) {
            for (CategoryRow cat : categories.findPage(type, null, 0, 100)) {
                if (!cat.hasUnpublishedChanges()) continue;
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", String.valueOf(cat.id()));
                item.put("categoryType", cat.categoryType().name());
                item.put("name", cat.draftName() != null && !cat.draftName().isBlank()
                        ? cat.draftName() : (cat.publishedName() != null ? cat.publishedName() : ""));
                item.put("publishedName", cat.publishedName());
                item.put("status", cat.status().name());
                item.put("draftVersion", cat.draftVersion());
                item.put("publishedVersion", cat.publishedVersion());
                item.put("lockVersion", cat.lockVersion());
                item.put("hasUnpublishedChanges", true);
                pendingCategories.add(item);
            }
        }

        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("pendingConfigs", pendingConfigs.size());
        counts.put("pendingContents", pendingContents.size());
        counts.put("pendingCategories", pendingCategories.size());
        counts.put("totalPending", pendingConfigs.size() + pendingContents.size() + pendingCategories.size());

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("configs", configs);
        resp.put("pendingConfigs", pendingConfigs);
        resp.put("pendingContents", pendingContents);
        resp.put("publishedContents", publishedContents);
        resp.put("pendingCategories", pendingCategories);
        resp.put("counts", counts);
        return resp;
    }

    private Map<String, Object> toRevisionItem(RevisionRow r) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", String.valueOf(r.id()));
        item.put("targetKind", r.targetKind());
        item.put("targetId", String.valueOf(r.targetId()));
        item.put("targetKey", r.targetKey());
        item.put("versionNo", r.versionNo());
        item.put("title", r.title() == null ? "" : r.title());
        item.put("publishedByName", r.publishedByName());
        item.put("publishedAt", r.publishedAt() == null ? null
                : r.publishedAt().atOffset(ZoneOffset.UTC).toString());
        item.put("summary", summarizeSnapshot(r));
        item.put("snapshot", r.snapshot());
        return item;
    }

    private String summarizeSnapshot(RevisionRow r) {
        JsonNode snap = r.snapshot();
        if (snap == null || !snap.isObject()) {
            return "快照版本 v" + r.versionNo();
        }
        if ("CONTENT".equals(r.targetKind())) {
            String title = text(snap, "title");
            String summary = text(snap, "summary");
            if (!title.isBlank() && !summary.isBlank()) {
                return title + " · " + truncate(summary, 60);
            }
            if (!title.isBlank()) {
                return title;
            }
            if ("CUSTOMER".equals(r.targetKey())) {
                String logoId = text(snap, "logoMediaId");
                return logoId.isBlank() ? "纯 Logo 客户标识" : "纯 Logo 客户标识（素材 #" + logoId + "）";
            }
            return "内容快照 v" + r.versionNo();
        }
        return switch (r.targetKey()) {
            case "HOME" -> {
                int heroCount = arraySize(snap.path("hero").path("items"));
                int svcCount = arraySize(snap.path("services").path("groups"));
                boolean marquee = snap.path("customers").path("marqueeEnabled").asBoolean(false);
                yield "首屏轮播 " + heroCount + " 项 · 核心产品 " + svcCount + " 组"
                        + (marquee ? " · 客户标识横向流动" : " · 客户标识静态平铺");
            }
            case "NAVIGATION" -> "顶栏导航 " + arraySize(snap.path("items")) + " 项 · 巨型菜单 "
                    + arraySize(snap.path("megaColumns")) + " 列";
            case "SITE" -> {
                String name = text(snap, "siteName");
                int footerCount = arraySize(snap.path("footerGroups"));
                yield (name.isBlank() ? "站点配置" : name) + " · 页脚分组 " + footerCount + " 组";
            }
            case "ABOUT" -> {
                String headline = text(snap, "heroTitle");
                int jobs = arraySize(snap.path("jobOpenings"));
                int offices = arraySize(snap.path("offices"));
                yield (headline.isBlank() ? "关于我们" : truncate(headline, 28))
                        + " · 网点 " + offices + " 个 · 岗位 " + jobs + " 个";
            }
            case "CONTACT" -> {
                String phone = text(snap, "phone");
                boolean enabled = snap.path("formEnabled").asBoolean(false);
                yield "电话 " + (phone.isBlank() ? "未填" : phone) + " · 表单" + (enabled ? "已开启" : "已关闭");
            }
            case "PRIVACY" -> {
                String title = text(snap, "title");
                String updated = text(snap, "updatedAt");
                yield (title.isBlank() ? "隐私说明" : title) + (updated.isBlank() ? "" : " · 更新于 " + updated);
            }
            default -> "配置快照 v" + r.versionNo();
        };
    }

    public static String configLabel(SiteConfigKey key) {
        return switch (key) {
            case HOME -> "官网首页";
            case NAVIGATION -> "顶栏导航与下拉菜单";
            case SITE -> "品牌标识、页脚与服务页";
            case ABOUT -> "关于我们";
            case CONTACT -> "联系我们与在线留资";
            case PRIVACY -> "隐私说明协议";
        };
    }

    private static String configAdminPath(SiteConfigKey key) {
        return switch (key) {
            case HOME -> "/home";
            case NAVIGATION -> "/settings/navigation";
            case SITE -> "/settings/site";
            case ABOUT -> "/pages/about";
            case CONTACT -> "/pages/contact";
            case PRIVACY -> "/pages/privacy";
        };
    }

    private static String contentSlug(ContentType type) {
        return switch (type) {
            case PRODUCT -> "products";
            case SOLUTION -> "solutions";
            case CASE -> "cases";
            case NEWS -> "news";
            case CUSTOMER -> "customers";
        };
    }

    private static String contentTypeLabel(ContentType type) {
        return switch (type) {
            case PRODUCT -> "核心产品";
            case SOLUTION -> "解决方案";
            case CASE -> "客户案例";
            case NEWS -> "新闻中心";
            case CUSTOMER -> "客户标识";
        };
    }

    private static String contentTitle(ContentRow row) {
        String draftTitle = text(row.draft(), "title");
        String pubTitle = row.publishedTitle();
        String title = !draftTitle.isBlank() ? draftTitle : (pubTitle != null ? pubTitle : "");
        if (row.contentType() == ContentType.CUSTOMER && title.isBlank()) {
            return "客户标识 #" + row.id();
        }
        return title.isBlank() ? "未命名内容 #" + row.id() : title;
    }

    private static int arraySize(JsonNode node) {
        return node != null && node.isArray() ? node.size() : 0;
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.isObject()) return "";
        JsonNode val = node.get(field);
        return val == null || val.isNull() ? "" : val.asString().trim();
    }

    private static String truncate(String raw, int max) {
        if (raw == null) return "";
        return raw.length() <= max ? raw : raw.substring(0, max) + "…";
    }
}
