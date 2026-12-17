package com.company.cms.ai.dto;

import tools.jackson.databind.JsonNode;

public record AiProviderRequest(
        String name,
        String remark,
        String protocolType,
        String baseUrl,
        Boolean useFullUrl,
        String apiKey,
        Boolean clearApiKey,
        String defaultModel,
        String embeddingModel,
        JsonNode advancedJson,
        Boolean activateNow,
        Integer expectedLockVersion
) {
}
