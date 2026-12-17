package com.company.cms.ai.service;

import com.company.cms.ai.config.AiProperties;
import com.company.cms.ai.dto.AiChatStreamRequest;
import com.company.cms.ai.dto.AiFeedbackRequest;
import com.company.cms.ai.dto.AiPlaygroundRequest;
import com.company.cms.ai.dto.AiToFaqRequest;
import com.company.cms.ai.repository.AiChatLogRepository;
import com.company.cms.ai.repository.AiChatLogRow;
import com.company.cms.ai.repository.AiKbChunkRepository;
import com.company.cms.auth.CmsPrincipal;
import com.company.cms.common.ApiException;
import com.company.cms.common.ErrorCode;
import com.company.cms.common.PageQuery;
import com.company.cms.common.PageResult;
import com.company.cms.content.ContentRepository;
import com.company.cms.content.ContentRow;
import com.company.cms.content.ContentType;
import com.company.cms.site.SiteConfigKey;
import com.company.cms.site.SiteConfigRepository;
import com.company.cms.site.SiteConfigRow;
import com.company.cms.system.AuditLogService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AI 流式对话核心：SSE 事件编排、防幻觉推荐卡片二次校验、超纲拒答、意向留资引导与匿名日志沉淀。
 */
@Service
public class AiChatService {

    private static final Logger log = LoggerFactory.getLogger(AiChatService.class);
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]");
    private static final List<String> OUT_OF_SCOPE_KEYWORDS = List.of(
            "财务报税", "代账", "报税", "税务筹划", "会计做账", "股票", "炒股", "理财", "买彩票", "写小说",
            "算命", "天气预报", "订外卖", "餐饮小程序", "电商零售小程序", "直播带货"
    );
    private static final List<String> LEAD_INTENT_KEYWORDS = List.of(
            "报价", "多少钱", "价格", "费用", "预约", "演示", "联系", "合作", "poc", "试用", "方案咨询", "实施周期", "电话"
    );
    private static final List<String> BROWSE_INTENT_KEYWORDS = List.of(
            "自由浏览", "原版官网", "浏览官网", "完整官网", "逛官网", "自己看资料", "进入官网"
    );
    private static final Pattern FOLLOW_UP_CHOICE_PATTERN = Pattern.compile(
            "^(第?[一二三四五六七八九十1-9]个?|选[1-9]|展开|继续|详细|说说.*|详细讲讲.*)$"
    );
    private static final Pattern NUMERIC_CHOICE_PATTERN = Pattern.compile("^(?:第|选)?([1-9])(?:个)?$");
    private static final List<String> CONTEXT_OVERFLOW_MARKERS = List.of(
            "context_length_exceeded", "maximum context length", "context window",
            "too many tokens", "token limit", "prompt is too long",
            "input is too long", "exceeds the context"
    );

    private final AiProperties properties;
    private final AiAgentConfigService configService;
    private final AiModelProviderService providerService;
    private final AiProtocolClient protocolClient;
    private final KbRetrievalService retrievalService;
    private final SiteGlobalSearchService siteGlobalSearchService;
    private final ContentRepository contentRepository;
    private final SiteConfigRepository siteConfigRepository;
    private final AiChatLogRepository chatLogRepository;
    private final AiKbChunkRepository chunkRepository;
    private final KbDocumentService kbDocumentService;
    private final AiRateLimiter rateLimiter;
    private final AuditLogService audit;
    private final ObjectMapper objectMapper;

    public AiChatService(AiProperties properties,
                         AiAgentConfigService configService,
                         AiModelProviderService providerService,
                         AiProtocolClient protocolClient,
                         KbRetrievalService retrievalService,
                         SiteGlobalSearchService siteGlobalSearchService,
                         ContentRepository contentRepository,
                         SiteConfigRepository siteConfigRepository,
                         AiChatLogRepository chatLogRepository,
                         AiKbChunkRepository chunkRepository,
                         KbDocumentService kbDocumentService,
                         AiRateLimiter rateLimiter,
                         AuditLogService audit,
                         ObjectMapper objectMapper) {
        this.properties = properties;
        this.configService = configService;
        this.providerService = providerService;
        this.protocolClient = protocolClient;
        this.retrievalService = retrievalService;
        this.siteGlobalSearchService = siteGlobalSearchService;
        this.contentRepository = contentRepository;
        this.siteConfigRepository = siteConfigRepository;
        this.chatLogRepository = chatLogRepository;
        this.chunkRepository = chunkRepository;
        this.kbDocumentService = kbDocumentService;
        this.rateLimiter = rateLimiter;
        this.audit = audit;
        this.objectMapper = objectMapper;
    }

    public SseEmitter streamPublicChat(AiChatStreamRequest request, String clientIp) {
        if (!rateLimiter.allow(clientIp, properties.getRateLimit().getIpPerMinute())) {
            throw new ApiException(ErrorCode.RATE_LIMITED, "提问过于频繁，请稍后再试");
        }
        String message = sanitizeQuery(request == null ? null : request.message());
        if (message.isEmpty()) {
            throw ApiException.validation("message", "请输入您的问题");
        }
        String sessionId = sanitizeSessionId(request.sessionId());
        List<AiChatStreamRequest.HistoryTurn> history = sanitizeHistory(request.history());

        SseEmitter emitter = new SseEmitter(60_000L);
        CompletableFuture.runAsync(() -> executeStream(emitter, sessionId, message, history, clientIp));
        return emitter;
    }

    private void executeStream(SseEmitter emitter, String sessionId, String query,
                               List<AiChatStreamRequest.HistoryTurn> history, String clientIp) {
        long start = System.currentTimeMillis();
        JsonNode cfgNode = configService.effectivePublishedJson();
        AiProtocolClient.ProtocolConfig protocolCfg = providerService.resolveEffectiveConfig(cfgNode);
        String fallbackMsg = text(cfgNode, "fallbackMessage",
                "感谢咨询！您提到的需求超出鑫链科技当前核心业务范围（数字供应链管理系统、智慧仓储运输、W300 智能手表与 AI 声纹质检）。");

        String replyText = "";
        String hitStatus = "HIT";
        List<KbRetrievalService.RetrievedChunk> matched = List.of();
        List<Map<String, Object>> cards = List.of();

        try {
            sendEvent(emitter, "status", Map.of(
                    "phase", "thinking",
                    "message", "正在检索鑫链科技产品方案..."
            ));

            if (isBrowseIntent(query)) {
                hitStatus = "HIT";
                replyText = "好的，已为您准备好进入原版官网的快捷入口。点击下方卡片即可切换至自由浏览模式，完整查看核心产品、数字供应链专题、客户案例与公司简介。";
                cards = List.of(buildBrowseCard());
                streamLocalText(emitter, replyText);
            } else if (isExplicitOutOfScope(query)) {
                hitStatus = "OUT_OF_SCOPE";
                replyText = fallbackMsg;
                streamLocalText(emitter, replyText);
            } else {
                int topK = ragTopK(cfgNode);
                double minScore = ragMinScore(cfgNode);
                matched = retrieveCombined(query, history, topK, minScore, cfgNode, protocolCfg);

                if (matched.isEmpty() && (history.isEmpty() || !protocolCfg.isReadyForChat())) {
                    String numericExpansion = (!history.isEmpty() && !protocolCfg.isReadyForChat())
                            ? expandNumericSelectionFromHistory(query, history) : null;
                    if (numericExpansion != null) {
                        hitStatus = "HIT";
                        replyText = numericExpansion;
                        streamLocalText(emitter, replyText);
                    } else {
                        hitStatus = "OUT_OF_SCOPE";
                        replyText = fallbackMsg;
                        streamLocalText(emitter, replyText);
                    }
                } else {
                    double bestScore = matched.isEmpty() ? 0.5 : matched.get(0).score();
                    hitStatus = bestScore >= Math.max(minScore, 0.35) ? "HIT" : "LOW_CONFIDENCE";
                    cards = assembleVerifiedCards(matched);

                    if (protocolCfg.isReadyForChat()) {
                        String systemPrompt = buildSystemPrompt(cfgNode, matched);
                        int memoryLimit = AiAgentConfigService.resolveContextMemoryLimit(cfgNode);
                        int historyBudget = Math.max(2000,
                                memoryLimit - estimateTokens(systemPrompt) - estimateTokens(query) - 4096);
                        List<AiChatStreamRequest.HistoryTurn> selectedHistory =
                                selectHistoryWithinBudget(history, historyBudget);

                        AtomicBoolean anyTokenSent = new AtomicBoolean(false);
                        try {
                            replyText = protocolClient.streamChat(protocolCfg,
                                    buildChatMessages(systemPrompt, selectedHistory, query),
                                    delta -> {
                                        anyTokenSent.set(true);
                                        sendEvent(emitter, "token", Map.of("delta", delta));
                                    });
                        } catch (Exception streamEx) {
                            if (!anyTokenSent.get() && !selectedHistory.isEmpty() && isContextLengthError(streamEx)) {
                                List<AiChatStreamRequest.HistoryTurn> halved = dropOldestHalfRounds(selectedHistory);
                                log.info("Upstream context overflow; retrying once with {} history turns", halved.size());
                                replyText = protocolClient.streamChat(protocolCfg,
                                        buildChatMessages(systemPrompt, halved, query),
                                        delta -> {
                                            anyTokenSent.set(true);
                                            sendEvent(emitter, "token", Map.of("delta", delta));
                                        });
                            } else {
                                throw streamEx;
                            }
                        }
                    } else {
                        String numericExpansion = expandNumericSelectionFromHistory(query, history);
                        replyText = numericExpansion != null
                                ? numericExpansion
                                : buildGroundedFallbackReply(query, matched);
                        streamLocalText(emitter, replyText);
                    }
                }
            }

            if (!cards.isEmpty()) {
                sendEvent(emitter, "cards", Map.of("items", cards));
            }

            if (!"OUT_OF_SCOPE".equals(hitStatus) && hasLeadIntent(query) && isContactFormEnabled()) {
                sendEvent(emitter, "lead_prompt", Map.of(
                        "enabled", true,
                        "title", "需要专属方案演示？",
                        "prefillDemand", buildPrefillDemand(query)
                ));
            }

            int latencyMs = (int) (System.currentTimeMillis() - start);
            String chunkIdsJson = objectMapper.writeValueAsString(matched.stream().map(KbRetrievalService.RetrievedChunk::chunkId).toList());
            String cardsJson = objectMapper.writeValueAsString(cards);
            long logId = chatLogRepository.insert(sessionId, query, replyText, hitStatus,
                    chunkIdsJson, cardsJson, latencyMs, hashIp(clientIp));

            List<Map<String, String>> citations = buildCitations(matched);
            sendEvent(emitter, "done", Map.of(
                    "logId", String.valueOf(logId),
                    "hitStatus", hitStatus,
                    "citations", citations
            ));
            emitter.complete();
        } catch (Exception ex) {
            log.warn("AI stream error: {}", ex.getMessage());
            try {
                String errReply = "抱歉，AI 顾问暂时繁忙，您可以稍后重试或点击「联系我们」获取顾问支持。";
                sendEvent(emitter, "token", Map.of("delta", errReply));
                int latencyMs = (int) (System.currentTimeMillis() - start);
                long logId = chatLogRepository.insert(sessionId, query, errReply, "ERROR",
                        "[]", "[]", latencyMs, hashIp(clientIp));
                sendEvent(emitter, "done", Map.of(
                        "logId", String.valueOf(logId),
                        "hitStatus", "ERROR",
                        "citations", List.of()
                ));
                emitter.complete();
            } catch (Exception inner) {
                emitter.completeWithError(inner);
            }
        }
    }

    public Map<String, Object> playgroundTest(AiPlaygroundRequest request) {
        long start = System.currentTimeMillis();
        String query = sanitizeQuery(request == null ? null : request.message());
        if (query.isEmpty()) {
            throw ApiException.validation("message", "请输入模拟提问内容");
        }
        JsonNode cfgNode = configService.effectiveDraftJson();
        AiProtocolClient.ProtocolConfig protocolCfg = providerService.resolveEffectiveConfig(cfgNode);
        String fallbackMsg = text(cfgNode, "fallbackMessage",
                "感谢咨询！您提到的需求超出鑫链科技当前核心业务范围。");
        List<AiChatStreamRequest.HistoryTurn> history = sanitizeHistory(request == null ? null : request.history());

        String hitStatus;
        String reply;
        List<KbRetrievalService.RetrievedChunk> matched = List.of();
        List<Map<String, Object>> cards = List.of();

        if (isBrowseIntent(query)) {
            hitStatus = "HIT";
            reply = "好的，已为您准备好进入原版官网的快捷入口。点击下方卡片即可切换至自由浏览模式，完整查看核心产品、数字供应链专题、客户案例与公司简介。";
            cards = List.of(buildBrowseCard());
        } else if (isExplicitOutOfScope(query)) {
            hitStatus = "OUT_OF_SCOPE";
            reply = fallbackMsg;
        } else {
            int topK = ragTopK(cfgNode);
            double minScore = ragMinScore(cfgNode);
            matched = retrieveCombined(query, history, topK, minScore, cfgNode, protocolCfg);

            if (matched.isEmpty() && (history.isEmpty() || !protocolCfg.isReadyForChat())) {
                String numericExpansion = (!history.isEmpty() && !protocolCfg.isReadyForChat())
                        ? expandNumericSelectionFromHistory(query, history) : null;
                if (numericExpansion != null) {
                    hitStatus = "HIT";
                    reply = numericExpansion;
                } else {
                    hitStatus = "OUT_OF_SCOPE";
                    reply = fallbackMsg;
                }
            } else {
                double bestScore = matched.isEmpty() ? 0.5 : matched.get(0).score();
                hitStatus = bestScore >= Math.max(minScore, 0.35) ? "HIT" : "LOW_CONFIDENCE";
                cards = assembleVerifiedCards(matched);
                if (protocolCfg.isReadyForChat()) {
                    String systemPrompt = buildSystemPrompt(cfgNode, matched);
                    int memoryLimit = AiAgentConfigService.resolveContextMemoryLimit(cfgNode);
                    int historyBudget = Math.max(2000,
                            memoryLimit - estimateTokens(systemPrompt) - estimateTokens(query) - 4096);
                    List<AiChatStreamRequest.HistoryTurn> selectedHistory =
                            selectHistoryWithinBudget(history, historyBudget);
                    try {
                        reply = protocolClient.streamChat(protocolCfg,
                                buildChatMessages(systemPrompt, selectedHistory, query), d -> {});
                    } catch (Exception ex) {
                        if (!selectedHistory.isEmpty() && isContextLengthError(ex)) {
                            try {
                                List<AiChatStreamRequest.HistoryTurn> halved = dropOldestHalfRounds(selectedHistory);
                                reply = protocolClient.streamChat(protocolCfg,
                                        buildChatMessages(systemPrompt, halved, query), d -> {});
                            } catch (Exception retryEx) {
                                reply = buildGroundedFallbackReply(query, matched)
                                        + "\n\n（注：实时模型调用失败，已展示本地知识库摘要：" + retryEx.getMessage() + "）";
                            }
                        } else {
                            reply = buildGroundedFallbackReply(query, matched)
                                    + "\n\n（注：实时模型调用失败，已展示本地知识库摘要：" + ex.getMessage() + "）";
                        }
                    }
                } else {
                    String numericExpansion = expandNumericSelectionFromHistory(query, history);
                    reply = numericExpansion != null
                            ? numericExpansion
                            : buildGroundedFallbackReply(query, matched);
                }
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("reply", reply);
        result.put("hitStatus", hitStatus);
        result.put("latencyMs", System.currentTimeMillis() - start);
        result.put("modelMode", protocolCfg.isReadyForChat() ? protocolCfg.protocolMode() : "LOCAL_KB_FALLBACK");
        result.put("matchedChunks", matched.stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("chunkId", String.valueOf(c.chunkId()));
            m.put("documentId", String.valueOf(c.documentId()));
            m.put("documentTitle", c.documentTitle());
            m.put("heading", c.heading());
            m.put("content", c.content());
            m.put("score", c.score());
            m.put("vectorScore", c.vectorScore());
            m.put("fulltextScore", c.fulltextScore());
            m.put("keywordScore", c.keywordScore());
            m.put("sourceOrigin", c.sourceOrigin());
            return m;
        }).toList());
        result.put("cards", cards);
        result.put("citations", buildCitations(matched));
        return result;
    }

    public void submitFeedback(AiFeedbackRequest req) {
        if (req == null || req.logId() == null || req.sessionId() == null || req.sessionId().isBlank()) {
            throw ApiException.validation("logId", "缺少反馈参数");
        }
        String fb = req.feedback() == null ? "" : req.feedback().trim().toUpperCase(Locale.ROOT);
        if (!"UP".equals(fb) && !"DOWN".equals(fb)) {
            throw ApiException.validation("feedback", "feedback 仅支持 UP 或 DOWN");
        }
        int updated = chatLogRepository.updateFeedback(req.logId(), req.sessionId().trim(), fb);
        if (updated == 0) {
            throw ApiException.notFound("未找到对应的对话记录");
        }
    }

    public PageResult<Map<String, Object>> listLogs(String hitStatus, String feedback, String keyword,
                                                    LocalDateTime from, LocalDateTime to, PageQuery query) {
        List<AiChatLogRow> rows = chatLogRepository.findPage(hitStatus, feedback, keyword, from, to,
                query.offset(), query.pageSize());
        long total = chatLogRepository.count(hitStatus, feedback, keyword, from, to);

        Set<Long> allChunkIds = new LinkedHashSet<>();
        Map<Long, List<Long>> rowChunkIds = new LinkedHashMap<>();
        for (AiChatLogRow r : rows) {
            List<Long> ids = parseLongList(r.matchedChunkIdsJson());
            rowChunkIds.put(r.id(), ids);
            allChunkIds.addAll(ids);
        }
        Map<Long, AiKbChunkRepository.ChunkDocSummary> chunkDocMap = chunkRepository.findDocSummariesByChunkIds(allChunkIds);

        List<Map<String, Object>> items = rows.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", String.valueOf(r.id()));
            m.put("sessionId", r.sessionId());
            m.put("userQuery", r.userQuery());
            m.put("assistantReply", r.assistantReply());
            m.put("hitStatus", r.hitStatus());
            m.put("matchedChunkIdsJson", r.matchedChunkIdsJson());
            m.put("recommendedCardsJson", r.recommendedCardsJson());
            m.put("latencyMs", r.latencyMs());
            m.put("feedback", r.feedback());
            m.put("convertedFaqDocId", r.convertedFaqDocId() == null ? null : String.valueOf(r.convertedFaqDocId()));

            Map<Long, String> uniqueDocs = new LinkedHashMap<>();
            for (Long cid : rowChunkIds.getOrDefault(r.id(), List.of())) {
                AiKbChunkRepository.ChunkDocSummary summary = chunkDocMap.get(cid);
                if (summary != null) {
                    uniqueDocs.putIfAbsent(summary.documentId(), summary.documentTitle());
                }
            }
            List<Map<String, String>> matchedDocs = new ArrayList<>();
            for (Map.Entry<Long, String> entry : uniqueDocs.entrySet()) {
                matchedDocs.add(Map.of("docId", String.valueOf(entry.getKey()), "title", entry.getValue()));
            }
            m.put("matchedDocs", matchedDocs);
            m.put("createdAt", r.createdAt() == null ? null : r.createdAt().atOffset(ZoneOffset.UTC).toString());
            return m;
        }).toList();
        return PageResult.of(items, query.page(), query.pageSize(), total);
    }

    public Map<String, Object> convertLogToFaq(long logId, AiToFaqRequest req, CmsPrincipal actor) {
        AiChatLogRow logRow = chatLogRepository.findById(logId)
                .orElseThrow(() -> ApiException.notFound("日志记录不存在"));
        String title = (req != null && req.title() != null && !req.title().isBlank())
                ? req.title().trim() : logRow.userQuery();
        String answer = (req != null && req.answer() != null && !req.answer().isBlank())
                ? req.answer().trim() : "";
        String tag = (req != null && req.categoryTag() != null && !req.categoryTag().isBlank())
                ? req.categoryTag().trim() : "FAQ";
        Map<String, Object> doc = kbDocumentService.createFaqDraft(title, answer, tag, actor.id());
        Object docIdObj = doc.get("id");
        if (docIdObj != null) {
            try {
                chatLogRepository.updateConvertedFaqDocId(logId, Long.parseLong(docIdObj.toString()));
            } catch (NumberFormatException ignored) {
            }
        }
        audit.success(actor.id(), "AI_LOG_TO_FAQ", "AI_CHAT_LOG", logId, "将访客提问转为 FAQ 草稿：" + title);
        return doc;
    }

    private List<Long> parseLongList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            JsonNode arr = objectMapper.readTree(json);
            if (arr == null || !arr.isArray()) return List.of();
            List<Long> out = new ArrayList<>(arr.size());
            for (JsonNode n : arr) {
                if (n != null && n.isNumber()) {
                    out.add(n.asLong());
                } else if (n != null && n.isString()) {
                    try {
                        out.add(Long.parseLong(n.asString().trim()));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            return out;
        } catch (Exception ex) {
            return List.of();
        }
    }

    /**
     * 服务端二次校验推荐卡片，确保 100% 来自当前已发布且未删除的 CMS 源记录。
     */
    List<Map<String, Object>> assembleVerifiedCards(List<KbRetrievalService.RetrievedChunk> matched) {
        List<Map<String, Object>> candidates = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();

        for (KbRetrievalService.RetrievedChunk c : matched) {
            if (!"CMS_SYNC".equals(c.docType()) || c.sourceContentType() == null || c.sourceContentId() == null) {
                continue;
            }
            String key = c.sourceContentType() + ":" + c.sourceContentId();
            if (!seen.add(key)) continue;

            Map<String, Object> card = buildVerifiedCard(c.sourceContentType(), c.sourceContentId(), c.heading());
            if (card != null) {
                candidates.add(card);
            }
        }
        return deduplicateCards(candidates, 3);
    }

    public static List<Map<String, Object>> deduplicateCards(List<Map<String, Object>> candidates, int maxCards) {
        if (candidates == null || candidates.isEmpty() || maxCards <= 0) {
            return List.of();
        }
        List<Map<String, Object>> selected = new ArrayList<>();
        Set<String> selectedTypes = new LinkedHashSet<>();

        // Pass 1: prioritize contentType diversity while respecting candidate relevance order
        for (Map<String, Object> cand : candidates) {
            if (selected.size() >= maxCards) break;
            String type = String.valueOf(cand.getOrDefault("contentType", ""));
            if (selectedTypes.contains(type)) continue;
            if (!conflictsWithAny(cand, selected)) {
                selected.add(cand);
                selectedTypes.add(type);
            }
        }
        // Pass 2: fill remaining slots with non-conflicting candidates
        for (Map<String, Object> cand : candidates) {
            if (selected.size() >= maxCards) break;
            if (selected.contains(cand)) continue;
            if (!conflictsWithAny(cand, selected)) {
                selected.add(cand);
            }
        }
        return selected;
    }

    private static boolean conflictsWithAny(Map<String, Object> cand, List<Map<String, Object>> selected) {
        String candCover = normalizeUrl(String.valueOf(cand.getOrDefault("coverUrl", "")));
        String candTitle = normalizeTitle(String.valueOf(cand.getOrDefault("title", "")));
        for (Map<String, Object> existing : selected) {
            String exCover = normalizeUrl(String.valueOf(existing.getOrDefault("coverUrl", "")));
            if (!candCover.isEmpty() && candCover.equals(exCover)) {
                return true;
            }
            String exTitle = normalizeTitle(String.valueOf(existing.getOrDefault("title", "")));
            if (isSimilarTitle(candTitle, exTitle)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeUrl(String url) {
        if (url == null) return "";
        return url.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeTitle(String title) {
        if (title == null) return "";
        return title.toLowerCase(Locale.ROOT).replaceAll("[\\p{Punct}\\p{IsPunctuation}\\s]+", "");
    }

    private static boolean isSimilarTitle(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return false;
        if (a.equals(b)) return true;
        if (a.length() >= 4 && b.length() >= 4 && a.substring(0, 4).equals(b.substring(0, 4))) {
            return true;
        }
        Set<String> bigramsA = cjkBigrams(a);
        Set<String> bigramsB = cjkBigrams(b);
        if (bigramsA.isEmpty() || bigramsB.isEmpty()) {
            return false;
        }
        int intersection = 0;
        for (String bg : bigramsA) {
            if (bigramsB.contains(bg)) {
                intersection++;
            }
        }
        int union = bigramsA.size() + bigramsB.size() - intersection;
        return union > 0 && ((double) intersection / union) >= 0.45;
    }

    private static Set<String> cjkBigrams(String s) {
        Set<String> set = new LinkedHashSet<>();
        if (s.length() < 2) {
            if (!s.isEmpty()) set.add(s);
            return set;
        }
        for (int i = 0; i < s.length() - 1; i++) {
            set.add(s.substring(i, i + 2));
        }
        return set;
    }

    private Map<String, Object> buildVerifiedCard(String srcType, String srcId, String heading) {
        return switch (srcType) {
            case "PRODUCT", "SOLUTION", "CASE", "NEWS" -> {
                try {
                    long id = Long.parseLong(srcId);
                    ContentRow row = contentRepository.findPublishedById(id)
                            .filter(r -> r.contentType() == ContentType.valueOf(srcType))
                            .orElse(null);
                    if (row == null) yield null;
                    JsonNode pub = row.published();
                    String url = switch (row.contentType()) {
                        case PRODUCT -> "/products";
                        case SOLUTION -> "/solutions/" + row.id();
                        case CASE -> "/cases/" + row.id();
                        case NEWS -> "/news/" + row.id();
                        default -> null;
                    };
                    if (url == null) yield null;
                    Map<String, Object> card = new LinkedHashMap<>();
                    card.put("id", String.valueOf(row.id()));
                    card.put("contentType", row.contentType().name());
                    card.put("title", nonBlank(row.publishedTitle(), text(pub, "title", "")));
                    card.put("summary", text(pub, "summary", ""));
                    Long coverId = pub != null && pub.get("coverMediaId") != null && pub.get("coverMediaId").isNumber()
                            ? pub.get("coverMediaId").asLong() : null;
                    card.put("coverUrl", coverId == null ? "" : "/api/public/media/" + coverId);
                    card.put("url", url);
                    card.put("reason", heading != null && !heading.isBlank() ? "匹配「" + heading + "」" : "匹配您的业务需求");
                    yield card;
                } catch (Exception ex) {
                    yield null;
                }
            }
            case "SERVICE_PAGE" -> {
                SiteConfigRow site = siteConfigRepository.find(SiteConfigKey.SITE).orElse(null);
                if (site == null || !site.status().isPublished() || site.published() == null) yield null;
                JsonNode sp = site.published().path("servicePages").get(srcId);
                if (sp == null || !sp.isObject()) yield null;
                JsonNode hero = sp.get("hero");
                Map<String, Object> card = new LinkedHashMap<>();
                card.put("id", srcId);
                card.put("contentType", "SERVICE_PAGE");
                card.put("title", CmsKnowledgeSyncService.resolveServicePageTitle(srcId, sp));
                card.put("summary", nonBlank(hero != null ? text(hero, "subtitle", "") : "", text(sp, "heroSubtitle", "")));
                card.put("coverUrl", nonBlank(hero != null ? text(hero, "image", "") : "", text(sp, "heroImage", "")));
                card.put("url", "/services/" + srcId);
                card.put("reason", "匹配数字供应链专题方案");
                yield card;
            }
            case "ABOUT" -> {
                SiteConfigRow about = siteConfigRepository.find(SiteConfigKey.ABOUT).orElse(null);
                if (about == null || !about.status().isPublished() || about.published() == null) yield null;
                Map<String, Object> card = new LinkedHashMap<>();
                card.put("id", "about");
                card.put("contentType", "ABOUT");
                card.put("title", "关于鑫链科技");
                card.put("summary", text(about.published(), "heroSubtitle", "了解公司实力、发展历程与全国办公网点"));
                card.put("coverUrl", "");
                card.put("url", "/about");
                card.put("reason", "了解公司背景与交付能力");
                yield card;
            }
            default -> null;
        };
    }

    private String buildSystemPrompt(JsonNode cfgNode, List<KbRetrievalService.RetrievedChunk> matched) {
        String persona = text(cfgNode, "personaPrompt",
                "你是鑫链科技官方 AI 顾问，专业友好、表达简洁，严格基于提供的知识库内容作答。");
        StringBuilder sb = new StringBuilder();
        sb.append(persona).append("\n\n");
        sb.append("【严格约束】\n");
        sb.append("1. 只能依据下方「鑫链科技参考知识」作答，严禁编造功能、案例、参数或具体报价。\n");
        sb.append("2. 如果参考知识不足以回答或超出公司业务范围，请礼貌说明并建议预约顾问演示沟通。\n\n");
        sb.append("【鑫链科技参考知识】\n");
        for (int i = 0; i < matched.size(); i++) {
            KbRetrievalService.RetrievedChunk c = matched.get(i);
            sb.append("[").append(i + 1).append("] 来源：").append(c.documentTitle());
            if (!c.heading().isBlank()) {
                sb.append(" / ").append(c.heading());
            }
            sb.append('\n').append(c.content()).append("\n\n");
        }
        return sb.toString();
    }

    private String buildGroundedFallbackReply(String query, List<KbRetrievalService.RetrievedChunk> matched) {
        StringBuilder sb = new StringBuilder();
        sb.append("根据鑫链科技官方知识库，围绕「").append(query).append("」为您整理如下要点：\n\n");
        int limit = Math.min(3, matched.size());
        for (int i = 0; i < limit; i++) {
            KbRetrievalService.RetrievedChunk c = matched.get(i);
            String snippet = c.content().replaceAll("\\s+", " ").trim();
            if (snippet.length() > 200) {
                snippet = snippet.substring(0, 200) + "…";
            }
            sb.append(i + 1).append(". **").append(c.documentTitle());
            if (!c.heading().isBlank()) {
                sb.append(" · ").append(c.heading());
            }
            sb.append("**：").append(snippet).append("\n\n");
        }
        sb.append("如需针对您的业务场景评估实施范围或预约产品演示，我可以为您发起顾问沟通。");
        return sb.toString().trim();
    }

    private void streamLocalText(SseEmitter emitter, String text) {
        int step = 8;
        for (int i = 0; i < text.length(); i += step) {
            String delta = text.substring(i, Math.min(text.length(), i + step));
            sendEvent(emitter, "token", Map.of("delta", delta));
        }
    }

    private void sendEvent(SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event()
                    .name(eventName)
                    .data(objectMapper.writeValueAsString(data)));
        } catch (Exception ex) {
            throw new RuntimeException("SSE send failed", ex);
        }
    }

    private List<Map<String, String>> buildCitations(List<KbRetrievalService.RetrievedChunk> matched) {
        Map<Long, String> uniqueDocs = new LinkedHashMap<>();
        for (KbRetrievalService.RetrievedChunk c : matched) {
            uniqueDocs.putIfAbsent(c.documentId(), c.documentTitle());
        }
        List<Map<String, String>> list = new ArrayList<>();
        for (Map.Entry<Long, String> entry : uniqueDocs.entrySet()) {
            list.add(Map.of("docId", String.valueOf(entry.getKey()), "title", entry.getValue()));
        }
        return list;
    }

    public static boolean isBrowseIntent(String query) {
        if (query == null || query.isBlank()) return false;
        String lower = query.toLowerCase(Locale.ROOT);
        for (String kw : BROWSE_INTENT_KEYWORDS) {
            if (lower.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private static Map<String, Object> buildBrowseCard() {
        Map<String, Object> card = new LinkedHashMap<>();
        card.put("id", "browse-home");
        card.put("contentType", "BROWSE");
        card.put("title", "进入原版官网 · 自由浏览模式");
        card.put("summary", "切换至完整官网视图，自由查看核心产品、数字供应链专题、客户案例与公司简介。");
        card.put("coverUrl", "");
        card.put("url", "/?mode=browse");
        card.put("reason", "进入原版官网自由浏览");
        return card;
    }

    public static boolean isExplicitOutOfScope(String query) {
        String lower = query.toLowerCase(Locale.ROOT);
        for (String kw : OUT_OF_SCOPE_KEYWORDS) {
            if (lower.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasLeadIntent(String query) {
        String lower = query.toLowerCase(Locale.ROOT);
        for (String kw : LEAD_INTENT_KEYWORDS) {
            if (lower.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private boolean isContactFormEnabled() {
        return siteConfigRepository.find(SiteConfigKey.CONTACT)
                .filter(row -> row.status().isPublished() && row.published() != null)
                .map(row -> row.published().path("formEnabled").asBoolean(false))
                .orElse(false);
    }

    private String buildPrefillDemand(String query) {
        String q = query.length() > 160 ? query.substring(0, 160) : query;
        return "客户通过官网 AI 顾问咨询：" + q;
    }

    private String sanitizeQuery(String raw) {
        if (raw == null) return "";
        String cleaned = CONTROL_CHARS.matcher(raw).replaceAll("")
                .replace("<", "＜")
                .replace(">", "＞")
                .trim();
        int max = Math.max(50, properties.getRateLimit().getMaxQueryLength());
        return cleaned.length() > max ? cleaned.substring(0, max) : cleaned;
    }

    private String sanitizeSessionId(String raw) {
        if (raw == null || raw.isBlank()) {
            return "anon-" + System.currentTimeMillis();
        }
        String cleaned = raw.trim().replaceAll("[^a-zA-Z0-9_-]", "");
        if (cleaned.isEmpty()) return "anon-" + System.currentTimeMillis();
        return cleaned.length() > 64 ? cleaned.substring(0, 64) : cleaned;
    }

    private List<AiChatStreamRequest.HistoryTurn> sanitizeHistory(List<AiChatStreamRequest.HistoryTurn> raw) {
        if (raw == null || raw.isEmpty()) return List.of();
        List<AiChatStreamRequest.HistoryTurn> out = new ArrayList<>();
        for (AiChatStreamRequest.HistoryTurn t : raw) {
            if (t == null) continue;
            String role = "assistant".equalsIgnoreCase(t.role()) ? "assistant" : "user";
            String content = sanitizeHistoryContent(t.content());
            if (!content.isEmpty()) {
                out.add(new AiChatStreamRequest.HistoryTurn(role, content));
            }
        }
        return out;
    }

    private static String sanitizeHistoryContent(String raw) {
        if (raw == null) return "";
        String cleaned = CONTROL_CHARS.matcher(raw).replaceAll("").trim();
        return cleaned.length() > 400_000 ? cleaned.substring(0, 400_000) : cleaned;
    }

    public static int estimateTokens(String text) {
        if (text == null || text.isEmpty()) {
            return 8;
        }
        double count = 8.0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.isWhitespace(ch)) {
                count += 0.25;
            } else if (Character.UnicodeBlock.of(ch) == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS
                    || Character.UnicodeBlock.of(ch) == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS
                    || Character.UnicodeBlock.of(ch) == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A) {
                count += 1.5;
            } else {
                count += 0.35;
            }
        }
        return (int) Math.ceil(count);
    }

    public static List<AiChatStreamRequest.HistoryTurn> selectHistoryWithinBudget(
            List<AiChatStreamRequest.HistoryTurn> history, int tokenBudget) {
        if (history == null || history.isEmpty() || tokenBudget <= 0) {
            return List.of();
        }
        List<List<AiChatStreamRequest.HistoryTurn>> rounds = groupIntoRounds(history);
        List<List<AiChatStreamRequest.HistoryTurn>> keptReverse = new ArrayList<>();
        int used = 0;
        for (int i = rounds.size() - 1; i >= 0; i--) {
            List<AiChatStreamRequest.HistoryTurn> round = rounds.get(i);
            int roundTokens = 0;
            for (AiChatStreamRequest.HistoryTurn t : round) {
                roundTokens += estimateTokens(t.content());
            }
            if (used + roundTokens > tokenBudget) {
                break;
            }
            keptReverse.add(round);
            used += roundTokens;
        }
        List<AiChatStreamRequest.HistoryTurn> selected = new ArrayList<>();
        for (int i = keptReverse.size() - 1; i >= 0; i--) {
            selected.addAll(keptReverse.get(i));
        }
        return selected;
    }

    private static List<List<AiChatStreamRequest.HistoryTurn>> groupIntoRounds(
            List<AiChatStreamRequest.HistoryTurn> history) {
        List<List<AiChatStreamRequest.HistoryTurn>> rounds = new ArrayList<>();
        int i = 0;
        while (i < history.size()) {
            AiChatStreamRequest.HistoryTurn cur = history.get(i);
            if ("user".equalsIgnoreCase(cur.role())
                    && i + 1 < history.size()
                    && "assistant".equalsIgnoreCase(history.get(i + 1).role())) {
                rounds.add(List.of(cur, history.get(i + 1)));
                i += 2;
            } else {
                rounds.add(List.of(cur));
                i += 1;
            }
        }
        return rounds;
    }

    private static List<AiChatStreamRequest.HistoryTurn> dropOldestHalfRounds(
            List<AiChatStreamRequest.HistoryTurn> history) {
        List<List<AiChatStreamRequest.HistoryTurn>> rounds = groupIntoRounds(history);
        if (rounds.size() <= 1) {
            return List.of();
        }
        int dropCount = Math.max(1, rounds.size() / 2);
        List<AiChatStreamRequest.HistoryTurn> out = new ArrayList<>();
        for (int i = dropCount; i < rounds.size(); i++) {
            out.addAll(rounds.get(i));
        }
        return out;
    }

    private static List<AiProtocolClient.ChatMessage> buildChatMessages(
            String systemPrompt, List<AiChatStreamRequest.HistoryTurn> history, String query) {
        List<AiProtocolClient.ChatMessage> messages = new ArrayList<>();
        messages.add(new AiProtocolClient.ChatMessage("system", systemPrompt));
        for (AiChatStreamRequest.HistoryTurn turn : history) {
            messages.add(new AiProtocolClient.ChatMessage(turn.role(), turn.content()));
        }
        messages.add(new AiProtocolClient.ChatMessage("user", query));
        return messages;
    }

    public static boolean isContextLengthError(Throwable ex) {
        Throwable cur = ex;
        while (cur != null) {
            String msg = cur.getMessage();
            if (msg != null) {
                String lower = msg.toLowerCase(Locale.ROOT);
                for (String marker : CONTEXT_OVERFLOW_MARKERS) {
                    if (lower.contains(marker)) {
                        return true;
                    }
                }
            }
            cur = cur.getCause();
        }
        return false;
    }

    private List<KbRetrievalService.RetrievedChunk> retrieveCombined(
            String query,
            List<AiChatStreamRequest.HistoryTurn> history,
            int topK,
            double minScore,
            JsonNode cfgNode,
            AiProtocolClient.ProtocolConfig protocolCfg) {
        String effectiveQuery = query;
        List<KbRetrievalService.RetrievedChunk> kbHits = retrievalService.retrieve(query, topK, minScore, protocolCfg);
        if (!history.isEmpty() && (kbHits.isEmpty() || isShortFollowUp(query))) {
            String contextualQuery = buildContextualQuery(query, history);
            if (!contextualQuery.equals(query)) {
                List<KbRetrievalService.RetrievedChunk> ctxHits =
                        retrievalService.retrieve(contextualQuery, topK, minScore, protocolCfg);
                if (!ctxHits.isEmpty()) {
                    kbHits = ctxHits;
                    effectiveQuery = contextualQuery;
                } else if (kbHits.isEmpty()) {
                    effectiveQuery = contextualQuery;
                }
            }
        }
        if (!AiAgentConfigService.isGlobalSiteSearchEnabled(cfgNode)) {
            return kbHits;
        }
        Set<String> scopes = AiAgentConfigService.resolveGlobalSearchScopes(cfgNode);
        int liveLimit = Math.max(topK, 10);
        List<KbRetrievalService.RetrievedChunk> liveHits =
                siteGlobalSearchService.search(effectiveQuery, scopes, liveLimit, minScore);
        if (liveHits.isEmpty()) {
            return kbHits;
        }

        Map<String, KbRetrievalService.RetrievedChunk> merged = new LinkedHashMap<>();
        int unkeyedIdx = 0;
        for (KbRetrievalService.RetrievedChunk c : kbHits) {
            String key = sourceKeyOf(c);
            if (key == null) {
                merged.put("kb:" + (unkeyedIdx++), c);
            } else {
                merged.merge(key, c, (a, b) -> a.score() >= b.score() ? a : b);
            }
        }
        for (KbRetrievalService.RetrievedChunk c : liveHits) {
            String key = sourceKeyOf(c);
            if (key == null) {
                merged.put("live:" + (unkeyedIdx++), c);
            } else {
                merged.merge(key, c, (a, b) -> a.score() >= b.score() ? a : b);
            }
        }
        List<KbRetrievalService.RetrievedChunk> sorted = new ArrayList<>(merged.values());
        sorted.sort(Comparator.comparingDouble(KbRetrievalService.RetrievedChunk::score).reversed());
        int effectiveCap = Math.max(topK, Math.min(10, liveHits.size()));
        return sorted.size() > effectiveCap ? sorted.subList(0, effectiveCap) : sorted;
    }

    private static String sourceKeyOf(KbRetrievalService.RetrievedChunk c) {
        if (c.sourceContentType() == null || c.sourceContentType().isBlank()
                || c.sourceContentId() == null || c.sourceContentId().isBlank()) {
            return null;
        }
        return c.sourceContentType() + ":" + c.sourceContentId();
    }

    private static boolean isShortFollowUp(String query) {
        if (query == null) return false;
        String q = query.trim();
        return q.length() <= 16 || FOLLOW_UP_CHOICE_PATTERN.matcher(q).matches();
    }

    private static String buildContextualQuery(String query, List<AiChatStreamRequest.HistoryTurn> history) {
        String lastUser = "";
        for (int i = history.size() - 1; i >= 0; i--) {
            if ("user".equalsIgnoreCase(history.get(i).role())) {
                lastUser = history.get(i).content();
                break;
            }
        }
        if (lastUser.isBlank()) {
            return query;
        }
        String trimmedPrev = lastUser.length() > 160 ? lastUser.substring(0, 160) : lastUser;
        return trimmedPrev + " " + query;
    }

    private static String expandNumericSelectionFromHistory(
            String query, List<AiChatStreamRequest.HistoryTurn> history) {
        if (query == null || history == null || history.isEmpty()) return null;
        Matcher m = NUMERIC_CHOICE_PATTERN.matcher(query.trim());
        if (!m.matches()) return null;
        int choice = Integer.parseInt(m.group(1));
        String lastAssistant = "";
        for (int i = history.size() - 1; i >= 0; i--) {
            if ("assistant".equalsIgnoreCase(history.get(i).role())) {
                lastAssistant = history.get(i).content();
                break;
            }
        }
        if (lastAssistant.isBlank()) return null;
        Pattern itemPattern = Pattern.compile("(?m)^" + choice + "\\.\\s+(.+?)(?=\\n\\d+\\.\\s+|\\n\\n|$)", Pattern.DOTALL);
        Matcher im = itemPattern.matcher(lastAssistant);
        if (im.find()) {
            return "为您展开第 " + choice + " 项详情：\n\n" + im.group(1).trim()
                    + "\n\n如需进一步评估实施细节或预约演示，欢迎继续告诉我。";
        }
        return null;
    }

    private int ragTopK(JsonNode cfgNode) {
        JsonNode n = cfgNode.path("rag").get("topK");
        return n != null && n.isNumber() ? Math.max(1, Math.min(10, n.asInt())) : properties.getRag().getTopK();
    }

    private double ragMinScore(JsonNode cfgNode) {
        JsonNode n = cfgNode.path("rag").get("minScore");
        return n != null && n.isNumber() ? Math.max(0.05, Math.min(0.95, n.asDouble())) : properties.getRag().getMinScore();
    }

    private static String hashIp(String ip) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(("xinlian-ai-salt:" + (ip == null ? "unknown" : ip)).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            return "unknown";
        }
    }

    private static String text(JsonNode node, String field, String fallback) {
        if (node == null || !node.isObject()) return fallback;
        JsonNode val = node.get(field);
        return val == null || val.isNull() ? fallback : val.asString().trim();
    }

    private static String nonBlank(String first, String fallback) {
        return first != null && !first.isBlank() ? first : (fallback == null ? "" : fallback);
    }
}
