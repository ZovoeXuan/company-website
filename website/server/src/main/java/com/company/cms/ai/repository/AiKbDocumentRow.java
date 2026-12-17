package com.company.cms.ai.repository;

import java.time.LocalDateTime;

public record AiKbDocumentRow(
        long id,
        String title,
        String docType,
        String categoryTag,
        String sourceKey,
        String sourceContentType,
        String sourceContentId,
        String rawContent,
        boolean enabled,
        int chunkCount,
        String syncStatus,
        String lastError,
        int lockVersion,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        boolean deleted
) {
}
