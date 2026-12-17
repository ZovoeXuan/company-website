package com.company.cms.ai.dto;

import tools.jackson.databind.JsonNode;

public record AiConfigDraftRequest(
        JsonNode draft,
        int expectedLockVersion
) {
}
