package com.company.cms.ai.service;

import com.company.cms.ai.repository.AiKbChunkRepository;
import com.company.cms.content.ContentRepository;
import com.company.cms.content.ContentRow;
import com.company.cms.content.ContentType;
import com.company.cms.site.SiteConfigKey;
import com.company.cms.site.SiteConfigRepository;
import com.company.cms.site.SiteConfigRow;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 混合检索（MySQL 8.4 ngram 全文 + 向量余弦相似度 + CJK 二元词/关键词降级评分）。
 * 严格过滤 enabled = 1 AND deleted = 0，并对 CMS_SYNC 来源二次校验处于 PUBLISHED 状态。
 */
@Service
public class KbRetrievalService {

    public record RetrievedChunk(
            long chunkId,
            long documentId,
            String documentTitle,
            String docType,
            String categoryTag,
            String sourceContentType,
            String sourceContentId,
            String heading,
            String content,
            double score,
            double vectorScore,
            double fulltextScore,
            double keywordScore,
            String sourceOrigin
    ) {
        public RetrievedChunk(
                long chunkId,
                long documentId,
                String documentTitle,
                String docType,
                String categoryTag,
                String sourceContentType,
                String sourceContentId,
                String heading,
                String content,
                double score,
                double vectorScore,
                double fulltextScore,
                double keywordScore
        ) {
            this(chunkId, documentId, documentTitle, docType, categoryTag,
                    sourceContentType, sourceContentId, heading, content,
                    score, vectorScore, fulltextScore, keywordScore, "KB");
        }
    }

    private final AiKbChunkRepository chunkRepository;
    private final ContentRepository contentRepository;
    private final SiteConfigRepository siteConfigRepository;
    private final AiProtocolClient protocolClient;
    private final ObjectMapper objectMapper;

    public KbRetrievalService(AiKbChunkRepository chunkRepository,
                              ContentRepository contentRepository,
                              SiteConfigRepository siteConfigRepository,
                              AiProtocolClient protocolClient,
                              ObjectMapper objectMapper) {
        this.chunkRepository = chunkRepository;
        this.contentRepository = contentRepository;
        this.siteConfigRepository = siteConfigRepository;
        this.protocolClient = protocolClient;
        this.objectMapper = objectMapper;
    }

    public List<RetrievedChunk> retrieve(String query, int topK, double minScore,
                                         AiProtocolClient.ProtocolConfig protocolConfig) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        int safeTopK = Math.max(1, Math.min(10, topK));
        String cleanedQuery = query.trim();

        Map<Long, AiKbChunkRepository.SearchCandidate> candidateMap = new LinkedHashMap<>();
        try {
            for (AiKbChunkRepository.SearchCandidate c : chunkRepository.searchFulltext(cleanedQuery, 40)) {
                candidateMap.put(c.chunkId(), c);
            }
        } catch (Exception ignored) {
            // Fallback gracefully if fulltext fails on unusual punctuation
        }
        for (AiKbChunkRepository.SearchCandidate c : chunkRepository.findAllActiveCandidates(200)) {
            candidateMap.putIfAbsent(c.chunkId(), c);
        }
        if (candidateMap.isEmpty()) {
            return List.of();
        }

        List<Double> queryVec = (protocolConfig != null && protocolConfig.isReadyForChat()
                && protocolConfig.embeddingModel() != null && !protocolConfig.embeddingModel().isBlank())
                ? protocolClient.embed(protocolConfig, cleanedQuery)
                : null;

        double maxFt = candidateMap.values().stream()
                .mapToDouble(AiKbChunkRepository.SearchCandidate::fulltextScore)
                .max().orElse(0.0);

        List<RetrievedChunk> scored = new ArrayList<>();
        for (AiKbChunkRepository.SearchCandidate c : candidateMap.values()) {
            if (!isSourceStillPublished(c)) {
                continue;
            }
            double vecScore = 0.0;
            if (queryVec != null && c.embeddingJson() != null && !c.embeddingJson().isBlank()) {
                vecScore = cosineSimilarity(queryVec, parseVector(c.embeddingJson()));
            }
            double ftNorm = maxFt > 0.0 ? Math.min(1.0, c.fulltextScore() / maxFt) : 0.0;
            double kwScore = computeKeywordOverlap(cleanedQuery, c.documentTitle() + " " + c.heading() + " " + c.content());

            double combined;
            if (queryVec != null && vecScore > 0.0) {
                combined = vecScore * 0.55 + Math.max(ftNorm, kwScore) * 0.45;
            } else {
                combined = ftNorm * 0.45 + kwScore * 0.55;
            }
            if (combined >= minScore) {
                scored.add(new RetrievedChunk(
                        c.chunkId(), c.documentId(), c.documentTitle(), c.docType(), c.categoryTag(),
                        c.sourceContentType(), c.sourceContentId(), c.heading(), c.content(),
                        round3(combined), round3(vecScore), round3(ftNorm), round3(kwScore)
                ));
            }
        }

        scored.sort(Comparator.comparingDouble(RetrievedChunk::score).reversed());
        return scored.size() > safeTopK ? scored.subList(0, safeTopK) : scored;
    }

    private boolean isSourceStillPublished(AiKbChunkRepository.SearchCandidate c) {
        if (!"CMS_SYNC".equals(c.docType())) {
            return true;
        }
        String srcType = c.sourceContentType();
        String srcId = c.sourceContentId();
        if (srcType == null || srcId == null || srcId.isBlank()) {
            return false;
        }
        return switch (srcType) {
            case "PRODUCT", "CASE", "NEWS" -> {
                try {
                    long id = Long.parseLong(srcId);
                    yield contentRepository.findPublishedById(id)
                            .filter(r -> r.contentType() == ContentType.valueOf(srcType))
                            .isPresent();
                } catch (Exception ex) {
                    yield false;
                }
            }
            case "SERVICE_PAGE" -> siteConfigRepository.find(SiteConfigKey.SITE)
                    .filter(s -> s.status().isPublished() && s.published() != null)
                    .map(SiteConfigRow::published)
                    .map(j -> j.path("servicePages").has(srcId))
                    .orElse(false);
            case "ABOUT" -> siteConfigRepository.find(SiteConfigKey.ABOUT)
                    .filter(s -> s.status().isPublished() && s.published() != null)
                    .isPresent();
            case "CONTACT" -> siteConfigRepository.find(SiteConfigKey.CONTACT)
                    .filter(s -> s.status().isPublished() && s.published() != null)
                    .isPresent();
            default -> false;
        };
    }

    /**
     * CJK 二元词 + 英文/数字词元召回率评分（无向量或短词查询时的稳定保底）。
     */
    public static double computeKeywordOverlap(String query, String haystack) {
        if (query == null || query.isBlank() || haystack == null || haystack.isBlank()) {
            return 0.0;
        }
        String qLower = query.toLowerCase(Locale.ROOT);
        String hLower = haystack.toLowerCase(Locale.ROOT);

        Set<String> tokens = extractTokens(qLower);
        if (tokens.isEmpty()) {
            return hLower.contains(qLower.trim()) ? 0.6 : 0.0;
        }
        int matched = 0;
        for (String tok : tokens) {
            if (hLower.contains(tok)) {
                matched++;
            }
        }
        return (double) matched / tokens.size();
    }

    static Set<String> extractTokens(String lowerText) {
        Set<String> tokens = new HashSet<>();
        StringBuilder word = new StringBuilder();
        StringBuilder cjk = new StringBuilder();
        for (int i = 0; i < lowerText.length(); i++) {
            char ch = lowerText.charAt(i);
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) {
                flushCjk(cjk, tokens);
                word.append(ch);
            } else if (isCjk(ch)) {
                flushWord(word, tokens);
                cjk.append(ch);
            } else {
                flushWord(word, tokens);
                flushCjk(cjk, tokens);
            }
        }
        flushWord(word, tokens);
        flushCjk(cjk, tokens);
        return tokens;
    }

    private static void flushWord(StringBuilder sb, Set<String> out) {
        if (sb.length() >= 2) {
            out.add(sb.toString());
        }
        sb.setLength(0);
    }

    private static void flushCjk(StringBuilder sb, Set<String> out) {
        String s = sb.toString();
        sb.setLength(0);
        if (s.length() == 1) {
            out.add(s);
            return;
        }
        for (int i = 0; i < s.length() - 1; i++) {
            String bg = s.substring(i, i + 2);
            if (!isStopBigram(bg)) {
                out.add(bg);
            }
        }
    }

    private static boolean isStopBigram(String bg) {
        return Set.of("我们", "你们", "什么", "怎么", "可以", "请问", "是否", "一下", "帮我", "我想", "你们的", "有哪些", "介绍", "了解")
                .contains(bg);
    }

    private static boolean isCjk(char ch) {
        Character.UnicodeBlock block = Character.UnicodeBlock.of(ch);
        return block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS
                || block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS
                || block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A;
    }

    public static double cosineSimilarity(List<Double> a, List<Double> b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty() || a.size() != b.size()) {
            return 0.0;
        }
        double dot = 0.0, normA = 0.0, normB = 0.0;
        for (int i = 0; i < a.size(); i++) {
            double va = a.get(i);
            double vb = b.get(i);
            dot += va * vb;
            normA += va * va;
            normB += vb * vb;
        }
        if (normA == 0.0 || normB == 0.0) {
            return 0.0;
        }
        return Math.max(0.0, dot / (Math.sqrt(normA) * Math.sqrt(normB)));
    }

    private List<Double> parseVector(String json) {
        try {
            JsonNode arr = objectMapper.readTree(json);
            if (arr == null || !arr.isArray()) return List.of();
            List<Double> list = new ArrayList<>(arr.size());
            for (JsonNode n : arr) {
                if (n != null && n.isNumber()) {
                    list.add(n.asDouble());
                }
            }
            return list;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
