package com.company.cms.ai.dto;

import tools.jackson.databind.JsonNode;

public record AiProviderProbeRequest(
        Long providerId,
        String protocolType,
        String baseUrl,
        Boolean useFullUrl,
        String apiKey,
        String defaultModel,
        JsonNode advancedJson
) {
}
