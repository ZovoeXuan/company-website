package com.company.cms.ai.repository;

import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;

public record AiAgentConfigRow(
        long id,
        String configKey,
        JsonNode draft,
        JsonNode published,
        String publicationStatus,
        int draftVersion,
        Integer publishedVersion,
        int lockVersion,
        LocalDateTime publishedAt,
        LocalDateTime updatedAt
) {
    public boolean isPublished() {
        return "PUBLISHED".equals(publicationStatus) && published != null;
    }

    public boolean hasUnpublishedChanges() {
        return !"PUBLISHED".equals(publicationStatus) || publishedVersion == null
                || draftVersion > publishedVersion;
    }
}
