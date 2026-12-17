package com.company.cms.ai.event;

import com.company.cms.content.ContentType;
import com.company.cms.site.SiteConfigKey;

/**
 * CMS 已发布内容/配置变更领域事件，用于驱动 AI 知识库异步增量同步或下线清理。
 */
public record CmsPublishedChangeEvent(
        TargetKind targetKind,
        ContentType contentType,
        Long contentId,
        SiteConfigKey siteConfigKey,
        ChangeAction action,
        Long actorId
) {
    public enum TargetKind {
        CONTENT,
        SITE_CONFIG
    }

    public enum ChangeAction {
        PUBLISHED,
        OFFLINE,
        DELETED
    }

    public static CmsPublishedChangeEvent contentChanged(ContentType contentType, long contentId,
                                                         ChangeAction action, Long actorId) {
        return new CmsPublishedChangeEvent(TargetKind.CONTENT, contentType, contentId, null, action, actorId);
    }

    public static CmsPublishedChangeEvent siteConfigChanged(SiteConfigKey key, ChangeAction action, Long actorId) {
        return new CmsPublishedChangeEvent(TargetKind.SITE_CONFIG, null, null, key, action, actorId);
    }
}
