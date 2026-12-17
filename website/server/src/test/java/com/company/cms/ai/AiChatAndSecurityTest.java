package com.company.cms.ai;

import com.company.cms.ai.config.AiProperties;
import com.company.cms.ai.controller.AdminAiController;
import com.company.cms.ai.dto.AiChatStreamRequest;
import com.company.cms.ai.dto.AiPlaygroundRequest;
import com.company.cms.ai.repository.AiChatLogRepository;
import com.company.cms.ai.repository.AiKbChunkRepository;
import com.company.cms.ai.service.AiAgentConfigService;
import com.company.cms.ai.service.AiChatService;
import com.company.cms.ai.service.AiModelProviderService;
import com.company.cms.ai.service.AiProtocolClient;
import com.company.cms.ai.service.AiRateLimiter;
import com.company.cms.ai.service.KbDocumentService;
import com.company.cms.ai.service.KbRetrievalService;
import com.company.cms.ai.service.SiteGlobalSearchService;
import com.company.cms.content.ContentRepository;
import com.company.cms.lead.LeadSourcePosition;
import com.company.cms.site.SiteConfigRepository;
import com.company.cms.system.AuditLogService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import tools.jackson.databind.ObjectMapper;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiChatAndSecurityTest {

    @Test
    void detectsExplicitOutOfScopeQueries() {
        assertTrue(AiChatService.isExplicitOutOfScope("你们能帮我做企业财务报税吗？"));
        assertTrue(AiChatService.isExplicitOutOfScope("可以帮忙开发餐饮小程序吗"));
        assertTrue(AiChatService.isBrowseIntent("我想自由浏览原版官网"));
        assertTrue(AiChatService.isBrowseIntent("带我进入官网"));
    }

    @Test
    void retrievalFiltersOutUnpublishedOrOfflineCmsSyncSources() {
        AiKbChunkRepository chunkRepo = mock(AiKbChunkRepository.class);
        ContentRepository contentRepo = mock(ContentRepository.class);
        SiteConfigRepository siteConfigRepo = mock(SiteConfigRepository.class);
        AiProtocolClient protocolClient = mock(AiProtocolClient.class);

        AiKbChunkRepository.SearchCandidate offlineCms = new AiKbChunkRepository.SearchCandidate(
                10L, 100L, "未发布测试产品", "CMS_SYNC", "产品能力",
                "PRODUCT", "999", 0, "未发布", "物流调度系统核心功能", null, 1.0
        );
        AiKbChunkRepository.SearchCandidate manualDoc = new AiKbChunkRepository.SearchCandidate(
                11L, 101L, "已启用产品手册", "MANUAL", "产品能力",
                null, null, 0, "核心能力", "物流调度系统支持全流程追踪与调度", null, 0.9
        );

        when(chunkRepo.searchFulltext(anyString(), anyInt())).thenReturn(List.of(offlineCms, manualDoc));
        when(chunkRepo.findAllActiveCandidates(anyInt())).thenReturn(List.of(offlineCms, manualDoc));
        when(contentRepo.findPublishedById(999L)).thenReturn(Optional.empty());

        KbRetrievalService service = new KbRetrievalService(
                chunkRepo, contentRepo, siteConfigRepo, protocolClient, new ObjectMapper());
        List<KbRetrievalService.RetrievedChunk> hits = service.retrieve("物流调度系统", 5, 0.2, null);

        assertEquals(1, hits.size());
        assertEquals(11L, hits.get(0).chunkId());
    }

    @Test
    void adminEndpointsEnforceAdminRoleWhereRequired() throws Exception {
        Class<AdminAiController> clazz = AdminAiController.class;
        for (String methodName : List.of("publish", "testConnection", "deleteDocument", "syncCms", "listLogs", "toFaq")) {
            Method target = null;
            for (Method m : clazz.getDeclaredMethods()) {
                if (m.getName().equals(methodName)) {
                    target = m;
                    break;
                }
            }
            assertNotNull(target, "Method not found: " + methodName);
            PreAuthorize ann = target.getAnnotation(PreAuthorize.class);
            assertNotNull(ann, methodName + " must declare @PreAuthorize");
            assertEquals("hasRole('ADMIN')", ann.value());
        }
    }

    @Test
    void leadSourcePositionAcceptsAiAgent() {
        assertEquals(LeadSourcePosition.AI_AGENT, LeadSourcePosition.parse("AI_AGENT"));
    }

    @Test
    void estimatesTokensWithCjkWeightingAndRetainsWholeNewestRounds() {
        int cjkTokens = AiChatService.estimateTokens("供应链数字化"); // 5 * 1.5 + 8 = 15.5 -> 16
        int enTokens = AiChatService.estimateTokens("hello world"); // 10*0.35 + 0.25 + 8 = 11.75 -> 12
        assertTrue(cjkTokens > enTokens);

        List<AiChatStreamRequest.HistoryTurn> history = List.of(
                new AiChatStreamRequest.HistoryTurn("user", "第一轮问题：".repeat(30)),
                new AiChatStreamRequest.HistoryTurn("assistant", "第一轮完整回答：".repeat(40)),
                new AiChatStreamRequest.HistoryTurn("user", "第二轮问题：介绍智能手表"),
                new AiChatStreamRequest.HistoryTurn("assistant", "第二轮完整回答：1. W300 定位手表；2. 工业传感")
        );
        int r2Tokens = AiChatService.estimateTokens(history.get(2).content())
                + AiChatService.estimateTokens(history.get(3).content());

        List<AiChatStreamRequest.HistoryTurn> selected = AiChatService.selectHistoryWithinBudget(history, r2Tokens + 5);
        assertEquals(2, selected.size());
        assertEquals("第二轮问题：介绍智能手表", selected.get(0).content());
        assertEquals("第二轮完整回答：1. W300 定位手表；2. 工业传感", selected.get(1).content());
    }

    @Test
    void handlesNumericFollowUpReplyInFallbackMode() {
        ObjectMapper om = new ObjectMapper();
        AiAgentConfigService cfgSvc = mock(AiAgentConfigService.class);
        AiModelProviderService provSvc = mock(AiModelProviderService.class);
        AiProtocolClient protoClient = mock(AiProtocolClient.class);
        KbRetrievalService retSvc = mock(KbRetrievalService.class);

        when(cfgSvc.effectiveDraftJson()).thenReturn(om.createObjectNode());
        when(provSvc.resolveEffectiveConfig(any())).thenReturn(new AiProtocolClient.ProtocolConfig(
                "OPENAI_COMPAT", "OPENAI", "https://api.openai.com", "/v1/chat/completions", "/v1/embeddings",
                "gpt-4o-mini", "", "{}", "", "choices[0].delta.content", "data[0].embedding",
                "", 30, 0.3
        ));
        when(retSvc.retrieve(anyString(), anyInt(), anyDouble(), any())).thenReturn(List.of());

        AiChatService chatSvc = new AiChatService(
                new AiProperties(), cfgSvc, provSvc, protoClient, retSvc,
                mock(SiteGlobalSearchService.class),
                mock(ContentRepository.class), mock(SiteConfigRepository.class),
                mock(AiChatLogRepository.class), mock(AiKbChunkRepository.class),
                mock(KbDocumentService.class), new AiRateLimiter(), mock(AuditLogService.class), om
        );

        AiPlaygroundRequest req = new AiPlaygroundRequest("1", List.of(
                new AiChatStreamRequest.HistoryTurn("user", "介绍供应链产品"),
                new AiChatStreamRequest.HistoryTurn("assistant",
                        "为您提供以下方案：\n\n1. **智能物流调度系统**：支持内贸外贸拖车报关订单自动拆分。\n\n2. **W300 智能手表**：融合定位与工单打卡。")
        ));
        Map<String, Object> res = chatSvc.playgroundTest(req);
        assertEquals("HIT", res.get("hitStatus"));
        String reply = String.valueOf(res.get("reply"));
        assertTrue(reply.contains("智能物流调度系统"), "Expected numeric selection 1 to expand item 1, got: " + reply);
    }

    @Test
    void detectsUpstreamContextLengthErrors() {
        assertTrue(AiChatService.isContextLengthError(new RuntimeException("HTTP 400: context_length_exceeded")));
        assertTrue(AiChatService.isContextLengthError(new RuntimeException(
                new IllegalStateException("This model's maximum context length is 128000 tokens"))));
        assertFalse(AiChatService.isContextLengthError(new RuntimeException("Connection timed out")));
    }

    @Test
    void deduplicatesCardsByCoverUrlAndSimilarTitleAndPrioritizesDiversity() {
        List<Map<String, Object>> candidates = List.of(
                Map.of("id", "60", "contentType", "CASE", "title", "珠海港环通供应链数字化标杆项目", "coverUrl", "/api/public/media/101"),
                Map.of("id", "71", "contentType", "NEWS", "title", "珠海港环通供应链项目荣获行业大奖", "coverUrl", "/api/public/media/202"),
                Map.of("id", "46", "contentType", "PRODUCT", "title", "智慧物流调度系统", "coverUrl", "/api/public/media/101"),
                Map.of("id", "supply-chain", "contentType", "SERVICE_PAGE", "title", "打造数字供应链体系", "coverUrl", "/api/public/media/303"),
                Map.of("id", "47", "contentType", "PRODUCT", "title", "W300 融合定位智能手表", "coverUrl", "/api/public/media/404")
        );

        List<Map<String, Object>> deduped = AiChatService.deduplicateCards(candidates, 3);
        assertEquals(3, deduped.size());
        assertEquals("CASE", deduped.get(0).get("contentType"));
        assertEquals("SERVICE_PAGE", deduped.get(1).get("contentType"));
        assertEquals("PRODUCT", deduped.get(2).get("contentType"));
        assertEquals("47", deduped.get(2).get("id"));
    }
}
