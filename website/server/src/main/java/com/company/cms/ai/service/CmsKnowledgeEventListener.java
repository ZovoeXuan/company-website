package com.company.cms.ai.service;

import com.company.cms.ai.event.CmsPublishedChangeEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 监听 CMS 发布/下线/删除事件，异步增量同步或清理 AI 知识库。
 * 下线/删除事件无条件清理，绝不受开关影响。
 */
@Component
public class CmsKnowledgeEventListener {

    private static final Logger log = LoggerFactory.getLogger(CmsKnowledgeEventListener.class);

    private final CmsKnowledgeSyncService syncService;
    private final AiAgentConfigService configService;

    public CmsKnowledgeEventListener(CmsKnowledgeSyncService syncService,
                                     AiAgentConfigService configService) {
        this.syncService = syncService;
        this.configService = configService;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCmsPublishedChange(CmsPublishedChangeEvent event) {
        if (event == null) {
            return;
        }
        try {
            if (event.targetKind() == CmsPublishedChangeEvent.TargetKind.CONTENT) {
                if (event.action() == CmsPublishedChangeEvent.ChangeAction.OFFLINE
                        || event.action() == CmsPublishedChangeEvent.ChangeAction.DELETED) {
                    syncService.disableSingleContent(event.contentType(), event.contentId(), event.actorId());
                    return;
                }
                if (event.action() == CmsPublishedChangeEvent.ChangeAction.PUBLISHED
                        && configService.isGlobalSiteSearchEnabled()) {
                    syncService.syncSingleContent(event.contentType(), event.contentId(), event.actorId());
                }
                return;
            }
            if (event.targetKind() == CmsPublishedChangeEvent.TargetKind.SITE_CONFIG
                    && event.action() == CmsPublishedChangeEvent.ChangeAction.PUBLISHED
                    && configService.isGlobalSiteSearchEnabled()) {
                syncService.syncSiteConfigKey(event.siteConfigKey(), event.actorId());
            }
        } catch (Exception ex) {
            log.warn("Failed to process CMS knowledge sync event {}: {}", event, ex.getMessage());
        }
    }
}
