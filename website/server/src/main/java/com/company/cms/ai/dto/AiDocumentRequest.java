package com.company.cms.ai.dto;

public record AiDocumentRequest(
        String title,
        String docType,
        String categoryTag,
        String rawContent,
        Boolean enabled,
        Integer expectedLockVersion
) {
}
