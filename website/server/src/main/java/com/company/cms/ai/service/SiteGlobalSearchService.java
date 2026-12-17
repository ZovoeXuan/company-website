package com.company.cms.ai.service;

import com.company.cms.content.ContentRepository;
import com.company.cms.content.ContentRow;
import com.company.cms.content.ContentType;
import com.company.cms.site.SiteConfigKey;
import com.company.cms.site.SiteConfigRepository;
import com.company.cms.site.SiteConfigRow;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 实时全站已发布公开内容检索：
 * 硬性安全约束——仅查询 deleted = 0 AND publication_status = 'PUBLISHED' AND published_json IS NOT NULL，
 * 绝不读取 draft_json、OFFLINE、deleted、cms_lead、sys_user 或 sys_audit_log。
 */
@Service
public class SiteGlobalSearchService {

    private static final int MAX_EXCERPT_CHARS = 420;
    private static final Pattern ARABIC_LIMIT_PATTERN = Pattern.compile("(?:最近|最新|前|推荐|列出|查看|给我)?\\s*(10|[1-9])\\s*(?:条|个|篇|项|款|家)?");
    private static final Map<String, Integer> CN_NUMERALS = Map.ofEntries(
            Map.entry("一", 1), Map.entry("二", 2), Map.entry("两", 2),
            Map.entry("三", 3), Map.entry("四", 4), Map.entry("五", 5),
            Map.entry("六", 6), Map.entry("七", 7), Map.entry("八", 8),
            Map.entry("九", 9), Map.entry("十", 10)
    );
    private static final List<String> NEWS_INTENT_KEYWORDS = List.of(
            "新闻", "资讯", "动态", "最新消息", "近期消息"
    );
    private static final List<String> PRODUCT_INTENT_KEYWORDS = List.of(
            "有哪些产品", "产品列表", "全部产品", "所有产品", "核心产品", "产品清单", "产品介绍"
    );
    private static final List<String> CASE_INTENT_KEYWORDS = List.of(
            "有哪些案例", "客户案例", "标杆案例", "案例列表", "全部案例", "成功案例"
    );
    private static final List<String> CONTACT_INTENT_KEYWORDS = List.of(
            "联系方式", "联系电话", "电话", "地址", "邮箱", "怎么联系", "如何联系", "客服电话", "公司地址"
    );

    private final ContentRepository contentRepository;
    private final SiteConfigRepository siteConfigRepository;
    private final CmsKnowledgeSyncService syncService;

    public SiteGlobalSearchService(ContentRepository contentRepository,
                                   SiteConfigRepository siteConfigRepository,
                                   CmsKnowledgeSyncService syncService) {
        this.contentRepository = contentRepository;
        this.siteConfigRepository = siteConfigRepository;
        this.syncService = syncService;
    }

    public List<KbRetrievalService.RetrievedChunk> search(String query, Set<String> scopes, int limit, double minScore) {
        if (query == null || query.isBlank() || scopes == null || scopes.isEmpty() || limit <= 0) {
            return List.of();
        }
        String cleanedQuery = query.trim();
        Map<String, KbRetrievalService.RetrievedChunk> directMerged = new LinkedHashMap<>();
        int requestedLimit = parseRequestedLimit(cleanedQuery, 5, 10);

        if (scopes.contains("NEWS") && matchesAny(cleanedQuery, NEWS_INTENT_KEYWORDS)) {
            collectDirectNews(requestedLimit, minScore, directMerged);
        }
        if (scopes.contains("PRODUCT") && matchesAny(cleanedQuery, PRODUCT_INTENT_KEYWORDS)) {
            collectDirectProducts(Math.max(requestedLimit, 8), minScore, directMerged);
        }
        if (scopes.contains("CASE") && matchesAny(cleanedQuery, CASE_INTENT_KEYWORDS)) {
            collectDirectCases(Math.max(requestedLimit, 6), minScore, directMerged);
        }
        if (scopes.contains("CONTACT") && matchesAny(cleanedQuery, CONTACT_INTENT_KEYWORDS)) {
            collectDirectContact(minScore, directMerged);
        }

        List<KbRetrievalService.RetrievedChunk> candidates = new ArrayList<>();

        if (scopes.contains("PRODUCT")) {
            collectContentCandidates(cleanedQuery, ContentType.PRODUCT, "产品能力", minScore, candidates);
            collectContentCandidates(cleanedQuery, ContentType.SOLUTION, "解决方案", minScore, candidates);
        }
        if (scopes.contains("CASE")) {
            collectContentCandidates(cleanedQuery, ContentType.CASE, "客户案例", minScore, candidates);
        }
        if (scopes.contains("NEWS")) {
            collectContentCandidates(cleanedQuery, ContentType.NEWS, "新闻动态", minScore, candidates);
        }
        if (scopes.contains("SERVICE_PAGE")) {
            collectServicePageCandidates(cleanedQuery, minScore, candidates);
        }
        if (scopes.contains("ABOUT")) {
            SiteConfigRow about = siteConfigRepository.find(SiteConfigKey.ABOUT).orElse(null);
            if (about != null && about.status().isPublished() && about.published() != null) {
                String body = syncService.renderAboutMarkdown(about.published());
                scoreAndAdd(cleanedQuery, "关于鑫链科技", "公司介绍", "ABOUT", "DEFAULT",
                        "", body, minScore, candidates);
            }
        }
        if (scopes.contains("CONTACT")) {
            SiteConfigRow contact = siteConfigRepository.find(SiteConfigKey.CONTACT).orElse(null);
            if (contact != null && contact.status().isPublished() && contact.published() != null) {
                String body = syncService.renderContactMarkdown(contact.published());
                scoreAndAdd(cleanedQuery, "联系鑫链科技", "公司介绍", "CONTACT", "DEFAULT",
                        "", body, minScore, candidates);
            }
        }

        for (KbRetrievalService.RetrievedChunk c : candidates) {
            String key = c.sourceContentType() + ":" + c.sourceContentId();
            directMerged.merge(key, c, (a, b) -> a.score() >= b.score() ? a : b);
        }

        List<KbRetrievalService.RetrievedChunk> finalResults = new ArrayList<>(directMerged.values());
        finalResults.sort(Comparator.comparingDouble(KbRetrievalService.RetrievedChunk::score).reversed());
        int cap = Math.max(limit, Math.min(10, directMerged.size()));
        return finalResults.size() > cap ? finalResults.subList(0, cap) : finalResults;
    }

    public static int parseRequestedLimit(String query, int defaultVal, int max) {
        if (query == null || query.isBlank()) {
            return defaultVal;
        }
        Matcher m = ARABIC_LIMIT_PATTERN.matcher(query);
        if (m.find()) {
            try {
                int val = Integer.parseInt(m.group(1));
                return Math.max(1, Math.min(max, val));
            } catch (NumberFormatException ignored) {
            }
        }
        for (Map.Entry<String, Integer> entry : CN_NUMERALS.entrySet()) {
            String cn = entry.getKey();
            if (query.contains(cn + "条") || query.contains(cn + "个")
                    || query.contains(cn + "篇") || query.contains(cn + "项")
                    || query.contains("前" + cn) || query.contains("最近" + cn)
                    || query.contains("最新" + cn)) {
                return Math.max(1, Math.min(max, entry.getValue()));
            }
        }
        return defaultVal;
    }

    private static boolean matchesAny(String query, List<String> keywords) {
        for (String kw : keywords) {
            if (query.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private void collectDirectNews(int n, double minScore, Map<String, KbRetrievalService.RetrievedChunk> out) {
        List<ContentRow> rows = contentRepository.findPublished(ContentType.NEWS, null, null, true, 0, n);
        List<ContentRow> valid = new ArrayList<>();
        for (ContentRow r : rows) {
            if (r != null && r.published() != null && r.status().isPublished() && !r.deleted()) {
                valid.add(r);
            }
        }
        valid.sort((a, b) -> {
            LocalDateTime ta = effectiveNewsTime(a);
            LocalDateTime tb = effectiveNewsTime(b);
            if (ta != null && tb != null) {
                int cmp = tb.compareTo(ta);
                if (cmp != 0) return cmp;
            } else if (ta != null) {
                return -1;
            } else if (tb != null) {
                return 1;
            }
            return Long.compare(b.id(), a.id());
        });

        for (int i = 0; i < valid.size(); i++) {
            ContentRow row = valid.get(i);
            String title = nonBlank(row.publishedTitle(), text(row.published(), "title"));
            String dateStr = resolveNewsDate(row);
            String summary = text(row.published(), "summary");
            String body = syncService.renderContentMarkdown(ContentType.NEWS, row.published(), title);
            StringBuilder snippet = new StringBuilder();
            if (!dateStr.isBlank()) {
                snippet.append("发布日期：").append(dateStr).append('\n');
            }
            snippet.append("标题：").append(title).append('\n');
            if (!summary.isBlank()) {
                snippet.append("摘要：").append(summary).append('\n');
            }
            if (body != null && !body.isBlank()) {
                String cleanBody = body.length() > 240 ? body.substring(0, 240) + "…" : body;
                snippet.append(cleanBody);
            }
            double score = Math.max(minScore, Math.round((0.96 - i * 0.01) * 1000.0) / 1000.0);
            addDirectHit("NEWS", String.valueOf(row.id()), title, "新闻动态",
                    dateStr.isBlank() ? title : dateStr + " · " + title,
                    snippet.toString().trim(), score, out);
        }
    }

    private void collectDirectProducts(int n, double minScore, Map<String, KbRetrievalService.RetrievedChunk> out) {
        List<ContentRow> rows = contentRepository.findPublished(ContentType.PRODUCT, null, null, false, 0, n);
        int idx = 0;
        for (ContentRow row : rows) {
            if (row == null || row.published() == null || !row.status().isPublished() || row.deleted()) {
                continue;
            }
            String title = nonBlank(row.publishedTitle(), text(row.published(), "title"));
            String summary = text(row.published(), "summary");
            StringBuilder snippet = new StringBuilder();
            snippet.append("产品名称：").append(title).append('\n');
            if (!summary.isBlank()) {
                snippet.append("核心简介：").append(summary);
            }
            double score = Math.max(minScore, Math.round((0.95 - idx * 0.01) * 1000.0) / 1000.0);
            addDirectHit("PRODUCT", String.valueOf(row.id()), title, "产品能力",
                    title, snippet.toString().trim(), score, out);
            idx++;
        }
    }

    private void collectDirectCases(int n, double minScore, Map<String, KbRetrievalService.RetrievedChunk> out) {
        List<ContentRow> rows = contentRepository.findPublished(ContentType.CASE, null, null, false, 0, n);
        int idx = 0;
        for (ContentRow row : rows) {
            if (row == null || row.published() == null || !row.status().isPublished() || row.deleted()) {
                continue;
            }
            String title = nonBlank(row.publishedTitle(), text(row.published(), "title"));
            String customerName = text(row.published(), "customerName");
            String industry = text(row.published(), "industry");
            String summary = text(row.published(), "summary");
            StringBuilder snippet = new StringBuilder();
            snippet.append("案例标题：").append(title).append('\n');
            if (!customerName.isBlank()) snippet.append("客户名称：").append(customerName).append('\n');
            if (!industry.isBlank()) snippet.append("所属行业：").append(industry).append('\n');
            if (!summary.isBlank()) snippet.append("项目成效：").append(summary);
            double score = Math.max(minScore, Math.round((0.95 - idx * 0.01) * 1000.0) / 1000.0);
            addDirectHit("CASE", String.valueOf(row.id()), title, "客户案例",
                    title, snippet.toString().trim(), score, out);
            idx++;
        }
    }

    private void collectDirectContact(double minScore, Map<String, KbRetrievalService.RetrievedChunk> out) {
        SiteConfigRow contact = siteConfigRepository.find(SiteConfigKey.CONTACT).orElse(null);
        if (contact == null || !contact.status().isPublished() || contact.published() == null) {
            return;
        }
        String body = syncService.renderContactMarkdown(contact.published());
        if (body == null || body.isBlank()) {
            return;
        }
        double score = Math.max(minScore, 0.96);
        addDirectHit("CONTACT", "DEFAULT", "联系鑫链科技", "公司介绍",
                "官方联系方式", body, score, out);
    }

    private void addDirectHit(String sourceType, String sourceId, String title, String categoryTag,
                              String heading, String excerpt, double score,
                              Map<String, KbRetrievalService.RetrievedChunk> out) {
        long syntheticId = -Math.abs((long) (sourceType + ":" + sourceId).hashCode());
        if (syntheticId == 0) syntheticId = -1L;
        KbRetrievalService.RetrievedChunk chunk = new KbRetrievalService.RetrievedChunk(
                syntheticId, syntheticId, title, "CMS_SYNC", categoryTag,
                sourceType, sourceId, heading, excerpt,
                score, 0.0, 0.0, 1.0, "LIVE_SITE"
        );
        out.merge(sourceType + ":" + sourceId, chunk, (a, b) -> a.score() >= b.score() ? a : b);
    }

    private static LocalDateTime effectiveNewsTime(ContentRow row) {
        if (row.publishedDisplayTime() != null) return row.publishedDisplayTime();
        return row.publishedAt();
    }

    private static String resolveNewsDate(ContentRow row) {
        if (row.publishedDisplayTime() != null) {
            return row.publishedDisplayTime().toLocalDate().toString();
        }
        String dt = text(row.published(), "displayTime");
        if (!dt.isBlank()) {
            return dt.length() >= 10 ? dt.substring(0, 10) : dt;
        }
        if (row.publishedAt() != null) {
            return row.publishedAt().toLocalDate().toString();
        }
        return "";
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.isObject()) return "";
        JsonNode v = node.get(field);
        return v == null || v.isNull() ? "" : v.asString().trim();
    }

    private static String nonBlank(String first, String fallback) {
        return first != null && !first.isBlank() ? first : (fallback == null ? "" : fallback);
    }

    private void collectContentCandidates(String query, ContentType type, String categoryTag,
                                          double minScore, List<KbRetrievalService.RetrievedChunk> out) {
        List<ContentRow> rows = contentRepository.findPublished(type, null, null, false, 0, 100);
        for (ContentRow row : rows) {
            if (row.published() == null || !row.status().isPublished() || row.deleted()) {
                continue;
            }
            String title = row.publishedTitle() != null && !row.publishedTitle().isBlank()
                    ? row.publishedTitle() : type.name() + " #" + row.id();
            String body = syncService.renderContentMarkdown(type, row.published(), title);
            scoreAndAdd(query, title, categoryTag, type.name(), String.valueOf(row.id()),
                    title, body, minScore, out);
        }
    }

    private void collectServicePageCandidates(String query, double minScore,
                                              List<KbRetrievalService.RetrievedChunk> out) {
        SiteConfigRow site = siteConfigRepository.find(SiteConfigKey.SITE).orElse(null);
        if (site == null || !site.status().isPublished() || site.published() == null) {
            return;
        }
        JsonNode servicePages = site.published().get("servicePages");
        if (servicePages == null || !servicePages.isObject()) {
            return;
        }
        for (Map.Entry<String, JsonNode> entry : servicePages.properties()) {
            String slug = entry.getKey();
            JsonNode sp = entry.getValue();
            if (sp == null || !sp.isObject()) continue;
            String title = CmsKnowledgeSyncService.resolveServicePageTitle(slug, sp);
            String body = syncService.renderServicePageMarkdown(title, sp);
            scoreAndAdd(query, title, "数字供应链专题", "SERVICE_PAGE", slug,
                    title, body, minScore, out);
        }
    }

    private void scoreAndAdd(String query, String title, String categoryTag,
                             String sourceType, String sourceId, String heading,
                             String fullBody, double minScore, List<KbRetrievalService.RetrievedChunk> out) {
        if (fullBody == null || fullBody.isBlank()) {
            return;
        }
        double titleScore = KbRetrievalService.computeKeywordOverlap(query, title);
        double bodyScore = KbRetrievalService.computeKeywordOverlap(query, fullBody);
        double score = Math.min(1.0, titleScore * 0.55 + bodyScore * 0.65);
        if (score < minScore) {
            return;
        }
        String excerpt = fullBody.length() > MAX_EXCERPT_CHARS
                ? fullBody.substring(0, MAX_EXCERPT_CHARS) + "…"
                : fullBody;
        long syntheticId = -Math.abs((long) (sourceType + ":" + sourceId).hashCode());
        if (syntheticId == 0) syntheticId = -1L;

        out.add(new KbRetrievalService.RetrievedChunk(
                syntheticId,
                syntheticId,
                title,
                "CMS_SYNC",
                categoryTag,
                sourceType,
                sourceId,
                heading,
                excerpt,
                Math.round(score * 1000.0) / 1000.0,
                0.0,
                0.0,
                Math.round(bodyScore * 1000.0) / 1000.0,
                "LIVE_SITE"
        ));
    }
}
