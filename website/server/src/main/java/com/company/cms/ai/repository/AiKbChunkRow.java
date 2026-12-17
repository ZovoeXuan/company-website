package com.company.cms.ai.repository;

import java.time.LocalDateTime;

public record AiKbChunkRow(
        long id,
        long documentId,
        int chunkIndex,
        String heading,
        String content,
        int charCount,
        String embeddingModel,
        String embeddingJson,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
