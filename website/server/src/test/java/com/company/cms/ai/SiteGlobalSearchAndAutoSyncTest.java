package com.company.cms.ai;

import com.company.cms.ai.config.AiProperties;
import com.company.cms.ai.dto.AiChatStreamRequest;
import com.company.cms.ai.dto.AiPlaygroundRequest;
import com.company.cms.ai.event.CmsPublishedChangeEvent;
import com.company.cms.ai.repository.AiChatLogRepository;
import com.company.cms.ai.repository.AiKbChunkRepository;
import com.company.cms.ai.repository.AiKbDocumentRepository;
import com.company.cms.ai.service.AiAgentConfigService;
import com.company.cms.ai.service.AiChatService;
import com.company.cms.ai.service.AiModelProviderService;
import com.company.cms.ai.service.AiProtocolClient;
import com.company.cms.ai.service.AiRateLimiter;
import com.company.cms.ai.service.CmsKnowledgeEventListener;
import com.company.cms.ai.service.CmsKnowledgeSyncService;
import com.company.cms.ai.service.KbDocumentService;
import com.company.cms.ai.service.KbRetrievalService;
import com.company.cms.ai.service.SiteGlobalSearchService;
import com.company.cms.content.ContentRepository;
import com.company.cms.content.ContentRow;
import com.company.cms.content.ContentType;
import com.company.cms.content.PublicationStatus;
import com.company.cms.site.SiteConfigKey;
import com.company.cms.site.SiteConfigRepository;
import com.company.cms.system.AuditLogService;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SiteGlobalSearchAndAutoSyncTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void publishedEventSyncsWhenEnabledAndSkipsWhenDisabled() {
        CmsKnowledgeSyncService syncSvc = mock(CmsKnowledgeSyncService.class);
        AiAgentConfigService cfgSvc = mock(AiAgentConfigService.class);
        CmsKnowledgeEventListener listener = new CmsKnowledgeEventListener(syncSvc, cfgSvc);

        when(cfgSvc.isGlobalSiteSearchEnabled()).thenReturn(true);
        listener.onCmsPublishedChange(CmsPublishedChangeEvent.contentChanged(
                ContentType.PRODUCT, 46L, CmsPublishedChangeEvent.ChangeAction.PUBLISHED, 1L));
        verify(syncSvc).syncSingleContent(ContentType.PRODUCT, 46L, 1L);

        when(cfgSvc.isGlobalSiteSearchEnabled()).thenReturn(false);
        listener.onCmsPublishedChange(CmsPublishedChangeEvent.contentChanged(
                ContentType.CASE, 60L, CmsPublishedChangeEvent.ChangeAction.PUBLISHED, 1L));
        verify(syncSvc, never()).syncSingleContent(ContentType.CASE, 60L, 1L);
    }

    @Test
    void offlineAndDeletedEventsUnconditionallyDisableEvenWhenToggleOff() {
        CmsKnowledgeSyncService syncSvc = mock(CmsKnowledgeSyncService.class);
        AiAgentConfigService cfgSvc = mock(AiAgentConfigService.class);
        CmsKnowledgeEventListener listener = new CmsKnowledgeEventListener(syncSvc, cfgSvc);

        when(cfgSvc.isGlobalSiteSearchEnabled()).thenReturn(false);

        listener.onCmsPublishedChange(CmsPublishedChangeEvent.contentChanged(
                ContentType.NEWS, 71L, CmsPublishedChangeEvent.ChangeAction.OFFLINE, 2L));
        listener.onCmsPublishedChange(CmsPublishedChangeEvent.contentChanged(
                ContentType.CASE, 88L, CmsPublishedChangeEvent.ChangeAction.DELETED, 2L));

        verify(syncSvc).disableSingleContent(ContentType.NEWS, 71L, 2L);
        verify(syncSvc).disableSingleContent(ContentType.CASE, 88L, 2L);
    }

    @Test
    void liveSearchNeverReturnsDraftOrOfflineContentAndRespectsScopes() {
        ContentRepository contentRepo = mock(ContentRepository.class);
        SiteConfigRepository siteRepo = mock(SiteConfigRepository.class);
        CmsKnowledgeSyncService syncSvc = new CmsKnowledgeSyncService(
                contentRepo, siteRepo, mock(AiKbDocumentRepository.class),
                mock(AiKbChunkRepository.class), mock(KbDocumentService.class), mock(AuditLogService.class));

        ObjectNode pubJson = objectMapper.createObjectNode();
        pubJson.put("title", "智能物流调度系统");
        pubJson.put("summary", "覆盖内贸外贸拖车报关调度");

        ObjectNode draftJson = objectMapper.createObjectNode();
        draftJson.put("title", "绝密未发布草稿量子跃迁");
        draftJson.put("summary", "绝密未发布草稿量子跃迁内容");

        ContentRow publishedProduct = new ContentRow(
                46L, ContentType.PRODUCT, pubJson, pubJson, PublicationStatus.PUBLISHED,
                1, 1, 0, "智能物流调度系统", null, 1, null,
                LocalDateTime.now(), LocalDateTime.now(), false
        );
        ContentRow unpublishedDraft = new ContentRow(
                99L, ContentType.PRODUCT, draftJson, null, PublicationStatus.UNPUBLISHED,
                1, null, 0, null, null, null, null,
                null, LocalDateTime.now(), false
        );
        ContentRow offlineCase = new ContentRow(
                77L, ContentType.CASE, pubJson, pubJson, PublicationStatus.OFFLINE,
                1, 1, 0, "已下线案例", null, 1, null,
                LocalDateTime.now(), LocalDateTime.now(), false
        );

        when(contentRepo.findPublished(ContentType.PRODUCT, null, null, false, 0, 100))
                .thenReturn(List.of(publishedProduct, unpublishedDraft, offlineCase));
        when(contentRepo.findPublished(ContentType.SOLUTION, null, null, false, 0, 100))
                .thenReturn(List.of());
        when(contentRepo.findPublished(ContentType.CASE, null, null, false, 0, 100))
                .thenReturn(List.of(offlineCase));

        SiteGlobalSearchService searchSvc = new SiteGlobalSearchService(contentRepo, siteRepo, syncSvc);

        List<KbRetrievalService.RetrievedChunk> draftHits =
                searchSvc.search("绝密未发布草稿量子跃迁", Set.of("PRODUCT", "CASE"), 5, 0.2);
        assertTrue(draftHits.isEmpty(), "Draft/offline content must never be returned");

        List<KbRetrievalService.RetrievedChunk> scopeExcluded =
                searchSvc.search("智能物流调度系统", Set.of("CASE"), 5, 0.1);
        assertTrue(scopeExcluded.isEmpty(), "Excluded scope must not return PRODUCT hits");

        List<KbRetrievalService.RetrievedChunk> productHits =
                searchSvc.search("智能物流调度系统", Set.of("PRODUCT"), 5, 0.1);
        assertEquals(1, productHits.size());
        assertEquals("LIVE_SITE", productHits.get(0).sourceOrigin());
        assertEquals("46", productHits.get(0).sourceContentId());
    }

    @Test
    void playgroundSkipsLiveGlobalSearchWhenDisabledInConfig() {
        ObjectMapper om = new ObjectMapper();
        AiAgentConfigService cfgSvc = mock(AiAgentConfigService.class);
        AiModelProviderService provSvc = mock(AiModelProviderService.class);
        AiProtocolClient protoClient = mock(AiProtocolClient.class);
        KbRetrievalService retSvc = mock(KbRetrievalService.class);
        SiteGlobalSearchService liveSearchSvc = mock(SiteGlobalSearchService.class);

        ObjectNode draftCfg = om.createObjectNode();
        draftCfg.put("globalSiteSearchEnabled", false);
        when(cfgSvc.effectiveDraftJson()).thenReturn(draftCfg);
        when(provSvc.resolveEffectiveConfig(any())).thenReturn(new AiProtocolClient.ProtocolConfig(
                "OPENAI_COMPAT", "OPENAI", "https://api.openai.com", "/v1/chat/completions", "/v1/embeddings",
                "gpt-4o-mini", "", "{}", "", "choices[0].delta.content", "data[0].embedding",
                "", 30, 0.3
        ));
        when(retSvc.retrieve(anyString(), anyInt(), anyDouble(), any())).thenReturn(List.of(
                new KbRetrievalService.RetrievedChunk(
                        1L, 10L, "KB 文档", "MANUAL", "产品能力",
                        null, null, "概述", "物流调度系统", 0.8, 0.0, 0.8, 0.8, "KB"
                )
        ));

        AiChatService chatSvc = new AiChatService(
                new AiProperties(), cfgSvc, provSvc, protoClient, retSvc, liveSearchSvc,
                mock(ContentRepository.class), mock(SiteConfigRepository.class),
                mock(AiChatLogRepository.class), mock(AiKbChunkRepository.class),
                mock(KbDocumentService.class), new AiRateLimiter(), mock(AuditLogService.class), om
        );

        chatSvc.playgroundTest(new AiPlaygroundRequest("物流调度系统", List.of()));
        verify(liveSearchSvc, never()).search(anyString(), any(), anyInt(), anyDouble());
    }

    @Test
    void directNewsListingRespectsRequestedCountAndExcludesNonPublished() throws Exception {
        ContentRepository contentRepo = mock(ContentRepository.class);
        SiteConfigRepository configRepo = mock(SiteConfigRepository.class);
        tools.jackson.databind.ObjectMapper om = new tools.jackson.databind.ObjectMapper();

        var n1 = new ContentRow(
                101L, ContentType.NEWS, null,
                om.readTree("{\"title\":\"新闻一\",\"summary\":\"摘要一\",\"publishedAt\":\"2026-05-01T10:00:00\"}"),
                PublicationStatus.PUBLISHED, 1, 1, 1, "新闻一", null, 1,
                java.time.LocalDateTime.of(2026, 5, 1, 10, 0),
                java.time.LocalDateTime.of(2026, 5, 1, 10, 0),
                java.time.LocalDateTime.of(2026, 5, 1, 10, 0), false
        );
        var n2 = new ContentRow(
                102L, ContentType.NEWS, null,
                om.readTree("{\"title\":\"新闻二\",\"summary\":\"摘要二\",\"publishedAt\":\"2026-06-15T10:00:00\"}"),
                PublicationStatus.PUBLISHED, 1, 1, 1, "新闻二", null, 2,
                java.time.LocalDateTime.of(2026, 6, 15, 10, 0),
                java.time.LocalDateTime.of(2026, 6, 15, 10, 0),
                java.time.LocalDateTime.of(2026, 6, 15, 10, 0), false
        );
        var nOffline = new ContentRow(
                103L, ContentType.NEWS, null,
                om.readTree("{\"title\":\"已下线新闻\",\"summary\":\"不应出现\"}"),
                PublicationStatus.OFFLINE, 1, 1, 1, "已下线新闻", null, 3,
                java.time.LocalDateTime.of(2026, 7, 1, 10, 0),
                java.time.LocalDateTime.of(2026, 7, 1, 10, 0),
                java.time.LocalDateTime.of(2026, 7, 1, 10, 0), false
        );
        var nDraft = new ContentRow(
                104L, ContentType.NEWS,
                om.readTree("{\"title\":\"未发布新闻\",\"summary\":\"不应出现\"}"),
                null,
                PublicationStatus.UNPUBLISHED, 1, null, 1, null, null, 4,
                java.time.LocalDateTime.of(2026, 8, 1, 10, 0),
                null,
                java.time.LocalDateTime.of(2026, 8, 1, 10, 0), false
        );

        when(contentRepo.findPublished(ContentType.NEWS, null, null, true, 0, 5))
                .thenReturn(List.of(n1, n2, nOffline, nDraft));
        when(contentRepo.findPublished(
                org.mockito.ArgumentMatchers.eq(ContentType.NEWS),
                org.mockito.ArgumentMatchers.isNull(),
                anyString(),
                org.mockito.ArgumentMatchers.eq(false),
                anyInt(),
                anyInt()))
                .thenReturn(List.of());

        var syncSvc = mock(com.company.cms.ai.service.CmsKnowledgeSyncService.class);
        when(syncSvc.renderContentMarkdown(any(), any(), anyString())).thenReturn("");

        SiteGlobalSearchService svc = new SiteGlobalSearchService(
                contentRepo, configRepo, syncSvc);
        var hits = svc.search("推荐最近的五个新闻", java.util.Set.of("NEWS"), 5, 0.0);

        verify(contentRepo).findPublished(ContentType.NEWS, null, null, true, 0, 5);
        assertEquals(2, hits.size());
        assertEquals("102", hits.get(0).sourceContentId());
        assertEquals("101", hits.get(1).sourceContentId());
        assertTrue(hits.get(0).content().contains("发布日期：2026-06-15"));
        assertTrue(hits.get(0).content().contains("标题：新闻二"));
        assertTrue(hits.get(0).content().contains("摘要：摘要二"));
        org.junit.jupiter.api.Assertions.assertFalse(hits.stream().anyMatch(h -> h.content().contains("不应出现")));
    }

    @Test
    void directSectionIntentsTriggerProductCaseAndContactPublishedRetrieval() throws Exception {
        ContentRepository contentRepo = mock(ContentRepository.class);
        SiteConfigRepository configRepo = mock(SiteConfigRepository.class);
        tools.jackson.databind.ObjectMapper om = new tools.jackson.databind.ObjectMapper();

        var prod = new ContentRow(
                201L, ContentType.PRODUCT, null,
                om.readTree("{\"title\":\"智能调度平台\",\"summary\":\"核心产品\"}"),
                PublicationStatus.PUBLISHED, 1, 1, 1, "智能调度平台", null, 1,
                null, java.time.LocalDateTime.of(2026, 5, 1, 10, 0),
                java.time.LocalDateTime.of(2026, 5, 1, 10, 0), false
        );
        var kase = new ContentRow(
                301L, ContentType.CASE, null,
                om.readTree("{\"title\":\"华东冷链案例\",\"summary\":\"标杆案例\"}"),
                PublicationStatus.PUBLISHED, 1, 1, 1, "华东冷链案例", null, 1,
                null, java.time.LocalDateTime.of(2026, 5, 1, 10, 0),
                java.time.LocalDateTime.of(2026, 5, 1, 10, 0), false
        );
        var contactRow = new com.company.cms.site.SiteConfigRow(
                1L, com.company.cms.site.SiteConfigKey.CONTACT, null,
                om.readTree("{\"phone\":\"400-800-1234\",\"address\":\"上海市浦东新区\"}"),
                PublicationStatus.PUBLISHED, 1, 1, 1,
                java.time.LocalDateTime.of(2026, 5, 1, 10, 0)
        );

        when(contentRepo.findPublished(ContentType.PRODUCT, null, null, false, 0, 8))
                .thenReturn(List.of(prod));
        when(contentRepo.findPublished(ContentType.CASE, null, null, false, 0, 6))
                .thenReturn(List.of(kase));
        when(configRepo.find(com.company.cms.site.SiteConfigKey.CONTACT))
                .thenReturn(java.util.Optional.of(contactRow));

        var syncSvc = mock(com.company.cms.ai.service.CmsKnowledgeSyncService.class);
        when(syncSvc.renderContactMarkdown(any()))
                .thenReturn("联系电话：400-800-1234\n公司地址：上海市浦东新区");

        SiteGlobalSearchService svc = new SiteGlobalSearchService(
                contentRepo, configRepo, syncSvc);

        var prodHits = svc.search("有哪些产品", java.util.Set.of("PRODUCT"), 5, 0.0);
        assertEquals(1, prodHits.size());
        assertEquals("智能调度平台", prodHits.get(0).documentTitle());

        var caseHits = svc.search("有哪些标杆客户案例", java.util.Set.of("CASE"), 5, 0.0);
        assertEquals(1, caseHits.size());
        assertEquals("华东冷链案例", caseHits.get(0).documentTitle());

        var contactHits = svc.search("你们的联系方式和地址是什么", java.util.Set.of("CONTACT"), 5, 0.0);
        assertEquals(1, contactHits.size());
        assertTrue(contactHits.get(0).content().contains("400-800-1234"));
        assertTrue(contactHits.get(0).content().contains("上海市浦东新区"));
    }
}
