package com.company.cms.ai.repository;

import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;

public record AiModelProviderRow(
        long id,
        String name,
        String remark,
        String protocolType,
        String baseUrl,
        boolean useFullUrl,
        String apiKeyEncrypted,
        String apiKeyMasked,
        String defaultModel,
        String embeddingModel,
        JsonNode advancedJson,
        boolean isActive,
        String lastTestStatus,
        Integer lastTestLatencyMs,
        int lockVersion,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
