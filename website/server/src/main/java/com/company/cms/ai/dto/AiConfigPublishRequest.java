package com.company.cms.ai.dto;

public record AiConfigPublishRequest(
        int expectedLockVersion,
        int expectedDraftVersion
) {
}
