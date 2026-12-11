package com.company.cms.dashboard;

import java.util.List;
import java.util.Map;

/**
 * 工作台统计。EDITOR 看不到账号数与待处理咨询，字段为 null；
 * recentPublished 仅展示已发布内容元数据，绝不暴露任何线索 PII。
 */
public record DashboardResponse(
        long publishedContents,
        long draftContents,
        Map<String, Long> contentsByType,
        Long pendingLeads,
        Long userCount,
        List<RecentPublication> recentPublished
) {
    public record RecentPublication(
            String id,
            String contentType,
            String title,
            Integer publishedVersion,
            String publishedAt
    ) {
    }
}
