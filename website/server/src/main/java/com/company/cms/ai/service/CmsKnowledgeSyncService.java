package com.company.cms.ai.service;

import com.company.cms.ai.repository.AiKbChunkRepository;
import com.company.cms.ai.repository.AiKbDocumentRepository;
import com.company.cms.ai.repository.AiKbDocumentRow;
import com.company.cms.auth.CmsPrincipal;
import com.company.cms.content.ContentRepository;
import com.company.cms.content.ContentRow;
import com.company.cms.content.ContentType;
import com.company.cms.site.SiteConfigKey;
import com.company.cms.site.SiteConfigRepository;
import com.company.cms.site.SiteConfigRow;
import com.company.cms.system.AuditLogService;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 一键同步已发布 CMS 内容至 AI 知识库：
 * 严格遵循红线——仅同步 publication_status = 'PUBLISHED' AND deleted = 0 的内容，
 * 并自动禁用/清理已下线或已删除源内容对应的同步文档。
 */
@Service
public class CmsKnowledgeSyncService {

    public static final Map<String, String> SERVICE_PAGE_TITLES = Map.of(
            "supply-chain", "打造数字供应链体系",
            "top-design", "数字供应链顶层方案设计",
            "paperless", "端到端无纸化落地实施",
            "visual", "全链路可视化协同能力",
            "iot-sensing", "物联网感知与设备健康监控",
            "in-transit-tracking", "在途全程跟踪与异常预警",
            "digitization", "企业级数智化底座",
            "energy-monitoring", "工厂园区能耗监测与碳排管理",
            "data-decision", "智能数据分析与运营决策"
    );

    public static String resolveServicePageTitle(String slug, JsonNode sp) {
        String t = nonBlank(text(sp, "pageTitle"), "");
        if (t.isBlank() && sp != null && sp.get("hero") != null) {
            t = text(sp.get("hero"), "title");
        }
        if (t.isBlank()) {
            t = text(sp, "heroTitle");
        }
        if (t.isBlank()) {
            t = SERVICE_PAGE_TITLES.getOrDefault(slug, slug);
        }
        return t;
    }

    private final ContentRepository contents;
    private final SiteConfigRepository siteConfigs;
    private final AiKbDocumentRepository documents;
    private final AiKbChunkRepository chunks;
    private final KbDocumentService documentService;
    private final AuditLogService audit;

    public CmsKnowledgeSyncService(ContentRepository contents,
                                   SiteConfigRepository siteConfigs,
                                   AiKbDocumentRepository documents,
                                   AiKbChunkRepository chunks,
                                   KbDocumentService documentService,
                                   AuditLogService audit) {
        this.contents = contents;
        this.siteConfigs = siteConfigs;
        this.documents = documents;
        this.chunks = chunks;
        this.documentService = documentService;
        this.audit = audit;
    }

    @Transactional
    public Map<String, Object> syncAll(CmsPrincipal actor) {
        Long actorId = actor == null ? null : actor.id();
        Set<String> activeSourceKeys = new HashSet<>();
        int syncedCount = 0;
        int disabledCount = 0;

        for (ContentType type : List.of(ContentType.PRODUCT, ContentType.SOLUTION, ContentType.CASE, ContentType.NEWS)) {
            List<ContentRow> rows = contents.findPublished(type, null, null, false, 0, 200);
            for (ContentRow row : rows) {
                String sourceKey = type.name() + ":" + row.id();
                String title = nonBlank(row.publishedTitle(), type.name() + " #" + row.id());
                String body = renderContentMarkdown(type, row.published(), title);
                if (body.isBlank()) continue;
                upsertSyncedDoc(sourceKey, type.name(), String.valueOf(row.id()), title,
                        categoryLabel(type), body, actorId);
                activeSourceKeys.add(sourceKey);
                syncedCount++;
            }
        }

        // Sync published SERVICE_PAGE entries from SITE.published_json.servicePages
        SiteConfigRow site = siteConfigs.find(SiteConfigKey.SITE).orElse(null);
        if (site != null && site.status().isPublished() && site.published() != null) {
            JsonNode servicePages = site.published().get("servicePages");
            if (servicePages != null && servicePages.isObject()) {
                for (Map.Entry<String, JsonNode> entry : servicePages.properties()) {
                    String slug = entry.getKey();
                    JsonNode sp = entry.getValue();
                    if (sp == null || !sp.isObject()) continue;
                    String sourceKey = "SERVICE_PAGE:" + slug;
                    String title = resolveServicePageTitle(slug, sp);
                    String body = renderServicePageMarkdown(title, sp);
                    if (body.isBlank()) continue;
                    upsertSyncedDoc(sourceKey, "SERVICE_PAGE", slug, title,
                            "数字供应链专题", body, actorId);
                    activeSourceKeys.add(sourceKey);
                    syncedCount++;
                }
            }
        }

        // Sync ABOUT
        SiteConfigRow about = siteConfigs.find(SiteConfigKey.ABOUT).orElse(null);
        if (about != null && about.status().isPublished() && about.published() != null) {
            String sourceKey = "ABOUT:DEFAULT";
            String body = renderAboutMarkdown(about.published());
            if (!body.isBlank()) {
                upsertSyncedDoc(sourceKey, "ABOUT", "DEFAULT", "关于鑫链科技", "公司介绍", body, actorId);
                activeSourceKeys.add(sourceKey);
                syncedCount++;
            }
        }

        // Sync CONTACT
        SiteConfigRow contact = siteConfigs.find(SiteConfigKey.CONTACT).orElse(null);
        if (contact != null && contact.status().isPublished() && contact.published() != null) {
            String sourceKey = "CONTACT:DEFAULT";
            String body = renderContactMarkdown(contact.published());
            if (!body.isBlank()) {
                upsertSyncedDoc(sourceKey, "CONTACT", "DEFAULT", "联系鑫链科技", "公司介绍", body, actorId);
                activeSourceKeys.add(sourceKey);
                syncedCount++;
            }
        }

        // Disable & soft-delete stale CMS_SYNC docs whose source went offline or deleted
        List<AiKbDocumentRow> existing = documents.findAllActiveCmsSync();
        for (AiKbDocumentRow doc : existing) {
            if (doc.sourceKey() == null || !activeSourceKeys.contains(doc.sourceKey())) {
                documents.disableAndSoftDeleteById(doc.id(), actorId);
                chunks.deleteByDocumentId(doc.id());
                disabledCount++;
            }
        }

        if (actor != null) {
            audit.success(actor.id(), "AI_KB_SYNC_CMS", "AI_KB_DOC", null,
                    "同步已发布 CMS 知识文档 " + syncedCount + " 篇，清理失效 " + disabledCount + " 篇");
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("syncedCount", syncedCount);
        result.put("disabledCount", disabledCount);
        result.put("activeSourceCount", activeSourceKeys.size());
        return result;
    }

    @Transactional
    public void syncSingleContent(ContentType type, long contentId, Long actorId) {
        if (type == null || type == ContentType.CUSTOMER) {
            return;
        }
        ContentRow row = contents.findPublishedById(contentId)
                .filter(r -> r.contentType() == type)
                .orElse(null);
        if (row == null) {
            disableSingleContent(type, contentId, actorId);
            return;
        }
        String sourceKey = type.name() + ":" + row.id();
        String title = nonBlank(row.publishedTitle(), type.name() + " #" + row.id());
        String body = renderContentMarkdown(type, row.published(), title);
        if (body.isBlank()) {
            disableSingleContent(type, contentId, actorId);
            return;
        }
        upsertSyncedDoc(sourceKey, type.name(), String.valueOf(row.id()), title,
                categoryLabel(type), body, actorId);
    }

    @Transactional
    public void disableSingleContent(ContentType type, long contentId, Long actorId) {
        if (type == null) return;
        String sourceKey = type.name() + ":" + contentId;
        documents.findBySourceKeyIncludingDeleted(sourceKey).ifPresent(doc -> {
            if (!doc.deleted() || doc.enabled()) {
                documents.disableAndSoftDeleteById(doc.id(), actorId);
            }
            chunks.deleteByDocumentId(doc.id());
        });
    }

    @Transactional
    public void syncSiteConfigKey(SiteConfigKey key, Long actorId) {
        if (key == null) return;
        if (key == SiteConfigKey.SITE) {
            SiteConfigRow site = siteConfigs.find(SiteConfigKey.SITE).orElse(null);
            Set<String> activeSlugs = new HashSet<>();
            if (site != null && site.status().isPublished() && site.published() != null) {
                JsonNode servicePages = site.published().get("servicePages");
                if (servicePages != null && servicePages.isObject()) {
                    for (Map.Entry<String, JsonNode> entry : servicePages.properties()) {
                        String slug = entry.getKey();
                        JsonNode sp = entry.getValue();
                        if (sp == null || !sp.isObject()) continue;
                        String sourceKey = "SERVICE_PAGE:" + slug;
                        String title = resolveServicePageTitle(slug, sp);
                        String body = renderServicePageMarkdown(title, sp);
                        if (body.isBlank()) continue;
                        upsertSyncedDoc(sourceKey, "SERVICE_PAGE", slug, title,
                                "数字供应链专题", body, actorId);
                        activeSlugs.add(sourceKey);
                    }
                }
            }
            for (AiKbDocumentRow doc : documents.findAllActiveCmsSync()) {
                if ("SERVICE_PAGE".equals(doc.sourceContentType())
                        && (doc.sourceKey() == null || !activeSlugs.contains(doc.sourceKey()))) {
                    documents.disableAndSoftDeleteById(doc.id(), actorId);
                    chunks.deleteByDocumentId(doc.id());
                }
            }
        } else if (key == SiteConfigKey.ABOUT) {
            SiteConfigRow about = siteConfigs.find(SiteConfigKey.ABOUT).orElse(null);
            if (about != null && about.status().isPublished() && about.published() != null) {
                String body = renderAboutMarkdown(about.published());
                if (!body.isBlank()) {
                    upsertSyncedDoc("ABOUT:DEFAULT", "ABOUT", "DEFAULT", "关于鑫链科技", "公司介绍", body, actorId);
                }
            }
        } else if (key == SiteConfigKey.CONTACT) {
            SiteConfigRow contact = siteConfigs.find(SiteConfigKey.CONTACT).orElse(null);
            if (contact != null && contact.status().isPublished() && contact.published() != null) {
                String body = renderContactMarkdown(contact.published());
                if (!body.isBlank()) {
                    upsertSyncedDoc("CONTACT:DEFAULT", "CONTACT", "DEFAULT", "联系鑫链科技", "公司介绍", body, actorId);
                }
            }
        }
    }

    private void upsertSyncedDoc(String sourceKey, String sourceType, String sourceId,
                                 String title, String categoryTag, String body, Long actorId) {
        String safeTitle = title.length() > 160 ? title.substring(0, 160) : title;
        AiKbDocumentRow existing = documents.findBySourceKeyIncludingDeleted(sourceKey).orElse(null);
        long docId;
        if (existing == null) {
            docId = documents.insert(safeTitle, "CMS_SYNC", categoryTag, sourceKey, sourceType, sourceId,
                    body, true, actorId);
        } else {
            documents.reactivateCmsSync(existing.id(), safeTitle, categoryTag, body, actorId);
            docId = existing.id();
        }
        documentService.rebuildChunks(docId, body);
    }

    public String renderContentMarkdown(ContentType type, JsonNode json, String title) {
        if (json == null || !json.isObject()) return "";
        StringBuilder sb = new StringBuilder();
        sb.append("## ").append(title).append('\n');
        String summary = text(json, "summary");
        if (!summary.isBlank()) {
            sb.append(summary).append("\n\n");
        }
        if (type == ContentType.CASE) {
            appendLine(sb, "客户名称", text(json, "customerName"));
            appendLine(sb, "所属行业", text(json, "industry"));
            appendLine(sb, "实施时间", text(json, "displayTime"));
        }
        String bodyText = stripHtml(text(json, "bodyHtml"));
        if (!bodyText.isBlank()) {
            sb.append('\n').append(bodyText);
        }
        return sb.toString().trim();
    }

    public String renderServicePageMarkdown(String title, JsonNode sp) {
        StringBuilder sb = new StringBuilder();
        sb.append("## ").append(title).append('\n');
        JsonNode hero = sp.get("hero");
        String subtitle = nonBlank(hero != null ? text(hero, "subtitle") : "", text(sp, "heroSubtitle"));
        if (!subtitle.isBlank()) {
            sb.append(subtitle).append("\n\n");
        }
        String seoDesc = text(sp, "seoDescription");
        if (!seoDesc.isBlank() && !seoDesc.equals(subtitle)) {
            sb.append(seoDesc).append("\n\n");
        }
        if (hero != null) {
            String note = text(hero, "note");
            if (!note.isBlank()) {
                sb.append(note).append("\n\n");
            }
            JsonNode badges = hero.get("badges");
            if (badges != null && badges.isArray() && !badges.isEmpty()) {
                appendArrayTitles(sb, badges, "核心特色");
            }
        }
        JsonNode cardGrid = sp.get("cardGrid");
        if (cardGrid != null && cardGrid.isObject()) {
            String heading = nonBlank(text(cardGrid, "heading"), "核心能力矩阵");
            JsonNode items = cardGrid.get("items");
            if (items != null && items.isArray() && !items.isEmpty()) {
                sb.append("\n### ").append(heading).append('\n');
                for (JsonNode item : items) {
                    if (item == null || !item.isObject()) continue;
                    String t = text(item, "title");
                    String d = text(item, "description");
                    if (!t.isBlank() || !d.isBlank()) {
                        sb.append("- ").append(t);
                        if (!d.isBlank()) sb.append("：").append(d);
                        sb.append('\n');
                    }
                    JsonNode bullets = item.get("bullets");
                    if (bullets != null && bullets.isArray()) {
                        for (JsonNode b : bullets) {
                            if (b != null && b.isString() && !b.asString().isBlank()) {
                                sb.append("  - ").append(b.asString().trim()).append('\n');
                            }
                        }
                    }
                }
            }
        }
        JsonNode overview = sp.get("overviewBanner");
        if (overview != null && overview.isObject()) {
            String oh = text(overview, "heading");
            if (!oh.isBlank()) sb.append("\n### ").append(oh).append('\n');
            JsonNode lines = overview.get("lines");
            if (lines != null && lines.isArray()) {
                for (JsonNode l : lines) {
                    if (l != null && l.isString() && !l.asString().isBlank()) {
                        sb.append("- ").append(l.asString().trim()).append('\n');
                    }
                }
            }
        }
        JsonNode splits = sp.get("splits");
        if (splits != null && splits.isArray()) {
            for (JsonNode s : splits) {
                if (s == null || !s.isObject()) continue;
                String st = text(s, "title");
                if (!st.isBlank()) sb.append("\n### ").append(st).append('\n');
                JsonNode lines = s.get("lines");
                if (lines != null && lines.isArray()) {
                    for (JsonNode l : lines) {
                        if (l != null && l.isString() && !l.asString().isBlank()) {
                            sb.append("- ").append(l.asString().trim()).append('\n');
                        }
                    }
                }
            }
        }
        JsonNode valueGrid = sp.get("valueGrid5");
        if (valueGrid != null && valueGrid.isObject()) {
            String vh = nonBlank(text(valueGrid, "heading"), "核心业务价值");
            JsonNode items = valueGrid.get("items");
            if (items != null && items.isArray() && !items.isEmpty()) {
                sb.append("\n### ").append(vh).append('\n');
                for (JsonNode item : items) {
                    if (item == null || !item.isObject()) continue;
                    String t = text(item, "title");
                    if (!t.isBlank()) sb.append("- ").append(t);
                    JsonNode lines = item.get("lines");
                    if (lines != null && lines.isArray() && !lines.isEmpty()) {
                        StringBuilder ls = new StringBuilder();
                        for (JsonNode l : lines) {
                            if (l != null && l.isString() && !l.asString().isBlank()) {
                                if (!ls.isEmpty()) ls.append("；");
                                ls.append(l.asString().trim());
                            }
                        }
                        if (!ls.isEmpty()) sb.append("：").append(ls);
                    }
                    sb.append('\n');
                }
            }
        }
        JsonNode advList = sp.get("advantagesList");
        if (advList != null && advList.isObject()) {
            appendArrayTitles(sb, advList.get("items"), nonBlank(text(advList, "heading"), "核心保障优势"));
        }
        appendArrayTitles(sb, sp.get("highlights"), "核心亮点");
        appendArrayTitles(sb, sp.get("painPoints"), "行业痛点");
        appendArrayTitles(sb, sp.get("capabilities"), "核心能力");
        appendArrayTitles(sb, sp.get("values"), "业务价值");
        appendArrayTitles(sb, sp.get("advantages"), "保障优势");
        JsonNode modules = sp.get("modules");
        if (modules != null && modules.isArray()) {
            for (JsonNode m : modules) {
                String mt = text(m, "title");
                String md = stripHtml(text(m, "description"));
                if (!mt.isBlank() || !md.isBlank()) {
                    sb.append("\n### ").append(mt).append('\n').append(md).append('\n');
                }
            }
        }
        return sb.toString().trim();
    }

    public String renderAboutMarkdown(JsonNode about) {
        StringBuilder sb = new StringBuilder();
        sb.append("## 关于鑫链科技\n");
        appendLine(sb, "公司标语", text(about, "heroTitle"));
        appendLine(sb, "副标题", text(about, "heroSubtitle"));
        String intro = stripHtml(text(about, "intro"));
        if (!intro.isBlank()) sb.append('\n').append(intro).append('\n');
        String body = stripHtml(text(about, "bodyHtml"));
        if (!body.isBlank()) sb.append('\n').append(body).append('\n');
        JsonNode milestones = about.get("milestones");
        if (milestones != null && milestones.isArray() && !milestones.isEmpty()) {
            sb.append("\n### 发展历程\n");
            for (JsonNode ms : milestones) {
                String year = text(ms, "year");
                String title = text(ms, "title");
                String desc = text(ms, "description");
                if (!year.isBlank() || !title.isBlank()) {
                    sb.append("- ").append(year).append(' ').append(title);
                    if (!desc.isBlank()) sb.append("：").append(desc);
                    sb.append('\n');
                }
            }
        }
        JsonNode offices = about.get("offices");
        if (offices != null && offices.isArray() && !offices.isEmpty()) {
            sb.append("\n### 全国办公网点\n");
            for (JsonNode o : offices) {
                String city = text(o, "city");
                String addr = text(o, "address");
                String phone = text(o, "phone");
                if (!city.isBlank()) {
                    sb.append("- ").append(city);
                    if (!addr.isBlank()) sb.append("，地址：").append(addr);
                    if (!phone.isBlank()) sb.append("，电话：").append(phone);
                    sb.append('\n');
                }
            }
        }
        return sb.toString().trim();
    }

    public String renderContactMarkdown(JsonNode contact) {
        StringBuilder sb = new StringBuilder();
        sb.append("## 联系鑫链科技\n");
        appendLine(sb, "公司名称", text(contact, "companyName"));
        appendLine(sb, "联系电话", text(contact, "phone"));
        appendLine(sb, "联系邮箱", text(contact, "email"));
        appendLine(sb, "公司地址", text(contact, "address"));
        appendLine(sb, "服务时间", nonBlank(text(contact, "serviceHours"), text(contact, "hours")));
        return sb.toString().trim();
    }

    private void appendArrayTitles(StringBuilder sb, JsonNode arr, String sectionTitle) {
        if (arr == null || !arr.isArray() || arr.isEmpty()) return;
        sb.append("\n### ").append(sectionTitle).append('\n');
        for (JsonNode item : arr) {
            if (item == null || !item.isObject()) continue;
            String t = nonBlank(text(item, "title"), text(item, "label"));
            String d = nonBlank(text(item, "description"), text(item, "desc"));
            if (!t.isBlank() || !d.isBlank()) {
                sb.append("- ").append(t);
                if (!d.isBlank()) sb.append("：").append(d);
                sb.append('\n');
            }
        }
    }

    private static void appendLine(StringBuilder sb, String label, String val) {
        if (val != null && !val.isBlank()) {
            sb.append("- ").append(label).append("：").append(val).append('\n');
        }
    }

    private static String categoryLabel(ContentType type) {
        return switch (type) {
            case PRODUCT -> "产品能力";
            case SOLUTION -> "解决方案";
            case CASE -> "客户案例";
            case NEWS -> "新闻动态";
            default -> "其他";
        };
    }

    private static String stripHtml(String html) {
        if (html == null || html.isBlank()) return "";
        return Jsoup.parse(html).text().replaceAll("\\s+", " ").trim();
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.isObject()) return "";
        JsonNode val = node.get(field);
        return val == null || val.isNull() ? "" : val.asString().trim();
    }

    private static String nonBlank(String first, String fallback) {
        return first != null && !first.isBlank() ? first : (fallback == null ? "" : fallback);
    }
}
