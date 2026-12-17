package com.company.cms.ai.repository;

import java.time.LocalDateTime;

public record AiChatLogRow(
        long id,
        String sessionId,
        String userQuery,
        String assistantReply,
        String hitStatus,
        String matchedChunkIdsJson,
        String recommendedCardsJson,
        int latencyMs,
        String feedback,
        Long convertedFaqDocId,
        String clientIpHash,
        LocalDateTime createdAt
) {
}
